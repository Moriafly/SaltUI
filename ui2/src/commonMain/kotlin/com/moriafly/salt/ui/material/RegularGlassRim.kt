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

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.isSimple
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize

internal class RegularGlassRim(
    shape: RoundedCornerShape,
    density: Density,
    layoutDirection: LayoutDirection,
    isDarkTheme: Boolean
) {
    private var size by mutableStateOf(IntSize.Zero)

    private val capsuleRim by lazy { createCapsuleRim(density.density) }

    // Haze observes the rim choice, so a width change alone need not invalidate its style.
    private val kind by derivedStateOf(structuralEqualityPolicy()) {
        val measured = size
        val square = measured.width == measured.height
        val needsCapsuleRim = isDarkTheme && measured.width > measured.height
        when {
            measured.height <= 0 || (!square && !needsCapsuleRim) -> Kind.Material
            !shape.hasRoundEnds(measured, layoutDirection, density) -> Kind.Material
            square -> Kind.Circle
            capsuleRim != null -> Kind.Capsule
            else -> Kind.Material
        }
    }

    val replacesHighlight: Boolean
        get() = kind != Kind.Material

    val modifier: Modifier = Modifier
        .onSizeChanged { size = it }
        .drawWithCache {
            when (kind) {
                Kind.Material -> onDrawWithContent { drawContent() }
                Kind.Circle -> drawCircularRim(isDarkTheme)
                Kind.Capsule -> {
                    val drawCapsule = checkNotNull(capsuleRim)
                    onDrawWithContent {
                        drawContent()
                        drawCapsule()
                    }
                }
            }
        }

    private fun RoundedCornerShape.hasRoundEnds(
        size: IntSize,
        layoutDirection: LayoutDirection,
        density: Density
    ): Boolean {
        if (this == CircleShape) {
            return true
        }
        val outline = createOutline(size.toSize(), layoutDirection, density)
        val bounds = (outline as? Outline.Rounded)?.roundRect ?: return false
        // Measurement may round a fractional height up to the next pixel.
        val minRadius = (size.height - 1) * 0.5f
        return bounds.isSimple && bounds.topLeftCornerRadius.x >= minRadius
    }

    private enum class Kind {
        Material,
        Circle,
        Capsule
    }
}

internal expect fun createCapsuleRim(density: Float): (DrawScope.() -> Unit)?

// Distance to the capsule clips the light. A separate, smooth normal lets the light turn
// gradually through the join without moving the silhouette, shadow or hit target.
internal const val CAPSULE_RIM_SHADER = """
    uniform float2 halfSize;
    uniform float density;

    half4 main(float2 xy) {
        float2 p = xy - halfSize;
        float radius = halfSize.y;
        float x = abs(p.x) - (halfSize.x - radius);
        float depth = radius - length(float2(max(x, 0.0), p.y));
        if (depth <= -0.5 || depth > 14.0 * density) return half4(0.0);

        float span = 0.68 * radius;
        float t = clamp((x + span) / (2.0 * span), 0.0, 1.0);
        float arcX = x <= -span ? 0.0 : (x >= span ? x : span * t * t);
        float arcLength = max(length(float2(arcX, p.y)), 0.001);
        float2 normal = float2(arcX * t, p.y) / arcLength;
        float normalLength = max(length(normal), 0.001);
        float distance = (radius - arcLength) / normalLength;
        float inset = max(distance / density, 0.0);

        float top = 0.33 * max(1.0 - inset / 1.16, 0.0) + 0.086 * exp(-inset / 1.7);
        float side = 0.16 * max(1.0 - inset / 0.98, 0.0);
        float light = mix(side, top, pow(abs(normal.y) / normalLength, 2.9));
        float u = x / radius;
        float shoulder = smoothstep(-0.63, 0.10, u) * (1.0 - smoothstep(0.34, 0.81, u));
        light *= 1.0 - 0.28 * shoulder;
        return half4(light * smoothstep(-0.56, 0.56, distance) * smoothstep(-0.5, 0.5, depth));
    }
"""
