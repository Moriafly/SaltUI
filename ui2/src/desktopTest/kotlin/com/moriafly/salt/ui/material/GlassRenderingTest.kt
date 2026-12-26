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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.moriafly.salt.ui.Card
import com.moriafly.salt.ui.SaltColors
import com.moriafly.salt.ui.SaltConfigs
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import androidx.compose.ui.graphics.Canvas as ImageCanvas

@OptIn(ExperimentalComposeUiApi::class, UnstableSaltUiApi::class)
class GlassRenderingTest {
    @Test
    fun solidGlassCutsOutTheSourceAndMatchesTheRegularPageTone() {
        val sourceColor = Color.Magenta
        for (isDarkTheme in listOf(false, true)) {
            val page = if (isDarkTheme) SaltColors.DarkBackground else SaltColors.LightBackground
            val regular = renderGlass(isDarkTheme) {}[150, 90].compositeOver(page)
            val solid = ImageComposeScene(
                width = SCENE_WIDTH,
                height = SCENE_HEIGHT,
                coroutineContext = Dispatchers.Unconfined
            ) {
                SaltTheme(configs = SaltConfigs.default(isDarkTheme = isDarkTheme)) {
                    val source = rememberGlassSource()
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .align(Alignment.Center)
                                .size(240.dp, 100.dp)
                                .glass(
                                    source = source,
                                    effect = GlassEffect.Solid()
                                )
                        )
                        Box(
                            Modifier
                                .matchParentSize()
                                .glassSource(source)
                                .background(sourceColor)
                        )
                    }
                }
            }.renderPixels()

