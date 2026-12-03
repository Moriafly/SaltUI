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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.shadow.ShadowContext
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.internal.SmoothRoundedRectangleShape
import com.moriafly.salt.ui.material.GlassEffect
import com.moriafly.salt.ui.material.GlassStyles
import com.moriafly.salt.ui.material.glassRimHighlight
import com.moriafly.salt.ui.thenIf
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.hazeGlass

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

internal fun Modifier.menuShadow(
    shape: Shape,
    dark: Boolean,
    desktop: Boolean,
    shadowContext: ShadowContext
): Modifier = drawWithCache {
    val silhouette = Path().apply {
        addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
    }
    val opacity = if (desktop) {
        if (dark) 0.24f else 0.075f
    } else {
        if (dark) 0.20f else 0.045f
    }
    val shadow = shadowContext.createDropShadowPainter(
        shape = shape,
        shadow = Shadow(
            radius = if (desktop) 9.dp else 7.dp,
            color = Color.Black.copy(alpha = opacity),
            offset = DpOffset(0.dp, if (desktop) 2.dp else 1.dp)
        )
    )
    onDrawBehind {
        clipPath(silhouette, ClipOp.Difference) {
            shadow.apply { draw(size) }
        }
    }
}

@OptIn(UnstableSaltUiApi::class)
@Composable
internal fun Modifier.menuMaterial(
    shape: SmoothRoundedRectangleShape,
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
            cornerRadius = shape.radius,
            isDarkTheme = isDarkTheme,
            isTransparent = effect == GlassEffect.Transparent,
            diffuseBackdrop = maxGlassLuminance != null
        )
    }
}

private fun Modifier.menuEdge(shape: Shape, color: Color): Modifier = thenIf(color.isSpecified) {
    border(Dp.Hairline, color, shape)
}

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
    return hazeBlur(input = input, style = style)
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun Modifier.menuGlass(
    input: HazeInput.Sources,
    backdropColor: Color,
    tintColor: Color,
    cornerRadius: Dp,
    isDarkTheme: Boolean,
    isTransparent: Boolean,
    diffuseBackdrop: Boolean
): Modifier {
    val style = remember(
        cornerRadius,
        isDarkTheme,
        backdropColor,
        tintColor,
        isTransparent,
        diffuseBackdrop
    ) {
        val base = if (isTransparent) {
            GlassStyles.transparent(isDarkTheme)
        } else {
            GlassStyles.regular(isDarkTheme)
        }
        base.then {
            // The optical mask is round-rect; the popup still clips to its smooth outline.
            shape(RoundedCornerShape(cornerRadius))
            tint(tintColor)
            if (diffuseBackdrop) {
                optics { copy(blurRadius = OpticalSizeValue.Fixed(8.dp)) }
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
    return hazeGlass(input = input, style = style)
}
