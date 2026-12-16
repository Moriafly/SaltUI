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

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.drawscope.DrawScope
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.impl.use

private val capsuleRimEffect by lazy { RuntimeEffect.makeForShader(CAPSULE_RIM_SHADER) }

internal actual fun createCapsuleRim(
    density: Float,
    isDarkTheme: Boolean
): (DrawScope.() -> Unit)? {
    val brush = object : ShaderBrush() {
        override fun createShader(size: Size): Shader = RuntimeShaderBuilder(capsuleRimEffect)
            .use { builder ->
                builder.uniform("halfSize", size.width / 2f, size.height / 2f)
                builder.uniform("density", density)
                builder.uniform("dark", if (isDarkTheme) 1f else 0f)
                builder.makeShader().asComposeShader()
            }
    }
    return { drawCapsuleRim(brush) }
}
