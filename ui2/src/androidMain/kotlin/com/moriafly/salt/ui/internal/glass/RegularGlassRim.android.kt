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

package com.moriafly.salt.ui.internal.glass

import android.graphics.RuntimeShader
import android.graphics.RuntimeXfermode
import android.os.Build
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.nativePaint

internal actual fun createRegularGlassRim(
    density: Float,
    isDarkTheme: Boolean,
    lightTipAlpha: Float
): (Size) -> DrawScope.() -> Unit {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return { size -> circularRim(size, density, isDarkTheme) }
    }
    val paint = Paint()
    val shader by lazy {
        val source = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            paint.nativePaint.xfermode = RuntimeXfermode(CAPSULE_LIGHT_BLENDER)
            CAPSULE_LIGHT_SHADER
        } else {
            CAPSULE_RIM_SHADER
        }
        RuntimeShader(source).apply {
            setFloatUniform("density", density)
            setFloatUniform("dark", if (isDarkTheme) 1f else 0f)
            setFloatUniform("lightTipAlpha", lightTipAlpha)
        }
    }
    val highlightBrush by lazy { glassRimBrush(isDarkTheme) }
    val outlineBrush by lazy {
        val alpha = if (isDarkTheme) DARK_OUTLINE_ALPHA else LIGHT_OUTLINE_ALPHA
        val strength = if (isDarkTheme) DARK_POLE_STRENGTH else LIGHT_POLE_STRENGTH
        val pole = Color.Black.copy(alpha = alpha * strength)
        Brush.verticalGradient(listOf(pole, Color.Black.copy(alpha = alpha), pole))
    }
    val outlineWidth = if (isDarkTheme) DARK_ROUND_OUTLINE_DP else LIGHT_ROUND_OUTLINE_DP
    val outlineStroke = Stroke(outlineWidth * density)
    val highlightStroke = Stroke(density)
    return { bounds ->
        val stroke = capsuleStroke(
            size = bounds,
            density = density,
            paint = paint,
            isDarkTheme = isDarkTheme
        )
        val hardwareStroke by lazy {
            shader.setFloatUniform("halfSize", bounds.width / 2f, bounds.height / 2f)
            paint.shader = shader
            stroke
        }
        val draw: DrawScope.() -> Unit = {
            if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                hardwareStroke()
            } else {
                // Software canvases cannot draw RuntimeShader, including bitmap captures of a View.
                inset(-outlineStroke.width / 2f) {
                    drawRoundRect(
                        brush = outlineBrush,
                        cornerRadius = CornerRadius(size.height / 2f),
                        style = outlineStroke
                    )
                }
                inset(minOf(highlightStroke.width, size.height) / 2f) {
                    drawRoundRect(
                        brush = highlightBrush,
                        cornerRadius = CornerRadius(size.height / 2f),
                        style = highlightStroke
                    )
                }
            }
        }
        draw
    }
}

private fun circularRim(
    size: Size,
    density: Float,
    isDarkTheme: Boolean
): DrawScope.() -> Unit {
    val outerRadius = size.width / 2f
    val width = if (isDarkTheme) 2.295f else 1f
    val stroke = Stroke((width * density).coerceAtMost(outerRadius))
    val radius = outerRadius - stroke.width / 2f
    val radialSpan = stroke.width / outerRadius
    val brush = if (isDarkTheme) {
        darkCircularRimBrush(outerRadius = outerRadius, radialSpan = radialSpan)
    } else {
        lightCircularRimBrush(outerRadius = outerRadius, radialSpan = radialSpan)
    }
    return {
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
