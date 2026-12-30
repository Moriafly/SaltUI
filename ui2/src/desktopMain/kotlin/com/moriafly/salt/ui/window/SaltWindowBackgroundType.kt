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

import com.moriafly.salt.core.os.OS
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.platform.linux.decoration.LinuxClientShadow

/**
 * Window background type.
 */
@UnstableSaltUiApi
enum class SaltWindowBackgroundType {
    None,

    /**
     * Windows 11 22000+
     */
    Mica,

    /**
     * Windows 11 22621+
     */
    Acrylic,

    /**
     * Windows 11 22621+
     */
    MicaAlt,

    /**
     * Native macOS 10.14+ vibrancy backed by `NSVisualEffectView`.
     */
    Vibrancy,

    /**
     * Linux only. Draws a translucent overlay across the client area and requests backdrop blur
     * from the compositor. The overlay remains available if the compositor does not provide blur.
     */
    BackdropBlur;

    /**
     * Whether the background type is supported on the current OS.
     */
    fun isSupported(): Boolean {
        val os = OS.current
        return when (this) {
            None -> true
            Mica if os is OS.Windows -> os.windowsBuild >= OS.Windows.WINDOWS_11_21H2
            Acrylic if os is OS.Windows -> os.windowsBuild >= OS.Windows.WINDOWS_11_22H2
            MicaAlt if os is OS.Windows -> os.windowsBuild >= OS.Windows.WINDOWS_11_22H2
            Vibrancy if os is OS.MacOS -> os.supportsVibrancy()
            BackdropBlur if os is OS.Linux -> LinuxClientShadow.isTranslucencySupported
            else -> false
        }
    }
}

private fun OS.MacOS.supportsVibrancy(): Boolean {
    val components = version.split('.')
    val major = components.getOrNull(0)?.toIntOrNull() ?: return false
    val minor = components.getOrNull(1)?.toIntOrNull() ?: 0
    return major > 10 || (major == 10 && minor >= 14)
}
