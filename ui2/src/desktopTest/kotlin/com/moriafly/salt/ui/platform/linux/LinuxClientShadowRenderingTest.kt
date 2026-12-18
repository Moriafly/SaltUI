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

package com.moriafly.salt.ui.platform.linux

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.platform.linux.decoration.LinuxClientShadow
import com.moriafly.salt.ui.platform.linux.decoration.linuxClientShadow
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class, UnstableSaltUiApi::class)
class LinuxClientShadowRenderingTest {
    @Test
    fun narrowAndWideWindowsKeepRoundedCornersAndContinuousEdges() {
        val fill = Color(0xFF4393DC)
        for (scale in listOf(0.5f, 1f, 1.2f, 1.25f, 1.375f, 1.75f, 64f / 24f, 2.75f)) {
            val margin = (LinuxClientShadow.margin.value * scale).roundToInt()
            val radius = ceil(LinuxClientShadow.cornerRadius.value * scale).toInt()
            val heights = if (scale == 1f) listOf(48, 49, 151) else listOf(151)

            fun render(width: Int, height: Int) = ImageComposeScene(
                width = width + 2 * margin,
                height = height,
                density = Density(scale),
                coroutineContext = Dispatchers.Unconfined
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(LinuxClientShadow.margin)
                        .linuxClientShadow(isBackgroundOpaque = true)
                        .clipToBounds()
                        .background(fill)
                )
            }.use { scene ->
                scene.render(0L).use { Bitmap.makeFromImage(it) }
            }

            for (width in listOf(1024, 1025, 1920)) {
                for (contentHeight in heights) {
                    render(width, contentHeight + 2 * margin).use { image ->
                        val left = margin
                        val right = image.width - margin - 1
                        val top = margin
                        val bottom = image.height - margin - 1
                        for (x in listOf(left, right)) {
                            for (y in listOf(top, bottom)) {
                                assertTrue((image.getColor(x, y) ushr 24) < 128)
                            }
                            // A new horizontal seam would cut the fill along either side.
                            for (y in top + radius..bottom - radius) {
                                assertEquals(fill.toArgb(), image.getColor(x, y))
                            }
                        }
                        for (y in listOf(top, bottom)) {
                            for (x in left + radius..right - radius) {
                                assertEquals(fill.toArgb(), image.getColor(x, y))
                            }
                        }
                        for (x in listOf(left + radius / 2, right - radius / 2)) {
                            for (y in listOf(top + radius / 2, bottom - radius / 2)) {
                                assertEquals(fill.toArgb(), image.getColor(x, y))
                            }
                        }
                        val center = image.width / 2
                        for (y in top..bottom) {
                            assertEquals(fill.toArgb(), image.getColor(center, y))
                        }
                        // The straight sides must keep the full fade outside the content.
                        val middle = image.height / 2
                        for (edge in listOf(left, right)) {
                            var previousAlpha = 0
                            for (distance in margin downTo 1) {
                                val x = if (edge == left) left - distance else right + distance
                                val alpha = image.getColor(x, middle) ushr 24
                                assertTrue(alpha >= previousAlpha)
                                previousAlpha = alpha
                            }
                            assertTrue(previousAlpha in 1..127)
                        }
                        assertTrue((image.getColor(center, bottom + 1) ushr 24) in 1..127)
                    }
                }
            }
        }
    }
}
