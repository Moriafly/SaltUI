/*
 * SaltUI
 * Copyright (C) 2025 Moriafly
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

@file:Suppress("unused")

package com.moriafly.salt.ui.window

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.awt.SwingWindow
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.rememberWindowState
import com.moriafly.salt.core.os.OS
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.platform.linux.LinuxSaltWindowFrame
import com.moriafly.salt.ui.platform.linux.decoration.LinuxClientShadow
import com.moriafly.salt.ui.platform.macos.MacOSSaltWindowFrame
import com.moriafly.salt.ui.platform.windows.WindowsSaltWindowFrame
import com.moriafly.salt.ui.thenIf
import com.moriafly.salt.ui.util.findSkiaLayer
import com.moriafly.salt.ui.util.hackContentPane
import com.moriafly.salt.ui.window.internal.SaltWindowEnvironment
import com.moriafly.salt.ui.window.internal.resolveForPlatform
import java.awt.Dimension
import java.awt.Window
import java.awt.event.ComponentEvent
import java.awt.event.ComponentListener
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent

/**
 * # Salt Window
 *
 * Composes platform window in the current composition. When [SaltWindow] enters the composition,
 * a new platform window will be created and receive focus. When [SaltWindow] leaves the composition,
 * the window will be disposed and closed.
 *
 * Note: On Linux, the window is always created undecorated at the AWT level so that the client
 * area extends to the whole window. When [decoration] is [WindowDecoration.SystemDefault], a
 * client-drawn shadow provides the window decoration: the window becomes transparent, the
 * content is inset by a shadow margin and rounded, and `_GTK_FRAME_EXTENTS` keeps window
 * snapping and positioning aligned with the content. If per-pixel translucency is not
 * available, or [decoration] is [WindowDecoration.Undecorated], the window stays fully
 * undecorated.
 *
 * @param properties The window appearance and adjustability. Keep the value stable between
 * compositions when nothing changed so the window decoration can skip recomposition.
 * @param onVisibleChange Called when the window becomes visible or hidden. Do **not** observe
 * `window.isVisible` inside the content:
 * ```
 * SaltWindow(
 *     // ...
 * ) {
 *     LaunchedEffect(window.isVisible) {
 *         // Do something
 *     }
 * }
 * ```
 * Report it here instead:
 * ```
 * SaltWindow(
 *     // ...,
 *     onVisibleChange = { window, visible ->
 *         // Do something
 *     }
 * ) {
 *     // ...
 * }
 * ```
 * @param onResizeEdgeChange Called when the pointer enters, moves along, or leaves a resize edge.
 * The callback receives the [WindowResizeEdge] indicating which edge the pointer is on, or
 * [WindowResizeEdge.None] if not on any resize edge.
 *
 * @see [Window]
 * @see [SwingWindow]
 * @see [SaltWindowProperties]
 */
