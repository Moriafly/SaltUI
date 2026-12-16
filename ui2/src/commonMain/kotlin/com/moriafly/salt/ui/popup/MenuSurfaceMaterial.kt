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

package com.moriafly.salt.ui.popup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.internal.glass.ContinuousRoundedCornerShape
import com.moriafly.salt.ui.internal.glass.OpticalSizeValue
import com.moriafly.salt.ui.internal.glass.saltGlass
import com.moriafly.salt.ui.material.GlassEffect
import com.moriafly.salt.ui.material.GlassStyles
import com.moriafly.salt.ui.material.glassRimHighlight
import com.moriafly.salt.ui.thenIf
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

internal val LocalMenuGlassFeedbackColor = staticCompositionLocalOf { Color.Unspecified }

@OptIn(UnstableSaltUiApi::class)
internal fun PopupMenuStyle.darkGlassLuminanceLimit(textColor: Color): Float? {
    if (glassEffect !is GlassEffect.Regular ||
        !tintColor.isSpecified || tintColor.alpha == 0f || !textColor.isSpecified
    ) {
        return null
    }
    // Leave room for 8-bit rounding and dither around the final 4.5:1 contrast target.
    val maxBackgroundLuminance = (textColor.luminance() + 0.05f) / 4.65f - 0.05f
    return maxBackgroundLuminance.takeIf { it > 0f }
}

internal fun menuGlassFeedbackColor(maxLuminance: Float): Color {
    val gray = Color(maxLuminance, maxLuminance, maxLuminance, colorSpace = ColorSpaces.LinearSrgb)
        .convert(ColorSpaces.Srgb)
        .red
    // Keep the explicit row highlight below the backdrop luminance limit.
    return Color(red = gray * 0.76f, green = gray * 0.84f, blue = gray * 0.93f)
}

@OptIn(UnstableSaltUiApi::class)
@Composable
internal fun Modifier.menuMaterial(
    shape: ContinuousRoundedCornerShape,
    style: PopupMenuStyle,
    backdrop: PopupBackdrop?,
    isDarkTheme: Boolean,
    maxGlassLuminance: Float?
): Modifier {
    val effect = style.glassEffect
    val drawRim = when (effect) {
        is GlassEffect.Solid, GlassEffect.Blur -> true
        GlassEffect.Transparent -> backdrop == null
        is GlassEffect.Regular -> false
    }
    val surface = menuEdge(shape = shape, color = style.borderColor)
        .thenIf(drawRim) {
            glassRimHighlight(
                shape = shape,
                isDarkTheme = isDarkTheme
            )
        }
    if (backdrop == null || effect is GlassEffect.Solid) {
        val color = style.containerColor
        return surface
            .thenIf(backdrop != null && color.alpha == 1f) { then(backdrop.cutout(shape)) }
            .thenIf(color.isSpecified) { background(color) }
    }

    val backdropColor = style.backdropColor.takeOrElse { Color.Transparent }
    val tintColor = style.tintColor.takeOrElse { Color.Transparent }
    val toneEffect = remember(maxGlassLuminance) {
        maxGlassLuminance?.let(::createMenuBackdropToneEffect)
    }
    val sampledSurface = surface
        .thenIf(toneEffect != null) { graphicsLayer { renderEffect = toneEffect } }
        .then(backdrop.cutout(shape))
        .thenIf(backdropColor.alpha == 1f) { background(backdropColor) }

    return if (effect == GlassEffect.Blur) {
        sampledSurface.menuBlur(
            input = backdrop.input,
            backdropColor = backdropColor,
            tintColor = tintColor
        )
    } else {
        sampledSurface.menuGlass(
            input = backdrop.input,
            backdropColor = backdropColor,
            tintColor = tintColor,
            shape = shape,
            isDarkTheme = isDarkTheme,
            isTransparent = effect == GlassEffect.Transparent
        )
    }
}

private fun Modifier.menuEdge(shape: Shape, color: Color): Modifier =
    thenIf(color.isSpecified && color.alpha > 0f) { border(Dp.Hairline, color, shape) }

@Composable
private fun Modifier.menuBlur(
    input: HazeInput.Sources,
    backdropColor: Color,
    tintColor: Color
): Modifier {
    val style = remember(backdropColor, tintColor) {
        HazeBlurStyle {
            backgroundColor(backdropColor)
            colorEffects(listOf(HazeColorEffect.tint(tintColor)))
            fallbackColorEffect(HazeColorEffect.tint(backdropColor))
            blurRadius(12.dp)
            noiseFactor(0f)
            alpha(1f)
        }
    }
    return hazeBlur(
        input = input,
        style = style,
        performanceMode = HazePerformanceMode.Quality
    )
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun Modifier.menuGlass(
    input: HazeInput.Sources,
    backdropColor: Color,
    tintColor: Color,
    shape: ContinuousRoundedCornerShape,
    isDarkTheme: Boolean,
    isTransparent: Boolean
): Modifier {
    val style = remember(
        shape,
        isDarkTheme,
        backdropColor,
        tintColor,
        isTransparent
    ) {
        val base = if (isTransparent) {
            GlassStyles.transparent(isDarkTheme)
        } else {
            GlassStyles.regular(isDarkTheme)
        }
        base.then {
            shape(shape)
            // The menu border already follows the caller's selected colour.
            edgeOutline(color = Color.Transparent, width = 0.dp)
            tint(tintColor)
            if (!isTransparent && tintColor.alpha > 0f) {
                val blurRadius = if (isDarkTheme) 10.dp else 6.dp
                optics { copy(blurRadius = OpticalSizeValue.Fixed(blurRadius)) }
            }
            if (isDarkTheme && !isTransparent) {
                // Keep the sampled background's tone close to the source-over tint.
                contrast(0f)
                whitePoint(0f)
            }
            backgroundColor(backdropColor)
            alpha(1f)
        }
    }
    return saltGlass(
        input = input,
        style = style,
        performanceMode = HazePerformanceMode.Quality
    )
}
