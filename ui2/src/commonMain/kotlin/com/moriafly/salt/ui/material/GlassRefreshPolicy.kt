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

package com.moriafly.salt.ui.material

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toIntSize
import com.moriafly.salt.ui.UnstableSaltUiApi
import kotlinx.coroutines.CompletableDeferred

/**
 * Controls how often [glass] refreshes its background independently of [GlassEffect].
 * Content, shadows and pointer feedback stay live. A change to the source selection, material,
 * shape or size starts a fresh sample. Moving the surface alone does not invalidate a snapshot.
 */
@UnstableSaltUiApi
enum class GlassRefreshPolicy {
    /** Follow source updates directly, without allocating a snapshot. */
    Realtime,

    /** Keep a single snapshot of the material. */
    Static
}

@OptIn(UnstableSaltUiApi::class)
@Composable
internal fun Modifier.sampleGlass(
    refreshPolicy: GlassRefreshPolicy,
    selection: GlassSource.Selection,
    shape: Shape,
    style: Any,
    material: Modifier.() -> Modifier
): Modifier {
    if (refreshPolicy == GlassRefreshPolicy.Realtime) return material()

    var bounds by remember { mutableStateOf(IntSize.Zero) }
    val surface = onSizeChanged { bounds = it }
    val frameSize = bounds
    if (frameSize.width == 0 || frameSize.height == 0) return surface.material()

    return key(
        selection,
        shape,
        style,
        frameSize,
        LocalDensity.current,
        LocalLayoutDirection.current
    ) {
        var snapshot by remember { mutableStateOf<ImageBitmap?>(null) }
        val frozen = snapshot
        if (frozen != null) {
            // Release the Haze consumer while keeping the source cutout in place.
            surface.drawWithContent {
                // Fit the previous frame until onSizeChanged triggers a new capture.
                val target = size.toIntSize()
                if (target == frameSize) {
                    drawImage(frozen)
                } else if (target.width > 0 && target.height > 0) {
                    drawImage(image = frozen, dstSize = target)
                }
                drawContent()
            }
        } else {
            val background = rememberGraphicsLayer()
            val foreground = rememberGraphicsLayer()
            val recorded = remember { CompletableDeferred<Unit>() }
            LaunchedEffect(recorded) {
                recorded.await()
                // Finish the draw pass before resolving nested source layers into frozen pixels.
                withFrameNanos { }
                if (background.size == frameSize) {
                    snapshot = background.toImageBitmap()
                }
            }
            surface
                .drawWithContent {
                    background.record { this@drawWithContent.drawContent() }
                    drawLayer(background)
                    drawLayer(foreground)
                    recorded.complete(Unit)
                }
                .material()
                .drawWithContent {
                    // Keep foreground changes out of the material recording.
                    foreground.record { this@drawWithContent.drawContent() }
                }
        }
    }
}
