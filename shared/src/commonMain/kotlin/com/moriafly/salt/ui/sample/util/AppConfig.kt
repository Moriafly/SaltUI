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

package com.moriafly.salt.ui.sample.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.material.GlassEffect
import com.moriafly.salt.ui.screen.BasicScreenStyle

@OptIn(UnstableSaltUiApi::class)
object AppConfig {
    var isDarkTheme by mutableStateOf(false)
    internal var glassStyle by mutableStateOf(GlassStyle.Regular)
    var titleBarBackdropType by mutableStateOf(BasicScreenStyle.TitleBarBackdropType.default())
    var windowBackground by mutableStateOf(WindowBackground.Default)
    var supportedWindowBackgrounds: List<WindowBackground> = emptyList()

    internal enum class GlassStyle(
        val effect: GlassEffect
    ) {
        Solid(GlassEffect.Solid()),
        Blur(GlassEffect.Blur),
        Regular(GlassEffect.Regular()),
        Transparent(GlassEffect.Transparent)
    }

    enum class WindowBackground(
        val label: String
    ) {
        Default("Default"),
        Acrylic("Acrylic"),
        Mica("Mica"),
        MicaAlt("Mica Alt")
    }
}