@UnstableSaltUiApi
@Suppress("ktlint:compose:modifier-missing-check")
@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun SaltWindow(
    onCloseRequest: () -> Unit,
    state: WindowState = rememberWindowState(),
    visible: Boolean = true,
    title: String = "Untitled",
    icon: Painter? = null,
    decoration: WindowDecoration = WindowDecoration.SystemDefault,
    transparent: Boolean = false,
    resizable: Boolean = true,
    enabled: Boolean = true,
    focusable: Boolean = true,
    alwaysOnTop: Boolean = false,
    properties: SaltWindowProperties = SaltWindowProperties.default(),
    onPreviewKeyEvent: (KeyEvent) -> Boolean = { false },
    onKeyEvent: (KeyEvent) -> Boolean = { false },
    onVisibleChange: (ComposeWindow, Boolean) -> Unit = { _, _ -> },
    onResizeEdgeChange: (ComposeWindow, WindowResizeEdge) -> Unit = { _, _ -> },
    init: (ComposeWindow) -> Unit = {},
    content: @Composable FrameWindowScope.() -> Unit
) {
    require(properties.captionButtonHeight <= properties.captionBarHeight) {
        "Caption button height must be less than caption bar height"
    }

    // On Linux the window is always undecorated
    val resolvedDecoration = decoration.resolveForPlatform()

    // The client-drawn shadow on Linux requires a transparent window for the shadow area
    val resolvedTransparent = transparent ||
        (OS.isLinux() && LinuxClientShadow.shouldUseClientShadow(decoration))

    SaltWindowEnvironment {
        SwingWindow(
            onCloseRequest = onCloseRequest,
            state = state,
            visible = visible,
            title = title,
            icon = icon,
            decoration = resolvedDecoration,
            transparent = resolvedTransparent,
            resizable = resizable,
            enabled = enabled,
            focusable = focusable,
            alwaysOnTop = alwaysOnTop,
            onPreviewKeyEvent = onPreviewKeyEvent,
            onKeyEvent = onKeyEvent,
            init = { window ->
                // TODO https://youtrack.jetbrains.com/issue/CMP-5651/When-the-dialog-window-is-closed-under-the-dark-theme-a-white-flash-will-appear.
                // The background color must be set to java.awt.Color.BLACK
                // Otherwise, background anomalies such as Mica will occur under Direct3D:
                // the Mica background will not update when the window is resized.
                // The Linux client-drawn shadow replaces this with a fully transparent
                // background once the window is undecorated, see LinuxClientShadowEffect
                window.background = java.awt.Color.BLACK
                window.findSkiaLayer()?.transparency = true

                // Move to before window creation
                window.hackContentPane()

                init(window)
            }
        ) {
            val density = LocalDensity.current

            @Suppress("UNCHECKED_CAST")
            CompositionLocalProvider(
                LocalWindowState provides state,
                LocalCaptionBarHitTestRegistration provides remember(window) {
                    CaptionBarHitTestRegistration()
                },
                LocalSaltWindowProperties provides properties,
                LocalDensity provides Density(
                    density = density.density * properties.extraDisplayScale,
                    fontScale = density.fontScale * properties.extraFontScale
                )
            ) {
                val minSize = properties.minSize
                LaunchedEffect(minSize) {
                    require(minSize.width.isSpecified && minSize.height.isSpecified) {
                        "minSize.width and minSize.height must be specified"
                    }

                    // TODO https://bugs.openjdk.org/browse/JDK-8221452
                    window.minimumSize =
                        Dimension(minSize.width.value.toInt(), minSize.height.value.toInt())
                }

                val currentOnVisibleChange by rememberUpdatedState(onVisibleChange)
                DisposableEffect(window) {
                    val adapter = object : WindowAdapter(), ComponentListener {
                        override fun windowActivated(e: WindowEvent?) {
                        }

                        override fun windowDeactivated(e: WindowEvent?) {
                        }

                        override fun windowIconified(e: WindowEvent?) {
                        }

                        override fun windowDeiconified(e: WindowEvent?) {
                        }

                        override fun windowStateChanged(e: WindowEvent) {
                        }

                        override fun componentResized(e: ComponentEvent?) {
                        }

                        override fun componentMoved(e: ComponentEvent?) {
                        }

                        override fun componentShown(e: ComponentEvent?) {
                            currentOnVisibleChange(window, true)
                        }

                        override fun componentHidden(e: ComponentEvent?) {
                            currentOnVisibleChange(window, false)
                        }
                    }

                    window.addWindowListener(adapter)
                    window.addWindowStateListener(adapter)
                    window.addComponentListener(adapter)

                    onDispose {
                        window.removeWindowListener(adapter)
                        window.removeWindowStateListener(adapter)
                        window.removeComponentListener(adapter)
                    }
                }

                // AWT requires an opaque peer during exclusive fullscreen on Linux.
                val frameProperties = if (OS.isLinux() &&
                    properties.backgroundType == SaltWindowBackgroundType.BackdropBlur &&
                    state.placement == WindowPlacement.Fullscreen
                ) {
                    properties.copy(backgroundType = SaltWindowBackgroundType.None)
                } else {
                    properties
                }
                WindowBackgroundBox(
                    transparent = resolvedTransparent,
                    backgroundType = frameProperties.backgroundType
                ) {
                    when (OS.current) {
                        is OS.Windows ->
                            WindowsSaltWindowFrame(
                                resizable = resizable,
                                properties = properties,
                                onResizeEdgeChange = onResizeEdgeChange,
                                content = content
                            )

                        is OS.MacOS ->
                            MacOSSaltWindowFrame(
                                properties = properties,
                                content = content
                            )

                        is OS.Linux ->
                            LinuxSaltWindowFrame(
                                resizable = resizable,
                                decoration = decoration,
                                properties = frameProperties,
                                onResizeEdgeChange = onResizeEdgeChange,
                                content = content
                            )

                        else -> content()
                    }
                }
            }
        }
    }
}

@UnstableSaltUiApi
val LocalWindowState = staticCompositionLocalOf<WindowState> {
    error("LocalWindowState is not provided")
}

/**
 * **Note**: This behavior breaks the UDF design, as it should only allow internal access.
 */
@Suppress("RemoveExplicitTypeArguments")
internal val LocalIsHitTestInCaptionBarState =
    compositionLocalOf<MutableState<Boolean>> { mutableStateOf(false) }

@UnstableSaltUiApi
@Composable
internal fun WindowBackgroundBox(
    transparent: Boolean,
    backgroundType: SaltWindowBackgroundType,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val useSolidBackground = when (backgroundType) {
        SaltWindowBackgroundType.None -> true
        SaltWindowBackgroundType.Vibrancy -> !OS.isMacOS()
        SaltWindowBackgroundType.BackdropBlur -> !backgroundType.isSupported()
        else -> !OS.isWindows()
    }

    Box(
        modifier = modifier
            .thenIf(!transparent && useSolidBackground) {
                background(SaltTheme.colors.background)
            },
        content = content
    )
}
