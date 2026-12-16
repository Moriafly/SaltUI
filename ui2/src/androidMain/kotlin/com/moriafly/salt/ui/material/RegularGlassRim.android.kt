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
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.nativeCanvas

internal actual fun createCapsuleRim(density: Float): (DrawScope.() -> Unit)? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    val brush = object : ShaderBrush() {
        private val shader by lazy {
            RuntimeShader(CAPSULE_RIM_SHADER).apply { setFloatUniform("density", density) }
        }

        override fun createShader(size: Size): Shader {
            shader.setFloatUniform("halfSize", size.width / 2f, size.height / 2f)
            return shader
        }
    }
    val fallback by lazy { glassRimBrush(isDarkTheme = true) }
    val stroke = Stroke(density)
    return {
        if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            drawRect(brush)
        } else {
            // Software canvases cannot draw RuntimeShader, including bitmap captures of a View.
            inset(minOf(stroke.width, size.height) / 2f) {
                drawRoundRect(
                    brush = fallback,
                    cornerRadius = CornerRadius(size.height / 2f),
                    style = stroke
                )
            }
        }
    }
}
