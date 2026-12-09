/*
 * SaltUI
 * Copyright (C) 2026 Moriafly
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.moriafly.salt.ui.sheet.internal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import kotlinx.coroutines.flow.first

/**
 * Main-thread registry: only the owning window's sheets coordinate their scrims.
 */
private val coordinators = mutableMapOf<WindowInfo, SheetHostCoordinator>()

internal class SheetHostCoordinator {
    private val presentations = mutableStateListOf<SheetLease>()
    private val requests = mutableStateListOf<SheetLease>()
    private var registeredCount = 0

    val isUnused: Boolean get() = registeredCount == 0
    val hasVisibleSheet: Boolean get() = requests.isNotEmpty()
    val activeLease: SheetLease? get() = requests.lastOrNull()

    val scrimAlpha: Float by derivedStateOf(structuralEqualityPolicy()) {
        val progress = presentations.fold(0f) { total, lease ->
            total + lease.state.scrimProgress
        }
        SheetDefaults.SCRIM_OPACITY * progress.coerceIn(0f, 1f)
    }

    // The background scrim stays below the oldest surface until that surface finishes exiting.
    val holder: SheetLease? get() = presentations.firstOrNull()

    fun updateWindowAttachment(lease: SheetLease, attached: Boolean) {
        lease.windowAttached = attached
    }

    fun register() {
        registeredCount++
    }

    fun addRequest(lease: SheetLease) {
        requests.add(lease)
    }

    fun removeRequest(lease: SheetLease) {
        requests.remove(lease)
    }

    fun acquire(lease: SheetLease) {
        if (lease !in presentations) presentations.add(lease)
    }

    suspend fun awaitPresentationReady() {
        snapshotFlow { activeLease?.state?.ready != false }.first { it }
        // Start the transitions after the incoming surface has been measured.
        withFrameNanos { }
    }

    fun release(lease: SheetLease) {
        presentations.remove(lease)
    }

    fun unregister(lease: SheetLease) {
        registeredCount--
        updateWindowAttachment(lease = lease, attached = false)
        release(lease)
    }
}

internal class SheetLease(
    val coordinator: SheetHostCoordinator,
    val state: SheetTransitionState
) {
    // Android uses attachment only to avoid yielding focus to the owner during replacement.
    var windowAttached by mutableStateOf(false)

    val scrimAlpha: Float
        get() = if (coordinator.holder === this) {
            coordinator.scrimAlpha
        } else {
            0f
        }
}

@Composable
internal fun rememberSheetLease(
    visible: Boolean,
    state: SheetTransitionState
): SheetLease {
    val owner = LocalWindowInfo.current
    val lease = remember(owner) {
        val coordinator = coordinators.getOrPut(owner) { SheetHostCoordinator() }
        SheetLease(coordinator = coordinator, state = state)
    }
    val coordinator = lease.coordinator
    DisposableEffect(lease) {
        // The previous window lease may have been disposed earlier in the same apply pass.
        coordinators.getOrPut(owner) { coordinator }
        coordinator.register()
        onDispose {
            coordinator.unregister(lease)
            if (coordinator.isUnused && coordinators[owner] === coordinator) {
                coordinators.remove(owner)
            }
        }
    }
    if (visible) {
        DisposableEffect(lease) {
            coordinator.addRequest(lease)
            onDispose { coordinator.removeRequest(lease) }
        }
    }
    return lease
}
