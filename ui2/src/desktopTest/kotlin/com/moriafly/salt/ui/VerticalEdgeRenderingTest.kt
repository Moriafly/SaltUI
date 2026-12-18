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

package com.moriafly.salt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

@OptIn(ExperimentalComposeUiApi::class)
class VerticalEdgeRenderingTest {
    @Test
    fun fadesRemainContinuousAcrossTheLayerAndLeaveItsCenterUnchanged() {
        for (density in listOf(1f, 1.35f, 2f)) {
            for (height in listOf(192, 193, 481, 1856)) {
                verifyFade(height, density, top = 32, bottom = 32)
            }
            verifyFade(481, density, top = 20, bottom = 40)
            verifyFade(481, density, top = 32, bottom = 0)
        }
    }

    @Test
    fun parentAlphaKeepsTheMiddleOfTheFadeUniform() {
        ImageComposeScene(
            width = 97,
            height = 384,
            density = Density(1f),
            coroutineContext = Dispatchers.Unconfined
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = 0.25f
                        scaleX = 0.97617f
                        scaleY = 0.97617f
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .verticalEdge(32.dp, 32.dp)
                        .graphicsLayer { shadowElevation = 2f }
                        .background(Color.White)
                )
            }
        }.use { scene ->
            scene.render(0L).use { Bitmap.makeFromImage(it) }
        }.use { image ->
            val center = image.width / 2
            val plateau = image.getColor(center, 64) ushr 24
            assertTrue(plateau in 1..254)
            for (y in 65..319) {
                val alpha = image.getColor(center, y) ushr 24
                if (abs(plateau - alpha) > 1) fail("Unexpected seam at $y with alpha $alpha")
            }
        }
    }

    private fun verifyFade(height: Int, density: Float, top: Int, bottom: Int) {
        val width = 97
        val fill = Color(0xB43AA3E1)
        ImageComposeScene(
            width = width,
            height = height,
            density = Density(density),
            coroutineContext = Dispatchers.Unconfined
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .verticalEdge(top.dp, bottom.dp)
                    .background(fill)
            )
        }.use { scene ->
            scene.render(0L).use { Bitmap.makeFromImage(it) }
        }.use { image ->
            val columns = intArrayOf(0, width / 2, width - 1)
            for (y in 0 until height) {
                val topAlpha = (y + 0.5f) / (top * density)
                val bottomAlpha = if (bottom == 0) 1f else (height - y - 0.5f) / (bottom * density)
                val expected = (255 * fill.alpha * minOf(1f, topAlpha, bottomAlpha)).roundToInt()
                for (x in columns) {
                    val alpha = image.getColor(x, y) ushr 24
                    if (abs(expected - alpha) > 2) {
                        fail(
                            "Expected alpha $expected at ($x, $y) with $top/$bottom dp fades " +
                                "in height $height at $density, got $alpha"
                        )
                    }
                }
            }
        }
    }
}
