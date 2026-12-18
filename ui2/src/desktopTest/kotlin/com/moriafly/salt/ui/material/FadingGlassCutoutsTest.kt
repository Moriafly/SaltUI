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

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.withSave
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import kotlin.math.abs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FadingGlassCutoutsTest {
    @OptIn(InternalComposeUiApi::class)
    @BeforeTest
    fun registerGraphics() {
        registerSkikoComposeImplementation()
    }

    @Test
    fun separatedHolesKeepOverlappingCoverageAndLeaveTheGapUntouched() {
        val source = Source()
        val first = Rect(20.25f, 20.5f, 220.5f, 160.75f)
        val second = Rect(140f, 40f, 300f, 180f)
        val last = Rect(800f, 1850f, 1050f, 2000f)
        val holes = listOf(first to 0.5f, last to 0.25f, second to 0.75f)
        source.draw(holes)

        assertEquals(
            setOf(Rect(20f, 20f, 300f, 180f), last),
            source.layers.toSet()
        )
        source.assertAlpha(100, 80, 96)
        source.assertAlpha(175, 80, 24)
        source.assertAlpha(270, 80, 48)
        source.assertAlpha(920, 1900, 144)
        source.assertAlpha(540, 1000, 192)
        source.assertAlpha(20, 20, 192)
        source.assertMatchesSingleLayer(holes)

        // The same bounds can hold a different path and a different opacity next frame.
        source.draw(
            holes = listOf(first to 0.25f, last to 0.75f, second to 0.5f),
            rounded = false
        )
        source.assertAlpha(21, 21, 144)
        source.assertAlpha(175, 80, 72)
        source.assertAlpha(920, 1900, 48)
    }

    @Test
    fun sparseGridUsesRowsInEitherOrderAndPreservesOpaqueClipping() {
        val source = Source()
        val rows = listOf(20f, 900f, 1800f)
        val holes = rows.flatMap { y ->
            listOf(
                Rect(20f, y, 220f, y + 150f) to 0.25f,
                Rect(800f, y, 1000f, y + 150f) to 0.5f
            )
        }

        for (order in listOf(holes, holes.reversed())) {
            source.draw(order)
            assertEquals(rows.map { Rect(20f, it, 1000f, it + 150f) }, source.layers)
            source.assertAlpha(100, 975, 144)
            source.assertAlpha(900, 975, 96)
            source.assertAlpha(500, 975, 192)
            source.assertAlpha(720, 975, 0)
            source.assertAlpha(720, 700, 0)
            source.assertMatchesSingleLayer(order)
        }
    }

    @Test
    fun mixedAxesAndTouchingPathsNeverDoubleDrawTheSource() {
        val source = Source()
        val holes = listOf(
            Rect(20.5f, 20f, 200.1f, 580.5f) to 0.5f,
            Rect(201.1f, 30f, 220f, 600f) to 0.5f,
            Rect(900f, 30f, 1050f, 600f) to 0.75f,
            Rect(10f, 1850f, 1060f, 2000f) to 0.25f
        )
        source.draw(holes)
        assertEquals(
            setOf(
                Rect(20f, 20f, 220f, 600f),
                Rect(900f, 30f, 1050f, 600f),
                Rect(10f, 1850f, 1060f, 2000f)
            ),
            source.layers.toSet()
        )
        source.assertAlpha(550, 300, 192)
        source.assertAlpha(550, 1900, 144)
        source.assertMatchesSingleLayer(holes)
    }

    @Test
    fun manyHolesShareFourStripsWithoutClippingThePixelsBetweenThem() {
        val source = Source()
        val holes = buildList {
            for (row in 0..3) {
                for (column in 0..7) {
                    val x = 20f + 130f * column
                    val y = 20f + 600f * row
                    add(Rect(x, y, x + 80f, y + 80f) to 0.5f)
                }
            }
        }
        source.draw(
            holes = holes,
            rounded = false
        )
        assertEquals(4, source.layers.size)
        for (row in 0..3) {
            val y = 40 + 600 * row
            for (column in 0..7) {
                val x = 40 + 130 * column
                source.assertAlpha(x, y, 96)
                source.assertAlpha(x + 80, y, 192)
            }
        }
    }

    @Test
    fun largeStripsOnlySplitWhenTheGapJustifiesTheExtraDraws() {
        val source = Source()
        val top = Rect(40f, 10f, 1040f, 810f)

        fun drawStrips(
            bottomStart: Float,
            expectedLayers: Int
        ) {
            val bottom = Rect(40f, bottomStart, 1040f, 2020f)
            source.draw(listOf(top to 0.5f, bottom to 0.25f))
            assertEquals(expectedLayers, source.layers.size)
            source.assertAlpha(100, 400, 96)
            source.assertAlpha(100, 1000, 192)
            source.assertAlpha(100, 1700, 144)
        }

        drawStrips(1220f, 1)
        drawStrips(1450f, 2)

        // Two smaller gaps of similar total area would require a third source replay.
        val strips = listOf(10f, 320f, 630f).map { y ->
            Rect(40f, y, 1040f, y + 100f) to 0.5f
        }
        source.draw(strips)
        assertEquals(1, source.layers.size)
        source.assertAlpha(100, 360, 96)
        source.assertAlpha(100, 500, 192)

        // Both gaps together now cover the cost of the third layer exactly.
        val separated = listOf(10f, 410f, 810f).map { y ->
            Rect(40f, y, 1040f, y + 100f) to 0.5f
        }
        source.draw(separated)
        assertEquals(3, source.layers.size)
        source.assertAlpha(100, 460, 96)
        source.assertAlpha(100, 600, 192)
        source.assertMatchesSingleLayer(separated)
    }

    @Test
    fun motionAcrossTheBreakEvenRangeDoesNotToggleLayersEveryFrame() {
        val source = Source()
        val top = Rect(40f, 20f, 1040f, 120f)

        fun moveTo(
            y: Int,
            expectedLayers: Int
        ) {
            val bottom = top.translate(0f, y - top.top)
            source.draw(listOf(top to 0.5f, bottom to 0.75f))
            assertEquals(expectedLayers, source.layers.size, "Second strip at $y")
            source.assertAlpha(100, 50, 96)
            source.assertAlpha(100, y + 50, 48)
            source.assertAlpha(100, 150, 192)
        }

        moveTo(200, 1)
        moveTo(470, 1)
        moveTo(519, 1)
        moveTo(520, 2)
        moveTo(470, 2)
        moveTo(420, 2)
        moveTo(419, 1)
        moveTo(470, 1)
        moveTo(1600, 2)
        source.draw(listOf(top to 0.25f))
        assertEquals(listOf(top), source.layers)
        source.assertAlpha(100, 1650, 192)
        source.draw(emptyList())
        assertTrue(source.layers.isEmpty())
        source.assertAlpha(100, 50, 192)
    }

    @Test
    fun connectedChainAndUnalignedSourcesKeepASingleLayer() {
        val source = Source()
        val start = Rect(20f, 20f, 320f, 360f)
        val end = Rect(760f, 1580f, 1040f, 2000f)
        val holes = listOf(start to 0.25f, end to 0.5f)
        val bridge = Rect(280f, 300f, 800f, 1650f)
        source.draw(holes + (bridge to 0.5f))
        assertEquals(1, source.layers.size)
        source.assertAlpha(300, 330, 72)

        source.draw(holes)
        assertEquals(2, source.layers.size)
        source.assertAlpha(300, 330, 144)
        source.assertMatchesSingleLayer(holes)

        source.draw(holes)
        assertEquals(2, source.layers.size)
        source.assertAlpha(900, 1800, 96)
    }

    // Exercise the real Skia canvas. Record layer bounds in addition to checking output pixels.
    private class Source {
        private val cutouts = FadingGlassCutouts()
        val layers = mutableListOf<Rect>()
        private val image = ImageBitmap(1080, 2048)
        private val pixels = IntArray(image.width * image.height)
        private val delegate = Canvas(image)
        private val canvas = object : Canvas by delegate {
            override fun saveLayer(
                bounds: Rect,
                paint: Paint
            ) {
                layers.add(bounds)
                delegate.saveLayer(bounds, paint)
            }
        }
        private val clear = Paint().apply { blendMode = BlendMode.Clear }
        private val source = Paint().apply { color = Color(0xC02288AA) }
        private val bounds = Rect(0f, 0f, image.width.toFloat(), image.height.toFloat())

        fun draw(
            holes: List<Pair<Rect, Float>>,
            rounded: Boolean = true,
            canSplit: Boolean = true
        ) {
            layers.clear()
            cutouts.clear()
            for ((rect, coverage) in holes) {
                val path = cutouts.nextPath()
                path.reset()
                if (rounded) {
                    path.addRoundRect(RoundRect(rect, CornerRadius(10f)))
                } else {
                    path.addRect(rect)
                }
                cutouts.add(
                    pathBounds = path.getBounds(),
                    coverage = coverage
                )
            }

            canvas.drawRect(bounds, clear)
            canvas.withSave {
                canvas.clipRect(Rect(700f, 500f, 740f, 1550f), ClipOp.Difference)
                cutouts.draw(
                    canvas = canvas,
                    canSplit = { canSplit }
                ) {
                    canvas.drawRect(bounds, source)
                }
            }
            image.readPixels(pixels)
        }

        fun assertMatchesSingleLayer(holes: List<Pair<Rect, Float>>) {
            val actual = pixels.copyOf()
            draw(
                holes = holes,
                canSplit = false
            )
            assertEquals(1, layers.size, "Disabling partitioning must draw one source layer")

            // Skia can quantize a few antialiased edge pixels differently in a smaller layer.
            var changed = 0
            for (index in pixels.indices) {
                if (actual[index] == pixels[index]) {
                    continue
                }
                changed++
                for (shift in 0..24 step 8) {
                    val before = (pixels[index] ushr shift) and 255
                    val after = (actual[index] ushr shift) and 255
                    assertTrue(abs(before - after) <= 3, "Channel mismatch at pixel $index")
                }
            }
            assertTrue(changed <= 8, "Unexpected differences in $changed pixels")
        }

        fun assertAlpha(
            x: Int,
            y: Int,
            expected: Int
        ) {
            val actual = pixels[y * image.width + x] ushr 24
            assertTrue(
                abs(expected - actual) <= 1,
                "Alpha at ($x, $y) was $actual, expected $expected"
            )
        }
    }
}
