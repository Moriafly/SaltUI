/*
 * SaltUI
 * Copyright (C) 2023 Moriafly
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// The hidden overloads still receive the original composable scope.
@file:Suppress("unused", "DEPRECATION_ERROR")

package com.moriafly.salt.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.moriafly.salt.core.os.OS
import com.moriafly.salt.ui.popup.PopupActionMenu
import com.moriafly.salt.ui.popup.PopupMenuAnchor
import com.moriafly.salt.ui.popup.PopupMenuDefaults
import com.moriafly.salt.ui.popup.PopupMenuPanel
import com.moriafly.salt.ui.popup.PopupMenuRadioScope
import com.moriafly.salt.ui.popup.PopupMenuStyle
import com.moriafly.salt.ui.popup.PopupState
import com.moriafly.salt.ui.popup.popupMenuAnchor
import com.moriafly.salt.ui.popup.rememberPopupMenuAnchor
import com.moriafly.salt.ui.popup.rememberPopupState

/**
 * A setting row that opens a single-choice menu.
 *
 * Use [PopupMenuRadioScope.radioItem] for each choice. Derive [value] and the selected choice
 * from the same state. The menu closes automatically before the choice's callback runs.
 * Use [PopupActionMenu] for mixed actions and [com.moriafly.salt.ui.popup.PopupMenu] for
 * custom composable content.
 *
 * @param text The primary text label for the item.
 * @param value The current value text displayed at the end of the item.
 * @param modifier The [Modifier] to be applied to this component.
 * @param state State object that controls the menu's expanded state.
 * @param enabled Controls the enabled state of the component. When `false`, the item will not
 * be clickable and will appear disabled.
 * @param iconPainter An optional [Painter] for the leading icon.
 * @param iconPaddingValues Padding to apply around the icon, if it exists.
 * @param iconColor Tint color for the icon. If `null`, the icon will be rendered with its
 * original colors.
 * @param sub Optional subtitle text displayed below the primary [text].
 * @param items The choices available for this setting.
 */
@UnstableSaltUiApi
@Composable
fun ItemDropdown(
    text: String,
    value: String,
    modifier: Modifier = Modifier,
    state: PopupState = rememberPopupState(),
    enabled: Boolean = true,
    iconPainter: Painter? = null,
    iconPaddingValues: PaddingValues = PaddingValues(0.dp),
    iconColor: Color? = SaltTheme.colors.text,
    sub: String? = null,
    items: PopupMenuRadioScope.() -> Unit
) {
    ItemDropdown(
        text = text,
        value = value,
        style = PopupMenuDefaults.style(),
        modifier = modifier,
        state = state,
        enabled = enabled,
        iconPainter = iconPainter,
        iconPaddingValues = iconPaddingValues,
        iconColor = iconColor,
        sub = sub,
        items = items
    )
}

/**
 * A single-choice setting row with a custom menu [style].
 */
