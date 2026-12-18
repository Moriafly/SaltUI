// Copyright 2026, Christopher Banes and the Haze project contributors
// SPDX-License-Identifier: Apache-2.0
// Adapted by SaltUI from Haze Glass 2.2.0.

@file:OptIn(InternalHazeApi::class)

package com.moriafly.salt.ui.internal.glass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.roundToIntSize
import androidx.compose.ui.unit.toSize
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.InternalHazeApi
import dev.chrisbanes.haze.PlatformRenderEffect
import dev.chrisbanes.haze.createBlurRenderEffect
import dev.chrisbanes.haze.createMutableRuntimeShaderRenderEffect
import dev.chrisbanes.haze.createRuntimeEffect
import kotlin.math.ceil

/**
 * Placement of a wide blur for fused source rendering. Both paths sample the same reduced grid.
 */
internal sealed interface GlassLayerBlur {
    data class Separate(
        val size: IntSize,
        val radiusPx: Float
    ) : GlassLayerBlur

    /**
     * Record the reduced source directly into the optical layer. The blur and expansion run
     * before the optical shader, so its refracted lookups still filter the expanded pixels.
     */
    data class Compact(
        val coordinates: GlassCoordinates,
        val reduction: ScaleFactor,
        val cropOrigin: Offset,
        private val expansionOffset: Offset,
        private val radiusPx: Float
    ) : GlassLayerBlur {
        val size: IntSize = coordinates.sampleSize.roundToIntSize()

        fun createInput(): PlatformRenderEffect {
            val blur = createBlurRenderEffect(
                radiusX = radiusPx,
                radiusY = radiusPx,
                tileMode = TileMode.Clamp,
                input = null
            )
            val shader = createMutableRuntimeShaderRenderEffect(
                effect = expansionProgram,
                shaderNames = arrayOf("content"),
                inputs = arrayOf(checkNotNull(blur))
            )
            return shader.updateUniforms {
                setFloatUniform("ratio", reduction.scaleX, reduction.scaleY)
                setFloatUniform("delta", expansionOffset.x, expansionOffset.y)
            }
        }

        private companion object {
            val expansionProgram by lazy(LazyThreadSafetyMode.NONE) {
                createRuntimeEffect(
                    """
                    uniform shader content;
                    uniform float2 ratio;
                    uniform float2 delta;

                    half4 main(float2 coord) {
                        return content.eval(coord * ratio + delta);
                    }
                    """
                )
            }
        }
    }
}

/**
 * Only a captured source can be recorded into a reduced layer. Backdrops and partial captures
 * keep their original filter chain so bounds and repeated edge cells remain intact.
 */
internal fun GlassRenderParams.resolveLayerBlur(
    refractionDetailActive: Boolean,
    interactionTopology: GlassInteractionTopology,
    preparedBlurPlan: SemanticBlurPlan? = null
): GlassLayerBlur? {
    if (isBackdrop || !supportsFusedGlassRenderEffect || layerBlurSigmaPx <= 0f ||
        depth <= 0.0001f || blurRadiusPx <= 0f || refractionDetailActive || progressive != null
    ) {
        return null
    }
    val blurPlan = preparedBlurPlan ?: createBlurPlan()
    if (!blurPlan.usesNativeWideBlur || blurPlan.sigmaPx <= layerBlurSigmaPx ||
        !coordinates.capturesWholeSample()
    ) {
        return null
    }

    val factor = blurPlan.sigmaPx / layerBlurSigmaPx
    val sample = blurPlan.sampleSize
    val reduced = IntSize(
        width = ceil(sample.width / factor).toInt().coerceAtLeast(1),
        height = ceil(sample.height / factor).toInt().coerceAtLeast(1)
    )
    if (canCompactLayerBlur(blurPlan, interactionTopology)) {
        val compact = coordinates.compactLayerBlur(
            reduced = reduced,
            sampleStepPx = sampleStepPx,
            sigmaPx = layerBlurSigmaPx
        )
        if (compact != null) {
            return compact
        }
    }
    return GlassLayerBlur.Separate(
        size = reduced,
        radiusPx = SemanticBlurKernel.sigmaToRadius(layerBlurSigmaPx)
    )
}

