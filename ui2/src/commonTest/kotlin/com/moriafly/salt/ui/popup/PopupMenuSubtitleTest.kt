package com.moriafly.salt.ui.popup

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moriafly.salt.ui.LocalContentColor
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.Text
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.material.GlassEffect
import com.moriafly.salt.ui.saltTextStyles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, UnstableSaltUiApi::class)
class PopupMenuSubtitleTest {
    @Test
    fun menuRowKeepsSingleLineHeightAndPadsWrappedSubtitles() = runComposeUiTest {
        val description = "Play this track when the current track finishes"
        var showSubtitle by mutableStateOf(false)
        var desktop by mutableStateOf(false)
        var subtitleLines = 0
        setContent {
            SaltTheme {
                MenuRow(
                    enabled = true,
                    desktop = desktop,
                    highlighted = false,
                    onClick = {},
                    modifier = Modifier.width(180.dp).testTag("row")
                ) {
                    val subtitle: @Composable () -> Unit = {
                        Text(
                            text = description,
                            onTextLayout = { subtitleLines = it.lineCount }
                        )
                    }
                    MenuItemContent(
                        text = { Text("Play next") },
                        leadingIcon = null,
                        sub = subtitle.takeIf { showSubtitle },
                        trailingContent = null
                    )
                }
            }
        }

        val row = onNodeWithTag("row")
        val title = onNodeWithText("Play next", useUnmergedTree = true)

        fun assertVerticalPadding(padding: Dp) {
            val bounds = row.fetchSemanticsNode().boundsInRoot
            val primary = title.fetchSemanticsNode().boundsInRoot
            val sub = onNodeWithText(description, useUnmergedTree = true)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot
            val expected = with(density) { padding.roundToPx().toFloat() }
            assertTrue(subtitleLines > 1)
            assertEquals(expected, primary.top - bounds.top)
            assertEquals(expected, bounds.bottom - sub.bottom)
        }

        row.assertHeightIsEqualTo(44.dp)
        runOnIdle { showSubtitle = true }
        assertVerticalPadding(10.dp)
        runOnIdle { desktop = true }
        assertVerticalPadding(4.dp)
        runOnIdle { showSubtitle = false }
        row.assertHeightIsEqualTo(32.dp)
    }

    @Test
    fun actionMenuPlacesEachSubtitleBelowItsOwnTitle() = runComposeUiTest {
        setContent {
            SaltTheme(glassEffect = GlassEffect.Solid()) {
                PopupActionMenu(
                    expanded = true,
                    onDismissRequest = {}
                ) {
                    item(
                        text = { Text("Play next") },
                        onClick = {},
                        sub = { Text("After this track") }
                    )
                    radioItem(
                        text = { Text("Lossless") },
                        selected = true,
                        onClick = {},
                        sub = { Text("CD quality") }
                    )
                    toggleItem(
                        text = { Text("Repeat") },
                        checked = true,
                        onCheckedChange = {},
                        sub = { Text("All tracks") }
                    )
                    submenu(
                        text = { Text("Order") },
                        sub = { Text("Ascending") }
                    ) {
                        item(
                            text = { Text("Reverse") },
                            onClick = {}
                        )
                    }
                }
            }
        }

        assertSubtitle("Play next", "After this track")
        assertSubtitle("Lossless", "CD quality")
        assertSubtitle("Repeat", "All tracks")
        assertSubtitle("Order", "Ascending")
    }

    @Test
    fun positionalSlotAfterLeadingIconDisplaysASubtitle() = runComposeUiTest {
        setContent {
            SaltTheme(glassEffect = GlassEffect.Solid()) {
                // A visible legacy overload would bind the same lambda to trailingContent.
                PopupActionMenu(
                    expanded = true,
                    onDismissRequest = {},
                    header = {
                        PopupMenuItem({ Text("Save") }, {}, Modifier, null, { Text("Offline") })
                    }
                ) {
                    item({ Text("Play") }, {}, Modifier, null, { Text("From start") })
                    radioItem({ Text("Album") }, true, {}, Modifier, null, { Text("12 tracks") })
                    toggleItem({ Text("Repeat") }, false, {}, Modifier, null, { Text("Off") })
                    submenu({ Text("Order") }, Modifier, null, { Text("Default") }, false) {}
                }
            }
        }

        assertSubtitle("Save", "Offline")
        assertSubtitle("Play", "From start")
        assertSubtitle("Album", "12 tracks")
        assertSubtitle("Repeat", "Off")
        assertSubtitle("Order", "Default")
        onNodeWithText("Order").assertIsNotEnabled()
    }

    @Test
    fun dropdownStylesTheSubtitleAndRestoresSingleLineLayoutWhenRemoved() = runComposeUiTest {
        var showSubtitle by mutableStateOf(false)
        var subtitleColor = Color.Unspecified
        var expectedColor = Color.Unspecified
        var subtitleSize = TextUnit.Unspecified
        setContent {
            SaltTheme(
                textStyles = saltTextStyles(sub = TextStyle(fontSize = 13.sp))
            ) {
                val subtitle: @Composable () -> Unit = {
                    val color = LocalContentColor.current
                    val subText = SaltTheme.colors.subText
                    SideEffect {
                        subtitleColor = color
                        expectedColor = subText
                    }
                    Text(
                        text = "High quality",
                        onTextLayout = { subtitleSize = it.layoutInput.style.fontSize }
                    )
                }
                PopupMenuItem(
                    text = { Text("Download") },
                    onClick = {},
                    modifier = Modifier.testTag("row"),
                    leadingIcon = { Box(Modifier.size(18.dp).testTag("icon")) },
                    sub = subtitle.takeIf { showSubtitle },
                    trailingContent = { Text("FLAC") }
                )
            }
        }

        val row = onNodeWithTag("row")
        val title = onNodeWithText("Download", useUnmergedTree = true)
        val originalRow = row.fetchSemanticsNode().boundsInRoot
        val originalTitle = title.fetchSemanticsNode().boundsInRoot
        val format = onNodeWithText("FLAC", useUnmergedTree = true)
        assertTrue(format.fetchSemanticsNode().boundsInRoot.left > originalTitle.right)
        runOnIdle { showSubtitle = true }

        val sub = onNodeWithText("High quality", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val primary = title.fetchSemanticsNode().boundsInRoot
        val centerY = (primary.top + sub.bottom) / 2f
        val icon = onNodeWithTag("icon", useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
        val trailing = format.fetchSemanticsNode().boundsInRoot
        assertTrue(row.fetchSemanticsNode().boundsInRoot.height > originalRow.height)
        assertEquals(centerY, icon.center.y, 1f)
        assertEquals(centerY, trailing.center.y, 1f)
        assertEquals(13.sp, subtitleSize)
        assertEquals(expectedColor, subtitleColor)

        runOnIdle { showSubtitle = false }
        onNodeWithText("High quality", useUnmergedTree = true).assertDoesNotExist()
        assertEquals(originalRow, row.fetchSemanticsNode().boundsInRoot)
        assertEquals(originalTitle, title.fetchSemanticsNode().boundsInRoot)
    }

    private fun ComposeUiTest.assertSubtitle(title: String, subtitle: String) {
        val primary = onNodeWithText(title, useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val secondary = onNodeWithText(subtitle, useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val expectedGap = with(density) { 2.dp.roundToPx().toFloat() }
        assertEquals(primary.left, secondary.left, title)
        assertEquals(expectedGap, secondary.top - primary.bottom, title)
    }
}
