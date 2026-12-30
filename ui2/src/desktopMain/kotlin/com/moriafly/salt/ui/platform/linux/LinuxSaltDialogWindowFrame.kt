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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeDialog
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowScope
import androidx.compose.ui.window.WindowDecoration
import com.moriafly.salt.ui.ChangeSaltThemeIsDark
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.platform.linux.decoration.LinuxCaptionButtonClose
import com.moriafly.salt.ui.platform.linux.decoration.LinuxCaptionButtonWidth
import com.moriafly.salt.ui.platform.linux.decoration.LinuxClientShadow
import com.moriafly.salt.ui.platform.linux.decoration.LinuxClientShadowEffect
import com.moriafly.salt.ui.platform.linux.decoration.LinuxWindowBackdropOverlay
import com.moriafly.salt.ui.platform.linux.decoration.linuxWindowBackground
import com.moriafly.salt.ui.platform.linux.input.LinuxWindowGestures
import com.moriafly.salt.ui.platform.linux.input.LinuxWindowInputEffect
import com.moriafly.salt.ui.platform.linux.input.LocalLinuxWindowGestures
import com.moriafly.salt.ui.platform.linux.window.LinuxCaptionBarHitTest
import com.moriafly.salt.ui.platform.linux.window.LinuxWindowGestureEffects
import com.moriafly.salt.ui.platform.linux.window.LocalLinuxCaptionBarHitTest
import com.moriafly.salt.ui.platform.linux.window.UndecoratedWindowResizer
import com.moriafly.salt.ui.thenIf
import com.moriafly.salt.ui.window.CaptionButtonsAlign
import com.moriafly.salt.ui.window.LocalIsHitTestInCaptionBarState
import com.moriafly.salt.ui.window.LocalSaltWindowInfo
import com.moriafly.salt.ui.window.SaltWindowInfo
import com.moriafly.salt.ui.window.SaltWindowProperties
import com.moriafly.salt.ui.window.WindowResizeEdge
import com.moriafly.salt.ui.window.internal.LocalSaltWindowContentDecoration
import com.moriafly.salt.ui.window.internal.SaltWindowContentDecoration
import java.awt.event.WindowEvent

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@UnstableSaltUiApi
@Composable
internal fun DialogWindowScope.LinuxSaltDialogWindowFrame(
    resizable: Boolean,
    decoration: WindowDecoration,
    properties: SaltWindowProperties,
    onResizeEdgeChange: (ComposeDialog, WindowResizeEdge) -> Unit,
    content: @Composable DialogWindowScope.() -> Unit
) {
    val isHitTestInCaptionBar = remember { mutableStateOf(false) }
    val captionBarHitTest = remember { LinuxCaptionBarHitTest() }

    val currentOnResizeEdgeChange by rememberUpdatedState(onResizeEdgeChange)
    val undecoratedWindowResizer = remember {
        UndecoratedWindowResizer(
            onResizeEdgeChange = { edge ->
                currentOnResizeEdgeChange(window, edge)
            }
        )
    }

    val clientShadow = LinuxClientShadow.shouldUseClientShadow(decoration)
    // Dialogs are never maximized, so the shadow margin is constant
    val shadowMargin = if (clientShadow) LinuxClientShadow.margin else 0.dp

    val cornerRadius = if (shadowMargin > 0.dp) LinuxClientShadow.cornerRadius else 0.dp
    val styler = rememberLinuxSaltWindowStyler(
        window = window,
        backgroundType = properties.backgroundType,
        clientShadow = clientShadow
    )
    var contentSize by remember(styler) { mutableStateOf(IntSize.Zero) }
    if (styler != null) {
        val density = LocalDensity.current
        val margin = with(density) { shadowMargin.roundToPx() }
        val radius = with(density) { cornerRadius.toPx() }
        LaunchedEffect(styler, contentSize, margin, radius) {
            styler.updateBackground(contentSize, margin, radius)
        }
    }

    val windowGestures = remember(window) {
        LinuxWindowGestures(
            window = window,
            caption = captionBarHitTest,
            resizer = undecoratedWindowResizer,
            captionHovered = isHitTestInCaptionBar,
            effects = LinuxWindowGestureEffects(window, undecoratedWindowResizer)
        )
    }

    CompositionLocalProvider(
        LocalSaltWindowInfo provides SaltWindowInfo(
            captionBarHeight = properties.captionBarHeight,
            captionButtonsAlign = CaptionButtonsAlign.End,
            captionButtonsFullWidth = LinuxCaptionButtonWidth
        ),
        LocalSaltWindowContentDecoration provides SaltWindowContentDecoration(
            inset = shadowMargin,
            cornerRadius = cornerRadius
        ),
        LocalLinuxCaptionBarHitTest provides captionBarHitTest,
        LocalLinuxWindowGestures provides windowGestures,
        LocalIsHitTestInCaptionBarState provides isHitTestInCaptionBar
    ) {
        LinuxWindowInputEffect(
            window = window,
            gestures = windowGestures,
            moveable = properties.moveable,
            resizable = resizable
        )

        LaunchedEffect(decoration) {
            undecoratedWindowResizer.resizerThickness =
                if (decoration == WindowDecoration.SystemDefault) {
                    4.dp
                } else {
                    window.undecoratedResizerThickness
                }
            window.undecoratedResizerThickness = 0.dp
        }

        if (clientShadow) {
            LinuxClientShadowEffect(
                window = window,
                margin = shadowMargin
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(shadowMargin)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .linuxWindowBackground(
                        shadowMargin = shadowMargin,
                        clientShadow = clientShadow,
                        blurEnabled = styler != null
                    )
                    .thenIf(styler != null) { onSizeChanged { contentSize = it } }
            ) {
                if (styler != null) {
                    LinuxWindowBackdropOverlay(
                        isDarkTheme = properties.backgroundIsDarkTheme,
                        shape = RoundedCornerShape(cornerRadius),
                        modifier = Modifier
                            .matchParentSize()
                    )
                }
                content()

                ChangeSaltThemeIsDark(
                    isDarkTheme = properties.captionButtonIsDarkTheme
                ) {
                    if (properties.captionButtonsVisible) {
                        DisposableEffect(captionBarHitTest) {
                            onDispose { captionBarHitTest.buttonsBounds = Rect.Zero }
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .onGloballyPositioned {
                                    captionBarHitTest.buttonsBounds = it.boundsInWindow()
                                }
                        ) {
                            LinuxCaptionButtonClose(
                                onClick = {
                                    window.dispatchEvent(
                                        WindowEvent(window, WindowEvent.WINDOW_CLOSING)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            undecoratedWindowResizer.Content(
                modifier = Modifier.layoutId("UndecoratedWindowResizer")
            )
        }
    }
}
