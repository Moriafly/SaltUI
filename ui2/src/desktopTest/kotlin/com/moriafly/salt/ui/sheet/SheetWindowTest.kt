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
    androidx.compose.ui.test.ExperimentalTestApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    com.moriafly.salt.adaptive.window.UnstableSaltAdaptiveWindowApi::class,
    com.moriafly.salt.ui.UnstableSaltUiApi::class
)

package com.moriafly.salt.ui.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.rememberWindowState
import com.moriafly.salt.adaptive.window.LocalSaltAdaptiveWindow
import com.moriafly.salt.ui.Button
import com.moriafly.salt.ui.ControlSize
import com.moriafly.salt.ui.LocalControlSize
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.Text
import com.moriafly.salt.ui.generated.resources.Res
import com.moriafly.salt.ui.generated.resources.sheet_close
import com.moriafly.salt.ui.util.findSkiaLayer
import com.moriafly.salt.ui.window.SaltWindow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Assume.assumeTrue
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Robot
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every action below uses a visible SaltWindow and native AWT input, never performClick.
 */
class SheetWindowTest {
    @Test
    fun fastDragAcrossMultipleHeightsSettlesAtTheReleasePosition() = runDesktopComposeUiTest {
        val fixture = SheetFixture(
            bottom = true,
            dismissible = false,
            configuredDetents = listOf(
                SheetDetent.Fraction(fraction = 0.35f),
                SheetDetent.Fraction(fraction = 0.65f),
                SheetDetent.Large
            )
        )
        setContent { fixture.Content() }
        val robot = fixture.activate()
        fixture.click(robot, "Open")
        val lowest = fixture.bounds.getValue("panel")
        robot.autoDelay = 2
        fixture.drag(
            robot = robot,
            x = lowest.center.x,
            y = lowest.top + 24f,
            delta = -lowest.height * 1.75f,
            stepDelay = 4
        )
        waitForIdle()
        val expanded = fixture.bounds.getValue("panel")
        assertTrue(expanded.height > lowest.height * 2.4f)
        fixture.click(robot, "Inside")
        runOnIdle {
            assertEquals(1, fixture.insideClicks)
            assertEquals(0, fixture.requests)
            assertTrue(fixture.visible)
        }
        fixture.click(robot, "Program close")
        fixture.restorePointer(robot)
    }

    @Test
    fun disabledOutsideDismissalConsumesBoundaryClicksAndKeepsOtherEntrypoints() =
        runDesktopComposeUiTest {
            val fixture = SheetFixture(retainRequest = true)
            fixture.properties = SheetProperties(dismissOnClickOutside = false)
            setContent { fixture.Content() }
            val robot = fixture.activate()
            fixture.click(robot, "Open")
            waitForIdle()
            val panel = fixture.bounds.getValue("panel")
            val pixel = fixture.window.graphicsConfiguration.defaultTransform.scaleX.toFloat()
            for (x in listOf(panel.left + pixel, panel.left, panel.left - pixel, panel.right)) {
                fixture.clickPoint(robot, x, panel.center.y)
            }
            fixture.click(robot, "Background")
            waitForIdle()
            runOnIdle {
                assertEquals(0, fixture.requests)
                assertEquals(0, fixture.backgroundClicks)
                assertTrue(fixture.visible)
            }
            robot.pressKey(KeyEvent.VK_ESCAPE)
            waitForIdle()
            runOnIdle { assertEquals(1, fixture.requests) }
            val close = onNode(sheetCloseButton()).fetchSemanticsNode().boundsInWindow
            fixture.clickPoint(robot, close.center.x, close.center.y)
            waitForIdle()
            runOnIdle { assertEquals(2, fixture.requests) }
            runOnIdle {
                fixture.properties = fixture.properties.copy(dismissOnClickOutside = true)
            }
            fixture.click(robot, "Background")
            waitForIdle()
            runOnIdle {
                assertEquals(3, fixture.requests)
                assertEquals(0, fixture.backgroundClicks)
            }
            fixture.click(robot, "Program close")
            waitForIdle()
            fixture.click(robot, "Background")
            runOnIdle { assertEquals(1, fixture.backgroundClicks) }
            fixture.restorePointer(robot)
        }

