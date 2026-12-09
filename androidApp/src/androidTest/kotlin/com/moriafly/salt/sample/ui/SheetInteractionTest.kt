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

@file:OptIn(
    com.moriafly.salt.ui.UnstableSaltUiApi::class,
    com.moriafly.salt.adaptive.window.UnstableSaltAdaptiveWindowApi::class
)

package com.moriafly.salt.sample.ui

import android.content.res.Configuration
import android.graphics.Point
import android.os.Build
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.moriafly.salt.adaptive.window.currentSaltAdaptiveWindow
import com.moriafly.salt.ui.Button
import com.moriafly.salt.ui.ItemButton
import com.moriafly.salt.ui.ItemEdit
import com.moriafly.salt.ui.RoundedColumn
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.Text
import com.moriafly.salt.ui.sheet.Sheet
import com.moriafly.salt.ui.sheet.SheetContentLayout
import com.moriafly.salt.ui.sheet.SheetDetent
import com.moriafly.salt.ui.sheet.SheetDisplayMode
import com.moriafly.salt.ui.sheet.SheetProperties
import com.moriafly.salt.ui.sheet.SheetScope
import com.moriafly.salt.ui.util.WindowUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

/**
 * Real Activity, dialog, IME, touchscreen swipes and system key events.
 */
