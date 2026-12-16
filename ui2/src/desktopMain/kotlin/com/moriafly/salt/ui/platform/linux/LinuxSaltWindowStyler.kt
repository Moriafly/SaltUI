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

package com.moriafly.salt.ui.platform.linux

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.IntSize
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.platform.linux.decoration.KWinBlurCoordinates
import com.moriafly.salt.ui.platform.linux.x11.LinuxX11
import com.moriafly.salt.ui.platform.linux.x11.usesX11Toolkit
import com.moriafly.salt.ui.window.SaltWindowBackgroundType
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.platform.unix.X11
import java.awt.Color
import java.awt.Window
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import kotlin.math.roundToInt
import kotlin.math.sqrt

@OptIn(UnstableSaltUiApi::class)
@Composable
internal fun rememberLinuxSaltWindowStyler(
    window: Window,
    backgroundType: SaltWindowBackgroundType,
    clientShadow: Boolean
): LinuxSaltWindowStyler? {
    if (backgroundType != SaltWindowBackgroundType.BackdropBlur || !backgroundType.isSupported()) {
        return null
    }
    val styler = remember(window, clientShadow) { LinuxSaltWindowStyler(window) }
    DisposableEffect(styler) {
        onDispose(styler.attach(clientShadow))
    }
    return styler
}

internal class LinuxSaltWindowStyler(
    private val window: Window
) {
    private var region: List<Int>? = null

    fun attach(clientShadow: Boolean): () -> Unit {
        val previousBackground = window.background
        val needsTransparency = window.isOpaque &&
            window.graphicsConfiguration.device.fullScreenWindow !== window
        if (needsTransparency) {
            window.background = Color(0, 0, 0, 0)
        }
        val listener = HierarchyListener { event ->
            if (event.changeFlags and HierarchyEvent.DISPLAYABILITY_CHANGED.toLong() != 0L) {
                setBlurRegion(enabled = true, rectangles = region)
            }
        }
        window.addHierarchyListener(listener)
        setBlurRegion(enabled = true, rectangles = region)
        return {
            window.removeHierarchyListener(listener)
            setBlurRegion(enabled = false)
            if (needsTransparency && !clientShadow) {
                window.background = previousBackground
            }
        }
    }

    suspend fun updateBackground(
        contentSize: IntSize,
        margin: Int,
        radius: Float
    ) {
        val newRegion = if (radius > 0f && contentSize.width > 0 && contentSize.height > 0) {
            val origin = if (margin == 0) {
                0
            } else {
                when (KWinBlurCoordinates.frameRelative()) {
                    true -> 0
                    false -> margin
                    null -> null
                }
            }
            origin?.let { roundedBlurRegion(contentSize, radius, it) }
        } else {
            null
        }
        if (region != newRegion) {
            region = newRegion
            setBlurRegion(enabled = true, rectangles = newRegion)
        }
    }

    private fun setBlurRegion(
        enabled: Boolean,
        rectangles: List<Int>? = null
    ) {
        if (!window.isDisplayable || !usesX11Toolkit) {
            return
        }
        val x11 = try {
            LinuxX11.INSTANCE
        } catch (_: LinkageError) {
            return
        }
        val display = x11.XOpenDisplay(null) ?: return
        try {
            val windowId = Native.getComponentID(window)
            if (windowId == 0L) {
                return
            }
            val xid = X11.Window(windowId)
            val atom = x11.XInternAtom(display, LinuxX11.BLUR_BEHIND_REGION, false) ?: return
            if (enabled) {
                // A present, empty CARDINAL property requests the whole content rectangle.
                val count = rectangles?.size ?: 0
                val buffer = if (count > 0) Memory(count.toLong() * NativeLong.SIZE) else null
                buffer.use { data ->
                    if (data != null && rectangles != null) {
                        rectangles.forEachIndexed { index, value ->
                            val offset = index.toLong() * NativeLong.SIZE
                            data.setNativeLong(offset, NativeLong(value.toLong()))
                        }
                    }
                    x11.XChangeProperty(
                        display,
                        xid,
                        atom,
                        X11.XA_CARDINAL,
                        32,
                        X11.PropModeReplace,
                        data,
                        count
                    )
                }
            } else {
                x11.XDeleteProperty(display, xid, atom)
            }
        } catch (failure: RuntimeException) {
            System.getLogger(LinuxX11::class.java.name)
                .log(System.Logger.Level.WARNING, "Failed to update window blur", failure)
        } finally {
            x11.XCloseDisplay(display)
        }
    }
}

private fun roundedBlurRegion(
    size: IntSize,
    radius: Float,
    origin: Int
): List<Int> = buildList {
    val r = minOf(radius.toDouble(), size.width / 2.0, size.height / 2.0)
    val rows = r.roundToInt().coerceAtMost(size.height / 2)

    fun addBand(y: Int, inset: Int, height: Int) {
        add(origin + inset)
        add(origin + y)
        add(size.width - 2 * inset)
        add(height)
    }

    for (row in 0 until rows) {
        val dy = r - row - 0.5
        val inset = (r - sqrt(r * r - dy * dy)).roundToInt()
        addBand(row, inset, 1)
        addBand(size.height - row - 1, inset, 1)
    }
    if (size.height > 2 * rows) {
        addBand(rows, 0, size.height - 2 * rows)
    }
}
