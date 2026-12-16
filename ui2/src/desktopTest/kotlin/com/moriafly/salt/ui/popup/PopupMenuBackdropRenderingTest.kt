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

package com.moriafly.salt.ui.popup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.moriafly.salt.ui.SaltColors
import com.moriafly.salt.ui.SaltConfigs
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.Text
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.material.GlassEffect
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import androidx.compose.ui.graphics.Canvas as ImageCanvas

@OptIn(ExperimentalComposeUiApi::class, UnstableSaltUiApi::class)
class PopupMenuBackdropRenderingTest {
    @Test
    fun glassMenuRespectsComposeCoverage() = verifyComposeCoverage(GlassEffect.Regular())

    @Test
    fun blurMenuRespectsComposeCoverage() = verifyComposeCoverage(GlassEffect.Blur)

    @Test
    fun glassMenuReplacesSharpBackdropDetails() = verifyBackdropReplacement(GlassEffect.Regular())

    @Test
    fun blurMenuReplacesSharpBackdropDetails() = verifyBackdropReplacement(GlassEffect.Blur)

    @Test
    fun defaultMenuUsesThemeGlassEffect() {
        val solid = GlassEffect.Solid(
            lightColor = Color(0xFFCEF3DF),
            darkColor = Color(0xFF23485D)
        )
        for (dark in listOf(false, true)) {
            val regular = renderMenu(dark = dark) {}[180, 132]
            val transparent = renderMenu(
                dark = dark,
                glassEffect = GlassEffect.Transparent,
                backdrop = {}
            )[180, 132]
            val solidPixel = renderMenu(dark = dark, glassEffect = solid) {}[180, 132]

            assertTrue(regular.alpha > 0.05f, "Expected the Regular fill in the menu center")
            assertEquals(0f, transparent.alpha, absoluteTolerance = 0.01f)
            assertEquals(if (dark) solid.darkColor else solid.lightColor, solidPixel)
        }
    }

    @Test
    fun lightRegularMenuSeparatesFromBrightBackgroundsWithoutADarkStroke() {
        for (backdrop in listOf(Color.White, Color(0xFFF2F2F2))) {
            val pixels = renderMenu(dark = false, backgroundColor = backdrop) {
                Box(Modifier.fillMaxSize().background(backdrop))
            }

            for (y in 93..180) {
                for (x in 73..295) {
                    assertTrue(
                        pixels[x, y].red >= backdrop.red - 0.06f,
                        "Dark menu edge at ($x, $y) on $backdrop"
                    )
                }
            }
        }
    }

    @Test
    fun lightRegularMenuHonorsAnExplicitBorder() {
        val style = translucentStyle(GlassEffect.Regular()).copy(borderColor = Color.Red)
        val pixels = renderMenu(style = style, backgroundColor = Color.White) {
            Box(Modifier.fillMaxSize().background(Color.White))
        }

        val border = pixels[80, 132]
        assertTrue(border.red > border.green + 0.5f)
        assertEquals(Color.White, pixels[165, 132])
    }

    @Test
    fun regularMenuKeepsItsStraightRimVisibleAndEvenInBothThemes() {
        val backdrop = Color(0xFF202020)
        for (dark in listOf(false, true)) {
            val pixels = renderMenu(dark = dark, backgroundColor = backdrop) {
                Box(Modifier.fillMaxSize().background(backdrop))
            }

            val body = pixels[184, 136].red
            for (y in listOf(100, 171)) {
                val edge = (136..232).map { x -> pixels[x, y].red }
                assertTrue(
                    edge.max() - edge.min() <= 4f / 255f,
                    "Uneven menu rim at y=$y, dark=$dark"
                )
                // Only dark menus have a white border. Light rims can be darker than the fill.
                val contrast = edge.min() - body
                if (dark) {
                    assertTrue(contrast > 0.05f, "Missing light border at y=$y")
                } else {
                    assertTrue(abs(contrast) > 0.025f, "Missing rim at y=$y")
                    assertTrue(edge.min() > backdrop.red + 0.05f)
                }
            }
        }
    }