@RunWith(AndroidJUnit4::class)
class SheetInteractionTest {
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Test
    fun sheetInheritsHiddenStatusBarOnLegacyAndroid() {
        assumeTrue(Build.VERSION.SDK_INT < 30)
        // On API 29 and below, inspect System UI itself so the assertion cannot repeat the
        // compat insets misreading that this regression test is intended to catch.
        val statusBar = By.res("com.android.systemui", "status_bar")
        for (displayMode in listOf(SheetDisplayMode.Bottom, SheetDisplayMode.Floating)) {
            val fixture = AndroidSheetFixture(displayMode = displayMode)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                        .hide(WindowInsetsCompat.Type.statusBars())
                    activity.setContent { fixture.Content() }
                }
                shown(By.text("Open sheet"))
                assertTrue(device.wait(Until.gone(statusBar), 5_000))
                click(By.text("Open sheet"))
                shown(By.text("Fixture sheet"))
                assertTrue(device.wait(Until.gone(statusBar), 5_000))
                click(By.text("Inside"))
                shown(By.text("Inside: 1"))
                assertTrue(device.wait(Until.gone(statusBar), 5_000))
                click(By.text("Program close"))
                assertTrue(device.wait(Until.gone(By.text("Fixture sheet")), 5_000))
            }
        }
    }

    @Test
    fun sheetInheritsSystemBarsAndAllowsContentToManageThem() {
        // On Android 10 (API 29) and earlier, dialog focus can clear the owner's hide flags.
        // Opening inheritance is tested separately there; this full isolation check needs API 30+.
        assumeTrue(Build.VERSION.SDK_INT >= 30)
        val statusBar = WindowInsetsCompat.Type.statusBars()
        val navigationBar = WindowInsetsCompat.Type.navigationBars()
        for (displayMode in listOf(SheetDisplayMode.Bottom, SheetDisplayMode.Floating)) {
            val fixture = AndroidSheetFixture(displayMode = displayMode, systemBarControls = true)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    val controller = WindowCompat.getInsetsController(
                        activity.window,
                        activity.window.decorView
                    )
                    controller.show(navigationBar)
                    controller.hide(statusBar)
                    activity.setContent { fixture.Content() }
                }
                shown(By.text("Open sheet"))
                assertBarVisibility(scenario, statusBar) { it.window.decorView }
                click(By.text("Open sheet"))
                shown(By.text("Fixture sheet"))
                assertBarVisibility(scenario, statusBar) { fixture.dialogView }
                listOf(0, statusBar or navigationBar, navigationBar)
                    .forEachIndexed { index, hiddenBars ->
                        scenario.onActivity { fixture.nextHiddenBars = hiddenBars }
                        click(By.text("Change system bars"))
                        assertBarVisibility(scenario, hiddenBars) { fixture.dialogView }
                        click(By.text("Inside"))
                        shown(By.text("Inside: ${index + 1}"))
                        assertBarVisibility(scenario, hiddenBars) { fixture.dialogView }
                    }
                click(By.text("Program close"))
                assertTrue(device.wait(Until.gone(By.text("Fixture sheet")), 5_000))
                assertBarVisibility(scenario, statusBar) { it.window.decorView }
                click(By.text("Open sheet"))
                shown(By.text("Fixture sheet"))
                assertBarVisibility(scenario, statusBar) { fixture.dialogView }
                click(By.text("Program close"))
                assertTrue(device.wait(Until.gone(By.text("Fixture sheet")), 5_000))
                assertBarVisibility(scenario, statusBar) { it.window.decorView }
            }
        }
    }

    private fun assertBarVisibility(
        scenario: ActivityScenario<MainActivity>,
        hiddenBars: Int,
        view: (MainActivity) -> android.view.View?
    ) {
        val statusBar = WindowInsetsCompat.Type.statusBars()
        val navigationBar = WindowInsetsCompat.Type.navigationBars()
        val expectedStatus = hiddenBars and statusBar == 0
        val expectedNavigation = hiddenBars and navigationBar == 0
        var actualStatus: Boolean? = null
        var actualNavigation: Boolean? = null
        val deadline = SystemClock.uptimeMillis() + 5_000
        do {
            scenario.onActivity { activity ->
                val insets = view(activity)?.let(ViewCompat::getRootWindowInsets)
                actualStatus = insets?.isVisible(statusBar)
                actualNavigation = insets?.isVisible(navigationBar)
            }
            if (actualStatus == expectedStatus && actualNavigation == expectedNavigation) return
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        assertEquals("status bar visibility", expectedStatus, actualStatus)
        assertEquals("navigation bar visibility", expectedNavigation, actualNavigation)
    }

    @Test
    fun bottomSheetRestoresOwnerSystemBarsConfiguredThroughWindowUtil() {
        verifyWindowUtilSystemBars(SheetDisplayMode.Bottom)
    }

    @Test
    fun floatingSheetPreservesOwnerNavigationBarsConfiguredThroughWindowUtil() {
        verifyWindowUtilSystemBars(SheetDisplayMode.Floating)
    }

    private fun verifyWindowUtilSystemBars(displayMode: SheetDisplayMode) {
        for (statusColor in WindowUtil.BarColor.entries) {
            val navigationColor = if (statusColor == WindowUtil.BarColor.Black) {
                WindowUtil.BarColor.White
            } else {
                WindowUtil.BarColor.Black
            }
            val fixture = AndroidSheetFixture(displayMode = displayMode)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.setContent { fixture.Content() } }
                shown(By.text("Open sheet"))
                scenario.onActivity { activity ->
                    val window = activity.window
                    WindowUtil.setNavigationBarForegroundColor(window, navigationColor)
                    WindowUtil.setStatusBarForegroundColor(window, statusColor)
                    assertOwnerSystemBars(activity, statusColor, navigationColor)
                }
                click(By.text("Open sheet"))
                scenario.onActivity { activity ->
                    assertEquals(false, fixture.statusDarkIcons?.invoke())
                    val navigation = fixture.navigationBarInsets?.invoke() ?: Insets.NONE
                    val darkNavigationIcons = if (displayMode == SheetDisplayMode.Bottom) {
                        fixture.lightBackground && navigation.left == 0 && navigation.right == 0
                    } else {
                        navigationColor == WindowUtil.BarColor.Black
                    }
                    assertEquals(
                        darkNavigationIcons && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
                        fixture.navigationDarkIcons?.invoke()
                    )
                    assertOwnerSystemBars(activity, statusColor, navigationColor)
                }
                click(By.text("Inside"))
                shown(By.text("Inside: 1"))
                click(By.text("Program close"))
                assertTrue(device.wait(Until.gone(By.text("Fixture sheet")), 5_000))
                click(By.text("Background"))
                shown(By.text("Background: 1"))
                scenario.onActivity { activity ->
                    assertOwnerSystemBars(activity, statusColor, navigationColor)
                    assertEquals(0, fixture.requests)
                    assertEquals(1, fixture.insideClicks)
                    assertEquals(1, fixture.backgroundClicks)
                }
            }
        }
    }

    private fun assertOwnerSystemBars(
        activity: MainActivity,
        statusColor: WindowUtil.BarColor,
        navigationColor: WindowUtil.BarColor
    ) {
        val controller = WindowCompat.getInsetsController(
            activity.window,
            activity.window.decorView
        )
        assertEquals(
            statusColor == WindowUtil.BarColor.Black,
            controller.isAppearanceLightStatusBars
        )
        assertEquals(
            navigationColor == WindowUtil.BarColor.Black &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
            controller.isAppearanceLightNavigationBars
        )
    }

    @Test
    fun pendingHandoffBlocksNativeBackgroundAndKeyboardInput() {
        for (displayMode in listOf(SheetDisplayMode.Bottom, SheetDisplayMode.Floating)) {
            val fixture = AndroidSheetFixture(
                handoff = true,
                displayMode = displayMode,
                dismissalProperties = SheetProperties(dismissOnClickOutside = false)
            )
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.setContent { fixture.Content() } }
                shown(By.text("Open sheet"))
                val background = device.findObject(By.text("Background")).visibleBounds
                for ((index, position) in listOf("inside", "boundary", "outside").withIndex()) {
                    click(By.text("Open sheet"))
                    shown(By.text("Fixture sheet"))
                    SystemClock.sleep(600)
                    val switch = device.findObject(By.text("Switch sheet")).visibleBounds
                    device.click(switch.centerX(), switch.centerY())
                    SystemClock.sleep(40)
                    val x = when (position) {
                        "boundary" -> background.left
                        "outside" -> background.left - 1
                        else -> background.centerX()
                    }
                    // Do not wait for UI idle before injecting into the handoff interval.
                    touch(x.toFloat(), background.centerY().toFloat(), waitForIdle = false)
                    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
                    val time = SystemClock.uptimeMillis()
                    for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                        assertTrue(
                            automation.injectInputEvent(
                                KeyEvent(
                                    time,
                                    SystemClock.uptimeMillis(),
                                    action,
                                    KeyEvent.KEYCODE_ENTER,
                                    0
                                ),
                                true
                            )
                        )
                    }
                    shown(By.text("Next fixture sheet"))
                    SystemClock.sleep(600)
                    click(By.text("Inside next sheet"))
                    scenario.onActivity {
                        assertTrue(!fixture.visible)
                        assertEquals(index + 1, fixture.insideClicks)
                        assertEquals(0, fixture.backgroundClicks)
                        assertEquals(0, fixture.requests)
                    }
                    click(By.text("Close next sheet"))
                }
                click(By.text("Background"))
                shown(By.text("Background: 1"))
            }
        }
    }

    @Test
    fun rapidSheetSwitchesRestoreTheRequestedSheetAndItsInput() {
        val fixture = AndroidSheetFixture(handoff = true, restoreCoveredSheet = true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            click(By.text("Open sheet"))
            click(By.text("Switch sheet"))
            shown(By.text("Next fixture sheet"))
            assertTrue(device.wait(Until.gone(By.text("Fixture sheet")), 5_000))
            click(By.text("Switch quickly"))
            shown(By.text("Fixture sheet"))
            assertTrue(device.wait(Until.gone(By.text("Next fixture sheet")), 5_000))
            click(By.text("Inside"))
            shown(By.text("Inside: 1"))
            shown(By.text("Requests: 0"))
            click(By.text("Program close"))
            click(By.text("Background"))
            shown(By.text("Background: 1"))
        }
    }

    @Test
    fun largeWindowUsesFloatingSheetWithCompactResourceConfiguration() {
        val fixture = AndroidSheetFixture(displayMode = SheetDisplayMode.Auto)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            shown(By.text("Open sheet"))
            val windowSize = fixture.windowSize.get()
            assumeTrue(windowSize.width >= 600.dp && windowSize.height >= 480.dp)
            scenario.onActivity {
                it.setContent {
                    val configuration = LocalConfiguration.current
                    val compactConfiguration = remember(configuration) {
                        Configuration(configuration).apply { smallestScreenWidthDp = 320 }
                    }
                    CompositionLocalProvider(LocalConfiguration provides compactConfiguration) {
                        fixture.Content()
                    }
                }
            }
            click(By.text("Open sheet"))
            shown(By.text("Fixture sheet"))
            SystemClock.sleep(600)
            val panel = fixture.panel.get()
            assertEquals(device.displayWidth / 2f, panel.center.x, 2f)
            assertEquals(device.displayHeight / 2f, panel.center.y, 2f)
            assertTrue(panel.bottom < device.displayHeight)
            click(By.text("Inside"))
            shown(By.text("Inside: 1"))
            click(By.text("Program close"))
            click(By.text("Background"))
            shown(By.text("Background: 1"))
            scenario.onActivity { assertEquals(0, fixture.requests) }
        }
    }

    @Test
    fun shortLandscapeWindowKeepsAdaptiveSheetBottomCenteredAndUsable() {
        val fixture = AndroidSheetFixture(retain = true, displayMode = SheetDisplayMode.Auto)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.setContent { fixture.Content() } }
                shown(By.text("Open sheet"))
                device.setOrientationLeft()
                device.waitForIdle()
                assertTrue(device.displayWidth > device.displayHeight)
                assumeTrue(fixture.windowSize.get().height < 480.dp)
                click(By.text("Open sheet"))
                shown(By.text("Fixture sheet"))
                SystemClock.sleep(600)
                val panel = fixture.panel.get()
                assertEquals(device.displayHeight.toFloat(), panel.bottom, 2f)
                assertEquals(device.displayWidth / 2f, panel.center.x, 2f)
                scenario.onActivity {
                    assertTrue(panel.width <= 540f * it.resources.displayMetrics.density + 2f)
                    val navigation = fixture.navigationBarInsets?.invoke() ?: Insets.NONE
                    val expectedDarkIcons = fixture.lightBackground &&
                        navigation.left == 0 && navigation.right == 0
                    assertEquals(expectedDarkIcons, fixture.navigationDarkIcons?.invoke())
                }
                val edgeY = device.findObject(By.text("Program close")).visibleBounds
                    .centerY().toFloat()
                touch(panel.left, edgeY)
                touch(panel.right - 1f, edgeY)
                scenario.onActivity { assertEquals(0, fixture.requests) }
                touch(panel.left - 1f, edgeY)
                shown(By.text("Requests: 1"))
                touch(panel.right, edgeY)
                shown(By.text("Requests: 2"))
                click(By.text("Inside"))
                shown(By.text("Inside: 1"))
                click(By.text("Program close"))
                click(By.text("Background"))
                shown(By.text("Background: 1"))
                scenario.onActivity { assertEquals(2, fixture.requests) }
            }
        } finally {
            device.setOrientationNatural()
            device.unfreezeRotation()
        }
    }

    @Test
    fun noActionListDrawsToTheBottomAndItsLastButtonScrollsIntoTheSafeArea() {
        val fixture = AndroidSheetFixture(list = true, noActions = true, edgeToEdge = true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            click(By.text("Open sheet"))
            val body = fixture.body.get()
            assertEquals(device.displayHeight.toFloat(), body.bottom, 2f)
            repeat(18) {
                if (!device.hasObject(By.text("Select last item"))) {
                    device.swipe(
                        body.center.x.toInt(),
                        (body.bottom - 100).toInt(),
                        body.center.x.toInt(),
                        (body.top + 20).toInt(),
                        10
                    )
                }
            }
            shown(By.text("Select last item"))
            device.swipe(
                body.center.x.toInt(),
                (body.bottom - 100).toInt(),
                body.center.x.toInt(),
                (body.top + 20).toInt(),
                20
            )
            device.waitForIdle()
            val last = device.findObject(By.text("Select last item")).visibleBounds
            assertTrue(last.bottom < device.displayHeight - fixture.navigationInset)
            click(By.text("Select last item"))
            shown(By.text("Last item selected"))
            scenario.onActivity {
                assertEquals(1, fixture.insideClicks)
                assertEquals(0, fixture.requests)
            }
            device.pressBack()
            shown(By.text("Open sheet"))
            click(By.text("Background"))
            shown(By.text("Background: 1"))
        }
    }

    @Test
    fun programmaticCloseWithTheImeOpenKeepsBackgroundInputAndRemovesSheetActions() {
        val fixture = AndroidSheetFixture(form = true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            click(By.text("Open sheet"))
            click(By.clazz("android.widget.EditText"))
            device.pressKeyCode(KeyEvent.KEYCODE_A)
            val close = device.findObject(By.text("Program close")).visibleBounds
            device.click(close.centerX(), close.centerY())
            SystemClock.sleep(60)
            if (Build.VERSION.SDK_INT >= 33) {
                InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            }
            assertTrue(!device.hasObject(By.text("Program close")))
            click(By.text("Background"))
            shown(By.text("Background: 1"))
            click(By.text("Open sheet"))
            shown(By.text("Fixture sheet"))
            scenario.onActivity { assertEquals(0, fixture.requests) }
            click(By.text("Program close"))
        }
    }

    @Test
    fun edgeToEdgeScrimDimsStatusBarAndKeepsActionsInTheSafeArea() {
        val fixture = AndroidSheetFixture()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            shown(By.text("Open sheet"))
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            val before = automation.takeScreenshot()
            click(By.text("Open sheet"))
            SystemClock.sleep(600)
            val after = automation.takeScreenshot()

            fun brightness(pixel: Int): Int = android.graphics.Color.red(pixel) +
                android.graphics.Color.green(pixel) + android.graphics.Color.blue(pixel)
            val x = before.width / 3
            for (y in listOf(12)) {
                assertTrue(
                    "Scrim covers the system bar at y=$y",
                    brightness(after.getPixel(x, y)) < brightness(before.getPixel(x, y)) * 0.8f
                )
            }
            val navigationPixel = after.getPixel(x, after.height - 12)
            for (channel in listOf<(Int) -> Int>(
                android.graphics.Color::red,
                android.graphics.Color::green,
                android.graphics.Color::blue
            )) {
                assertTrue(
                    "The Sheet background reaches behind the navigation bar",
                    kotlin.math.abs(channel(navigationPixel) - channel(fixture.sheetBackground)) <=
                        5
                )
            }
            scenario.onActivity {
                assertEquals(fixture.lightBackground, fixture.navigationDarkIcons?.invoke())
            }
            val close = device.findObject(By.text("Program close")).visibleBounds
            assertTrue(
                "Close action stays above the system gesture area",
                close.bottom < after.height - 30
            )
            click(By.text("Program close"))
            click(By.text("Background"))
            shown(By.text("Background: 1"))
            before.recycle()
            after.recycle()
        }
    }

    @Test
    fun roundedContentUsesOneHorizontalMarginAndItsButtonRemainsClickable() {
        val fixture = AndroidSheetFixture(retain = true, rounded = true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            click(By.text("Open sheet"))
            val panel = fixture.panel.get()
            val button = fixture.roundedButton.get()
            val left = (panel.left + fixture.contentMargin).toInt()
            device.click(left + 1, button.center.y.toInt())
            SystemClock.sleep(300)
            device.click(left, button.center.y.toInt())
            SystemClock.sleep(300)
            device.click(left - 1, button.center.y.toInt())
            SystemClock.sleep(300)
            scenario.onActivity {
                assertEquals(2, fixture.insideClicks)
                assertEquals(0, fixture.requests)
            }
            click(By.text("Program close"))
        }
    }

    @Test
    fun rejectedRequestsKeepModalInputAndProgrammaticExitRestoresBackground() {
        val fixture = AndroidSheetFixture(retain = true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            val background = device.wait(
                Until.findObject(By.text("Background")),
                5_000
            ).visibleBounds
            click(By.text("Open sheet"))
            click(By.text("Inside"))
            shown(By.text("Inside: 1"))
            device.click(background.centerX(), background.centerY())
            shown(By.text("Requests: 1"))
            device.pressBack()
            SystemClock.sleep(500)
            scenario.onActivity {
                assertEquals("One request for a system Back", 2, fixture.requests)
            }
            shown(By.text("Requests: 2"))
            scenario.onActivity { assertEquals(0, fixture.backgroundClicks) }
            click(By.text("Program close"))
            assertTrue(device.wait(Until.gone(By.text("Fixture sheet")), 5_000))
            click(By.text("Background"))
            shown(By.text("Background: 1"))
            scenario.onActivity { assertEquals(2, fixture.requests) }
        }
    }

    @Test
    fun closeIconRequestsOnceAndRoundedSurfaceBlocksBackgroundInput() {
        val fixture = AndroidSheetFixture(retain = true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            click(By.text("Open sheet"))
            click(By.desc(java.util.regex.Pattern.compile("Close sheet|关闭面板")))
            shown(By.text("Requests: 1"))
            click(By.text("Inside"))
            shown(By.text("Inside: 1"))
            val surface = fixture.panel.get()
            // Interior and included top edge, then the adjacent outside point and clipped corner.
            device.click(surface.center.x.toInt(), (surface.top + 3).toInt())
            device.click(surface.center.x.toInt(), surface.top.toInt())
            SystemClock.sleep(300)
            scenario.onActivity { assertEquals(1, fixture.requests) }
            device.click(surface.center.x.toInt(), surface.top.toInt() - 1)
            SystemClock.sleep(300)
            device.click(surface.left.toInt() + 1, surface.top.toInt() + 1)
            SystemClock.sleep(300)
            scenario.onActivity {
                assertEquals(3, fixture.requests)
                assertEquals(0, fixture.backgroundClicks)
                assertTrue(fixture.visible)
            }
            click(By.text("Program close"))
            assertTrue(device.wait(Until.gone(By.text("Fixture sheet")), 5_000))
            click(By.text("Background"))
            shown(By.text("Background: 1"))
        }
    }

    @Test
    fun disabledUserDismissalStillAllowsTheBusinessCloseAction() {
        val fixture = AndroidSheetFixture(dismissible = false)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            val background = device.wait(
                Until.findObject(By.text("Background")),
                5_000
            ).visibleBounds
            click(By.text("Open sheet"))
            assertTrue(
                !device.hasObject(By.desc(java.util.regex.Pattern.compile("Close sheet|关闭面板")))
            )
            device.click(background.centerX(), background.centerY())
            device.pressBack()
            SystemClock.sleep(300)
            shown(By.text("Fixture sheet"))
            scenario.onActivity {
                assertEquals(0, fixture.requests)
                assertEquals(0, fixture.backgroundClicks)
            }
            click(By.text("Program close"))
            assertTrue(device.wait(Until.gone(By.text("Fixture sheet")), 5_000))
            click(By.text("Background"))
            shown(By.text("Background: 1"))
        }
    }

    @Test
    fun disabledOutsideDismissalKeepsBackAndCloseButtonWorkingWithoutClickThrough() {
        val fixture = AndroidSheetFixture(
            retain = true,
            dismissalProperties = SheetProperties(dismissOnClickOutside = false)
        )
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            val background = device.wait(
                Until.findObject(By.text("Background")),
                5_000
            ).visibleBounds
            click(By.text("Open sheet"))
            device.click(background.centerX(), background.centerY())
            SystemClock.sleep(300)
            scenario.onActivity {
                assertEquals(0, fixture.requests)
                assertEquals(0, fixture.backgroundClicks)
                assertTrue(fixture.visible)
            }
            device.pressBack()
            shown(By.text("Requests: 1"))
            click(By.desc(java.util.regex.Pattern.compile("Close sheet|关闭面板")))
            shown(By.text("Requests: 2"))
            click(By.text("Program close"))
            assertTrue(device.wait(Until.gone(By.text("Fixture sheet")), 5_000))
            click(By.text("Background"))
            shown(By.text("Background: 1"))
        }
    }

    @Test
    fun disabledBackDismissalKeepsOutsideAndCloseButtonWorking() {
        val fixture = AndroidSheetFixture(
            retain = true,
            dismissalProperties = SheetProperties(dismissOnBackPress = false)
        )
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            val background = device.wait(
                Until.findObject(By.text("Background")),
                5_000
            ).visibleBounds
            click(By.text("Open sheet"))
            device.pressBack()
            SystemClock.sleep(300)
            scenario.onActivity {
                assertEquals(0, fixture.requests)
                assertTrue(fixture.visible)
            }
            device.click(background.centerX(), background.centerY())
            shown(By.text("Requests: 1"))
            click(By.desc(java.util.regex.Pattern.compile("Close sheet|关闭面板")))
            shown(By.text("Requests: 2"))
            click(By.text("Program close"))
        }
    }

    @Test
    fun firstBackHidesImeAndSecondBackRequestsSheetDismissal() {
        val fixture = AndroidSheetFixture(retain = true, form = true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            click(By.text("Open sheet"))
            click(By.clazz("android.widget.EditText"))
            device.pressKeyCode(KeyEvent.KEYCODE_A)
            device.pressKeyCode(KeyEvent.KEYCODE_B)
            SystemClock.sleep(500)
            device.pressBack()
            SystemClock.sleep(500)
            shown(By.text("Fixture sheet"))
            scenario.onActivity {
                assertEquals(0, fixture.requests)
                assertEquals("ab", fixture.draft)
            }
            device.pressBack()
            shown(By.text("Requests: 1"))
            click(By.text("Program close"))
        }
    }

    @Test
    fun handleAndNestedTouchScrollingReachTheConfiguredHeights() {
        val fixture = AndroidSheetFixture(list = true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { fixture.Content() } }
            click(By.text("Open sheet"))
            SystemClock.sleep(500)
            val medium = fixture.panel.get()
            val centerX = medium.center.x.toInt()
            device.swipe(
                centerX,
                (medium.top + 50).toInt(),
                centerX,
                (
                    medium.top -
                        medium.height * 0.7f
                ).toInt(),
                35
            )
            SystemClock.sleep(700)
            assertTrue(
                "Handle expands the visible sheet",
                fixture.panel.get().height > medium.height * 1.5f
            )
            val large = fixture.panel.get()
            device.swipe(
                centerX,
                (large.bottom - 300).toInt(),
                centerX,
                (large.top + 250).toInt(),
                35
            )
            SystemClock.sleep(500)
            assertTrue("List scrolls after expansion", !device.hasObject(By.text("Row 0")))
            click(By.text("Program close"))
            scenario.onActivity { assertEquals(0, fixture.requests) }
        }
    }

    @Test
    fun predictiveBackCancelKeepsSheetAndCommitRequestsOnce() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val navigation = device.executeShellCommand("cmd overlay list")
            .lineSequence().firstOrNull {
                it.trim().startsWith("[x]") && "systemui.navbar." in it
            }?.substringAfter("] ")?.trim()
        val fixture = AndroidSheetFixture(retain = true)
        try {
            device.executeShellCommand(
                "cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural"
            )
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.setContent { fixture.Content() } }
                click(By.text("Open sheet"))
                val y = device.displayHeight / 2
                val distance = device.displayWidth / 3
                device.swipe(
                    arrayOf(Point(1, y), Point(distance, y), Point(1, y)),
                    30
                )
                SystemClock.sleep(700)
                shown(By.text("Fixture sheet"))
                scenario.onActivity { assertEquals(0, fixture.requests) }
                device.swipe(1, y, distance * 2, y, 35)
                SystemClock.sleep(700)
                scenario.onActivity { assertEquals(1, fixture.requests) }
                shown(By.text("Fixture sheet"))
                click(By.text("Program close"))
            }
        } finally {
            if (navigation != null) {
                device.executeShellCommand("cmd overlay enable-exclusive --category $navigation")
            }
        }
    }

    @Test
    fun sampleSheetScreenOpensAndItsFeatureSwitchesRemainUsable() {
        ActivityScenario.launch(MainActivity::class.java).use {
            repeat(4) {
                if (!device.hasObject(By.text("Sheet"))) device.swipe(500, 1900, 500, 600, 20)
            }
            click(By.text("Sheet"))
            shown(By.text("Open a sheet"))
            click(By.text("Display mode"))
            click(By.text("Bottom"))
            click(By.text("Open Short content"))
            click(By.text("Show more content"))
            shown(
                By.text(
                    java.util.regex.Pattern.compile(
                        "(?s).*Extra content to see how the Content detent.*"
                    )
                )
            )
            click(By.text("Close directly"))
            assertTrue(device.wait(Until.gone(By.text("Show less content")), 5_000))
            shown(By.text("Open a sheet"))
            click(By.text("Height"))
            click(By.text("Medium / Large"))
            click(By.text("Example content"))
            click(By.text("Playback queue"))
            shown(By.text("Playback queue"))
            click(By.text("Open Playback queue"))
            shown(By.text("Track 1"))
            click(By.text("Close directly"))
            assertTrue(device.wait(Until.gone(By.text("Track 1")), 5_000))
            click(By.text("Example content"))
            click(By.text("Draft form"))
            click(By.text("Open Draft form"))
            click(By.clazz("android.widget.EditText"))
            device.pressKeyCode(KeyEvent.KEYCODE_A)
            device.pressBack()
            SystemClock.sleep(400)
            device.pressBack()
            click(By.text("Keep editing"))
            shown(By.text("a"))
            click(By.text("Save"))
            shown(By.text("Open a sheet"))
            click(By.text("Example content"))
            click(By.text("Horizontal interactions"))
            click(By.text("Open Horizontal interactions"))
            val page = device.wait(Until.findObject(By.text("Page 1 / 5")), 5_000).visibleBounds
            device.swipe(page.right - 20, page.centerY(), page.left + 20, page.centerY(), 25)
            SystemClock.sleep(600)
            InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            shown(By.text("Current page: 2"))
            // Expand with a vertical gesture, then operate the horizontal Slider.
            device.swipe(540, page.bottom - 15, 540, 500, 30)
            SystemClock.sleep(650)
            InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            val slider = device.wait(
                Until.findObject(By.clazz("android.widget.SeekBar")),
                5_000
            ).visibleBounds
            device.swipe(
                slider.left + 20,
                slider.centerY(),
                slider.right - 40,
                slider.centerY(),
                30
            )
            SystemClock.sleep(600)
            InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            assertTrue("Slider's value changes", !device.hasObject(By.text("40%")))
            click(By.text("Button taps: 0"))
            shown(By.text("Button taps: 1"))
            click(By.text("Done"))
            shown(By.text("Open a sheet"))
        }
    }

    private fun touch(x: Float, y: Float, waitForIdle: Boolean = true) {
        val time = SystemClock.uptimeMillis()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(time, SystemClock.uptimeMillis(), action, x, y, 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try {
                assertTrue(automation.injectInputEvent(event, true))
            } finally {
                event.recycle()
            }
        }
        if (waitForIdle) device.waitForIdle()
    }

    private fun click(selector: BySelector) {
        val node = device.wait(Until.findObject(selector), 5_000)
        if (node == null) {
            val directory = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
            device.takeScreenshot(java.io.File(directory, "sheet-test-failure.png"))
            device.dumpWindowHierarchy(java.io.File(directory, "sheet-test-failure.xml"))
        }
        assertTrue("Missing native UI node: $selector", node != null)
        val rect = node.visibleBounds
        device.click(rect.centerX(), rect.centerY())
        device.waitForIdle()
        SystemClock.sleep(350)
        if (Build.VERSION.SDK_INT >= 33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
        }
    }

    private fun shown(selector: BySelector) {
        val found = device.wait(Until.hasObject(selector), 5_000)
        if (!found) {
            val directory = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
            device.takeScreenshot(java.io.File(directory, "sheet-test-failure.png"))
            device.dumpWindowHierarchy(java.io.File(directory, "sheet-test-failure.xml"))
        }
        assertTrue("Missing UI: $selector", found)
    }
}