    @Test
    fun disabledDragDismissalKeepsHeightAdjustmentAndShortcutCopyControlsAllEntrypoints() =
        runDesktopComposeUiTest {
            val fixture = SheetFixture(bottom = true, retainRequest = true)
            fixture.properties = SheetProperties(dismissOnDrag = false)
            setContent { fixture.Content() }
            val robot = fixture.activate()
            fixture.click(robot, "Open")
            waitForIdle()
            val medium = fixture.bounds.getValue("panel")
            fixture.drag(robot, medium.center.x, medium.top + 36f, -medium.height * 0.75f)
            waitForIdle()
            val large = fixture.bounds.getValue("panel")
            assertTrue(large.height > medium.height + 100f)
            fixture.drag(robot, large.center.x, large.top + 36f, medium.height * 0.75f)
            waitForIdle()
            val restored = fixture.bounds.getValue("panel")
            fixture.drag(robot, restored.center.x, restored.top + 36f, restored.height * 0.35f)
            waitForIdle()
            assertEquals(medium.height, fixture.bounds.getValue("panel").height, 2f)
            val closeButton = sheetCloseButton()
            runOnIdle {
                assertEquals(0, fixture.requests)
                fixture.properties = fixture.properties.copy(dismissible = false)
            }
            // SaltWindow recomposes on its real frame clock, outside the test harness clock.
            waitUntil(timeoutMillis = 5_000) {
                onAllNodes(closeButton).fetchSemanticsNodes().isEmpty()
            }
            onNode(closeButton).assertDoesNotExist()
            fixture.click(robot, "Background")
            robot.pressKey(KeyEvent.VK_ESCAPE)
            waitForIdle()
            runOnIdle {
                assertEquals(0, fixture.requests)
                assertEquals(0, fixture.backgroundClicks)
                fixture.properties = fixture.properties.copy(dismissible = true)
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodes(closeButton).fetchSemanticsNodes().size == 1
            }
            onNode(closeButton).assertIsDisplayed()
            val enabled = fixture.bounds.getValue("panel")
            fixture.drag(robot, enabled.center.x, enabled.top + 36f, enabled.height * 0.35f)
            waitForIdle()
            runOnIdle {
                assertEquals(1, fixture.requests)
                assertTrue(fixture.visible)
            }
            fixture.click(robot, "Program close")
            waitForIdle()
            fixture.restorePointer(robot)
        }

    @Test
    fun surfaceEdgesAndRoundedCornersSeparateInteriorFromScrim() = runDesktopComposeUiTest {
        val fixture = SheetFixture(retainRequest = true)
        setContent { fixture.Content() }
        val robot = fixture.activate()
        fixture.click(robot, "Open")
        waitForIdle()
        val panel = fixture.bounds.getValue("panel")
        // Interior, included left edge, excluded right edge, adjacent exterior, clipped corner.
        fixture.clickPoint(robot, panel.center.x, panel.center.y)
        fixture.clickPoint(robot, panel.left, panel.center.y)
        waitForIdle()
        runOnIdle { assertEquals(0, fixture.requests) }
        // A one-pixel offset can round back onto the edge in Robot's screen coordinates.
        val transform = fixture.window.graphicsConfiguration.defaultTransform
        val stepX = transform.scaleX.toFloat()
        val stepY = transform.scaleY.toFloat()
        fixture.clickPoint(robot, panel.right, panel.center.y)
        fixture.clickPoint(robot, panel.left - stepX, panel.center.y)
        fixture.clickPoint(robot, panel.left + stepX, panel.top + stepY)
        waitForIdle()
        runOnIdle {
            assertEquals(3, fixture.requests)
            assertEquals(0, fixture.backgroundClicks)
            assertTrue(fixture.visible)
        }
        fixture.click(robot, "Program close")
        waitForIdle()
        fixture.restorePointer(robot)
    }