    @Test
    fun regularMenuKeepsOppositeCornersBalancedAndTheExteriorClear() {
        val backdrop = Color(0xFF323544)
        for (dark in listOf(false, true)) {
            val pixels = renderMenu(dark = dark) {
                Box(Modifier.fillMaxSize().background(backdrop))
            }

            // The 208 x 72 panel starts at (80, 100). Compare opposite points on its curve.
            val upperLeft = pixels[83, 103].red
            val lowerRight = pixels[284, 168].red
            assertEquals(upperLeft, lowerRight, absoluteTolerance = 0.02f)
            assertEquals(upperLeft, pixels[284, 103].red, absoluteTolerance = 0.02f)
            assertEquals(backdrop.red, pixels[80, 100].red, absoluteTolerance = 0.02f)
            assertEquals(pixels[165, 132].red, pixels[86, 106].red, absoluteTolerance = 0.015f)
        }
    }

    @Test
    fun transparentMenuKeepsItsRimWithoutABackdropSource() {
        val background = Color(0xFF1C212D)
        val style = translucentStyle(GlassEffect.Transparent).copy(
            containerColor = Color.Transparent,
            backdropColor = Color.Transparent
        )
        val pixels = renderMenu(
            style = style,
            dark = true,
            backgroundColor = background,
            backdropEnabled = false,
            backdrop = {}
        )

        val minimumHighlight = background.red + 0.05f
        assertEquals(background, pixels[180, 132])
        assertTrue((0 until 132).any { pixels[180, it].red > minimumHighlight })
        assertTrue((133 until SCENE_HEIGHT).any { pixels[180, it].red > minimumHighlight })
    }

    @Test
    fun simplePopupMenuUsesTheThemeSolidColor() {
        val menuColor = Color(0xFF256C53)
        val pixels = ImageComposeScene(
            width = SCENE_WIDTH,
            height = SCENE_HEIGHT,
            coroutineContext = Dispatchers.Unconfined
        ) {
            SaltTheme(
                configs = SaltConfigs.default(isDarkTheme = false),
                glassEffect = GlassEffect.Solid(lightColor = menuColor)
            ) {
                Box(Modifier.size(1.dp)) {
                    PopupMenu(
                        expanded = true,
                        onDismissRequest = {}
                    ) {
                        Box(Modifier.size(120.dp, 64.dp))
                    }
                }
            }
        }.use { scene ->
            repeat(4) { frame -> scene.render((frame + 1) * 16_666_667L).close() }
            scene.renderPixels(100_000_000L)
        }

        assertTrue(
            (0 until SCENE_WIDTH).any { x ->
                (0 until SCENE_HEIGHT).any { y -> pixels[x, y] == menuColor }
            },
            "Expected the menu to draw the Solid color from the theme"
        )
    }

