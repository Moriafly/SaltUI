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

import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.moriafly.salt.ui.SaltColors
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.glass.GlassDefaults
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue

internal object GlassStyles {
    const val DARK_CONTRAST = 0.08f

    val RegularLightTint = Color(0x4DFFFFFF)
    val RegularDarkTint = Color(0x3D666666)
    val RegularLightBackdrop = regularBackdropColor(
        tint = RegularLightTint,
        isDarkTheme = false
    )
    val RegularDarkBackdrop = regularBackdropColor(
        tint = RegularDarkTint,
        isDarkTheme = true
    )
    val SolidLightColor = RegularLightBackdrop.compositeOver(SaltColors.LightBackground)
    val SolidDarkColor = RegularDarkBackdrop.compositeOver(SaltColors.DarkBackground)

    /**
     * Shared base for Regular Glass, Transparent Glass, and glass popup menus.
     *
     * Disables Haze's default outline, rim highlight, and fallback scrim so each
     * caller controls its own appearance. [regularSurface] and [transparent] add
     * SaltUI's themed rim highlight.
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
        // Use SaltTheme for SaltUI's lighting and tone adjustments.
        if (isDarkTheme) {
            edgeShadow(Color(0x33000000))
            ambientResponse(0.08f)
            contrast(DARK_CONTRAST)
            whitePoint(-0.22f)
        } else {
            edgeShadow(GlassDefaults.edgeShadow)
            ambientResponse(GlassDefaults.ambientResponse)
            contrast(GlassDefaults.contrast)
            whitePoint(GlassDefaults.whitePoint)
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
    }

    fun transparent(isDarkTheme: Boolean): GlassStyle = regular(isDarkTheme).then {
        tint(Color.Transparent)
        contrast(0f)
        whitePoint(0f)
        rimHighlight(
            intensity = if (isDarkTheme) 0.25f else 0.7f,
            width = 1.dp,
            sides = 0f
        )
    }

    fun blur(): HazeBlurStyle = HazeBlurStyle {
        backgroundColor(Color.Transparent)
        colorEffects(emptyList())
        blurRadius(16.dp)
        noiseFactor(0f)
    }

    // Apply the same lift and tint where the underlying color shows through.
    private fun regularBackdropColor(
        tint: Color,
        isDarkTheme: Boolean
    ): Color = tint.compositeOver(Color.White.copy(alpha = regularWhitePoint(isDarkTheme)))

    private fun regularWhitePoint(isDarkTheme: Boolean): Float = if (isDarkTheme) 0.05f else 0.20f
}

internal fun Modifier.glassRimHighlight(
    shape: Shape,
    isDarkTheme: Boolean
): Modifier {
    val highlight = Color.White.copy(alpha = if (isDarkTheme) 0.12f else 0.35f)
    val fade = highlight.copy(alpha = 0f)
    return border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            0f to highlight,
            0.25f to fade,
            0.75f to fade,
            1f to highlight
        ),
        shape = shape
    )
}
