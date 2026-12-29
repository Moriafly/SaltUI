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

package com.moriafly.salt.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class, UnstableSaltUiApi::class)
class SheetPanelRenderingTest {
    @Test
    fun bottomSheetCornersFollowDensityAtTheSamePixelSize() {
        val density = mutableStateOf(Density(1f))
        val properties = SheetProperties(
            displayMode = SheetDisplayMode.Bottom,
            detents = listOf(SheetDetent.Large),
            dragEnabled = false,
            dismissOnCloseButtonClick = false,
            contentLayout = SheetContentLayout.EdgeToEdge
        )
        ImageComposeScene(
            width = 320,
            height = 384,
            coroutineContext = Dispatchers.Unconfined
        ) {
            CompositionLocalProvider(
                LocalDensity provides density.value
            ) {
                SaltTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Green)
                    )

                    Sheet(
                        visible = true,
                        onDismissRequest = {},
                        properties = properties
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Red)
                        )
                    }
                }
            }
        }
            .use { scene ->
                fun pixelsAt(time: Long) = scene
                    .render(time)
                    .use { image ->
                        Bitmap.makeFromImage(image).use { it.asComposeImageBitmap().toPixelMap() }
                    }

                repeat(60) { frame -> scene.render((frame + 1) * 16_666_667L).close() }
                val inset = 14
                assertEquals(Color.Red, pixelsAt(1_050_000_000L)[inset, inset])

                density.value = Density(2f)
                val pixels = pixelsAt(1_100_000_000L)
                // The larger top corner exposes the scrim while the bottom corner stays square.
                val topCorner = pixels[inset, inset]
                assertTrue(topCorner.green > topCorner.red)
                assertEquals(Color.Red, pixels[pixels.width / 2, inset])
                assertEquals(Color.Red, pixels[inset, pixels.height - 1 - inset])
            }
    }
}
