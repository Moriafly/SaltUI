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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.unit.IntSize
import dev.chrisbanes.haze.InternalHazeApi
import dev.chrisbanes.haze.createBlurRenderEffect
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.math.abs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GlassLayerBlurTest {
    @BeforeTest
    fun setUp() {
        registerSkikoComposeImplementation()
    }

    @Test
    fun movingStripesStayAlignedAcrossTheMaterialAndItsEdges() {
        compareStripes(
            origin = Offset(52f, 42f),
            positions = listOf(39, 46, 93, 138, 145),
            background = 0xFF000000.toInt()
        )
    }

    @Test
    fun translucentHalosSurviveNearTheRightAndBottomCaptureEdges() {
        // Only one reduced pixel can be cropped on the trailing sides.
        compareStripes(
            origin = Offset(70f, 55f),
            positions = listOf(56, 63, 104, 153, 160),
            background = 0
        )
    }

    private fun compareStripes(
        origin: Offset,
        positions: List<Int>,
        background: Int
    ) {
        val reduced = IntSize(180, 111)
        val coordinates = GlassCoordinates(
            sampleSize = Size(201f, 124f),
            materialOrigin = origin,
            materialSize = Size(109f, 47f),
            scaleFactor = 1f,
            pixelAligned = true
        )
        val sigma = 3.5f
        val compact = coordinates.compactLayerBlur(
            reduced = reduced,
            sampleStepPx = 1.58f,
            sigmaPx = sigma
        )
        assertNotNull(compact)
        val radius = SemanticBlurKernel.sigmaToRadius(sigma)
        val blur = createBlurRenderEffect(
            radiusX = radius,
            radiusY = radius,
            tileMode = TileMode.Clamp,
            input = null
        )
        assertNotNull(blur).use { filter ->
            compact.createInput().use { expansion ->
                for (x in positions) {
                    stripes(reduced, x, background).use { source ->
                        val expected = fullBlur(
                            source = source,
                            blur = filter,
                            coordinates = coordinates
                        )
                        val actual = compactBlur(
                            source = source,
                            expansion = expansion,
                            compact = compact
                        )
                        assertTrue(expected.max() > 128 && expected.min() == 0)
                        val error = actual.indices.maxOf { i -> abs(actual[i] - expected[i]) }
                        assertTrue(error <= 1, "Stripe at $x moved or lost its halo (error $error)")
                    }
                }
            }
        }
    }

    private fun fullBlur(
        source: Image,
        blur: ImageFilter,
        coordinates: GlassCoordinates
    ): IntArray {
        val blurred = raster(IntSize(source.width, source.height)) { output ->
            Canvas(output).use { it.drawFiltered(source, blur) }
        }
        return blurred.use { input ->
            readMaterial(coordinates) { canvas ->
                val src = Rect.makeWH(input.width.toFloat(), input.height.toFloat())
                val sample = coordinates.sampleSize
                val dst = Rect.makeWH(sample.width, sample.height)
                canvas.drawImageRect(input, src, dst, SamplingMode.LINEAR, null, true)
            }
        }
    }

    private fun compactBlur(
        source: Image,
        expansion: ImageFilter,
        compact: GlassLayerBlur.Compact
    ): IntArray {
        val cropped = raster(compact.size) { output ->
            Canvas(output).use {
                it.drawImage(source, -compact.cropOrigin.x, -compact.cropOrigin.y)
            }
        }
        return cropped.use { input ->
            readMaterial(compact.coordinates) { canvas ->
                canvas.drawFiltered(input, expansion)
            }
        }
    }

    private fun Canvas.drawFiltered(input: Image, filter: ImageFilter) {
        Paint().use { paint ->
            paint.imageFilter = filter
            drawImage(input, 0f, 0f, paint)
        }
    }

    private fun stripes(
        size: IntSize,
        x: Int,
        background: Int
    ): Image = raster(size) {
        it.erase(background)
        it.erase(0xFFFFFFFF.toInt(), IRect.makeLTRB(x, 0, x + 9, size.height))
        it.erase(0xFFFFFFFF.toInt(), IRect.makeLTRB(0, 32, size.width, 40))
        it.erase(0xFFFFFFFF.toInt(), IRect.makeLTRB(0, 77, size.width, 83))
        it.erase(0xFFFFFFFF.toInt(), IRect.makeLTRB(0, 91, size.width, 96))
    }

    private fun readMaterial(
        coordinates: GlassCoordinates,
        draw: (Canvas) -> Unit
    ): IntArray {
        val width = coordinates.materialSize.width.toInt()
        val height = coordinates.materialSize.height.toInt()
        return Bitmap().use { output ->
            output.allocN32Pixels(width, height)
            // Composite white over black so an alpha change also changes the measured intensity.
            output.erase(0xFF000000.toInt())
            Canvas(output).use { canvas ->
                canvas.translate(-coordinates.materialOrigin.x, -coordinates.materialOrigin.y)
                draw(canvas)
            }
            IntArray(width * height) { output.getColor(it % width, it / width) and 255 }
        }
    }

    private fun raster(
        size: IntSize,
        draw: (Bitmap) -> Unit
    ): Image = Bitmap().use {
        it.allocN32Pixels(size.width, size.height)
        it.erase(0)
        draw(it)
        Image.makeFromBitmap(it)
    }
}
