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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSimple
import androidx.compose.ui.graphics.Brush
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

    private val capsuleRim by lazy {
        createCapsuleRim(
            density = density.density,
            isDarkTheme = isDarkTheme
        )
    }

    // Haze observes the rim choice, so a width change alone need not invalidate its style.
    private val kind by derivedStateOf(structuralEqualityPolicy()) {
        val measured = size
        when {
            measured.width <= 0 || measured.height <= 0 -> Kind.Material
            !shape.hasRoundEnds(measured, layoutDirection, density) -> Kind.Material
            measured.width == measured.height -> Kind.Circle
            measured.width > measured.height && capsuleRim != null -> Kind.Capsule
            else -> Kind.RoundMaterial
        }
    }

    val hasRoundEnds: Boolean
        get() = kind != Kind.Material

    val drawsCapsuleRim: Boolean
        get() = kind == Kind.Capsule

    val replacesHighlight: Boolean
        get() = kind == Kind.Circle || kind == Kind.Capsule

    val modifier: Modifier = Modifier
        .onSizeChanged { size = it }
        .drawWithCache {
            when (kind) {
                Kind.Material, Kind.RoundMaterial -> onDrawWithContent { drawContent() }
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
        // Measurement may round a fractional dimension up to the next pixel.
        val minRadius = (minOf(size.width, size.height) - 1) * 0.5f
        return bounds.isSimple && bounds.topLeftCornerRadius.x >= minRadius
    }

    private enum class Kind {
        Material,
        RoundMaterial,
        Circle,
        Capsule
    }
}

internal expect fun createCapsuleRim(
    density: Float,
    isDarkTheme: Boolean
): (DrawScope.() -> Unit)?

internal fun DrawScope.drawCapsuleRim(brush: Brush) {
    if (size.width <= size.height || size.height <= 0f) {
        return
    }
    val outset = maxOf(LIGHT_ROUND_OUTLINE_DP, DARK_ROUND_OUTLINE_DP) * density + 0.5f
    drawRect(
        brush = brush,
        topLeft = Offset(-outset, -outset),
        size = Size(size.width + 2f * outset, size.height + 2f * outset)
    )
}

// The two sides of the rim share one signed distance. The join starts turning before
// the tangent, while the outermost points of each cap stay on the original circle.
internal const val CAPSULE_RIM_SHADER = """
    uniform float2 halfSize;
    uniform float density;
    uniform float dark;

    half4 main(float2 xy) {
        float2 p = xy - halfSize;
        float radius = halfSize.y;
        float x = abs(p.x) - (halfSize.x - radius);

        // The integral of smoothstep matches the first two derivatives at both joins.
        float span = min(0.9 * radius, halfSize.x - radius);
        float t = clamp((x + span) / (2.0 * span), 0.0, 1.0);
        float arcX = x >= span ? x : span * t * t * t * (2.0 - t);
        float arcLength = max(length(float2(arcX, p.y)), 0.001);
        float width = mix($LIGHT_ROUND_OUTLINE_DP, $DARK_ROUND_OUTLINE_DP, dark) * density;
        float reach = dark < 0.5 ? max(density, 2.0) : 14.0 * density;
        if (arcLength >= radius + width + 0.5 || arcLength < radius - reach) return half4(0.0);

        float slope = t * t * (3.0 - 2.0 * t);
        float2 normal = float2(arcX * slope, p.y) / arcLength;
        float normalLength = max(length(normal), 0.001);
        float distance = (radius - arcLength) / normalLength;
        float vertical = abs(normal.y) / normalLength;
        float inside = clamp(distance + 0.5, 0.0, 1.0);
        float outside = clamp(distance + width + 0.5, 0.0, 1.0) - inside;
        float alpha = mix($LIGHT_OUTLINE_ALPHA, $DARK_OUTLINE_ALPHA, dark);
        float pole = mix($LIGHT_POLE_STRENGTH, $DARK_POLE_STRENGTH, dark);
        float outline = outside * alpha * mix(1.0, pole, vertical * vertical);

        float light;
        if (dark < 0.5) {
            float band = 1.0 - smoothstep(max(density - 2.0, 0.0), density, distance);
            light = $LIGHT_RIM_INTENSITY * band * vertical * vertical * inside;
        } else {
            float inset = max(distance / density, 0.0);
            float top = 0.33 * max(1.0 - inset / 1.16, 0.0) + 0.086 * exp(-inset / 1.7);
            float side = 0.16 * max(1.0 - inset / 0.98, 0.0);
            light = mix(side, top, pow(vertical, 2.9));
            float u = x / radius;
            float shoulder = smoothstep(-0.63, 0.10, u) * (1.0 - smoothstep(0.34, 0.81, u));
            light *= 1.0 - 0.28 * shoulder;
            light *= inside;
        }
        float v = clamp(distance / max(density, 2.0), 0.0, 1.0);
        float fade = v * v * v * (v * (v * 6.0 - 15.0) + 10.0);
        // Ease the inner shadow at each tip so it doesn't read as a second stroke.
        float strength = mix($LIGHT_EDGE_SHADOW_ALPHA, $DARK_EDGE_SHADOW_ALPHA, dark);
        float falloff = mix(0.5, 1.0, smoothstep(0.0, 0.6, vertical));
        float shadow = strength * falloff * (1.0 - fade) * (inside - light);
        return half4(light, light, light, light + shadow + outline);
    }
"""
