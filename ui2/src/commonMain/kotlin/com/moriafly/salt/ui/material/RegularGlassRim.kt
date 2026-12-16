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
    isDarkTheme: Boolean,
    lightTipAlpha: Float
) {
    private var size by mutableStateOf(IntSize.Zero)

    private val capsuleRim by lazy {
        createCapsuleRim(
            density = density.density,
            isDarkTheme = isDarkTheme,
            lightTipAlpha = lightTipAlpha
        )
    }

    // Haze observes the rim choice, so a width change alone need not invalidate its style.
    private val kind by derivedStateOf(structuralEqualityPolicy()) {
        val measured = size
        when {
            measured.width <= 0 || measured.height <= 0 -> Kind.Material
            !shape.hasRoundEnds(measured, layoutDirection, density) -> Kind.Material
            measured.width >= measured.height && capsuleRim != null -> Kind.Capsule
            measured.width == measured.height -> Kind.CircleFallback
            else -> Kind.RoundMaterial
        }
    }

    val hasRoundEnds: Boolean
        get() = kind != Kind.Material

    val drawsCapsuleRim: Boolean
        get() = kind == Kind.Capsule

    val replacesHighlight: Boolean
        get() = kind == Kind.CircleFallback || kind == Kind.Capsule

    val outerModifier: Modifier = Modifier
        .onSizeChanged { size = it }
        .drawWithCache {
            if (kind == Kind.CircleFallback) {
                drawCircularRim(isDarkTheme)
            } else {
                onDrawWithContent { drawContent() }
            }
        }

    // Only blend with the glass. Text and icons are drawn afterwards.
    val capsuleModifier: Modifier = Modifier.drawWithCache {
        if (drawsCapsuleRim && size.width >= size.height && size.height > 0f) {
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
        CircleFallback,
        Capsule
    }
}

internal expect fun createCapsuleRim(
    density: Float,
    isDarkTheme: Boolean,
    lightTipAlpha: Float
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
    uniform float lightTipAlpha;

    half4 main(float2 xy) {
        float2 p = xy - halfSize;
        float radius = halfSize.y;
        float x = abs(p.x) - (halfSize.x - radius);

        // A circle has no join. Only the shoulders need the integral of smoothstep.
        float span = min(0.9 * radius, halfSize.x - radius);
        float arcX = x;
        float slope = 1.0;
        if (x < span) {
            float t = max((x + span) / (2.0 * span), 0.0);
            arcX = span * t * t * t * (2.0 - t);
            slope = t * t * (3.0 - 2.0 * t);
        }
        float arcLength = max(length(float2(arcX, p.y)), 0.001);

        float reach = dark < 0.5
            ? max(density * $CAPSULE_HIGHLIGHT_REACH_DP, 2.0)
            : density * $DARK_RIM_REACH_DP;
        float outerLimit = radius + $DARK_ROUND_OUTLINE_DP * density + 0.5;
        if (arcLength >= outerLimit || arcLength < radius - reach) return half4(0.0);

        float normalLength = x >= span ? arcLength : max(length(float2(arcX * slope, p.y)), 0.001);
        float distance = (radius - arcLength) * (arcLength / normalLength);
        float vertical = abs(p.y) / normalLength;
        // Complementary weights keep the rim visible between the sides and poles.
        float pole = vertical * vertical;
        float side = 1.0 - pole;
        // Ease the cap lighting into the original straight rim at the shoulder.
        float u = x / radius;
        float turn = smoothstep(-0.35, 0.0, u);
        float width = mix($LIGHT_ROUND_OUTLINE_DP, $DARK_ROUND_OUTLINE_DP, max(dark, side)) * density;
        float inside = clamp(distance + 0.5, 0.0, 1.0);
        float outside = clamp(distance + width + 0.5, 0.0, 1.0) - inside;
        float lightOutline = $LIGHT_OUTLINE_ALPHA * mix($LIGHT_POLE_STRENGTH, 1.0, side);
        float darkOutline = $DARK_OUTLINE_ALPHA * (0.9 * side + $DARK_POLE_STRENGTH * (1.0 - turn));
        float outline = outside * mix(lightOutline, darkOutline, dark);

        float inset = max(distance / density, 0.0);
        float v = clamp(distance / max(density, 2.0), 0.0, 1.0);
        float fade = 1.0 - v * v * v * (v * (v * 6.0 - 15.0) + 10.0);
        float edgeLight = dark < 0.5 ? lightTipAlpha * fade : 0.16 * max(1.0 - inset / 0.98, 0.0);
        float strength = mix($LIGHT_EDGE_SHADOW_ALPHA, $DARK_EDGE_SHADOW_ALPHA, dark);
        float light = edgeLight * inside;
"""

internal const val CAPSULE_RIM_SHADER = CAPSULE_RIM_BASE + """
        float top;
        if (dark < 0.5) {
            float band = 1.0 - smoothstep(max(density - 2.0, 0.0), density, distance);
            top = $LIGHT_RIM_INTENSITY * band;
        } else {
            top = 0.33 * max(1.0 - inset / 1.16, 0.0) + 0.086 * exp(-inset / 1.7);
            top *= 1.0 - 0.12 * turn;
        }
        light = mix(light, top * inside, pole);
        // Keep the straight rim intact while clearing the shadow under the cap highlight.
        float shadow = strength * mix(1.0, 0.5 * side, turn) * fade * (inside - light);
        return half4(light, light, light, light + shadow + outline);
    }
"""

// R carries white, G the outer tint or inner highlight, B the light theme flag.
// Keep all three premultiplied for the shared Skia and Android blender.
internal const val CAPSULE_LIGHT_SHADER = CAPSULE_RIM_BASE + """
        if (inside == 0.0) {
            return half4(0.0, turn * outline, (1.0 - dark) * outline, outline);
        }

        // Fade into the original soft glow beyond the bright band.
        float tail = 0.0;
        if (dark > 0.0 && inset > 2.0) {
            float shoulder = smoothstep(-0.63, 0.10, u) * (1.0 - smoothstep(0.34, 0.81, u));
            tail = 0.086 * exp(-inset / 1.7) * pow(vertical, 2.9);
            tail *= 1.0 - 0.28 * shoulder;
            tail *= smoothstep(2.0, $CAPSULE_HIGHLIGHT_REACH_DP, inset);
        }
        if (inset >= $CAPSULE_HIGHLIGHT_REACH_DP) return half4(tail, 0.0, 0.0, tail);

        float spread = dark < 0.5
            ? clamp(2.0 * density - 2.0, 1.0, $CAPSULE_HIGHLIGHT_REACH_DP)
            : $CAPSULE_HIGHLIGHT_REACH_DP;
        float band = 1.0 - smoothstep(max(0.5, spread - 1.0), spread, inset);
        float glow = exp(-1.06 * inset) * (1.0 - 0.5 * smoothstep(0.75, 1.25, inset));
        // Haze fades the tint along the original curve before the shoulder turns.
        float depth = radius - length(float2(max(x, 0.0), p.y));
        float edge = 1.0 - smoothstep(0.0, 1.25 * density, depth);
        float straight = smoothstep(0.0, 0.25 * radius, halfSize.x - radius);
        float top = dark < 0.5 ? 0.5 * glow + 0.28 * edge : 0.33 * glow + 0.1 * edge;
        float lift = top * inside * pole * band * mix(0.90, 1.0, straight);
        lift *= 1.0 - dark * turn * (0.12 + 0.3 * side);
        float white = light * side + lift + tail;
        float shadow = 0.5 * strength * side * fade * (inside - light);
        float opacity = white + shadow + outline;
        return half4(white, lift, (1.0 - dark) * opacity, opacity);
    }
"""

internal const val CAPSULE_LIGHT_BLENDER = """
    float4 main(float4 rim, float4 glass) {
        float4 color = float4(rim.rrr, rim.a) + (1.0 - rim.a) * glass;
        // Neither the flat outline nor the soft inner tail needs color correction.
        if (rim.g == 0.0 && (rim.r == rim.a || rim.r == 0.0)) return color;

        float3 lumaWeights = float3(0.2126, 0.7152, 0.0722);
        float luma = dot(glass.rgb, lumaWeights);
        float3 chroma = glass.rgb - luma;
        // The outer outline carries no white. When white fills the entire alpha,
        // the remaining glow already has the intended color.
        float lift = rim.r == 0.0 ? 0.0 : rim.g;
        float shade = rim.r == 0.0 ? rim.g : rim.a - rim.r;
        float edge = rim.r == rim.a ? 0.0 : rim.r - lift;
        float3 shift;
        if (rim.b > 0.0) {
            float tint = shade + 0.65 * edge;
            shift = lift * (0.14 * luma + 1.32 * chroma);
            shift += tint * chroma - shade * min(1.25 * luma, glass.a - luma);
        } else {
            float rolloff = smoothstep(0.65, 0.95, luma);
            shift = lift * (1.95 * chroma - 0.03 * luma - 0.26 * rolloff);
            shift += (shade + 1.1 * edge) * chroma;
        }

        // Use a relative threshold for the premultiplied theme flag. A zero blue
        // channel can pick up a small positive value when the rim is dithered.
        if (rim.b < 0.5 * rim.a && rim.r > 0.0 && luma < 0.36) {
            // Let the poles brighten above the glass while the sides approach its tone.
            float response = 1.0 - smoothstep(0.14, 0.36, luma);
            float sideLight = max(0.125 - luma, 0.0);
            float highlight = lift * (0.75 - 0.38 * lift - 4.5 * edge);
            float reflected = rim.r - rim.a * luma + dot(shift, lumaWeights);
            shift -= response * max(reflected - sideLight - highlight, 0.0);
        }

        // Protect the weaker channels of saturated backgrounds from clipping to black.
        color.rgb = max(color.rgb + shift, 0.3 * glass.rgb);
        return float4(clamp(color.rgb, 0.0, color.a), color.a);
    }
"""
