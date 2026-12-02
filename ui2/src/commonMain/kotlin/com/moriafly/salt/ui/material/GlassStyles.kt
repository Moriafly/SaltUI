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

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.glass.GlassDefaults
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue

internal object GlassStyles {
    const val DARK_CONTRAST = 0.08f

    /**
     * Shared base for Regular Glass, Transparent Glass, and glass popup menus.
     *
     * Disables Haze's default outline, rim highlight, and fallback scrim so each
     * caller controls its own appearance. [regularSurface] adds the rim highlight
     * for Regular Glass.
     */
    fun regular(isDarkTheme: Boolean): GlassStyle = GlassStyle.regular.then {
        optics {
            copy(
                depth = OpticalSizeValue.Fixed(1f),
                blurRadius = OpticalSizeValue.Fixed(2.5.dp)
            )
        }
        specularIntensity(0f)
        edgeOutline(
            color = Color.Transparent,
            width = 0.dp
        )
        rimHighlight(
            intensity = 0f,
            width = 0.dp,
            sides = 0f
        )
        fallbackColor(Color.Transparent)
        // Follow SaltTheme for the Regular preset's light or dark appearance.
        if (isDarkTheme) {
            edgeShadow(Color(0x33000000))
            ambientResponse(0.08f)
            contrast(DARK_CONTRAST)
            whitePoint(-0.22f)
            chromaMultiplier(1.1f)
        } else {
            edgeShadow(GlassDefaults.edgeShadow)
            ambientResponse(GlassDefaults.ambientResponse)
            contrast(GlassDefaults.contrast)
            whitePoint(GlassDefaults.whitePoint)
            chromaMultiplier(GlassDefaults.chromaMultiplier)
        }
    }

    fun regularSurface(isDarkTheme: Boolean): GlassStyle = regular(isDarkTheme).then {
        contrast(0f)
        whitePoint(regularWhitePoint(isDarkTheme))
        rimHighlight(
            intensity = if (isDarkTheme) 0.25f else 0.7f,
            width = 1.dp,
            sides = 0f
        )
        if (isDarkTheme) {
            chromaMultiplier(1f)
        }
    }

    // Apply the same lift and tint where the underlying color shows through.
    fun regularBackdropColor(
        tint: Color,
        isDarkTheme: Boolean
    ): Color = tint.compositeOver(Color.White.copy(alpha = regularWhitePoint(isDarkTheme)))

    private fun regularWhitePoint(isDarkTheme: Boolean): Float = if (isDarkTheme) 0.05f else 0.20f

    fun transparent(isDarkTheme: Boolean): GlassStyle = regular(isDarkTheme).then {
        tint(Color.Transparent)
        contrast(0f)
        whitePoint(0f)
        chromaMultiplier(1f)
    }

    fun blur(isDarkTheme: Boolean): HazeBlurStyle = HazeBlurStyle {
        backgroundColor(Color.Transparent)
        colorEffects(
            if (isDarkTheme) {
                listOf(
                    HazeColorEffect.tint(color = Color(0x35666666)),
                    HazeColorEffect.tint(
                        color = Color(0x15333333),
                        blendMode = BlendMode.Softlight
                    ),
                    HazeColorEffect.tint(
                        color = Color(0x99000000),
                        blendMode = BlendMode.Overlay
                    ),
                    HazeColorEffect.tint(
                        color = Color(0x18000000),
                        blendMode = BlendMode.Luminosity
                    )
                )
            } else {
                listOf(
                    HazeColorEffect.tint(
                        color = Color(0x65DBDBDB),
                        blendMode = BlendMode.Softlight
                    ),
                    HazeColorEffect.tint(
                        color = Color(0x38EFEFEF),
                        blendMode = BlendMode.Plus
                    )
                )
            }
        )
        blurRadius(16.dp)
        noiseFactor(0.01f)
    }
}
