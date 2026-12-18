// Copyright 2025, Christopher Banes and the Haze project contributors
// SPDX-License-Identifier: Apache-2.0
// Adapted by SaltUI from Haze Glass 2.2.0.

@file:OptIn(InternalHazeApi::class)

package com.moriafly.salt.ui.internal.glass

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.toSize
import dev.chrisbanes.haze.InternalHazeApi
import dev.chrisbanes.haze.MutableRuntimeShaderRenderEffect
import dev.chrisbanes.haze.PlatformRenderEffect
import dev.chrisbanes.haze.PlatformRuntimeEffect
import dev.chrisbanes.haze.RuntimeShaderUniformProvider
import dev.chrisbanes.haze.createMutableRuntimeShaderRenderEffect
import dev.chrisbanes.haze.createRuntimeEffect

/**
 * Share compiled programs, but keep mutable bindings and kernel storage local to each source.
 * Progressive radii can animate across the small-kernel limit without changing programs.
 */
internal enum class GlassBlurProgram(
    val tapPairs: Int
) {
    // The default shallow blur fits this program. Always check both axes before using it.
    Small(5),
    Full(SemanticBlurKernel.MAX_TAP_PAIRS),
    Progressive(SemanticBlurKernel.MAX_TAP_PAIRS);

    // Center weight followed by interleaved (offset, weight) pairs.
    val kernelSize = 1 + 2 * tapPairs
    private val effects = arrayOfNulls<PlatformRuntimeEffect>(4)

    fun createPass(
        horizontal: Boolean,
        clampToMaterial: Boolean
    ): MutableRuntimeShaderRenderEffect {
        val index = (if (horizontal) 1 else 0) + (if (clampToMaterial) 2 else 0)
        val effect = effects[index] ?: createRuntimeEffect(
            GlassShaders.buildBlur(
                horizontal = horizontal,
                program = this,
                clampToMaterial = clampToMaterial
            )
        ).also { effects[index] = it }
        return createMutableRuntimeShaderRenderEffect(
            effect = effect,
            shaderNames = arrayOf("content"),
            inputs = arrayOf(null)
        )
    }

    companion object {
        fun select(key: GlassBlurEffectKey): GlassBlurProgram {
            if (key.progressive != null) {
                return Progressive
            }
            val plan = key.plan
            val pairs = maxOf(plan.horizontalKernel.taps.size, plan.verticalKernel.taps.size)
            return if (pairs <= Small.tapPairs) Small else Full
        }
    }
}

internal class GlassBlurShaders(
    key: GlassBlurEffectKey,
    factory: GlassRuntimeEffectFactory
) {
    private val program = GlassBlurProgram.select(key)
    private val clampToMaterial = key.tapBounds != null
    private val packedKernel = FloatArray(program.kernelSize)
    private val horizontal = factory.create {
        program.createPass(horizontal = true, clampToMaterial = clampToMaterial)
    }
    private val vertical = factory.create {
        program.createPass(horizontal = false, clampToMaterial = clampToMaterial)
    }

    fun matches(key: GlassBlurEffectKey): Boolean =
        program == GlassBlurProgram.select(key) && clampToMaterial == (key.tapBounds != null)

    // The fused path chains both passes directly onto its current backdrop.
    fun updateInputs(
        key: GlassBlurEffectKey,
        sampleSize: Size,
        input: PlatformRenderEffect?
    ): PlatformRenderEffect {
        val uniforms = prepareUniforms(key, sampleSize)
        val horizontalEffect = horizontal.updateInputs(inputs = arrayOf(input), uniforms = uniforms)
        prepareVerticalKernel(key.plan)
        return vertical.updateInputs(inputs = arrayOf(horizontalEffect), uniforms = uniforms)
    }

    // The retained path draws each pass into its own layer.
    fun updateUniforms(key: GlassBlurEffectKey): GlassBlurRenderEffects {
        val uniforms = prepareUniforms(key, key.plan.sampleSize.toSize())
        val horizontalEffect = horizontal.updateUniforms(uniforms)
        prepareVerticalKernel(key.plan)
        val verticalEffect = vertical.updateUniforms(uniforms)
        return GlassBlurRenderEffects(
            key = key,
            native = null,
            horizontal = horizontalEffect,
            vertical = verticalEffect
        )
    }

    // Haze snapshots the array on each upload. Both passes can share the mask and binding.
    private fun prepareUniforms(
        key: GlassBlurEffectKey,
        sampleSize: Size
    ): RuntimeShaderUniformProvider.() -> Unit {
        packKernel(key.plan.horizontalKernel)
        val mask = key.progressive?.toShader(key.maskSize)
        val bounds = key.tapBounds
        return {
            setFloatUniform("sampleSize", sampleSize.width, sampleSize.height)
            setFloatUniform("sourceIsOpaque", if (key.sourceIsOpaque) 1f else 0f)
            if (bounds != null) {
                // The clamped material and progressive mask share an origin.
                setFloatUniform("materialOrigin", bounds.left, bounds.top)
                setFloatUniform("materialSize", bounds.width, bounds.height)
            } else if (mask != null) {
                setFloatUniform("materialOrigin", key.maskOrigin.x, key.maskOrigin.y)
            }
            if (mask != null) {
                setFloatUniform("maskCoordinateScale", key.maskCoordinateScale)
                setChildShader("mask", mask)
            }
            setFloatUniform("kernel", packedKernel)
        }
    }

    private fun prepareVerticalKernel(plan: SemanticBlurPlan) {
        if (plan.verticalKernel !== plan.horizontalKernel) {
            packKernel(plan.verticalKernel)
        }
    }

    private fun packKernel(kernel: SemanticBlurKernel) {
        packedKernel[0] = kernel.centerWeight
        var index = 1
        for (tap in kernel.taps) {
            packedKernel[index++] = tap.offsetPx
            packedKernel[index++] = tap.weight
        }
        // A smaller radius must not leave weights from the previous frame.
        packedKernel.fill(0f, fromIndex = index)
    }
}
