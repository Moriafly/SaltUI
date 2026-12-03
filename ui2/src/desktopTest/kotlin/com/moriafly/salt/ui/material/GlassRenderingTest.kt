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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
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
    fun restingGlassCapsuleHasThinEvenHighlightsOnBothStraightEdges() {
        for (isDarkTheme in listOf(false, true)) {
            val pixels = renderGlass(isDarkTheme, surfaceSize = DpSize(192.dp, 52.dp)) {
                Box(Modifier.fillMaxSize().background(Color(0xFF1C212D)))
            }

            val side = maxOf(pixels[54, 90].red, pixels[245, 90].red)
            for ((edgeY, insideY) in listOf(64 to 67, 115 to 112)) {
                val midpoint = pixels[150, edgeY].red
                assertTrue(
                    midpoint > pixels[150, insideY].red + 0.025f && midpoint > side + 0.025f,
                    "Expected a thin highlight on the edge at y=$edgeY, dark=$isDarkTheme"
                )
                for (x in listOf(95, 205)) {
                    assertEquals(midpoint, pixels[x, edgeY].red, absoluteTolerance = 0.02f)
                }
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
                    lift in 0.025f..0.16f,
                    "Expected a subtle visible rim at y=$edgeY, dark=$isDarkTheme, lift=$lift"
                )
                assertTrue(
                    pixels[centerX, insideY].red <= body + 0.025f,
                    "Expected the rim to recede toward the interior, dark=$isDarkTheme"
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

    private fun renderGlass(
        isDarkTheme: Boolean,
        surfaceSize: DpSize = DpSize(240.dp, 100.dp),
        sceneSize: IntSize = IntSize(SCENE_WIDTH, SCENE_HEIGHT),
        density: Density = Density(1f),
        effect: GlassEffect = GlassEffect.Regular(),
        backdrop: @Composable () -> Unit
    ): PixelMap =
        ImageComposeScene(
            width = sceneSize.width,
            height = sceneSize.height,
            density = density,
            coroutineContext = Dispatchers.Unconfined
        ) {
            SaltTheme(
                configs = SaltConfigs.default(isDarkTheme = isDarkTheme),
                glassEffect = effect
            ) {
                val source = rememberGlassSource()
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
                            .size(surfaceSize)
                            .glass(source)
                    )
                }
            }
        }.renderPixels()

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
    }
}
