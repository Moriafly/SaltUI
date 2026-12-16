// Copyright 2025, Christopher Banes and the Haze project contributors
// SPDX-License-Identifier: Apache-2.0
// Adapted by SaltUI from Haze Glass 2.2.0.

package com.moriafly.salt.ui.internal.glass

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Light-calibrated default values used by `saltGlass`, `saltGlassContainer` and [GlassStyle] resolution.
 *
 * These values are calibrated and may change between releases. The `const val`s are inlined into
 * your code when it compiles, so recompile to pick up a change.
 */
@Suppress("ConstPropertyName", "ktlint:standard:property-naming")
internal object GlassDefaults {
    /** Default interaction light radius as a fraction of the material's shortest side. */
    internal const val interactionLightRadiusFraction: Float = 0.7f

    /** Default animation used for focus and [InteractionSource]-derived positions. */
    internal val interactionPositionAnimationSpec: FiniteAnimationSpec<Offset> = spring(
        dampingRatio = 1f,
        stiffness = Spring.StiffnessMedium,
    )

    /** Default intensity of specular highlights, in the range `0f..1f`. */
    internal const val specularIntensity: Float = 0.48f

    /** Default dark edge composited with the directional specular highlight. */
    val edgeShadow: Color = Color.Black.copy(alpha = 0.14f)

    /** Default strength of the ambient lighting response and Fresnel accent, in `0f..1f`. */
    const val ambientResponse: Float = 0.15f

    /** Default color composited behind captured content before Glass optics are applied. */
    internal val backgroundColor: Color = Color.Transparent

    /** Default tint applied to refracted content. */
    internal val tint: Color = Color.Transparent

    /** Default softening distance for the glass boundary. */
    internal val edgeSoftness: Dp = 1.dp

    /** Default chromatic aberration strength, where `0f` disables dispersion. */
    internal const val chromaticAberrationStrength: Float = 0f

    /**
     * Former default boundary, with circular 16 dp corners.
     *
     * Glass no longer uses this value. A Glass surface without an authored shape uses
     * [continuousShape].
     */
    @Deprecated(
        message =
            "Glass now defaults to continuous corners. Use GlassDefaults.continuousShape, or " +
                "RoundedCornerShape(16.dp) for the former circular corners.",
        replaceWith = ReplaceWith(
            "RoundedCornerShape(16.dp)",
            "androidx.compose.foundation.shape.RoundedCornerShape",
            "androidx.compose.ui.unit.dp",
        ),
    )
    internal val shape: RoundedCornerShape = RoundedCornerShape(16.dp)

    /**
     * Default boundary used for refraction and masking when no shape is authored, with continuous
     * 16 dp corners.
     *
     * It applies to every Glass style that does not write a shape, including custom styles. Pass it
     * to `Modifier.clip`, `Modifier.border` or an indication to match the default Glass silhouette.
     */
    internal val continuousShape: ContinuousRoundedCornerShape = ContinuousRoundedCornerShape(16.dp)

    /** Default cross-section profile used by the refraction bezel. */
    internal val surfaceProfile: SurfaceProfile = SurfaceProfile.Circle

    /** Default quality mode used to render chromatic aberration. */
    internal val chromaticAberrationMode: ChromaticAberrationMode = ChromaticAberrationMode.Simple

    /** Default gap below which `saltGlassContainer` members start to merge. */
    internal val mergeDistance: Dp = 16.dp

    /** Default overall opacity, in the range `0f..1f`. */
    internal const val alpha: Float = 1f

    /** Default contrast adjustment, in the range `-1f..1f`. */
    const val contrast: Float = 0f

    /** Default white-point adjustment, in the range `-1f..1f`. */
    const val whitePoint: Float = 0.55f

    /** Default chroma multiplier, in the range `0f..2f`. */
    internal const val chromaMultiplier: Float = 1.5f

    /** Default blend between generated surface normals and captured content normals. */
    internal const val contentNormalBlend: Float = 0.15f

    /** Default exponent controlling the concentration of specular highlights. */
    internal const val specularExponent: Float = 24f

    /** Default exponent controlling the falloff of the Fresnel response. */
    internal const val fresnelExponent: Float = 3f
}