            val center = solid[150, 90]
            assertEquals(sourceColor, solid[150, 20])
            assertEquals(1f, center.alpha)
            assertEquals(regular.red, center.red, absoluteTolerance = 4f / 255f)
            assertEquals(regular.green, center.green, absoluteTolerance = 4f / 255f)
            assertEquals(regular.blue, center.blue, absoluteTolerance = 4f / 255f)
        }
    }

    @Test
    fun regularGlassPreservesComposeCoverage() {
        for (isDarkTheme in listOf(false, true)) {
            val pixels = renderGlass(isDarkTheme) { StripedBackdrop() }
            val opaque = pixels[65, 90]
            val translucent = pixels[150, 90]
            val empty = pixels[235, 90]

            assertEquals(1f, opaque.alpha, absoluteTolerance = 0.01f)
            assertTrue(opaque.blue > opaque.red, "Expected the captured blue, dark=$isDarkTheme")
            assertTrue(
                empty.alpha > 0f && empty.alpha < translucent.alpha &&
                    translucent.alpha < opaque.alpha,
                "Expected the background to show through, dark=$isDarkTheme: $empty, $translucent"
            )
        }
    }

    @Test
    fun darkGlassIsLighterThanThePageAndCard() {
        val pixels = renderGlass(isDarkTheme = true) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SaltTheme.colors.background)
            ) {
                Card(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .fillMaxWidth(0.5f)
                ) {}
            }
        }

        val page = pixels[65, 20]
        val card = pixels[235, 20]
        val glass = pixels[65, 90]
        val glassOverCard = pixels[235, 90]
        assertTrue(
            page.luminance() < card.luminance() && card.luminance() < glass.luminance() &&
                glass.luminance() < glassOverCard.luminance(),
            "Expected distinct dark surfaces: page=$page, card=$card, glass=$glass, " +
                "glass over card=$glassOverCard"
        )
    }

    @Test
    fun roundGlassSidesFadeWithoutASecondSolidColumn() {
        val sizes = listOf(DpSize(52.dp, 52.dp), DpSize(164.dp, 52.dp), DpSize(52.dp, 136.dp))
        for (dark in listOf(false, true)) {
            for (size in sizes) {
                val pixels = renderRoundGlassAt3x(
                    isDarkTheme = dark,
                    surfaceSize = size,
                    backdrop = Color.White
                )
                val center = pixels.height / 2
                val left = ROUND_GLASS_PADDING_PX
                val right = pixels.width - left - 1
                for ((edge, direction) in listOf(left to -1, right to 1)) {
                    // Measure against the adjacent shadow. A thin outline on a 3x display
                    // covers one pixel and only part of the second at the tangent.
                    fun shade(distance: Int) = pixels[edge + direction * distance, center].red

                    val outside = shade(4)
                    val first = outside - shade(1)
                    val second = outside - shade(2)
                    val context = "size=$size, dark=$dark, x=$edge"
                    assertTrue(first > 0.2f, "Missing side at $context")
                    assertTrue(second in (first * 0.25f)..(first * 0.6f), "Thick side at $context")
                    assertEquals(outside, shade(3), absoluteTolerance = 0.02f, message = context)
                }
            }
        }
    }

    @Test
    fun darkRoundEndsKeepAnEvenOutlineAtFractionalScale() {
        val density = Density(1.5f)
        for (width in listOf(32.dp, 76.dp)) {
            val pixels = renderGlass(
                isDarkTheme = true,
                surfaceSize = DpSize(width, 32.dp),
                density = density
            ) {
                Box(Modifier.fillMaxSize().background(Color(0xFF848484)))
            }
            val center = pixels.height / 2
            val widthPx = with(density) { width.roundToPx() }
            val left = (pixels.width - widthPx) / 2
            val right = pixels.width - left - 1
            val body = pixels[pixels.width / 2, center].red
            for ((x, inward) in listOf(left to 1, right to -1)) {
                // Follow the darkest pixel as the arc crosses columns above and below the center.
                fun outline(y: Int) = (-2..6).minOf { dx -> pixels[x + dx * inward, y].red }

                val context = "width=$width, x=$x"
                val inside = pixels[x, center].red
                assertTrue(body - outline(center) > 0.12f, "Missing outline at $context")
                assertEquals(body, inside, absoluteTolerance = 0.02f, message = context)
                for (y in center - 13..center + 13) {
                    assertEquals(
                        expected = outline(y - 1),
                        actual = outline(y),
                        absoluteTolerance = 0.06f,
                        message = "Uneven outline at y=$y, $context"
                    )
                }
            }
        }
    }

    @Test
    fun lightGlassKeepsAFaintVisibleEdgeOnWhiteAndLightGray() {
        for (backdrop in listOf(Color.White, Color(0xFFF2F2F2))) {
            val pixels = renderGlass(isDarkTheme = false, surfaceSize = DpSize(44.dp, 44.dp)) {
                Box(Modifier.fillMaxSize().background(backdrop))
            }

            // Include the antialiased outline and the adjacent drop shadow on all sides.
            var darkest = 1f
            for (y in 61..118) {
                for (x in 121..178) {
                    darkest = minOf(darkest, pixels[x, y].compositeOver(backdrop).red)
                }
            }
            val edgeContrast = backdrop.red - darkest
            assertTrue(edgeContrast in 0.08f..0.34f, "Unexpected edge on $backdrop: $darkest")
            val exterior = pixels[125, 90].compositeOver(backdrop)
            assertTrue(exterior.red >= backdrop.red - 0.04f, "Dark outer shadow on $backdrop")
        }
    }

    @Test
    fun compactGlassKeepsItsHighlightsBalancedAcrossTheButton() {
        for (dark in listOf(false, true)) {
            val pixels = renderGlass(dark, surfaceSize = DpSize(44.dp, 44.dp)) {
                Box(Modifier.fillMaxSize().background(Color(0xFF1C212D)))
            }

            val body = pixels[150, 90].red
            val top = pixels[150, 68].red
            assertTrue(top > body + 0.05f, "Expected a visible top rim, dark=$dark")
            assertEquals(top, pixels[150, 111].red, absoluteTolerance = 0.02f)
            assertEquals(pixels[135, 74].red, pixels[164, 105].red, absoluteTolerance = 0.02f)
            assertEquals(pixels[164, 74].red, pixels[135, 105].red, absoluteTolerance = 0.02f)
        }
    }

    @Test
    fun darkRoundButtonHighlightTapersWithTheCurve() {
        val backdrop = Color(0xFF202020)
        val pixels = renderGlass(
            isDarkTheme = true,
            surfaceSize = DpSize(44.dp, 44.dp),
            density = Density(2.5f)
        ) {
            Box(Modifier.fillMaxSize().background(backdrop))
        }

        // The 110 px circle is centered at (150, 90). Sample across the rim at each angle.
        val top = (35..38).maxOf { y -> pixels[150, y].compositeOver(backdrop).red }
        val shoulder = (41..46).maxOf { y -> pixels[177, y].compositeOver(backdrop).red }
        val side = (201..204).maxOf { x -> pixels[x, 90].compositeOver(backdrop).red }
        assertTrue(
            top > shoulder + 0.02f && shoulder > side + 0.02f,
            "Expected the highlight to taper around the circle: $top, $shoulder, $side"
        )
    }

    @Test
    fun darkCircularRimFadesFromTheOuterEdgeIntoTheFace() {
        for (scale in listOf(2f, 3f)) {
            val pixels = renderGlass(
                isDarkTheme = true,
                surfaceSize = DpSize(44.dp, 44.dp),
                density = Density(scale)
            ) {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }

            val x = pixels.width / 2
            val centerY = pixels.height / 2
            val radius = (22 * scale).toInt()
            val body = pixels[x, centerY].compositeOver(Color.Black).red
            for (direction in listOf(1, -1)) {
                val edgeY = if (direction > 0) centerY - radius else centerY + radius - 1

                fun brightness(depth: Int) =
                    pixels[x, edgeY + depth * direction].compositeOver(Color.Black).red

                val outer = brightness(0)
                val middle = brightness((0.8f * scale).toInt())
                val inner = brightness((1.5f * scale).toInt())
                assertTrue(
                    outer > middle + 0.025f && middle > inner + 0.025f,
                    "Expected the inner edge to fade at density $scale: $outer, $middle, $inner"
                )
                assertTrue(inner > body, "Expected a faint highlight inside the bright edge")
                assertEquals(body, brightness((3 * scale).toInt()), absoluteTolerance = 2f / 255f)
            }
        }
    }

    @Test
    fun circularRimHasNoThickSpotAtEitherPole() {
        for (dark in listOf(false, true)) {
            for (shape in listOf(CircleShape, RoundedCornerShape(22.dp))) {
                checkCircularRim(isDarkTheme = dark, shape = shape)
            }
        }
    }

    private fun checkCircularRim(
        isDarkTheme: Boolean,
        shape: RoundedCornerShape
    ) {
        val pixels = renderGlass(
            isDarkTheme = isDarkTheme,
            surfaceSize = DpSize(44.dp, 44.dp),
            density = Density(3f),
            shape = shape
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }
        val body = pixels[150, 90].compositeOver(Color.Black).red
        // Integrate across the whole stroke so pixel alignment cannot hide a thicker band.
        for ((edge, direction) in listOf(24 to 1, 155 to -1)) {
            fun rimLight(columns: IntRange): Float = columns
                .map { x ->
                    (0..8).sumOf { depth ->
                        val color = pixels[x, edge + direction * depth].compositeOver(Color.Black)
                        (color.red - body).coerceAtLeast(0f).toDouble()
                    }
                }
                .average()
                .toFloat()

            val context = "y=$edge, dark=$isDarkTheme, shape=$shape"
            val pole = rimLight(145..154)
            assertTrue(pole < 0.6f, "Excessive circular highlight at $context: $pole")
            for (shoulder in listOf(rimLight(133..138), rimLight(161..166))) {
                assertTrue(shoulder > 0.15f, "Missing circular highlight at $context")
                assertEquals(
                    expected = shoulder,
                    actual = pole,
                    absoluteTolerance = shoulder * 0.15f,
                    message = context
                )
            }
        }
    }

    @Test
    fun glassRimTracksResizingAndThemeChangesAtFixedBounds() {
        val circle = DpSize(44.dp, 44.dp)
        val pill = DpSize(88.dp, 44.dp)
        val surface = mutableStateOf(circle)
        val dark = mutableStateOf(false)
        val density = Density(3f)
        val backdrop: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }
        glassScene(
            isDarkTheme = { dark.value },
            sceneSize = IntSize(SCENE_WIDTH, SCENE_HEIGHT),
            density = density,
            effect = GlassEffect.Regular(),
            surfaceSize = { surface.value },
            backdrop = backdrop
        ).use { scene ->
            var time = 0L
            val references = mutableMapOf<Pair<DpSize, Boolean>, PixelMap>()

            fun checkRim(
                size: DpSize,
                isDarkTheme: Boolean
            ) {
                surface.value = size
                dark.value = isDarkTheme
                repeat(3) {
                    scene.render(time).close()
                    time += 16_666_667L
                }
                val pixels = scene.pixelsAt(time)
                val expected = references.getOrPut(size to isDarkTheme) {
                    renderGlass(
                        isDarkTheme = isDarkTheme,
                        surfaceSize = size,
                        density = density,
                        backdrop = backdrop
                    )
                }
                val context = "size=$size, dark=$isDarkTheme"
                for (x in 130..169) {
                    for (y in 23..32) {
                        assertEquals(expected[x, y], pixels[x, y], context)
                        val bottom = pixels.height - 1 - y
                        assertEquals(expected[x, bottom], pixels[x, bottom], context)
                    }
                }
            }

            for (initialDark in listOf(false, true)) {
                checkRim(size = circle, isDarkTheme = initialDark)
                checkRim(size = pill, isDarkTheme = initialDark)
                checkRim(size = pill, isDarkTheme = !initialDark)
                checkRim(size = circle, isDarkTheme = !initialDark)
                checkRim(size = circle, isDarkTheme = initialDark)
            }
        }
    }

    @Test
    fun capsuleHighlightsFollowTheLocalBackdropOnBothEdges() {
        for (dark in listOf(false, true)) {
            val pixels = renderTwoToneGlass(
                isDarkTheme = dark,
                width = 164.dp
            )

            for (y in listOf(24, 179)) {
                val blue = pixels[192, y]
                val warm = pixels[348, y]
                val context = "dark=$dark, y=$y, blue=$blue, warm=$warm"
                assertTrue(blue.blue > blue.red + 0.17f, context)
                assertTrue(warm.red > warm.blue + 0.17f, context)
                assertTrue(blue.green > pixels[192, 102].green + 0.08f, context)
                assertTrue(warm.green > pixels[348, 102].green + 0.08f, context)
            }
        }
    }

    @Test
    fun capsuleLightDoesNotRecolorContentAtTheRim() {
        val pixels = glassScene(
            isDarkTheme = { true },
            sceneSize = IntSize(540, 204),
            density = Density(3f),
            effect = GlassEffect.Regular(),
            surfaceSize = { DpSize(164.dp, 52.dp) },
            content = {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(Color.Black)
                )
            }
        ) {
            Box(Modifier.fillMaxSize().background(Color(0xFF84A8E3)))
        }.renderPixels()

        for (y in listOf(24, 25, 178, 179)) {
            assertEquals(Color.Black, pixels[270, y], "Recolored foreground at y=$y")
            assertTrue(pixels[278, y].blue > 0.9f, "Missing adjacent light at y=$y")
        }
    }

    @Test
    fun horizontalCapsulesSoftenWhereTheStraightEdgeMeetsTheCap() {
        val density = Density(3f)
        for (surface in listOf(DpSize(88.dp, 44.dp), DpSize(368.dp, 56.dp))) {
            val radius = with(density) { (surface.height / 2f).roundToPx() }
            val width = with(density) { surface.width.roundToPx() }
            val pixels = renderGlass(
                isDarkTheme = true,
                surfaceSize = surface,
                sceneSize = IntSize(width + 16, 2 * radius + 16),
                density = density,
                shape = if (surface.width == 88.dp) CircleShape else RoundedCornerShape(28.dp)
            ) { Box(Modifier.fillMaxSize().background(Color.Black)) }

            for (fromTop in listOf(true, false)) {
                val y = if (fromTop) 8 else pixels.height - 9
                val inward = if (fromTop) 1 else -1
                val flat = pixels[width / 2 + 8, y].red
                for (join in listOf(8 + radius, width + 7 - radius)) {
                    // The light starts moving inward before the geometric tangent.
                    val outer = pixels[join, y].red
                    val peak = (1..4).maxOf { pixels[join, y + it * inward].red }
                    assertTrue(peak > outer + 0.08f, "Abrupt join at ($join, $y): $outer, $peak")
                    assertTrue(
                        peak in (flat - 0.12f)..(flat + 0.01f),
                        "Uneven shoulder: $peak, $flat"
                    )
                }
            }
        }
    }

    @Test
    fun horizontalCapsuleHighlightsTurnGraduallyBeforeAllFourJoins() {
        for (dark in listOf(false, true)) {
            val pixels = renderRoundGlassAt3x(
                isDarkTheme = dark,
                surfaceSize = DpSize(164.dp, 52.dp),
                backdrop = Color(0xFF202020)
            )

            val top = ROUND_GLASS_PADDING_PX
            val bottom = pixels.height - top - 1
            val leftJoin = pixels.height / 2
            val rightJoin = pixels.width - leftJoin - 1
            for (y in listOf(top, bottom)) {
                for ((join, inward) in listOf(leftJoin to 1, rightJoin to -1)) {
                    // Follow the outer row from each tangent towards the straight edge.
                    val row = (0..40).map { pixels[join + it * inward, y].green }
                    val context = "dark=$dark, join=($join, $y)"
                    assertTrue(row[8] > row.first() + 0.06f, "Abrupt turn at $context")
                    assertTrue(row[8] < row.last() - 0.06f, "Short transition at $context")
                    for ((a, b) in row.zipWithNext()) {
                        assertTrue(b - a in -0.01f..0.06f, "Uneven transition at $context")
                    }
                }
            }
        }
    }

    @Test
    fun roundEndsStaySmoothFromACircleToAWideCapsule() {
        for (dark in listOf(false, true)) {
            // At 3x the second sample is one physical pixel wider than the circle.
            for (width in listOf(52.dp, (157f / 3f).dp, 76.dp, 164.dp)) {
                val pixels = renderRoundGlassAt3x(
                    isDarkTheme = dark,
                    surfaceSize = DpSize(width, 52.dp),
                    backdrop = Color(0xFF84A8E3)
                )
                val center = pixels.height / 2
                val left = ROUND_GLASS_PADDING_PX - 1
                val right = pixels.width - ROUND_GLASS_PADDING_PX
                for ((x, inward) in listOf(left to 1, right to -1)) {
                    val context = "width=$width, dark=$dark, x=$x"
                    val tip = pixels[x, center].green
                    for (y in center - 9..center + 8) {
                        assertEquals(
                            expected = tip,
                            actual = pixels[x, y].green,
                            absoluteTolerance = 0.04f,
                            message = "Pointed end at y=$y, $context"
                        )
                    }
                    for (y in listOf(center - 17, center + 16)) {
                        assertTrue(pixels[x, y].green > tip + 0.12f, "Flat end at $context")
                    }
                    // The inner shadow must not read as a second dark stroke beside the outline.
                    val inside = pixels[x + inward, center].green
                    val body = pixels[x + 8 * inward, center].green
                    assertEquals(body, inside, absoluteTolerance = 0.06f, message = context)
                }
            }
        }
    }

    @Test
    fun lightGlassKeepsTheOutlineVisibleAcrossTheDiagonalArcs() {
        for (width in listOf(52.dp, 76.dp, 164.dp)) {
            val pixels = renderRoundGlassAt3x(
                isDarkTheme = false,
                surfaceSize = DpSize(width, 52.dp),
                backdrop = Color(0xFF84A8E3)
            )
            val center = pixels.height / 2
            val left = ROUND_GLASS_PADDING_PX
            val right = pixels.width - left - 1
            for ((x, inward) in listOf(left to 1, right to -1)) {
                // Average adjacent scanlines so pixel alignment cannot hide a faded outline.
                fun contrast(
                    dx: Int,
                    dy: Int
                ): Double = (-3..3)
                    .map { row ->
                        val y = center + dy + row
                        val samples = (dx - 4..dx + 4)
                            .map { column -> pixels[x + column * inward, y].green }
                        samples.max() - samples.min()
                    }
                    .average()

                val side = contrast(dx = 0, dy = 0)
                for (direction in listOf(-1, 1)) {
                    // At 3x these windows cross the arc at 30 and 45 degrees from horizontal.
                    val at30Degrees = contrast(dx = 10, dy = 39 * direction)
                    val at45Degrees = contrast(dx = 23, dy = 55 * direction)
                    val context = "width=$width, x=$x, direction=$direction"
                    assertTrue(
                        minOf(at30Degrees, at45Degrees) > side * 0.75,
                        "Faded arc at $context, contrast=$side, $at30Degrees, $at45Degrees"
                    )
                }
            }
        }
    }

    @Test
    fun darkGlassHighlightsMeetTheBackdropWithoutAnExtraDarkLine() {
        for (width in listOf(52.dp, 76.dp, 164.dp)) {
            val pixels = renderRoundGlassAt3x(
                isDarkTheme = true,
                surfaceSize = DpSize(width, 52.dp),
                backdrop = Color(0xFF84A8E3)
            )
            val top = ROUND_GLASS_PADDING_PX
            val bottom = pixels.height - top - 1
            val join = pixels.height / 2
            for (x in listOf(join, pixels.width - join - 1)) {
                for ((y, inward) in listOf(top to 1, bottom to -1)) {
                    val backdrop = pixels[x, y - 4 * inward].green
                    val outline = pixels[x, y - inward].green
                    val inner = pixels[x, y + inward].green
                    val highlight = maxOf(pixels[x, y].green, inner)
                    val context = "width=$width, x=$x, y=$y"
                    assertTrue(highlight > backdrop + 0.06f, "Missing highlight at $context")
                    assertTrue(inner > backdrop + 0.03f, "Thin highlight at $context")
                    assertTrue(outline > backdrop - 0.015f, "Dark lip at $context")
                }
            }
        }
    }

    @Test
    fun roundEndsKeepTheBackdropHueAcrossTheOutlineAndInnerEdge() {
        for (dark in listOf(false, true)) {
            for (width in listOf(52.dp, 164.dp)) {
                val pixels = renderTwoToneGlass(
                    isDarkTheme = dark,
                    width = width
                )
                val center = pixels.height / 2
                val left = ROUND_GLASS_PADDING_PX
                val right = pixels.width - left - 1
                for ((x, inward) in listOf(left to 1, right to -1)) {
                    val context = "width=$width, dark=$dark, x=$x"
                    val outline = pixels[x - inward, center]
                    val body = pixels[x + 8 * inward, center]
                    val contrast = if (x == left) {
                        outline.blue - outline.red
                    } else {
                        outline.red - outline.blue
                    }
                    assertTrue(outline.green < body.green - 0.1f, "Missing outline at $context")
                    assertTrue(contrast > 0.30f, "Gray outline at $context")
                    for (depth in 0..2) {
                        val edge = pixels[x + depth * inward, center]
                        assertEquals(
                            expected = body.blue - body.red,
                            actual = edge.blue - edge.red,
                            absoluteTolerance = 0.04f,
                            message = "Discolored inner edge at depth=$depth, $context"
                        )
                    }
                }
            }
        }
    }

    @Test
    fun clearTintDoesNotLeaveWhitePatchesAtTheRoundEnds() {
        for (width in listOf(52.dp, 76.dp)) {
            val pixels = renderRoundGlassAt3x(
                isDarkTheme = false,
                surfaceSize = DpSize(width, 52.dp),
                backdrop = Color.Black,
                effect = GlassEffect.Regular(lightTint = Color.Transparent)
            )
            val center = pixels.height / 2
            val left = ROUND_GLASS_PADDING_PX
            val body = pixels[pixels.width / 2, center].red
            for (edge in listOf(left, pixels.width - left - 1)) {
                assertTrue(pixels[edge, center].red <= body + 0.02f, "White tip at $edge")
            }
        }
    }

    @Test
    fun changingOnlyTheCornerRadiusRestoresTheMatchingHighlight() {
        val size = DpSize(88.dp, 44.dp)
        val density = Density(3f)
        val radius = mutableFloatStateOf(22f)
        val corner = object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float =
                with(density) { radius.floatValue.dp.toPx() }
        }
        val backdrop: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }
        val references = listOf(22f, 8f).associateWith {
            renderGlass(
                isDarkTheme = true,
                surfaceSize = size,
                density = density,
                shape = RoundedCornerShape(it.dp),
                backdrop = backdrop
            )
        }
        assertTrue(references.getValue(22f)[150, 27] != references.getValue(8f)[150, 27])
        glassScene(
            isDarkTheme = { true },
            sceneSize = IntSize(SCENE_WIDTH, SCENE_HEIGHT),
            density = density,
            effect = GlassEffect.Regular(),
            surfaceSize = { size },
            shape = RoundedCornerShape(corner),
            backdrop = backdrop
        ).use { scene ->
            var time = 0L
            for (value in listOf(22f, 8f, 22f)) {
                radius.floatValue = value
                repeat(3) {
                    scene.render(time).close()
                    time += 16_666_667L
                }
                val frame = scene.pixelsAt(time)
                val expected = references.getValue(value)
                for (x in 80..151) {
                    for (y in 23..34) assertEquals(expected[x, y], frame[x, y])
                }
            }
        }
    }

    @Test
    fun glassShadowPresetsCastProgressivelyStrongerShadowsBelowTheSurface() {
        for (dark in listOf(false, true)) {
            fun render(shadow: GlassShadow) = glassScene(
                isDarkTheme = { dark },
                sceneSize = IntSize(636, 300),
                density = Density(3f),
                effect = GlassEffect.Regular(),
                surfaceSize = { DpSize(164.dp, 52.dp) },
                shadow = shadow
            ) {
                Box(Modifier.fillMaxSize().background(Color.White))
            }.renderPixels()

            val none = render(GlassShadow.None)
            val low = render(GlassShadow.Low)
            val medium = render(GlassShadow.Medium)
            val high = render(GlassShadow.High)
            val x = medium.width / 2

            // The 3x capsule spans y=72..227. Sample beyond its two-pixel rim.
            fun PixelMap.below(distance: Int) = this[x, 227 + distance].red

            val context = "dark=$dark"
            assertEquals(1f, none.below(6), context)
            assertEquals(Color.White, medium[x, 66], context)
            assertEquals(Color.White, medium[66, 150], context)

            // Native regular glass on white measures 252/255 at 2 dp below the capsule.
            val regular = medium.below(6)
            assertEquals(252f / 255f, regular, absoluteTolerance = 0.004f, message = context)
            assertTrue(none.below(6) > low.below(6) && low.below(6) > regular, context)
            assertTrue(regular > high.below(6), context)
            assertEquals(1f, low.below(21), context)
            assertTrue(medium.below(21) > regular && medium.below(21) < 1f, context)
            assertEquals(1f, high.below(37), context)
        }
    }

    @Test
    fun compactGlassUsesTheSameSoftOuterShadowAsLargerSurfaces() {
        val pixels = renderGlass(isDarkTheme = true, surfaceSize = DpSize(44.dp, 44.dp)) {
            Box(Modifier.fillMaxSize().background(Color.White))
        }

        // The button occupies y=68..111. Neither edge should have a pronounced dark lip.
        val above = pixels[150, 66].red
        val below = pixels[150, 113].red
        assertTrue(above > 0.9f && below > 0.9f)
        assertEquals(above, below, absoluteTolerance = 0.025f)
    }

    @Test
    fun outerShadowTracksShapeChangesAcrossRedrawsWithoutInteraction() {
        val background = mutableStateOf(Color.White)
        val shape = mutableStateOf(RoundedCornerShape(0.dp))
        ImageComposeScene(
            width = 120,
            height = 120,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            SaltTheme(configs = SaltConfigs.default(isDarkTheme = true)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind { drawRect(background.value) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .glassShadow(
                                shape = shape.value,
                                shadow = GlassShadow.High
                            )
                    )
                }
            }
        }.use { scene ->
            var time = 0L

            fun frame(color: Color): PixelMap {
                background.value = color
                time += 16_666_667L
                return scene.pixelsAt(time)
            }

            // Sample below the square's lower left corner, clear of the circle's shadow.
            val corner = frame(Color.White)[20, 101]
            assertTrue(corner.red < 1f)
            repeat(2) {
                val tinted = frame(Color.Yellow)
                assertEquals(Color.Yellow, tinted[60, 60])
                assertEquals(corner.red, tinted[20, 101].red)
                assertEquals(corner, frame(Color.White)[20, 101])
            }

            shape.value = CircleShape
            val circle = frame(Color.White)
            assertEquals(Color.White, circle[20, 101])
            assertTrue(circle[60, 101].red < 1f)
        }
    }

    @Test
    fun outerShadowFollowsTheGlassAfterRepeatedPressesAndResizing() {
        val surface = mutableStateOf(DpSize(208.dp, 56.dp))
        lateinit var interaction: GlassInteractionState
        glassScene(
            isDarkTheme = { true },
            sceneSize = IntSize(SCENE_WIDTH, SCENE_HEIGHT),
            density = Density(1f),
            effect = GlassEffect.Regular(),
            surfaceSize = { surface.value },
            onInteractionState = { interaction = it }
        ) {
            Box(Modifier.fillMaxSize().background(Color.White))
        }.use { scene ->
            var time = 0L

            fun pixelsAfter(frames: Int): PixelMap {
                repeat(frames - 1) {
                    time += 16_666_667L
                    scene.render(time).close()
                }
                time += 16_666_667L
                return scene.pixelsAt(time)
            }

            // Just below the capsule's flat edge, outside the smaller circle's shadow.
            val resting = pixelsAfter(4)[86, 119]
            assertTrue(resting.red < 1f)
            repeat(2) {
                interaction.press(
                    position = Offset(104f, 28f),
                    size = IntSize(208, 56)
                )
                interaction.move(Offset(104f, -84f))
                val raised = pixelsAfter(6)[86, 119].red
                assertTrue(raised > resting.red && raised < 1f)

                interaction.release()
                assertTrue(pixelsAfter(2)[86, 119].red > resting.red)
                assertEquals(resting, pixelsAfter(60)[86, 119])
            }

            surface.value = DpSize(56.dp, 56.dp)
            val circle = pixelsAfter(4)
            assertEquals(Color.White, circle[86, 119])
            assertTrue(circle[150, 119].red < 1f)
        }
    }

    @Test
    fun lightGlassCapsuleKeepsBothStraightEdgesEvenOnADarkBackdrop() {
        val backdrop = Color(0xFF1C212D)
        for (scale in listOf(1, 3)) {
            val pixels = renderGlass(
                isDarkTheme = false,
                surfaceSize = DpSize(192.dp, 52.dp),
                sceneSize = IntSize(SCENE_WIDTH * scale, SCENE_HEIGHT * scale),
                density = Density(scale.toFloat())
            ) {
                Box(Modifier.fillMaxSize().background(backdrop))
            }

            val centerX = pixels.width / 2
            val centerY = pixels.height / 2
            val body = pixels[centerX, centerY].red
            val left = 54 * scale
            val right = pixels.width - left - 1
            val side = maxOf(pixels[left, centerY].red, pixels[right, centerY].red)
            val top = 64 * scale
            val bottom = pixels.height - top - 1
            for ((edge, inward) in listOf(top to 1, bottom to -1)) {
                val highlight = pixels[centerX, edge].red
                assertTrue(highlight > maxOf(body, side) + 0.025f, "Missing rim at y=$edge")
                // Check the whole band so a wider center can't hide behind an even peak.
                for (depth in 0..3 * scale) {
                    val y = edge + depth * inward
                    val row = (95 * scale until 205 * scale).map { x -> pixels[x, y].red }
                    val min = row.min()
                    val max = row.max()
                    assertTrue(
                        max - min <= 4f / 255f,
                        "Uneven rim at y=$y, density=$scale: $min..$max"
                    )
                }
                val inside = pixels[centerX, edge + 3 * scale * inward].red
                assertEquals(body, inside, absoluteTolerance = 0.02f)
            }
        }
    }

    @Test
    fun darkGlassCapsuleKeepsBothStraightEdgesEvenAndThin() {
        for (backdrop in listOf(Color(0xFF101010), Color(0xFF202020), Color(0xFF404040))) {
            val pixels = renderGlass(
                isDarkTheme = true,
                surfaceSize = DpSize(164.dp, 52.dp),
                sceneSize = IntSize(500, 180),
                density = Density(2.5f)
            ) {
                Box(Modifier.fillMaxSize().background(backdrop))
            }

            val body = pixels[250, 90].compositeOver(backdrop).red
            for ((edgeY, inward) in listOf(25 to 1, 154 to -1)) {
                val edge = (170..330).map { x ->
                    (0..2).maxOf { depth ->
                        pixels[x, edgeY + depth * inward].compositeOver(backdrop).red
                    }
                }
                assertTrue(
                    edge.max() - edge.min() <= 4f / 255f,
                    "Uneven rim at y=$edgeY on $backdrop"
                )
                assertTrue(edge.min() > body + 0.05f, "Missing rim at y=$edgeY on $backdrop")
                val tail = pixels[250, edgeY + 4 * inward].compositeOver(backdrop).red
                assertTrue(tail in (body + 2f / 255f)..(edge.min() - 0.05f))
                val face = pixels[250, edgeY + 12 * inward].compositeOver(backdrop).red
                assertEquals(body, face, absoluteTolerance = 2f / 255f)
            }
        }
    }

    @Test
    fun solidAndBlurKeepTheRimOnTheTopAndBottomEdges() {
        for (effect in listOf(GlassEffect.Solid(), GlassEffect.Blur)) {
            val pixels = renderGlass(
                isDarkTheme = true,
                surfaceSize = DpSize(192.dp, 52.dp),
                effect = effect
            ) {
                Box(Modifier.fillMaxSize().background(Color(0xFF1C212D)))
            }

            val body = pixels[150, 90].red
            for ((edgeY, insideY) in listOf(64 to 67, 115 to 112)) {
                val lift = pixels[150, edgeY].red - body
                assertTrue(lift in 0.05f..0.16f, "Expected a thin rim at y=$edgeY for $effect")
                assertEquals(body, pixels[150, insideY].red, absoluteTolerance = 0.02f)
            }
            assertTrue(pixels[54, 90].red <= body + 0.02f, "Expected the side to stay clear")
            assertTrue(pixels[245, 90].red <= body + 0.02f, "Expected the side to stay clear")
        }
    }

    @Test
    fun wideGlassCapsuleKeepsTheRimSubtleAtScaledDensity() {
        // A 960 by 96 px bar on a display scaled to 150 percent.
        val sceneSize = IntSize(1042, 180)
        val centerX = sceneSize.width / 2
        for (isDarkTheme in listOf(false, true)) {
            val pixels = renderGlass(
                isDarkTheme = isDarkTheme,
                surfaceSize = DpSize(640.dp, 64.dp),
                sceneSize = sceneSize,
                density = Density(1.5f)
            ) {
                Box(Modifier.fillMaxSize().background(Color(0xFF1E2334)))
            }

            val body = pixels[centerX, sceneSize.height / 2].red
            for ((edgeY, insideY) in listOf(42 to 43, 137 to 136)) {
                val lift = pixels[centerX, edgeY].red - body
                assertTrue(
                    lift in 0.025f..0.25f,
                    "Expected a subtle visible rim at y=$edgeY, dark=$isDarkTheme, lift=$lift"
                )
                val depth = if (isDarkTheme) 6 else 1
                val faceY = edgeY + (insideY - edgeY) * depth
                assertTrue(
                    pixels[centerX, insideY].red < pixels[centerX, edgeY].red &&
                        pixels[centerX, faceY].red <= body + 0.025f,
                    "Expected the rim to recede toward the interior, dark=$isDarkTheme"
                )
            }
        }
    }

    @Test
    fun darkGlassOverBlackKeepsTheSidesQuietAndTheHighlightVisible() {
        for (width in listOf(44.dp, 76.dp, 164.dp)) {
            // An empty wallpaper layer leaves the black window behind the glass unsampled.
            val pixels = renderRoundGlassAt3x(
                isDarkTheme = true,
                surfaceSize = DpSize(width, 44.dp)
            ) {}
            val centerX = pixels.width / 2
            val centerY = pixels.height / 2
            val start = ROUND_GLASS_PADDING_PX

            fun brightness(x: Int, y: Int): Float = pixels[x, y].compositeOver(Color.Black).red

            val face = brightness(centerX, centerY)
            for (x in listOf(start, pixels.width - start - 1)) {
                val side = brightness(x, centerY)
                assertEquals(face, side, 0.025f, "Bright spot on the side at x=$x, width=$width")
            }
            for (y in listOf(start, pixels.height - start - 1)) {
                val highlight = brightness(centerX, y)
                assertTrue(
                    highlight - face in 0.12f..0.26f,
                    "Unexpected rim over black at y=$y, width=$width, highlight=$highlight, face=$face"
                )
            }
        }
    }

    @Test
    fun darkGlassLiftsAnUncapturedWindowBackground() {
        val glass = renderGlass(isDarkTheme = true) {}[150, 90]
        val windowBackgrounds = listOf(Color(0xFF444547), Color(0xFF2A51B9), Color(0xFF274EE2))
        for (background in windowBackgrounds) {
            val surface = glass.compositeOver(background)
            assertTrue(
                surface.luminance() > background.luminance() + 0.008f,
                "Expected an elevated surface over $background: $surface"
            )
        }

        val blueSurface = glass.compositeOver(Color(0xFF274EE2))
        assertTrue(blueSurface.blue - blueSurface.red > 0.4f, "Expected blue to show through")
    }

    @Test
    fun lightGlassKeepsContrastInSampledContent() {
        val pixels = renderGlass(isDarkTheme = false) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color.White)
                drawRect(Color.Black, size = Size(size.width / 2f, size.height))
            }
        }

        val dark = pixels[65, 90]
        val light = pixels[235, 90]
        assertTrue(
            light.red - dark.red > 0.4f,
            "Expected visible contrast through light glass: $dark, $light"
        )
    }

    @Test
    fun regularGlassKeepsSimilarBrightnessWhileBoostingSampledBlue() {
        for (isDarkTheme in listOf(false, true)) {
            val image = backdropImage(isDarkTheme)
            val imagePixels = image.toPixelMap()
            val translucent = renderGlass(isDarkTheme) { StripedBackdrop() }
            val captured = renderGlass(isDarkTheme) { StripedBackdrop(image) }

            for (x in listOf(65, 150, 235)) {
                val overWindow = translucent[x, 90].compositeOver(imagePixels[x, 90])
                val overImage = captured[x, 90]
                assertEquals(
                    expected = overWindow.luminance(),
                    actual = overImage.luminance(),
                    absoluteTolerance = if (isDarkTheme) 0.015f else 0.04f,
                    message = "Expected similar brightness at x=$x, dark=$isDarkTheme"
                )
                if (isDarkTheme && x == 150) {
                    val windowBlueDelta = overWindow.blue - overWindow.red
                    val capturedBlueDelta = overImage.blue - overImage.red
                    assertTrue(
                        capturedBlueDelta > windowBlueDelta + 0.025f,
                        "Expected sampled blue to be more saturated: $overImage vs $overWindow"
                    )
                }
            }
        }
    }

    @Test
    fun regularRimDisappearsAndReturnsWithTheSelectedGlassSource() {
        val selected = mutableStateOf(true)
        ImageComposeScene(
            width = SCENE_WIDTH,
            height = SCENE_HEIGHT,
            density = Density(3f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            SaltTheme(configs = SaltConfigs.default(isDarkTheme = true)) {
                val source = rememberGlassSource()
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .glassSource(source, key = "backdrop")
                            .background(Color.Black)
                    )
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(84.dp, 44.dp)
                            .glass(
                                source = source,
                                effect = GlassEffect.Regular(),
                                sourceKeys = if (selected.value) setOf("backdrop") else emptySet(),
                                shadow = GlassShadow.None
                            )
                    )
                }
            }
        }.use { scene ->
            var time = 0L
            for (visible in listOf(true, false, true)) {
                selected.value = visible
                repeat(3) {
                    scene.render(time).close()
                    time += 16_666_667L
                }
                val pixels = scene.pixelsAt(time)
                val face = pixels[150, 90]
                for (y in listOf(24, 155)) {
                    val rim = pixels[150, y]
                    if (visible) {
                        assertTrue(face.red > 0f && rim.red > face.red, "Missing glass at y=$y")
                    } else {
                        assertEquals(Color.Black, face)
                        assertEquals(Color.Black, rim, "Stray highlight at y=$y")
                    }
                }
            }
        }
    }

    @Test
    fun keyedGlassSamplesOnlySelectedLayersOutsideItsAncestors() {
        val wallpaperKey = "wallpaper"
        val listKey = "list"
        val bothLayers = setOf(wallpaperKey, listKey)
        val pixels = ImageComposeScene(
            width = SCENE_WIDTH,
            height = SCENE_HEIGHT,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            SaltTheme(configs = SaltConfigs.default(isDarkTheme = false)) {
                val source = rememberGlassSource()
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .glassSource(
                                source = source,
                                key = wallpaperKey
                            )
                            .background(Color.Blue)
                    )
                    LazyColumn(
                        modifier = Modifier
                            .matchParentSize()
                            .glassSource(
                                source = source,
                                key = listKey
                            )
                            .background(Color.Red)
                    ) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(SCENE_HEIGHT.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .size(100.dp)
                                        .glass(
                                            source = source,
                                            effect = GlassEffect.Transparent,
                                            sourceKeys = bothLayers
                                        )
                                )
                            }
                        }
                    }
                    val overlays = listOf(
                        Alignment.Center to setOf(wallpaperKey),
                        Alignment.CenterEnd to bothLayers
                    )
                    for ((alignment, keys) in overlays) {
                        Box(
                            modifier = Modifier
                                .align(alignment)
                                .size(100.dp)
                                .glass(
                                    source = source,
                                    effect = GlassEffect.Transparent,
                                    sourceKeys = keys
                                )
                        )
                    }
                }
            }
        }.renderPixels()

        val header = pixels[50, 90]
        val wallpaperOnly = pixels[150, 90]
        val overlay = pixels[250, 90]
        assertTrue(
            header.blue - header.red > 0.5f,
            "Expected wallpaper through the list header: $header"
        )
        assertTrue(
            wallpaperOnly.blue - wallpaperOnly.red > 0.5f,
            "Expected only wallpaper through the overlay: $wallpaperOnly"
        )
        assertTrue(
            overlay.red - overlay.blue > 0.5f,
            "Expected the list over the wallpaper through the overlay: $overlay"
        )
    }

    @Test
    fun scrollingSourceTracksResizedGlassAndChangingCorners() {
        val list = LazyListState()
        val width = mutableStateOf(120.dp)
        val shape = mutableStateOf(CircleShape)
        val glass = GlassEffect.Solid(
            lightColor = Color.Green,
            darkColor = Color.Green
        )
        ImageComposeScene(
            width = SCENE_WIDTH,
            height = SCENE_HEIGHT,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            SaltTheme {
                val source = rememberGlassSource()
                // A stale cutout exposes the black background instead of the current row.
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    LazyColumn(
                        modifier = Modifier.matchParentSize().glassSource(source),
                        state = list
                    ) {
                        items(12) { index ->
                            val color = if (index % 2 == 0) Color.Red else Color.Blue
                            Box(Modifier.fillMaxWidth().height(100.dp).background(color))
                        }
                    }

                    Box(
                        Modifier
                            .size(
                                width = width.value,
                                height = 64.dp
                            )
                            .glass(
                                source = source,
                                shape = shape.value,
                                effect = glass,
                                shadow = GlassShadow.None
                            )
                    )
                }
            }
        }.use { scene ->
            var time = 0L

            fun scrollTo(index: Int): PixelMap {
                list.requestScrollToItem(index)
                repeat(3) {
                    time += 16_666_667L
                    scene.render(time).close()
                }
                time += 16_666_667L
                return scene.pixelsAt(time)
            }

            val capsule = scrollTo(0)
            assertEquals(Color.Red, capsule[140, 32])
            assertEquals(Color.Green, capsule[56, 6])
            val scrolled = scrollTo(1)
            assertEquals(Color.Blue, scrolled[140, 32])
            assertEquals(Color.Green, scrolled[56, 6])

            width.value = 64.dp
            val circle = scrollTo(2)
            assertEquals(Color.Red, circle[56, 6])
            assertEquals(Color.Green, circle[32, 32])
            assertEquals(Color.Green, circle[14, 14])

            // The bounds stay fixed while the new corner exposes part of the old cutout.
            shape.value = RoundedCornerShape(topStart = 64.dp)
            val asymmetric = scrollTo(3)
            assertEquals(Color.Blue, asymmetric[14, 14])
            assertEquals(Color.Green, asymmetric[32, 32])

            val radius = mutableFloatStateOf(0f)
            val corner = object : CornerSize {
                override fun toPx(
                    shapeSize: Size,
                    density: Density
                ): Float = radius.floatValue
            }
            width.value = 120.dp
            shape.value = RoundedCornerShape(corner)
            assertEquals(Color.Green, scrollTo(4)[6, 6])
            radius.floatValue = 32f
            assertEquals(Color.Blue, scrollTo(5)[6, 6])
        }
    }

    @Test
    fun glassCutoutFollowsOpacityRelativeToItsSource() {
        val showGlass = mutableStateOf(false)
        val glassOpacity = mutableFloatStateOf(1f)
        val groupOpacity = mutableFloatStateOf(1f)
        ImageComposeScene(
            width = SCENE_WIDTH,
            height = SCENE_HEIGHT,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            SaltTheme(configs = SaltConfigs.default(isDarkTheme = true)) {
                val source = rememberGlassSource()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = groupOpacity.floatValue }
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .glassSource(source)
                    ) {
                        StripedBackdrop()
                    }

                    if (showGlass.value) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .graphicsLayer { alpha = glassOpacity.floatValue }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(240.dp, 100.dp)
                                    .glass(source)
                            )
                        }
                    }
                }
            }
        }.use { scene ->
            var time = 0L

            fun frame(): PixelMap {
                time += 16_666_667L
                return scene.pixelsAt(time)
            }

            val uncovered = frame()
            showGlass.value = true
            repeat(4) { frame() }
            val opaque = frame()
            assertTrue(opaque[150, 90].alpha > uncovered[150, 90].alpha)

            glassOpacity.floatValue = 0.999f
            val nearOpaque = frame()
            assertEquals(
                opaque[150, 90].alpha,
                nearOpaque[150, 90].alpha,
                absoluteTolerance = 3f / 255f
            )

            glassOpacity.floatValue = 0.5f
            assertEquals(1f, frame()[65, 90].alpha, absoluteTolerance = 0.01f)

            glassOpacity.floatValue = 0f
            val hidden = frame()
            for (x in listOf(65, 150, 235)) {
                assertEquals(uncovered[x, 90], hidden[x, 90], "Glass at zero opacity at $x")
            }

            glassOpacity.floatValue = 1f
            groupOpacity.floatValue = 0.5f
            assertEquals(
                opaque[150, 90].alpha * 0.5f,
                frame()[150, 90].alpha,
                absoluteTolerance = 0.01f
            )

            glassOpacity.floatValue = 0.5f
            assertEquals(0.5f, frame()[65, 90].alpha, absoluteTolerance = 0.01f)
        }
    }

    private fun renderTwoToneGlass(
        isDarkTheme: Boolean,
        width: Dp
    ): PixelMap = renderRoundGlassAt3x(
        isDarkTheme = isDarkTheme,
        surfaceSize = DpSize(width, 52.dp)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0xFFE3A884))
            drawRect(
                color = Color(0xFF84A8E3),
                size = Size(size.width / 2f, size.height)
            )
        }
    }

    private fun renderRoundGlassAt3x(
        isDarkTheme: Boolean,
        surfaceSize: DpSize,
        backdrop: Color,
        effect: GlassEffect = GlassEffect.Regular()
    ): PixelMap = renderRoundGlassAt3x(
        isDarkTheme = isDarkTheme,
        surfaceSize = surfaceSize,
        effect = effect
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdrop)
        )
    }

    private fun renderRoundGlassAt3x(
        isDarkTheme: Boolean,
        surfaceSize: DpSize,
        effect: GlassEffect = GlassEffect.Regular(),
        backdrop: @Composable () -> Unit
    ): PixelMap {
        val density = Density(3f)
        val sceneSize = with(density) {
            IntSize(
                width = surfaceSize.width.roundToPx() + 2 * ROUND_GLASS_PADDING_PX,
                height = surfaceSize.height.roundToPx() + 2 * ROUND_GLASS_PADDING_PX
            )
        }
        return renderGlass(
            isDarkTheme = isDarkTheme,
            surfaceSize = surfaceSize,
            sceneSize = sceneSize,
            density = density,
            effect = effect,
            backdrop = backdrop
        )
    }

    private fun renderGlass(
        isDarkTheme: Boolean,
        surfaceSize: DpSize = DpSize(240.dp, 100.dp),
        sceneSize: IntSize = IntSize(SCENE_WIDTH, SCENE_HEIGHT),
        density: Density = Density(1f),
        effect: GlassEffect = GlassEffect.Regular(),
        shape: RoundedCornerShape = CircleShape,
        backdrop: @Composable () -> Unit
    ): PixelMap = glassScene(
        isDarkTheme = { isDarkTheme },
        sceneSize = sceneSize,
        density = density,
        effect = effect,
        surfaceSize = { surfaceSize },
        shape = shape,
        backdrop = backdrop
    ).renderPixels()

    private fun glassScene(
        isDarkTheme: () -> Boolean,
        sceneSize: IntSize,
        density: Density,
        effect: GlassEffect,
        surfaceSize: () -> DpSize,
        shape: RoundedCornerShape = CircleShape,
        shadow: GlassShadow = GlassShadow.Medium,
        onInteractionState: ((GlassInteractionState) -> Unit)? = null,
        content: @Composable BoxScope.() -> Unit = {},
        backdrop: @Composable () -> Unit
    ): ImageComposeScene =
        ImageComposeScene(
            width = sceneSize.width,
            height = sceneSize.height,
            density = density,
            coroutineContext = Dispatchers.Unconfined
        ) {
            SaltTheme(
                configs = SaltConfigs.default(isDarkTheme = isDarkTheme()),
                glassEffect = effect
            ) {
                val source = rememberGlassSource()
                val interactionState = rememberGlassInteractionState()
                if (onInteractionState != null) {
                    SideEffect { onInteractionState(interactionState) }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .glassSource(source)
                    ) {
                        backdrop()
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(surfaceSize())
                            .glass(
                                source = source,
                                shape = shape,
                                shadow = shadow,
                                interactionState = interactionState
                            ),
                        content = content
                    )
                }
            }
        }

    private fun ImageComposeScene.renderPixels(): PixelMap = use { scene ->
        repeat(4) { frame -> scene.render((frame + 1) * 16_666_667L).close() }
        scene.pixelsAt(100_000_000L)
    }

    private fun ImageComposeScene.pixelsAt(time: Long): PixelMap = render(time).use { image ->
        Bitmap.makeFromImage(image).use { bitmap ->
            bitmap.asComposeImageBitmap().toPixelMap()
        }
    }

    @Composable
    private fun StripedBackdrop(image: ImageBitmap? = null) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize()
                )
            }

            Canvas(Modifier.matchParentSize()) {
                val stripe = Size(size.width / 3f, size.height)
                drawRect(Color(0xFF2D63A8), size = stripe)
                drawRect(
                    color = Color(0x80C7B09C),
                    topLeft = Offset(stripe.width, 0f),
                    size = stripe
                )
            }
        }
    }

    private fun backdropImage(isDarkTheme: Boolean): ImageBitmap {
        val colors = if (isDarkTheme) {
            listOf(Color(0xFF174CCD), Color(0xFF515B56))
        } else {
            listOf(Color(0xFF93ABC4), Color(0xFFC9B6AF))
        }
        val image = ImageBitmap(SCENE_WIDTH, SCENE_HEIGHT)
        val paint = Paint().apply {
            shader = LinearGradientShader(
                from = Offset.Zero,
                to = Offset(SCENE_WIDTH.toFloat(), 0f),
                colors = colors
            )
        }
        ImageCanvas(image).drawRect(
            left = 0f,
            top = 0f,
            right = SCENE_WIDTH.toFloat(),
            bottom = SCENE_HEIGHT.toFloat(),
            paint = paint
        )
        return image
    }

    private companion object {
        const val SCENE_WIDTH = 300
        const val SCENE_HEIGHT = 180
        const val ROUND_GLASS_PADDING_PX = 24
    }
}