    @Test
    fun listWheelPreservesDetentAndReopeningResetsScroll() = runDesktopComposeUiTest {
        val fixture = SheetFixture(bottom = true, list = true)
        setContent { fixture.Content() }
        val robot = fixture.activate()
        fixture.click(robot, "Open")
        waitForIdle()
        val medium = fixture.bounds.getValue("panel")
        val listBounds = fixture.bounds.getValue("list")
        fixture.capture(robot, "before-wheel")
        fixture.movePoint(robot, listBounds.center.x, listBounds.center.y)
        robot.mouseWheel(8)
        robot.delay(450)
        waitForIdle()
        fixture.capture(robot, "after-wheel")
        assertEquals(medium.height, fixture.bounds.getValue("panel").height, 2f)
        onNodeWithText("Row 0").assertDoesNotExist()
        fixture.click(robot, "Program close")
        waitForIdle()
        fixture.click(robot, "Open")
        waitForIdle()
        onNodeWithText("Row 0").assertIsDisplayed()
        runOnIdle { assertEquals(0, fixture.requests) }
        fixture.click(robot, "Program close")
        waitForIdle()
        fixture.restorePointer(robot)
    }

    @Test
    fun rapidReopeningCancelsOldDisposalAndTabStaysInsideTheModal() = runDesktopComposeUiTest {
        val fixture = SheetFixture()
        setContent { fixture.Content() }
        val robot = fixture.activate()
        fixture.click(robot, "Open")
        waitForIdle()
        fixture.click(robot, "Reopen")
        robot.delay(250)
        waitForIdle()
        onNodeWithTag("sheet-panel").assertIsDisplayed()
        fixture.click(robot, "Inside")
        fixture.focusTrace.clear()
        repeat(12) { robot.pressKey(KeyEvent.VK_TAB) }
        assertTrue(fixture.focusTrace.none { it == "Open" || it == "Background" })
        robot.pressKey(KeyEvent.VK_ENTER)
        robot.delay(650)
        waitForIdle()
        runOnIdle {
            assertEquals(0, fixture.backgroundClicks)
            assertEquals(0, fixture.requests)
        }
        if (fixture.visible) fixture.click(robot, "Program close")
        waitForIdle()
        fixture.click(robot, "Background")
        waitForIdle()
        runOnIdle { assertEquals(1, fixture.backgroundClicks) }
        fixture.restorePointer(robot)
    }

    @Test
    fun switchingSheetsRestoresTheListUnlessItsRequestWasCancelled() = runDesktopComposeUiTest {
        val fixture = SheetFixture(bottom = true, list = true, switching = true)
        setContent { fixture.Content() }
        val robot = fixture.activate()
        try {
            fixture.click(robot, "Open")
            onNodeWithText("Row 0").assertIsDisplayed()
            val listBounds = fixture.bounds.getValue("list")
            fixture.movePoint(robot, listBounds.center.x, listBounds.center.y)
            robot.mouseWheel(8)
            robot.delay(450)
            onNodeWithText("Row 0").assertDoesNotExist()

            fixture.click(robot, "Open second")
            waitForIdle()
            onNodeWithTag("second-panel").assertIsDisplayed()
            onNodeWithTag("sheet-panel").assertDoesNotExist()
            robot.pressKey(KeyEvent.VK_ESCAPE)
            assertEquals(listBounds, fixture.awaitStableBounds("list"))
            onNodeWithTag("sheet-panel").assertIsDisplayed()
            onNodeWithText("Row 0").assertDoesNotExist()

            fixture.click(robot, "Open second")
            fixture.click(robot, "Cancel first")
            onNodeWithTag("second-panel").assertIsDisplayed()
            robot.pressKey(KeyEvent.VK_ESCAPE)
            waitForIdle()
            onNodeWithTag("sheet-panel").assertDoesNotExist()
            onNodeWithTag("second-panel").assertDoesNotExist()
            fixture.click(robot, "Background")
            runOnIdle {
                assertEquals(0, fixture.requests)
                assertEquals(1, fixture.backgroundClicks)
            }
        } finally {
            fixture.restorePointer(robot)
        }
    }