private class AndroidSheetFixture(
    private val retain: Boolean = false,
    private val dismissible: Boolean = true,
    private val form: Boolean = false,
    private val list: Boolean = false,
    private val rounded: Boolean = false,
    private val noActions: Boolean = false,
    private val edgeToEdge: Boolean = false,
    private val systemBarControls: Boolean = false,
    private val displayMode: SheetDisplayMode = SheetDisplayMode.Bottom,
    private val handoff: Boolean = false,
    private val restoreCoveredSheet: Boolean = false,
    private val dismissalProperties: SheetProperties = SheetProperties(dismissible = dismissible)
) {
    var visible by mutableStateOf(false)
    private var nextVisible by mutableStateOf(false)
    var requests by mutableIntStateOf(0)
    var backgroundClicks by mutableIntStateOf(0)
    var insideClicks by mutableIntStateOf(0)
    var draft by mutableStateOf("")
    val panel = AtomicReference(Rect.Zero)
    val roundedButton = AtomicReference(Rect.Zero)
    val body = AtomicReference(Rect.Zero)
    var navigationInset = 0
    var sheetBackground = 0
    var lightBackground = false
    var statusDarkIcons: (() -> Boolean)? = null
    var navigationDarkIcons: (() -> Boolean)? = null
    var navigationBarInsets: (() -> Insets)? = null
    var dialogView: android.view.View? = null
    private var changeSystemBars: (Int) -> Unit = {}
    var nextHiddenBars = 0
    val windowSize = AtomicReference(DpSize.Unspecified)
    var contentMargin = 0f

    @Composable
    fun Content() {
        SaltTheme {
            windowSize.set(currentSaltAdaptiveWindow().windowSize)
            sheetBackground = SaltTheme.colors.background.toArgb()
            lightBackground = SaltTheme.colors.background.luminance() > 0.179f
            contentMargin = with(LocalDensity.current) { SaltTheme.dimens.padding.toPx() }
            Background()
            PrimarySheet()
            if (handoff) NextSheet()
        }
    }

    @Composable
    private fun Background() {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(color = Color(0xFFF8F8F8))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Button(onClick = { visible = true }, text = "Open sheet")
            Button(onClick = { backgroundClicks++ }, text = "Background")
            Text("Background: $backgroundClicks")
        }
    }

    @Composable
    private fun PrimarySheet() {
        Sheet(
            visible = visible,
            onDismissRequest = {
                requests++
                if (!retain) visible = false
            },
            modifier = Modifier.onGloballyPositioned { panel.set(it.boundsInWindow()) },
            title = "Fixture sheet",
            properties = sheetProperties(),
            actions = {
                if (!noActions) Button(onClick = { visible = false }, text = "Program close")
            }
        ) {
            PrimarySheetContent()
        }
    }

    private fun sheetProperties(): SheetProperties {
        val detents = if (list) {
            listOf(SheetDetent.Medium, SheetDetent.Large)
        } else {
            listOf(SheetDetent.Content)
        }
        return dismissalProperties.copy(
            displayMode = displayMode,
            contentLayout = if (edgeToEdge) {
                SheetContentLayout.EdgeToEdge
            } else {
                SheetContentLayout.Inset
            },
            detents = detents,
            initialDetent = detents.first()
        )
    }

    @Composable
    private fun SheetScope.PrimarySheetContent() {
        RecordSheetWindow()
        if (list) {
            ListContent(contentPadding)
        } else {
            ButtonContent()
        }
    }

    @Composable
    private fun RecordSheetWindow() {
        val dialogView = LocalView.current
        this.dialogView = dialogView
        val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
        if (systemBarControls && dialogWindow != null) {
            val controller = WindowCompat.getInsetsController(dialogWindow, dialogWindow.decorView)
            changeSystemBars = { hiddenBars ->
                val statusBar = WindowInsetsCompat.Type.statusBars()
                val navigationBar = WindowInsetsCompat.Type.navigationBars()
                if (hiddenBars and statusBar == 0) {
                    controller.show(statusBar)
                } else {
                    controller.hide(statusBar)
                }
                if (hiddenBars and navigationBar == 0) {
                    controller.show(navigationBar)
                } else {
                    controller.hide(navigationBar)
                }
            }
        }
        navigationBarInsets = {
            ViewCompat.getRootWindowInsets(dialogView)
                ?.getInsets(WindowInsetsCompat.Type.navigationBars()) ?: Insets.NONE
        }
        statusDarkIcons = dialogWindow?.let { window ->
            {
                WindowCompat.getInsetsController(
                    window,
                    window.decorView
                ).isAppearanceLightStatusBars
            }
        }
        navigationDarkIcons = dialogWindow?.let { window ->
            {
                WindowCompat.getInsetsController(
                    window,
                    window.decorView
                ).isAppearanceLightNavigationBars
            }
        }
    }

    @Composable
    private fun ListContent(contentPadding: PaddingValues) {
        navigationInset = with(LocalDensity.current) {
            WindowInsets.navigationBars.getBottom(this)
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { body.set(it.boundsInWindow()) },
            contentPadding = if (edgeToEdge) contentPadding else PaddingValues()
        ) {
            items(100) { Text("Row $it", Modifier.padding(12.dp)) }
            if (noActions) {
                item {
                    Button(
                        onClick = { insideClicks++ },
                        text = if (insideClicks > 0) {
                            "Last item selected"
                        } else {
                            "Select last item"
                        }
                    )
                }
            }
        }
    }

    @Composable
    private fun ColumnScope.ButtonContent() {
        Button(onClick = { insideClicks++ }, text = "Inside")
        if (systemBarControls) {
            Button(
                onClick = { changeSystemBars(nextHiddenBars) },
                text = "Change system bars"
            )
        }
        if (handoff) {
            Button(
                onClick = {
                    if (!restoreCoveredSheet) visible = false
                    nextVisible = true
                },
                text = "Switch sheet"
            )
        }
        Text("Inside: $insideClicks")
        Text("Requests: $requests")
        if (rounded) {
            RoundedColumn {
                ItemButton(
                    onClick = { insideClicks++ },
                    text = "Rounded content action",
                    modifier = Modifier.onGloballyPositioned {
                        roundedButton.set(it.boundsInWindow())
                    }
                )
            }
        }
        if (form) {
            ItemEdit(text = draft, onChange = { draft = it }, hint = "Draft input")
        }
    }

    @Composable
    private fun NextSheet() {
        val scope = rememberCoroutineScope()
        Sheet(
            visible = nextVisible,
            onDismissRequest = {
                requests++
                if (!retain) nextVisible = false
            },
            title = "Next fixture sheet",
            properties = dismissalProperties.copy(displayMode = displayMode),
            actions = {
                Button(onClick = { nextVisible = false }, text = "Close next sheet")
            }
        ) {
            if (restoreCoveredSheet) {
                Button(
                    onClick = {
                        scope.launch {
                            repeat(5) {
                                nextVisible = false
                                delay(80)
                                nextVisible = true
                                delay(80)
                            }
                            nextVisible = false
                        }
                    },
                    text = "Switch quickly"
                )
            } else {
                Button(onClick = { insideClicks++ }, text = "Inside next sheet")
            }
        }
    }
}
