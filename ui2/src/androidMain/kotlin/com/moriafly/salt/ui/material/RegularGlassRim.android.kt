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

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.nativeCanvas

internal actual fun createCapsuleRim(
    density: Float,
    isDarkTheme: Boolean
): (DrawScope.() -> Unit)? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return null
    }
    val brush = object : ShaderBrush() {
        private val shader by lazy {
            RuntimeShader(CAPSULE_RIM_SHADER)
                .apply {
                    setFloatUniform("density", density)
                    setFloatUniform("dark", if (isDarkTheme) 1f else 0f)
                }
        }

        override fun createShader(size: Size): Shader {
            shader.setFloatUniform("halfSize", size.width / 2f, size.height / 2f)
            return shader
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
    return {
        if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            drawCapsuleRim(brush)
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
}
