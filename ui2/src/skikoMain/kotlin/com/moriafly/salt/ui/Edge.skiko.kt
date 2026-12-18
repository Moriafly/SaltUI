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

package com.moriafly.salt.ui

import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.withSave
import com.moriafly.salt.core.os.OS
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.Rect
import kotlin.math.ceil

internal actual fun CacheDrawScope.platformVerticalEdgeMask(
    brush: Brush,
    topPx: Float,
    bottomPx: Float
): DrawResult? {
    if (!OS.isLinux() || topPx != bottomPx || topPx !in 8f..128f) return null

    // Leave room for fractional sampling when the layer is scaled down, and keep
    // the original rectangle and gradient coordinates on both sides of the clip.
    val band = ceil(topPx) + 64f
    if (size.height <= band * 2f) return null
    val outset = maxOf(size.width, size.height)
    val middle = Rect.makeLTRB(-outset, band, size.width + outset, size.height - band)

    return onDrawWithContent {
        drawContent()

        val canvas = drawContext.canvas
        val skia = try {
            canvas.skiaCanvas
        } catch (_: IllegalArgumentException) {
            // A custom Compose canvas may not expose a Skia canvas.
            drawRect(brush, blendMode = BlendMode.DstIn)
            return@onDrawWithContent
        }

        // Use complementary hard clips. Blending two antialiased masks at the
        // boundary would leave a seam under a scaled ModulateAlpha parent.
        canvas.withSave {
            skia.clipRect(middle, ClipMode.DIFFERENCE, false)
            drawRect(brush, blendMode = BlendMode.DstIn)
        }
        canvas.withSave {
            skia.clipRect(middle, ClipMode.INTERSECT, false)
            // The opaque fill is a no-op unless a parent modulates its alpha.
            drawRect(Color.Black, blendMode = BlendMode.DstIn)
        }
    }
}