    @Test
    fun glassActionMenuKeepsTheBackdropUntilItDraws() {
        val rootColor = Color(0xFFF3F3F3)
        val backdropColor = Color(0xFF48645A)
        var expanded by mutableStateOf(false)
        var drawMenu by mutableStateOf(false)
        ImageComposeScene(
            width = SCENE_WIDTH,
            height = SCENE_HEIGHT,
            coroutineContext = Dispatchers.Unconfined
        ) {
            SaltTheme(configs = SaltConfigs.default(isDarkTheme = true)) {
                PopupMenuBackdrop(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(rootColor)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(backdropColor)
                    )
                    PopupActionMenu(
                        expanded = expanded,
                        onDismissRequest = {},
                        modifier = Modifier.drawWithContent {
                            if (drawMenu) {
                                drawContent()
                            }
                        },
                        popupPositionProvider = createMenuPositionProvider { _, _, _, _ ->
                            IntOffset(80, 100)
                        }
                    ) {
                        item(
                            text = { Text("Track information") },
                            onClick = {}
                        )
                    }
                }
            }
        }.use { scene ->
            var frame = 0

            fun renderMenuPixel(): Color = scene
                .renderPixels(++frame * 16_666_667L)[95, 113]

            repeat(2) {
                assertEquals(backdropColor, renderMenuPixel())
                expanded = true
                // The popup is laid out, but its layer has yet to draw.
                repeat(2) {
                    assertEquals(backdropColor, renderMenuPixel(), "Opening frame $frame")
                }
                drawMenu = true
                repeat(3) {
                    assertTrue(renderMenuPixel() != rootColor, "Drawing frame $frame")
                }
                val renderedMenu = renderMenuPixel()
                assertTrue(renderedMenu != backdropColor && renderedMenu != rootColor)
                expanded = false
                drawMenu = false
                assertEquals(backdropColor, renderMenuPixel())
            }
        }
    }

    @Test
    fun lightGlassRetainsBackdropColorAndKeepsTextReadable() {
        val pixels = renderMenu {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color.Black)
                drawRect(
                    color = Color(0xFF85A5E8),
                    size = Size(size.width / 2f, size.height)
                )
            }
        }
        val blueUnderMenu = pixels[120, 132]
        assertTrue(
            blueUnderMenu.blue - blueUnderMenu.red > 0.12f,
            "Expected the blue backdrop to show through the menu: $blueUnderMenu"
        )

        val blackUnderMenu = pixels[239, 132]
        val textLuminance = SaltColors.defaultLight().text.luminance()
        val contrast = (blackUnderMenu.luminance() + 0.05f) / (textLuminance + 0.05f)
        assertTrue(contrast >= 4.5f, "Expected readable text over black artwork, got $contrast")
    }

    @Test
    fun unspecifiedTintLeavesTheBackdropUntinted() {
        val backdrop: @Composable () -> Unit = {
            Canvas(Modifier.fillMaxSize()) { drawRect(Color.Blue) }
        }

        for (glassEffect in listOf(GlassEffect.Regular(), GlassEffect.Blur)) {
            val untintedStyle = translucentStyle(glassEffect)
            val untinted = renderMenu(style = untintedStyle, backdrop = backdrop)
            val unspecified = renderMenu(
                style = untintedStyle.copy(tintColor = Color.Unspecified),
                backdrop = backdrop
            )

            assertEquals(untinted[180, 132], unspecified[180, 132], glassEffect.toString())
        }
    }

    @Test
    fun glassLeavesAnUncapturedBackgroundVisible() {
        val pixels = renderMenu(
            style = translucentStyle(GlassEffect.Regular()),
            backgroundColor = Color.Green
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Color.Blue, radius = 30f, center = Offset(180f, 132f))
            }
        }

        val circle = pixels[180, 132]
        val surrounding = pixels[239, 132]
        assertTrue(circle.blue > circle.green + 0.2f, "Expected the opaque sampled circle")
        assertEquals(1f, surrounding.alpha, absoluteTolerance = 0.01f)
        assertTrue(surrounding.green > surrounding.blue + 0.5f, "Expected the visible green base")
    }

    @Test
    fun glassBlursAnOpaqueCircleWithTransparentSurroundings() {
        val pixels = renderMenu(style = translucentStyle(GlassEffect.Regular())) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color.Blue,
                    radius = 30f,
                    center = Offset(180f, 132f)
                )
            }
        }

        val circle = pixels[180, 132]
        val edge = pixels[210, 132]
        val clear = pixels[235, 132]
        assertEquals(1f, circle.alpha, absoluteTolerance = 0.01f)
        assertTrue(circle.blue > circle.red + 0.2f, "Expected the sampled blue circle")
        assertEquals(0.25f, clear.alpha, absoluteTolerance = 0.01f)
        assertTrue(edge.alpha > clear.alpha && edge.alpha < circle.alpha, "Expected a blurred edge")
    }

    @Test
    fun darkGlassPreservesTheDefaultBackgroundTone() {
        val colors = SaltColors.defaultDark()
        val previousTint = colors.popup.copy(alpha = 0.78f)
        val previousStyle = PopupMenuStyle(
            glassEffect = GlassEffect.Regular(),
            containerColor = colors.popup,
            tintColor = previousTint,
            borderColor = Color.White.copy(alpha = 0.16f),
            backdropColor = previousTint
        )
        val backdrop: @Composable () -> Unit = {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(colors.background)
                drawRect(colors.subBackground, size = Size(size.width / 2f, size.height))
            }
        }
        val previous = renderMenu(style = previousStyle, dark = true, backdrop = backdrop)
        val current = renderMenu(dark = true, backdrop = backdrop)

        assertEquals(previous[239, 132].red, current[239, 132].red, absoluteTolerance = 0.008f)
        assertEquals(previous[120, 132].red, current[120, 132].red, absoluteTolerance = 0.015f)
        assertEquals(1f, current[239, 132].alpha)
        assertEquals(1f, current[120, 132].alpha)
    }

    @Test
    fun darkGlassLiftsGrayAndBlueWindowBackgrounds() {
        val glass = renderMenu(dark = true) {}[239, 132]
        val blue = Color(0xFF274EE2)
        for (background in listOf(Color(0xFF4A4E46), Color(0xFF2A51B9), blue)) {
            val menu = glass.compositeOver(background)
            assertTrue(
                menu.luminance() > background.luminance() + 0.003f,
                "Expected a visible elevation over $background: $menu"
            )
        }

        val blueMenu = glass.compositeOver(blue)
        assertTrue(blueMenu.blue - blueMenu.red > 0.5f, "Expected blue to show through")
    }

    @Test
    fun darkGlassControlsWhiteArtworkWhileLiftingTheAdjacentGraySurface() {
        val gray = Color(0xFF4A4E46)
        val pixels = renderMenu(dark = true) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color.White)
                drawRect(gray, size = Size(size.width / 2f, size.height))
            }
        }
        val grayUnderMenu = pixels[120, 132]
        val whiteUnderMenu = pixels[239, 132]
        val textLuminance = SaltColors.defaultDark().text.luminance()
        val whiteContrast = (textLuminance + 0.05f) / (whiteUnderMenu.luminance() + 0.05f)

        assertTrue(
            grayUnderMenu.luminance() > gray.luminance() + 0.003f,
            "Expected the menu to lift the adjacent gray: $grayUnderMenu"
        )
        assertTrue(
            whiteUnderMenu.luminance() > grayUnderMenu.luminance(),
            "Expected the white artwork to remain distinguishable through the glass"
        )
        assertTrue(
            whiteContrast >= 4.5f,
            "Expected readable text over white artwork, got $whiteContrast"
        )
        assertEquals(Color.White, pixels[320, 132])
    }

    @Test
    fun darkGlassKeepsBrightGradientsAndArtworkColor() {
        val pixels = renderMenu(dark = true) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    Brush.horizontalGradient(
                        colors = listOf(Color(0xFF808080), Color.White),
                        startX = 100f,
                        endX = 255f
                    )
                )
                val split = 143f
                drawRect(
                    color = Color(0xFFFFE450),
                    topLeft = Offset(0f, split),
                    size = Size(size.width, size.height - split)
                )
            }
        }
        val tones = assertSmoothToneRamp(pixels, 170..247)
        assertTrue(
            tones.last() - tones.first() > 0.015,
            "Expected near-white shades to stay distinct"
        )

        val yellow = pixels[160, 155]
        assertTrue(yellow.red > yellow.green && yellow.green - yellow.blue > 0.18f)
        val text = SaltColors.defaultDark().text
        val contrast = (text.luminance() + 0.05f) / (yellow.luminance() + 0.05f)
        assertTrue(contrast >= 4.5f, "Expected readable text over bright yellow, got $contrast")
    }

    @Test
    fun darkGlassBlendsTranslucentArtworkIntoTheWindowTone() {
        val pixels = renderMenu(dark = true, backgroundColor = Color(0xFF4A4E46)) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    Brush.horizontalGradient(
                        colors = listOf(Color.White.copy(alpha = 0f), Color.White),
                        startX = 116f,
                        endX = 244f
                    )
                )
            }
        }
        assertSmoothToneRamp(pixels, 106..254)
        val textLuminance = SaltColors.defaultDark().text.luminance()
        for (x in 106..254) {
            val contrast = (textLuminance + 0.05f) / (pixels[x, 124].luminance() + 0.05f)
            assertTrue(
                contrast >= 4.5f,
                "Expected readable text on the alpha ramp at x=$x, got $contrast"
            )
        }
    }

    private fun assertSmoothToneRamp(pixels: PixelMap, columns: IntRange): List<Double> {
        val tones = columns.map { x ->
            (122..126)
                .map { y -> pixels[x, y].red }
                .average()
        }
        val steps = tones.zipWithNext { left, right -> right - left }
        assertTrue(
            steps.all { it >= -1.0 / 255.0 && it <= 2.5 / 255.0 },
            "Expected a smooth tone ramp, got adjacent steps ${steps.min()} to ${steps.max()}"
        )
        return tones
    }

    @Test
    fun darkGlassKeepsTheHighlightedRowReadableOverWhiteArtwork() {
        val pixels = renderMenu(
            dark = true,
            content = {
                MenuRow(
                    enabled = true,
                    desktop = true,
                    highlighted = true,
                    onClick = {},
                    modifier = Modifier.width(200.dp)
                ) {
                    Text("Action")
                }
            },
            backdrop = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White)
                )
            }
        )
        val rowBackgroundLuminance = pixels[239, 122].luminance()
        val textLuminance = SaltColors.defaultDark().text.luminance()
        val contrast = (textLuminance + 0.05f) / (rowBackgroundLuminance + 0.05f)
        assertTrue(contrast >= 4.5f, "Expected readable text in a highlighted row, got $contrast")
    }

    @Test
    fun menuItemFitsAnOversizedLeadingIconIntoTheIconColumn() {
        val pixels = renderMenu(
            content = {
                PopupMenuItem(
                    text = { Text("Action") },
                    onClick = {},
                    leadingIcon = {
                        Canvas(Modifier.size(52.dp)) { drawRect(Color.Magenta) }
                    }
                )
            },
            backdrop = {}
        )
        val iconPixels = (0 until SCENE_WIDTH).sumOf { x ->
            (0 until SCENE_HEIGHT).count { y -> pixels[x, y] == Color.Magenta }
        }
        assertEquals(18 * 18, iconPixels)
    }

    @Test
    fun glassKeepsSimilarBrightnessWhileBoostingSampledBlue() {
        val overlay: @Composable () -> Unit = {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color(0x80D2B8A2), size = Size(size.width / 2f, size.height))
            }
        }

        for (dark in listOf(false, true)) {
            val backdropColors = if (dark) {
                listOf(Color(0xFF174CCD), Color(0xFF303948))
            } else {
                listOf(Color(0xFF849AB1), Color(0xFFB3A6A2))
            }
            val acrylicImage = ImageBitmap(SCENE_WIDTH, SCENE_HEIGHT)
            val acrylicPaint = Paint().apply {
                shader = LinearGradientShader(
                    from = Offset.Zero,
                    to = Offset(SCENE_WIDTH.toFloat(), 0f),
                    colors = backdropColors
                )
            }
            ImageCanvas(acrylicImage).drawRect(
                left = 0f,
                top = 0f,
                right = SCENE_WIDTH.toFloat(),
                bottom = SCENE_HEIGHT.toFloat(),
                paint = acrylicPaint
            )
            val acrylicPixels = acrylicImage.toPixelMap()
            val transparentBackdrop = renderMenu(dark = dark, backdrop = overlay)
            val composeBackdrop = renderMenu(dark = dark) {
                Image(
                    bitmap = acrylicImage,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
                overlay()
            }

            for (x in listOf(120, 239)) {
                val blendedColor = transparentBackdrop[x, 132].compositeOver(acrylicPixels[x, 132])
                val composeColor = composeBackdrop[x, 132]
                assertEquals(
                    expected = blendedColor.luminance(),
                    actual = composeColor.luminance(),
                    absoluteTolerance = if (dark) 0.015f else 0.04f,
                    message = "Expected similar brightness at x=$x, dark=$dark"
                )
                if (dark && x == 239) {
                    val capturedBlueDelta = composeColor.blue - composeColor.red
                    val blendedBlueDelta = blendedColor.blue - blendedColor.red
                    assertTrue(
                        capturedBlueDelta > blendedBlueDelta + 0.025f,
                        "Expected the sampled blue to be more saturated: $composeColor vs $blendedColor"
                    )
                }
            }
        }
    }

    private fun verifyComposeCoverage(glassEffect: GlassEffect) {
        val pixels = renderMenu(style = translucentStyle(glassEffect)) {
            Canvas(Modifier.fillMaxSize()) {
                val halfWidth = size.width / 2f
                val half = Size(halfWidth, size.height)
                drawRect(Color.Red, size = half)
                drawRect(
                    color = Color.Blue.copy(alpha = 0.5f),
                    topLeft = Offset(halfWidth, 0f),
                    size = half
                )
            }
        }

        val opaque = pixels[120, 132]
        val translucent = pixels[239, 132]
        val opaqueSide = pixels[179, 132]
        val translucentSide = pixels[180, 132]

        assertEquals(1f, opaque.alpha, absoluteTolerance = 0.01f)
        assertEquals(0.625f, translucent.alpha, absoluteTolerance = 0.01f)
        assertTrue(
            translucent.alpha < translucentSide.alpha &&
                translucentSide.alpha <= opaqueSide.alpha && opaqueSide.alpha < opaque.alpha,
            "Expected a filtered transition at the split: $opaqueSide, $translucentSide"
        )
        assertTrue(opaque.red > opaque.blue + 0.15f, "Expected the sampled red: $opaque")
        assertTrue(
            translucent.blue > translucent.red + 0.15f,
            "Expected the sampled blue: $translucent"
        )
    }

    private fun verifyBackdropReplacement(glassEffect: GlassEffect) {
        val pixels = renderMenu(style = translucentStyle(glassEffect)) {
            Canvas(Modifier.fillMaxSize()) {
                val width = size.width.toInt()
                for (x in 0 until width) {
                    val alpha = if (x < width / 2) 1f else 0.5f
                    val color = if (x % 2 == 0) Color.Black else Color.White
                    drawRect(
                        color.copy(alpha = alpha),
                        topLeft = Offset(x.toFloat(), 0f),
                        size = Size(1f, size.height)
                    )
                }
            }
        }

        for (x in listOf(120, 238)) {
            val outsideContrast = abs(pixels[x, 72].red - pixels[x + 1, 72].red)
            val insideContrast = abs(pixels[x, 132].red - pixels[x + 1, 132].red)
            assertTrue(outsideContrast > 0.95f, "Expected sharp stripes outside the menu")
            assertTrue(
                insideContrast < 0.06f,
                "$glassEffect lets sharp stripes through at x=$x: $insideContrast"
            )
        }
    }

    private fun translucentStyle(glassEffect: GlassEffect) = PopupMenuStyle(
        glassEffect = glassEffect,
        containerColor = Color.White,
        tintColor = Color.Transparent,
        borderColor = Color.Transparent,
        backdropColor = Color.White.copy(alpha = 0.25f)
    )

    private fun renderMenu(
        style: PopupMenuStyle? = null,
        dark: Boolean = false,
        glassEffect: GlassEffect = GlassEffect.Regular(),
        backgroundColor: Color = Color.Transparent,
        backdropEnabled: Boolean = true,
        content: @Composable () -> Unit = { Box(Modifier.size(200.dp, 64.dp)) },
        backdrop: @Composable () -> Unit
    ): PixelMap =
        ImageComposeScene(
            width = SCENE_WIDTH,
            height = SCENE_HEIGHT,
            coroutineContext = Dispatchers.Unconfined
        ) {
            SaltTheme(
                configs = SaltConfigs.default(isDarkTheme = dark),
                glassEffect = glassEffect
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundColor)
                ) {
                    PopupMenuBackdrop(
                        modifier = Modifier.fillMaxSize(),
                        enabled = backdropEnabled
                    ) {
                        backdrop()
                        PopupMenu(
                            expanded = true,
                            onDismissRequest = {},
                            scrollable = false,
                            popupPositionProvider = createMenuPositionProvider { _, _, _, _ ->
                                IntOffset(80, 100)
                            },
                            style = style ?: PopupMenuDefaults.style()
                        ) {
                            content()
                        }
                    }
                }
            }
        }
            .use { scene ->
                repeat(4) { frame -> scene.render((frame + 1) * 16_666_667L).close() }
                scene.renderPixels(100_000_000L)
            }

    private fun ImageComposeScene.renderPixels(frameTimeNanos: Long): PixelMap =
        render(frameTimeNanos).use { image ->
            Bitmap
                .makeFromImage(image)
                .use { bitmap -> bitmap.asComposeImageBitmap().toPixelMap() }
        }

    private companion object {
        const val SCENE_WIDTH = 360
        const val SCENE_HEIGHT = 240
    }
}