    @Test
    fun rapidSwitchesBetweenTwoSheetsRestoreInputToTheFirst() = runDesktopComposeUiTest {
        val fixture = SheetFixture(switching = true)
        setContent { fixture.Content() }
        val robot = fixture.activate()
        try {
            fixture.click(robot, "Open")
            fixture.click(robot, "Recreate first")
            onNodeWithText("Recreated sheet").assertIsDisplayed()
            fixture.click(robot, "Open second")
            fixture.awaitStableBounds("Switch quickly")
            waitUntil(timeoutMillis = 5_000) { "panel" !in fixture.bounds }
            fixture.click(robot, "Switch quickly")
            waitUntil(timeoutMillis = 5_000) { fixture.finishedSwitching }
            waitForIdle()
            onNodeWithTag("second-panel").assertDoesNotExist()
            onNodeWithTag("sheet-panel").assertIsDisplayed()
            fixture.click(robot, "Inside")
            runOnIdle {
                assertEquals(1, fixture.insideClicks)
                assertEquals(0, fixture.requests)
            }
        } finally {
            fixture.restorePointer(robot)
        }
    }

    @Test
    fun ownerResizeKeepsSheetUsableAndOtherWindowAcceptsInput() = runDesktopComposeUiTest {
        val owner = SheetFixture(windowX = 50.dp, resizeWindow = true)
        val other = SheetFixture(windowX = 850.dp)
        setContent {
            owner.Content()
            other.Content()
        }
        val robot = owner.activate()
        owner.click(robot, "Open")
        other.activate()
        other.click(robot, "Background")
        waitForIdle()
        runOnIdle {
            assertEquals(1, other.backgroundClicks)
            assertEquals(0, owner.backgroundClicks)
            assertTrue(owner.visible)
        }
        owner.activate()
        owner.click(robot, "Resize window")
        robot.delay(650)
        waitForIdle()
        assertEquals(580, owner.window.width)
        owner.capture(robot, "resized-owner")
        owner.click(robot, "Inside")
        waitForIdle()
        runOnIdle { assertEquals(1, owner.insideClicks) }
        owner.click(robot, "Program close")
        waitForIdle()
        owner.restorePointer(robot)
    }

