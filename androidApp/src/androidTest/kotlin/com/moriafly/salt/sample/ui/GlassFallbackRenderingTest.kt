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

package com.moriafly.salt.sample.ui

import android.graphics.Bitmap
import android.os.Build
import android.view.View
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.moriafly.salt.ui.Button
import com.moriafly.salt.ui.SaltConfigs
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.material.GlassEffect
import com.moriafly.salt.ui.material.glass
import com.moriafly.salt.ui.material.glassSource
import com.moriafly.salt.ui.material.rememberGlassSource
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.ceil
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor

@OptIn(UnstableSaltUiApi::class)
@RunWith(AndroidJUnit4::class)
class GlassFallbackRenderingTest {
    @Test
    fun darkCapsuleKeepsItsHighlightOnASoftwareCanvas() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val measured = CountDownLatch(1)
            lateinit var view: ComposeView
            scenario.onActivity { activity ->
                view = ComposeView(activity)
                view.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                activity.setContentView(view)
                view.setContent {
                    SaltTheme(configs = SaltConfigs.default(isDarkTheme = true)) {
                        Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
                            Box(
                                Modifier
                                    .size(88.dp, 44.dp)
                                    .onSizeChanged { measured.countDown() }
                                    .glass(
                                        source = rememberGlassSource(),
                                        effect = GlassEffect.Regular()
                                    )
                            )
                        }
                    }
                }
            }
            assertTrue("Capsule was not laid out", measured.await(5, TimeUnit.SECONDS))
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                try {
                    view.draw(AndroidCanvas(bitmap))
                    val x = bitmap.width / 2
                    val centerY = bitmap.height / 2
                    val face = AndroidColor.red(bitmap.getPixel(x, centerY))
                    val radius = (22 * view.resources.displayMetrics.density).toInt()
                    for (direction in listOf(-1, 1)) {
                        val edge = centerY + direction * radius
                        val peak = (-2..2).maxOf { AndroidColor.red(bitmap.getPixel(x, edge + it)) }
                        assertTrue(
                            "Missing software rim at y=$edge: face=$face, peak=$peak",
                            peak > face + 8
                        )
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    @Test
    fun transparentGlassBlursAndUpdatesItsBackdropOnAndroid12() {
        assumeTrue(Build.VERSION.SDK_INT in Build.VERSION_CODES.S..Build.VERSION_CODES.S_V2)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    SaltTheme(configs = SaltConfigs.default(isDarkTheme = false)) {
                        val source = rememberGlassSource()
                        var showStripes by remember { mutableStateOf(true) }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .matchParentSize()
                                    .glassSource(source)
                            ) {
                                drawRect(if (showStripes) Color.White else Color.Red)
                                if (showStripes) {
                                    val stripeWidth = 2.dp.toPx()
                                    repeat(ceil(size.width / (2 * stripeWidth)).toInt()) { index ->
                                        drawRect(
                                            color = Color.Black,
                                            topLeft = Offset(index * 2 * stripeWidth, 0f),
                                            size = Size(stripeWidth, size.height)
                                        )
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(width = 200.dp, height = 100.dp)
                                    .glass(
                                        source = source,
                                        effect = GlassEffect.Transparent
                                    )
                                    .semantics { contentDescription = "Transparent glass" }
                            )
                            Button(
                                onClick = { showStripes = false },
                                text = if (showStripes) "Change backdrop" else "Backdrop changed",
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 64.dp)
                            )
                        }
                    }
                }
            }

            val glass = device.wait(Until.findObject(By.desc("Transparent glass")), 5_000)
                ?: throw AssertionError("Transparent glass did not appear")
            val bounds = glass.visibleBounds
            val sampleWidth = bounds.width() / 2
            val sampleLeft = bounds.centerX() - sampleWidth / 2
            val screenshot = instrumentation.uiAutomation.takeScreenshot()
            try {
                val inside = screenshot.redContrast(
                    x = sampleLeft,
                    y = bounds.centerY(),
                    width = sampleWidth
                )
                val outside = screenshot.redContrast(
                    x = sampleLeft,
                    y = bounds.top - sampleWidth / 4,
                    width = sampleWidth
                )
                assertTrue(
                    "Expected the stripes to blur only under Glass. Inside contrast $inside, outside $outside",
                    outside > 200 && inside < outside / 2
                )
            } finally {
                screenshot.recycle()
            }

            val change = device.wait(Until.findObject(By.text("Change backdrop")), 5_000)
                ?: throw AssertionError("Backdrop control did not appear")
            change.click()
            assertTrue(device.wait(Until.hasObject(By.text("Backdrop changed")), 5_000))
            device.waitForIdle()
            val updated = instrumentation.uiAutomation.takeScreenshot()
            try {
                val color = updated.getPixel(
                    bounds.centerX(),
                    bounds.centerY()
                )
                val red = AndroidColor.red(color)
                val green = AndroidColor.green(color)
                val blue = AndroidColor.blue(color)
                assertTrue(
                    "Expected the Glass to show the new red backdrop. Pixel ($red, $green, $blue)",
                    red > 220 && green < 35 && blue < 35
                )
            } finally {
                updated.recycle()
            }
        }
    }

    private fun Bitmap.redContrast(x: Int, y: Int, width: Int): Int {
        val reds = (x until x + width).map { AndroidColor.red(getPixel(it, y)) }
        return reds.max() - reds.min()
    }
}
