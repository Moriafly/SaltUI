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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.moriafly.salt.core.os.OS
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi

/**
 * Drop shadow presets for glass surfaces.
 */
@UnstableSaltUiApi
enum class GlassShadow {
    /**
     * Draws the glass surface without an outer shadow.
     */
    None,

    /**
     * A faint shadow for glass surfaces that sit close to the background.
     */
    Low,

    /**
     * The default shadow for [glass], also used by floating navigation bars.
     */
    Medium,

    /**
     * The strongest shadow, used by popup menus.
     */
    High
}

@OptIn(UnstableSaltUiApi::class)
@Composable
internal fun Modifier.glassShadow(
    shape: Shape,
    shadow: GlassShadow
): Modifier {
    if (shadow == GlassShadow.None) {
        return this
    }

    val desktop = OS.isDesktop()
    val dark = SaltTheme.configs.isDarkTheme
    val highOpacity = if (desktop) {
        if (dark) 0.24f else 0.075f
    } else {
        if (dark) 0.20f else 0.045f
    }
    return drawWithCache {
        val preset = when (shadow) {
            GlassShadow.Low -> Shadow(
                radius = 12.dp,
                color = Color.Black.copy(alpha = highOpacity * 0.35f)
            )
            GlassShadow.Medium -> Shadow(
                radius = 16.dp,
                color = Color.Black.copy(alpha = highOpacity * 0.6f),
                offset = DpOffset(0.dp, 1.dp)
            )
            GlassShadow.High -> Shadow(
                radius = if (desktop) 9.dp else 7.dp,
                color = Color.Black.copy(alpha = highOpacity),
                offset = DpOffset(0.dp, if (desktop) 2.dp else 1.dp)
            )
        }
        val silhouette = Path().apply {
            addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
        }
        val painter = obtainShadowContext().createDropShadowPainter(
            shape = shape,
            shadow = preset
        )

        fun DrawScope.drawOuterShadow() {
            clipPath(silhouette, ClipOp.Difference) {
                painter.apply { draw(size) }
            }
        }

        // Android already caches shadow renderers. Desktop rebuilds the mask on each draw.
        if (!desktop) {
            return@drawWithCache onDrawBehind { drawOuterShadow() }
        }

        val shadowLayer by lazy(LazyThreadSafetyMode.NONE) {
            val layer = obtainGraphicsLayer()
            layer.record { drawOuterShadow() }
            layer
        }
        // Static glass can draw twice during setup. Retain a layer only on further redraws.
        var directDrawsRemaining = 2
        onDrawBehind {
            if (directDrawsRemaining > 0) {
                directDrawsRemaining--
                drawOuterShadow()
            } else {
                drawLayer(shadowLayer)
            }
        }
    }
}