    @Test
    fun handleHitRegionHonorsItsBoundaryAndOutsideRequestsDismissal() = runDesktopComposeUiTest {
        val fixture = SheetFixture(bottom = true, retainRequest = true)
        setContent { fixture.Content() }
        val robot = fixture.activate()
        fixture.click(robot, "Open")
        val medium = fixture.bounds.getValue("panel").height
        val pixelSize = fixture.window.graphicsConfiguration.defaultTransform.scaleX.toFloat()

        fun boundary(value: Float) = ceil(value / pixelSize) * pixelSize

        fun handle() = onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription)
        ).fetchSemanticsNode().boundsInWindow
        var region = handle()
        fixture.clickPoint(robot, region.center.x, boundary(region.top))
        waitForIdle()
        val large = fixture.bounds.getValue("panel").height
        assertTrue(large > medium)
        region = handle()
        fixture.clickPoint(robot, region.center.x, boundary(region.bottom))
        waitForIdle()
        assertEquals(large, fixture.bounds.getValue("panel").height, 2f)
        fixture.clickPoint(robot, boundary(region.left), boundary(region.bottom) - pixelSize)
        waitForIdle()
        assertEquals(medium, fixture.bounds.getValue("panel").height, 2f)
        region = handle()
        fixture.clickPoint(robot, boundary(region.right), boundary(region.bottom) - pixelSize)
        fixture.clickPoint(
            robot,
            boundary(region.right) + pixelSize,
            boundary(region.bottom) - pixelSize
        )
        waitForIdle()
        assertEquals(medium, fixture.bounds.getValue("panel").height, 2f)
        runOnIdle { assertEquals(0, fixture.requests) }
        fixture.clickPoint(robot, region.center.x, boundary(region.top) - pixelSize)
        waitForIdle()
        runOnIdle {
            assertEquals(1, fixture.requests)
            assertEquals(0, fixture.backgroundClicks)
        }
        fixture.click(robot, "Inside")
        runOnIdle { assertEquals(1, fixture.insideClicks) }
        fixture.click(robot, "Program close")
        fixture.click(robot, "Background")
        runOnIdle { assertEquals(1, fixture.backgroundClicks) }
        fixture.restorePointer(robot)
    }
}

