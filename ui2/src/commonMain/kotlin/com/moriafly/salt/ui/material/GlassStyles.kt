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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.moriafly.salt.ui.SaltColors
import com.moriafly.salt.ui.internal.glass.DARK_EDGE_SHADOW_ALPHA
import com.moriafly.salt.ui.internal.glass.GlassDefaults
import com.moriafly.salt.ui.internal.glass.GlassStyle
import com.moriafly.salt.ui.internal.glass.LIGHT_EDGE_SHADOW_ALPHA
import com.moriafly.salt.ui.internal.glass.LIGHT_RIM_INTENSITY
import com.moriafly.salt.ui.internal.glass.OpticalSizeValue
import com.moriafly.salt.ui.internal.glass.glassRimBrush
import dev.chrisbanes.haze.blur.HazeBlurStyle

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

    fun regular(isDarkTheme: Boolean): GlassStyle = base(isDarkTheme).then {
        rimHighlight(
            intensity = if (isDarkTheme) 0.38f else LIGHT_RIM_INTENSITY,
            width = 1.dp,
            sides = if (isDarkTheme) 0.22f else 0f
        )
    }

    fun regularSurface(
        isDarkTheme: Boolean,
        tintColor: Color
    ): GlassStyle = regular(isDarkTheme).then {
        tint(tintColor)
        // Restore the default tint at the tips without whitening custom tints.
        val lightTipAlpha = if (!isDarkTheme && tintColor == RegularLightTint) {
            RegularLightBackdrop.alpha
        } else {
            0f
        }
        regularRim(isDarkTheme, lightTipAlpha)
        contrast(0f)
        whitePoint(regularWhitePoint(isDarkTheme))
    }

    fun transparent(isDarkTheme: Boolean): GlassStyle = base(isDarkTheme).then {
        tint(Color.Transparent)
        contrast(0f)
        whitePoint(0f)
        rimHighlight(
            intensity = if (isDarkTheme) 0.25f else LIGHT_RIM_INTENSITY,
            width = 1.dp,
            sides = 0f
        )
        edgeOutline(color = Color.Transparent, width = 0.dp)
        edgeShadow(if (isDarkTheme) Color(0x33000000) else GlassDefaults.edgeShadow)
    }

    fun blur(): HazeBlurStyle = HazeBlurStyle {
        backgroundColor(Color.Transparent)
        colorEffects(emptyList())
        blurRadius(16.dp)
        noiseFactor(0f)
    }

    private fun base(isDarkTheme: Boolean): GlassStyle = GlassStyle.regular.then {
        optics {
            copy(
                depth = OpticalSizeValue.Fixed(1f),
                blurRadius = OpticalSizeValue.Fixed(2.5.dp)
            )
        }
        // A centered specular highlight would thicken the directional rim on dark backgrounds.
        specularIntensity(0f)
        fallbackColor(Color.Transparent)
        // Use SaltTheme for SaltUI's lighting and tone adjustments.
        if (isDarkTheme) {
            edgeShadow(Color.Black.copy(alpha = DARK_EDGE_SHADOW_ALPHA))
            ambientResponse(0.08f)
            contrast(DARK_CONTRAST)
            whitePoint(-0.22f)
        } else {
            edgeShadow(Color.Black.copy(alpha = LIGHT_EDGE_SHADOW_ALPHA))
            ambientResponse(GlassDefaults.ambientResponse)
            contrast(GlassDefaults.contrast)
            whitePoint(GlassDefaults.whitePoint)
        }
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
): Modifier = border(width = 1.dp, brush = glassRimBrush(isDarkTheme), shape = shape)
