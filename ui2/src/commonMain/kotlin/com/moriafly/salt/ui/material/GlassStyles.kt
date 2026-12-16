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
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.moriafly.salt.ui.SaltColors
import com.moriafly.salt.ui.internal.glass.GlassDefaults
import com.moriafly.salt.ui.internal.glass.GlassStyle
import com.moriafly.salt.ui.internal.glass.OpticalSizeValue
import dev.chrisbanes.haze.blur.HazeBlurStyle

// Haze and the capsule shader use the same lighting and round-end outline widths.
internal const val LIGHT_RIM_INTENSITY = 0.7f
internal const val LIGHT_ROUND_OUTLINE_DP = 0.46f
internal const val DARK_ROUND_OUTLINE_DP = 0.5f
internal const val LIGHT_OUTLINE_ALPHA = 0.3f
internal const val DARK_OUTLINE_ALPHA = 0.6f
internal const val LIGHT_POLE_STRENGTH = 0.28f
internal const val DARK_POLE_STRENGTH = 0.1f
internal const val LIGHT_EDGE_SHADOW_ALPHA = 0.04f
internal const val DARK_EDGE_SHADOW_ALPHA = 0.32f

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
        regularGlassRim: RegularGlassRim
    ): GlassStyle = regular(isDarkTheme)
        .then {
            if (regularGlassRim.drawsCapsuleRim) {
                // Draw the whole rim on one curve, including its inner shadow.
                edgeOutline(color = Color.Transparent, width = 0.dp)
                edgeShadow(Color.Transparent)
            } else {
                // Keep the second pixel partially covered at 3x on round ends.
                val width = when {
                    !regularGlassRim.hasRoundEnds -> if (isDarkTheme) 0.7.dp else 0.48.dp
                    isDarkTheme -> DARK_ROUND_OUTLINE_DP.dp
                    else -> LIGHT_ROUND_OUTLINE_DP.dp
                }
                val alpha = if (isDarkTheme) DARK_OUTLINE_ALPHA else LIGHT_OUTLINE_ALPHA
                val strength = if (isDarkTheme) DARK_POLE_STRENGTH else LIGHT_POLE_STRENGTH
                edgeOutline(
                    color = Color.Black.copy(alpha = alpha),
                    width = width,
                    topAndBottomStrength = strength
                )
            }
            if (regularGlassRim.replacesHighlight) {
                rimHighlight(intensity = 0f, width = 0.dp, sides = 0f)
            }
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

internal fun glassRimBrush(isDarkTheme: Boolean): Brush {
    val highlight = Color.White.copy(alpha = if (isDarkTheme) 0.12f else 0.35f)
    val fade = highlight.copy(alpha = 0f)
    return Brush.verticalGradient(
        0f to highlight,
        0.25f to fade,
        0.75f to fade,
        1f to highlight
    )
}

internal fun CacheDrawScope.drawCircularRim(isDarkTheme: Boolean): DrawResult {
    val outerRadius = size.width / 2f
    val width = if (isDarkTheme) 2.295.dp else 1.dp
    val stroke = Stroke(width.toPx().coerceAtMost(outerRadius))
    val radius = outerRadius - stroke.width / 2f
    val radialSpan = stroke.width / outerRadius
    val brush = if (isDarkTheme) {
        darkCircularRimBrush(outerRadius = outerRadius, radialSpan = radialSpan)
    } else {
        lightCircularRimBrush(outerRadius = outerRadius, radialSpan = radialSpan)
    }
    return onDrawWithContent {
        drawContent()
        drawCircle(brush = brush, radius = radius, style = stroke)
    }
}

private fun lightCircularRimBrush(
    outerRadius: Float,
    radialSpan: Float
): Brush {
    // Fade across the stroke, keeping its width constant as the edge curves away from each pole.
    val light = Brush.verticalGradient(
        0f to Color.White.copy(alpha = LIGHT_RIM_INTENSITY),
        1f to Color.White.copy(alpha = 0f),
        endY = outerRadius,
        tileMode = TileMode.Mirror
    )
    val falloff = Brush.radialGradient(
        (1f - radialSpan) to Color.White.copy(alpha = 0.4f),
        1f to Color.White,
        radius = outerRadius
    )
    return Brush.composite(
        dstBrush = light,
        srcBrush = falloff,
        blendMode = BlendMode.DstIn
    )
}

private fun darkCircularRimBrush(
    outerRadius: Float,
    radialSpan: Float
): Brush {
    // Mirror the top half so both poles have the same light and the sides stay quiet.
    val light = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.405f),
        0.044f to Color.White.copy(alpha = 0.37f),
        0.11f to Color.White.copy(alpha = 0.266f),
        0.24f to Color.White.copy(alpha = 0.211f),
        0.5f to Color.White.copy(alpha = 0.145f),
        0.76f to Color.White.copy(alpha = 0.046f),
        1f to Color.White.copy(alpha = 0.01f),
        endY = outerRadius,
        tileMode = TileMode.Mirror
    )
    // Scale the bright edge and its faint tail together, including on very small circles.
    val falloff = Brush.radialGradient(
        0f to Color.Transparent,
        (1f - radialSpan) to Color.Transparent,
        (1f - 0.5882f * radialSpan) to Color.White.copy(alpha = 0.065f),
        (1f - 0.4576f * radialSpan) to Color.White.copy(alpha = 0.13f),
        1f to Color.White,
        radius = outerRadius
    )
    return Brush.composite(
        dstBrush = light,
        srcBrush = falloff,
        blendMode = BlendMode.DstIn
    )
}