internal class SheetFixture(
    private val retainRequest: Boolean = false,
    dismissible: Boolean = true,
    private val bottom: Boolean = false,
    private val list: Boolean = false,
    private val resizeWindow: Boolean = false,
    private val scrollBehavior: SheetScrollBehavior = SheetScrollBehavior.ExpandFirst,
    private val configuredDetents: List<SheetDetent>? = null,
    private val windowX: Dp = 100.dp,
    private val displayMode: SheetDisplayMode? = null,
    private val initialWindowSize: DpSize = DpSize(720.dp, 640.dp),
    private val adaptiveControls: Boolean = false,
    private val adaptiveSizes: List<DpSize> = emptyList(),
    private val undecorated: Boolean = false,
    private val switching: Boolean = false
) {
    lateinit var window: ComposeWindow
    private val coordinates = ConcurrentHashMap<String, LayoutCoordinates>()

    // A graphics-layer animation changes these bounds without another positioning callback.
    // Read the live coordinates on AWT's UI thread after native input has settled.
    val bounds: Map<String, Rect>
        get() {
            var rectangles: Map<String, Rect> = emptyMap()
            val readBounds = {
                rectangles = coordinates
                    .filterValues { it.isAttached }
                    .mapValues { it.value.boundsInWindow() }
            }
            if (javax.swing.SwingUtilities.isEventDispatchThread()) {
                readBounds()
            } else {
                javax.swing.SwingUtilities.invokeAndWait(readBounds)
            }
            return rectangles
        }
    var properties by mutableStateOf(SheetProperties(dismissible = dismissible))
    var visible by mutableStateOf(false)
    private var primaryGeneration by mutableIntStateOf(0)
    private var secondCreated by mutableStateOf(false)
    private var secondVisible by mutableStateOf(false)
    var finishedSwitching by mutableStateOf(false)
        private set
    private var nextWindowSize = 0
    var requests by mutableIntStateOf(0)
    var insideClicks by mutableIntStateOf(0)
    var backgroundClicks by mutableIntStateOf(0)
    val focusTrace = CopyOnWriteArrayList<String>()
    private val previousPointer: Point = run {
        assumeTrue(
            "Sheet interaction tests require a desktop display",
            !java.awt.GraphicsEnvironment.isHeadless()
        )
        MouseInfo.getPointerInfo().location
    }

    @Composable
    fun Content() {
        SaltTheme {
            val windowState = rememberWindowState(
                size = initialWindowSize,
                position = WindowPosition.Absolute(windowX, 100.dp)
            )
            SaltWindow(
                onCloseRequest = {},
                state = windowState,
                decoration = if (undecorated) {
                    WindowDecoration.Undecorated()
                } else {
                    WindowDecoration.SystemDefault
                },
                alwaysOnTop = true,
                title = "SaltUI Sheet real input test",
                init = { window = it }
            ) {
                WindowContent(windowState)
            }
        }
    }

    @Composable
    private fun WindowContent(windowState: WindowState) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (adaptiveControls) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(probe("owner"))
                )
            }
            BackgroundContent()
            key(primaryGeneration) {
                PrimarySheet(windowState)
            }
            if (secondCreated) SecondSheet()
        }
    }

    @Composable
    private fun BackgroundContent() {
        Column(
            modifier = Modifier
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            FixtureButton("Open") { visible = true }
            FixtureButton("Background") { backgroundClicks++ }
            Text("Background clicks: $backgroundClicks")
        }
    }

    @Composable
    private fun PrimarySheet(windowState: WindowState) {
        val scope = rememberCoroutineScope()
        Sheet(
            visible = visible,
            onDismissRequest = {
                requests++
                if (!retainRequest) visible = false
            },
            title = if (primaryGeneration == 0) "Sheet test" else "Recreated sheet",
            modifier = probe("panel").testTag("sheet-panel"),
            properties = sheetProperties(),
            actions = {
                if (switching) {
                    FixtureButton("Open second") {
                        secondCreated = true
                        secondVisible = true
                    }
                }
                FixtureButton("Program close") { visible = false }
            }
        ) {
            PrimarySheetContent(windowState) {
                scope.launch {
                    visible = false
                    delay(80)
                    visible = true
                }
            }
        }
    }

    @Composable
    private fun SecondSheet() {
        val scope = rememberCoroutineScope()
        Sheet(
            visible = secondVisible,
            onDismissRequest = { secondVisible = false },
            title = "Second sheet",
            modifier = Modifier.testTag("second-panel"),
            properties = sheetProperties()
        ) {
            Column {
                FixtureButton("Cancel first") { visible = false }
                FixtureButton("Switch quickly") {
                    scope.launch {
                        repeat(5) {
                            secondVisible = false
                            delay(80)
                            secondVisible = true
                            delay(80)
                        }
                        secondVisible = false
                        finishedSwitching = true
                    }
                }
            }
        }
    }

    private fun sheetProperties(): SheetProperties {
        val detents = configuredDetents ?: if (bottom) {
            listOf(SheetDetent.Medium, SheetDetent.Large)
        } else {
            listOf(SheetDetent.Content)
        }
        return properties.copy(
            displayMode = displayMode ?: if (bottom) {
                SheetDisplayMode.Bottom
            } else {
                SheetDisplayMode.Floating
            },
            scrollBehavior = scrollBehavior,
            detents = detents,
            initialDetent = detents.first()
        )
    }

    @Composable
    private fun SheetScope.PrimarySheetContent(
        windowState: WindowState,
        onReopen: () -> Unit
    ) {
        if (list) {
            ListContent()
        } else {
            ButtonContent(windowState = windowState, onReopen = onReopen)
        }
    }

    @Composable
    private fun ListContent() {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(probe("list")),
            state = rememberLazyListState()
        ) {
            items(100) { Text("Row $it", Modifier.padding(12.dp)) }
        }
    }

    @Composable
    private fun ButtonContent(
        windowState: WindowState,
        onReopen: () -> Unit
    ) {
        FixtureButton("Inside") { insideClicks++ }
        if (switching) FixtureButton("Recreate first") { primaryGeneration++ }
        if (!adaptiveControls) {
            FixtureButton(text = "Reopen", onClick = onReopen)
            Text("Inside clicks: $insideClicks")
        }
        if (adaptiveControls) AdaptiveWindowControls(windowState)
        if (resizeWindow) {
            FixtureButton("Resize window") {
                windowState.size = DpSize(580.dp, 400.dp)
            }
        }
    }

    @Composable
    private fun AdaptiveWindowControls(windowState: WindowState) {
        Text("Window class: ${LocalSaltAdaptiveWindow.current.sizeClass}")
        if (adaptiveSizes.isEmpty()) {
            FixtureButton("Portrait window") { windowState.size = DpSize(500.dp, 700.dp) }
            FixtureButton("Landscape window") { windowState.size = DpSize(580.dp, 400.dp) }
            FixtureButton("Wide landscape window") { windowState.size = DpSize(900.dp, 400.dp) }
        } else {
            FixtureButton("Next window size") {
                windowState.size = adaptiveSizes[nextWindowSize]
                nextWindowSize = (nextWindowSize + 1) % adaptiveSizes.size
            }
        }
    }

    @Composable
    private fun FixtureButton(
        text: String,
        key: String = text,
        onClick: () -> Unit
    ) {
        Button(
            onClick = onClick,
            text = text,
            modifier = probe(key),
            size = if (adaptiveControls) ControlSize.Small else LocalControlSize.current
        )
    }

    private fun probe(key: String) = Modifier
        .onGloballyPositioned { coordinates[key] = it }
        .onFocusChanged { if (it.isFocused) focusTrace += key }

    fun activate(): Robot = Robot().apply {
        autoDelay = 60
        javax.swing.SwingUtilities.invokeAndWait {
            window.isAlwaysOnTop = true
            window.toFront()
            window.requestFocus()
        }
        delay(200)
    }

    fun click(robot: Robot, key: String) {
        val rect = awaitStableBounds(key)
        clickPoint(robot, rect.center.x, rect.center.y)
        if (visible && !secondVisible) awaitStableBounds("panel")
    }

    fun awaitStableBounds(key: String): Rect {
        val deadline = System.nanoTime() + 5_000_000_000L
        var previous: Rect? = null
        var stableSince = System.nanoTime()
        while (System.nanoTime() < deadline) {
            val current = bounds[key]
            val now = System.nanoTime()
            if (current == null || current.width <= 0f || current.height <= 0f) {
                stableSince = now
            } else if (current != previous) {
                stableSince = now
            } else if (now - stableSince >= 100_000_000L) {
                return current
            }
            previous = current
            Thread.sleep(20)
        }
        error("The native input target '$key' did not settle: ${bounds[key]}")
    }

    fun movePoint(robot: Robot, x: Float, y: Float) {
        val layer = window.findSkiaLayer()!!
        val origin = layer.locationOnScreen
        val transform = window.graphicsConfiguration.defaultTransform
        robot.mouseMove(
            origin.x + (x / transform.scaleX).roundToInt(),
            origin.y + (y / transform.scaleY).roundToInt()
        )
    }

    fun clickPoint(robot: Robot, x: Float, y: Float) {
        movePoint(robot, x, y)
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
        // These are real top-level windows with a real frame clock, outside the harness clock.
        robot.delay(650)
    }

    fun drag(
        robot: Robot,
        x: Float,
        y: Float,
        delta: Float,
        stepDelay: Int = 20
    ) {
        movePoint(robot, x, y)
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
        val steps = 16
        repeat(steps) {
            movePoint(robot, x, y + delta * (it + 1) / steps)
            robot.delay(stepDelay)
        }
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
        robot.delay(650)
        if (visible) awaitStableBounds("panel")
    }

    fun restorePointer(robot: Robot) {
        robot.mouseMove(previousPointer.x, previousPointer.y)
    }

    fun capture(robot: Robot, name: String) {
        val directory = java.io.File("build/reports/sheet").apply { mkdirs() }
        javax.imageio.ImageIO.write(
            robot.createScreenCapture(window.bounds),
            "png",
            java.io.File(directory, "$name.png")
        )
    }
}

private fun Robot.pressKey(key: Int) {
    keyPress(key)
    keyRelease(key)
}

private fun sheetCloseButton() = hasContentDescription(
    runBlocking { getString(Res.string.sheet_close) }
)