// Limit the fused expansion to the Balanced grid tested at 3x, up to the platform's
// first downsampling threshold. Wider kernels keep the separate reduced layer.
private const val MAX_COMPACT_BLUR_SIGMA_PX = 4f

private fun GlassRenderParams.canCompactLayerBlur(
    blurPlan: SemanticBlurPlan,
    interactionTopology: GlassInteractionTopology
): Boolean {
    // With a uniform circular outline the edge profile refracts inward by at most half
    // the shorter side. Other optics may need the full capture outside the material.
    val uniformCorners = cornerRadii.isCircular &&
        cornerRadii.topLeft == cornerRadii.topRight &&
        cornerRadii.topLeft == cornerRadii.bottomLeft &&
        cornerRadii.topLeft == cornerRadii.bottomRight
    return depth == 1f && coordinates.pixelAligned && mergedField == null &&
        !interactionTopology.hasOptics && interactionTopology.maxScale == 1f &&
        edgeRefractionWidthPx >= 0f && refractionFoldStrength == 0f &&
        chromaticAberrationStrength == 0f && uniformCorners &&
        layerBlurSigmaPx == HazePerformanceMode.Balanced.resolveGlassLayerBlurSigma() &&
        blurPlan.sigmaPx <= MAX_COMPACT_BLUR_SIGMA_PX
}

internal fun GlassCoordinates.compactLayerBlur(
    reduced: IntSize,
    sampleStepPx: Float,
    sigmaPx: Float
): GlassLayerBlur.Compact? {
    // Keep the rounded full-grid pitch on each axis. Recomputing it after cropping shifts
    // the entire blur as the backdrop scrolls.
    val scaleX = reduced.width / sampleSize.width
    val scaleY = reduced.height / sampleSize.height
    // Cover the outline, the content normal's forward difference and bilinear filtering on
    // both grids. The reduced input also needs the Gaussian support and a rounding cell.
    val opticalPadding = ceil(EDGE_COVERAGE_OUTSET + sampleStepPx + 2f).toInt()
    val blurPadding = ceil(3f * sigmaPx).toInt() + opticalPadding + 1
    val trailingWidth = sampleSize.width - materialOrigin.x - materialSize.width
    val trailingHeight = sampleSize.height - materialOrigin.y - materialSize.height
    val left = (materialOrigin.x * scaleX).toInt() - blurPadding
    val top = (materialOrigin.y * scaleY).toInt() - blurPadding
    val right = (trailingWidth * scaleX).toInt() - blurPadding
    val bottom = (trailingHeight * scaleY).toInt() - blurPadding
    // A window edge may truncate just one side. Preserve the original clamp if visible.
    if (left <= 0 || top <= 0 || right <= 0 || bottom <= 0) {
        return null
    }

    val material = materialSize.roundToIntSize()
    val size = IntSize(
        width = maxOf(material.width + 2 * opticalPadding, reduced.width - left - right),
        height = maxOf(material.height + 2 * opticalPadding, reduced.height - top - bottom)
    )
    val localOrigin = Offset(
        x = ((size.width - material.width) / 2).toFloat(),
        y = ((size.height - material.height) / 2).toFloat()
    )
    val shift = materialOrigin - localOrigin
    val localSize = size.toSize()
    return GlassLayerBlur.Compact(
        coordinates = copy(
            sampleSize = localSize,
            materialOrigin = localOrigin,
            captureBounds = Rect(Offset.Zero, localSize)
        ),
        reduction = ScaleFactor(scaleX, scaleY),
        cropOrigin = Offset(left.toFloat(), top.toFloat()),
        expansionOffset = Offset(
            x = shift.x * scaleX - left,
            y = shift.y * scaleY - top
        ),
        radiusPx = SemanticBlurKernel.sigmaToRadius(sigmaPx)
    )
}
