// Copyright 2026, Christopher Banes and the Haze project contributors
// SPDX-License-Identifier: Apache-2.0
// Adapted by SaltUI from Haze Glass 2.2.0.

@file:OptIn(dev.chrisbanes.haze.InternalHazeApi::class)

package com.moriafly.salt.ui.internal.glass

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import dev.chrisbanes.haze.HazeEffectFactory
import dev.chrisbanes.haze.HazeEffectRenderer
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.LocalHazePerformanceMode
import dev.chrisbanes.haze.Poko
import dev.chrisbanes.haze.hazeEffect

/**
 * Draws Salt Glass using [input] with the supplied [style]. Remember the style when its
 * inputs are stable. A null [performanceMode] inherits [LocalHazePerformanceMode].
 *
 * The modifier draws the material behind the content. Style reads of snapshot state
 * invalidate the material without recomposing the caller.
 */
@Stable
internal fun Modifier.saltGlass(
    input: HazeInput,
    style: GlassStyle,
    performanceMode: HazePerformanceMode? = null
): Modifier {
    val member = GlassMemberBinding(input, expandLayerBounds = true)
    val configuration = GlassNodeConfiguration(
        style = style,
        performanceMode = performanceMode,
        interactionSource = null,
        member = member
    )
    return this
        .then(GlassMemberElement(member, configuration, GlassHazeEffectFactory))
        .hazeEffect(
            factory = GlassHazeEffectFactory,
            input = input,
            style = configuration,
            expandLayerBounds = member.expandLayerBounds
        )
}

@Poko
internal class GlassNodeConfiguration(
    val style: GlassStyle,
    val performanceMode: HazePerformanceMode? = null,
    val interactionSource: InteractionSource?,
    val interactionTransformTarget: GlassTransformTarget = GlassTransformTarget.MaterialOnly,
    val interactionTransformPivot: GlassTransformPivot = GlassTransformPivot.Pointer,
    val interactionReducedMotionPolicy: GlassReducedMotionPolicy = GlassReducedMotionPolicy.System,
    val member: GlassMemberBinding? = null,
    val surfaceSnapshot: GlassSurfaceSnapshot? = null,
    // Read by the member node; here so both nodes always update together with one binding.
    val memberTransition: GlassMemberTransition = GlassMemberTransition.MatchedGeometry,
    val groupKey: Any? = null,
)

private object GlassHazeEffectFactory : HazeEffectFactory<GlassNodeConfiguration> {
    override fun createRenderer(): HazeEffectRenderer<GlassNodeConfiguration> = GlassRuntimeEffect()
}
