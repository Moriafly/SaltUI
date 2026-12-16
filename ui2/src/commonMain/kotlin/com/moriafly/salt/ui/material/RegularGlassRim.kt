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
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSimple
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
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

    val outerModifier: Modifier = Modifier
        .onSizeChanged { size = it }
        .drawWithCache {
            if (kind == Kind.Circle) {
                drawCircularRim(isDarkTheme)
            } else {
                onDrawWithContent { drawContent() }
            }
        }

    // Only blend with the glass. Text and icons are drawn afterwards.
    val capsuleModifier: Modifier = Modifier.drawWithCache {
        if (drawsCapsuleRim && size.width > size.height && size.height > 0f) {
            checkNotNull(capsuleRim).invoke(this)
        } else {
            onDrawWithContent { drawContent() }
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
): (CacheDrawScope.() -> DrawResult)?

private const val CAPSULE_HIGHLIGHT_REACH_DP = 3f

// The dark rim extends until its falloff is below half an 8-bit step.
private const val DARK_RIM_REACH_DP = 7f

internal fun CacheDrawScope.capsuleStroke(
    paint: Paint,
    isDarkTheme: Boolean
): DrawScope.() -> Unit {
    // Bound the blend to the rim. Allow for the shoulder turning inside the circular cap.
    val radius = size.height / 2f
    val outset = maxOf(LIGHT_ROUND_OUTLINE_DP, DARK_ROUND_OUTLINE_DP) * density + 1.5f
    val reach = if (isDarkTheme) {
        DARK_RIM_REACH_DP * density
    } else {
        maxOf(CAPSULE_HIGHLIGHT_REACH_DP * density, 2f)
    }
    val inset = minOf(radius, reach + radius * 0.04f + 1f)
    val offset = (inset - outset) * 0.5f
    val strokeRadius = radius - offset
    paint.style = PaintingStyle.Stroke
    paint.strokeWidth = inset + outset
    return {
        drawContext.canvas.drawRoundRect(
            left = offset,
            top = offset,
            right = size.width - offset,
            bottom = size.height - offset,
            radiusX = strokeRadius,
            radiusY = strokeRadius,
            paint = paint
        )
    }
}

// The two sides of the rim share one signed distance. The join starts turning before
// the tangent, while the outermost points of each cap stay on the original circle.
private const val CAPSULE_RIM_BASE = """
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
        float reach = dark < 0.5
            ? max(density * $CAPSULE_HIGHLIGHT_REACH_DP, 2.0)
            : density * $DARK_RIM_REACH_DP;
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

        float inset = max(distance / density, 0.0);
        float light;
        if (dark < 0.5) {
            float band = 1.0 - smoothstep(max(density - 2.0, 0.0), density, distance);
            light = $LIGHT_RIM_INTENSITY * band * vertical * vertical * inside;
        } else {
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
"""

internal const val CAPSULE_RIM_SHADER = CAPSULE_RIM_BASE + """
        return half4(light, light, light, light + shadow + outline);
    }
"""

// Carry the light and dark highlight weights in green and blue. The blender uses
// the glass already under the rim, so no source capture or second rim pass is needed.
internal const val CAPSULE_LIGHT_SHADER = CAPSULE_RIM_BASE + """
        if (inset >= $CAPSULE_HIGHLIGHT_REACH_DP || x >= 0.8 * radius || inside == 0.0) {
            return half4(light, 0.0, 0.0, light + shadow + outline);
        }

        // A single-pixel light rim has no room for a separate halo.
        float spread = dark < 0.5
            ? clamp(2.0 * density - 2.0, 1.0, $CAPSULE_HIGHLIGHT_REACH_DP)
            : $CAPSULE_HIGHLIGHT_REACH_DP;
        float cap = 1.0 - smoothstep(0.0, 0.8, x / radius);
        float band = cap * (1.0 - smoothstep(max(0.5, spread - 1.0), spread, inset));
        float glow = exp(-1.06 * inset) * (1.0 - 0.5 * smoothstep(0.75, 1.25, inset));
        // Haze fades the tint along its circular edge, before our smoother rim turns.
        float depth = radius - length(float2(max(x, 0.0), p.y));
        float edge = 1.0 - smoothstep(0.0, 1.25 * density, depth);
        float lift = dark < 0.5 ? 0.5 * glow + 0.28 * edge : 0.33 * glow + 0.1 * edge;
        lift *= inside * band;
        float white = light * (1.0 - band) + lift;
        float opacity = white + shadow * (1.0 - band) + outline;
        return half4(white, lift * (1.0 - dark), lift * dark, opacity);
    }
"""

internal const val CAPSULE_LIGHT_BLENDER = """
    float4 main(float4 rim, float4 glass) {
        float4 color = float4(rim.rrr, rim.a) + (1.0 - rim.a) * glass;
        if (rim.g + rim.b == 0.0) return color;

        float luma = dot(glass.rgb, float3(0.2126, 0.7152, 0.0722));
        float3 chroma = glass.rgb - luma;
        // Roll off bright backgrounds without washing out saturated edges.
        float rolloff = smoothstep(0.65, 0.95, luma);
        color.rgb += rim.g * (0.14 * luma + 1.32 * chroma);
        color.rgb += rim.b * (1.95 * chroma - 0.03 * luma - 0.26 * rolloff);
        return float4(clamp(color.rgb, 0.0, color.a), color.a);
    }
"""
