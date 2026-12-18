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

@file:OptIn(InternalHazeApi::class, InternalComposeUiApi::class)

package com.moriafly.salt.ui.internal.glass

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.InternalHazeApi
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GlassBlurShadersTest {
    private lateinit var renderer: RuntimeShaderGlassDelegate

    @BeforeTest
    fun setUp() {
        registerSkikoComposeImplementation()
        renderer = RuntimeShaderGlassDelegate(GlassRuntimeEffect())
    }

    @Test
    fun shrinkingRadiusClearsThePreviousHaloAndKeepsTheOldFrame() {
        val wide = blurKey(4f)
        val narrow = blurKey(0.25f)
        val first = blur(wide)
        val second = blur(narrow)

        val softened = draw(first)
        val sharp = draw(second)
        assertTrue(softened.red(41, 48) > 0)
        assertEquals(0, sharp.red(41, 48))
        assertEquals(255, sharp.red(48, 48))
        assertContentEquals(drawFresh(narrow), sharp)
        assertContentEquals(softened, draw(blur(wide)))
    }

    @Test
    fun widerVerticalKernelReachesBeyondTheShortHorizontalPass() {
        val narrow = blurKey(0.25f)
        val vertical = SemanticBlurKernel.create(12f)
        val asymmetric = narrow.copy(plan = narrow.plan.copy(verticalKernel = vertical))
        val stripe = IRect.makeLTRB(42, 42, 54, 54)
        val sharp = draw(blur(narrow), stripe)
        val pixels = draw(blur(asymmetric), stripe)
        assertTrue(pixels.red(48, 30) > 0)
        assertEquals(0, pixels.red(30, 48))
        assertTrue(pixels.red(48, 48) in 1..254)
        assertContentEquals(sharp, draw(blur(narrow), stripe))
    }

    @Test
    fun progressiveBlurPreservesTheSharpEndWhenTheRadiusChanges() {
        val mask = HazeProgressive.verticalGradient(
            startY = 24f,
            endY = 52f
        )
        val wide = blurKey(12f).copy(progressive = mask)
        val narrow = blurKey(0.25f).copy(progressive = mask)
        val softened = draw(blur(wide))
        assertEquals(255, softened.red(48, 12))
        assertEquals(0, softened.red(38, 12))
        assertTrue(softened.red(48, 80) in 1..254)
        assertTrue(softened.red(30, 80) > 0)
        val sharp = draw(blur(narrow))
        assertEquals(0, sharp.red(38, 80))
        assertContentEquals(drawFresh(narrow), sharp)
    }

    @Test
    fun clampingExcludesBrightPixelsBeyondTheMaterialEdge() {
        val open = blurKey(4f)
        val clamped = open.copy(tapBounds = Rect(52f, 0f, 96f, 96f))
        val free = draw(blur(open))
        val clipped = draw(blur(clamped))
        assertTrue(free.red(52, 48) > 0)
        assertEquals(0, clipped.red(52, 48))
        assertEquals(0, clipped.red(54, 48))
        assertContentEquals(free, draw(blur(open)))
    }

    @Test
    fun switchingBetweenUniformAndProgressiveBlurRestoresEachEndOfTheGradient() {
        val uniform = blurKey(4f)
        val gradient = uniform.copy(
            progressive = HazeProgressive.verticalGradient(
                startY = 24f,
                endY = 52f
            )
        )
        val softened = draw(blur(uniform))
        val masked = draw(blur(gradient))
        assertTrue(softened.red(41, 12) > 0)
        assertEquals(0, masked.red(41, 12))
        assertEquals(softened.red(41, 80), masked.red(41, 80))
        assertContentEquals(softened, draw(blur(uniform)))
        assertContentEquals(masked, draw(blur(gradient)))
    }

    private fun blurKey(radius: Float) = GlassBlurEffectKey(
        plan = SemanticBlurPlan.createForSigma(
            sampleWidth = SIZE,
            sampleHeight = SIZE,
            effectiveRadiusPx = radius,
            sigmaPx = SemanticBlurKernel.radiusToSigma(radius),
            allowNativeWideBlur = false
        ),
        progressive = null,
        maskOrigin = Offset.Zero,
        maskSize = Size(SIZE.toFloat(), SIZE.toFloat()),
        maskCoordinateScale = 1f
    )

    private fun blur(key: GlassBlurEffectKey) = checkNotNull(renderer.updateBlurRenderEffects(key))

    private fun drawFresh(key: GlassBlurEffectKey): IntArray {
        val fresh = RuntimeShaderGlassDelegate(GlassRuntimeEffect())
        return draw(checkNotNull(fresh.updateBlurRenderEffects(key)))
    }

    private fun draw(
        effects: GlassBlurRenderEffects,
        stripe: IRect = IRect.makeLTRB(44, 0, 52, SIZE)
    ): IntArray {
        val horizontal = checkNotNull(effects.horizontal)
        val vertical = checkNotNull(effects.vertical)
        val input = Bitmap().apply {
            allocN32Pixels(SIZE, SIZE)
            erase(0xFF000000.toInt())
            erase(0xFFFFFFFF.toInt(), stripe)
        }
        val output = Bitmap().apply {
            allocN32Pixels(SIZE, SIZE)
            erase(0)
        }
        val image = Image.makeFromBitmap(input)
        val filter = ImageFilter.makeCompose(vertical, horizontal)
        val paint = Paint().apply { imageFilter = filter }
        try {
            Canvas(output).use { canvas ->
                canvas.drawImage(image, 0f, 0f, paint)
            }
            return IntArray(SIZE * SIZE) { output.getColor(it % SIZE, it / SIZE) }
        } finally {
            paint.close()
            filter.close()
            image.close()
            output.close()
            input.close()
            horizontal.close()
            vertical.close()
        }
    }

    private fun IntArray.red(
        x: Int,
        y: Int
    ): Int = (this[y * SIZE + x] ushr 16) and 255

    private companion object {
        const val SIZE = 96
    }
}