@UnstableSaltUiApi
@Composable
fun ItemDropdown(
    text: String,
    value: String,
    style: PopupMenuStyle,
    modifier: Modifier = Modifier,
    state: PopupState = rememberPopupState(),
    enabled: Boolean = true,
    iconPainter: Painter? = null,
    iconPaddingValues: PaddingValues = PaddingValues(0.dp),
    iconColor: Color? = SaltTheme.colors.text,
    sub: String? = null,
    items: PopupMenuRadioScope.() -> Unit
) {
    ItemDropdownLayout(
        text = text,
        value = value,
        modifier = modifier,
        state = state,
        enabled = enabled,
        iconPainter = iconPainter,
        iconPaddingValues = iconPaddingValues,
        iconColor = iconColor,
        sub = sub
    ) { anchor, offset ->
        PopupActionMenu(
            expanded = state.expend,
            onDismissRequest = state::dismiss,
            anchor = anchor,
            offset = offset,
            style = style
        ) {
            PopupMenuRadioScope(this).items()
        }
    }
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun ItemDropdownLayout(
    text: String,
    value: String,
    state: PopupState,
    enabled: Boolean,
    iconPainter: Painter?,
    iconPaddingValues: PaddingValues,
    iconColor: Color?,
    sub: String?,
    modifier: Modifier = Modifier,
    menu: @Composable (PopupMenuAnchor, DpOffset) -> Unit
) {
    val anchor = rememberPopupMenuAnchor()
    Box(
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(SaltTheme.dimens.item)
                .enabledAlpha(enabled)
                .popupMenuAnchor(anchor)
                .clickable(enabled = enabled) {
                    anchor.open(state::expend)
                }
                .innerPadding(vertical = false),
            verticalAlignment = Alignment.CenterVertically
        ) {
            iconPainter?.let {
                Image(
                    modifier = Modifier
                        .size(SaltTheme.dimens.itemIcon)
                        .padding(iconPaddingValues),
                    painter = iconPainter,
                    contentDescription = null,
                    colorFilter = iconColor?.let { ColorFilter.tint(iconColor) }
                )
                Spacer(Modifier.width(SaltTheme.dimens.subPadding))
            }

            JustifiedRow(
                startContent = {
                    Column {
                        ProvideTextStyle(
                            value = SaltTheme.textStyles.itemTitle
                        ) {
                            Text(text = text)
                        }
                        sub?.let {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = sub,
                                color = SaltTheme.colors.subText,
                                style = SaltTheme.textStyles.sub
                            )
                        }
                    }
                },
                endContent = {
                    Text(
                        text = value,
                        color = SaltTheme.colors.subText,
                        textAlign = TextAlign.End,
                        style = SaltTheme.textStyles.sub
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .innerPadding(horizontal = false),
                verticalAlignment = Alignment.CenterVertically
            )

            Spacer(Modifier.width(SaltTheme.dimens.subPadding))

            ItemPopupArrow()
        }

        val offset = if (OS.isDesktop()) DpOffset.Zero else DpOffset(16.dp, 0.dp)
        menu(anchor, offset)
    }
}

// Previously compiled dropdowns use a composable ColumnScope and dismiss themselves.
@Deprecated("Retained for binary compatibility", level = DeprecationLevel.HIDDEN)
@Stable
interface ItemDropdownScope : ColumnScope {
    /**
     * The [PopupState] that controls the menu, allowing you to dismiss it from within the content.
     */
    val state: PopupState
}

private class ItemDropdownScopeImpl(
    override val state: PopupState,
    private val columnScope: ColumnScope
) : ItemDropdownScope,
    ColumnScope by columnScope

@Deprecated("Retained for binary compatibility", level = DeprecationLevel.HIDDEN)
@UnstableSaltUiApi
@Composable
fun ItemDropdown(
    text: String,
    value: String,
    modifier: Modifier = Modifier,
    state: PopupState = rememberPopupState(),
    enabled: Boolean = true,
    iconPainter: Painter? = null,
    iconPaddingValues: PaddingValues = PaddingValues(0.dp),
    iconColor: Color? = SaltTheme.colors.text,
    sub: String? = null,
    content: @Composable ItemDropdownScope.() -> Unit
) {
    LegacyItemDropdown(
        text = text,
        value = value,
        style = PopupMenuDefaults.style(),
        modifier = modifier,
        state = state,
        enabled = enabled,
        iconPainter = iconPainter,
        iconPaddingValues = iconPaddingValues,
        iconColor = iconColor,
        sub = sub,
        content = content
    )
}

@Deprecated("Retained for binary compatibility", level = DeprecationLevel.HIDDEN)
@UnstableSaltUiApi
@Composable
fun ItemDropdown(
    text: String,
    value: String,
    style: PopupMenuStyle,
    modifier: Modifier = Modifier,
    state: PopupState = rememberPopupState(),
    enabled: Boolean = true,
    iconPainter: Painter? = null,
    iconPaddingValues: PaddingValues = PaddingValues(0.dp),
    iconColor: Color? = SaltTheme.colors.text,
    sub: String? = null,
    content: @Composable ItemDropdownScope.() -> Unit
) {
    LegacyItemDropdown(
        text = text,
        value = value,
        style = style,
        modifier = modifier,
        state = state,
        enabled = enabled,
        iconPainter = iconPainter,
        iconPaddingValues = iconPaddingValues,
        iconColor = iconColor,
        sub = sub,
        content = content
    )
}

@Deprecated("Retained for binary compatibility", level = DeprecationLevel.HIDDEN)
@UnstableSaltUiApi
@Composable
fun ItemDropdown(
    state: PopupState,
    text: String,
    value: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconPainter: Painter? = null,
    iconPaddingValues: PaddingValues = PaddingValues(0.dp),
    iconColor: Color? = SaltTheme.colors.text,
    sub: String? = null,
    content: @Composable ItemDropdownScope.() -> Unit
) {
    LegacyItemDropdown(
        text = text,
        value = value,
        modifier = modifier,
        state = state,
        enabled = enabled,
        iconPainter = iconPainter,
        iconPaddingValues = iconPaddingValues,
        iconColor = iconColor,
        sub = sub,
        content = content
    )
}

@OptIn(UnstableSaltUiApi::class)
@Composable
internal fun LegacyItemDropdown(
    text: String,
    value: String,
    state: PopupState,
    enabled: Boolean,
    iconPainter: Painter?,
    iconPaddingValues: PaddingValues,
    iconColor: Color?,
    modifier: Modifier = Modifier,
    style: PopupMenuStyle = PopupMenuDefaults.style(),
    sub: String? = null,
    content: @Composable ItemDropdownScope.() -> Unit
) {
    ItemDropdownLayout(
        text = text,
        value = value,
        modifier = modifier,
        state = state,
        enabled = enabled,
        iconPainter = iconPainter,
        iconPaddingValues = iconPaddingValues,
        iconColor = iconColor,
        sub = sub
    ) { anchor, offset ->
        PopupMenuPanel(
            expanded = state.expend,
            onDismissRequest = state::dismiss,
            modifier = Modifier,
            offset = offset,
            properties = PopupProperties(focusable = true),
            style = style,
            anchor = anchor,
            popupPositionProvider = null,
            scrollable = true,
            dropdownSlideSelection = true
        ) {
            val scope = ItemDropdownScopeImpl(state, this)
            scope.content()
        }
    }
}
