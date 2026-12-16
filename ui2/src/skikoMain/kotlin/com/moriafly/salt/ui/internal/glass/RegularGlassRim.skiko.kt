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

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.skiaPaint
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.impl.use

private val capsuleRimEffect by lazy { RuntimeEffect.makeForShader(CAPSULE_LIGHT_SHADER) }
private val capsuleLightBlender by lazy {
    RuntimeEffect.makeForBlender(CAPSULE_LIGHT_BLENDER).use { it.makeBlender(null) }
}

internal actual fun createRegularGlassRim(
    density: Float,
    isDarkTheme: Boolean,
    lightTipAlpha: Float
): (Size) -> DrawScope.() -> Unit {
    val paint = Paint().apply { skiaPaint.blender = capsuleLightBlender }
    return { size ->
        paint.shader = RuntimeShaderBuilder(capsuleRimEffect)
            .use { builder ->
                builder.uniform("halfSize", size.width / 2f, size.height / 2f)
                builder.uniform("density", density)
                builder.uniform("dark", if (isDarkTheme) 1f else 0f)
                builder.uniform("lightTipAlpha", lightTipAlpha)
                builder.makeShader().asComposeShader()
            }
        capsuleStroke(
            size = size,
            density = density,
            paint = paint,
            isDarkTheme = isDarkTheme
        )
    }
}
