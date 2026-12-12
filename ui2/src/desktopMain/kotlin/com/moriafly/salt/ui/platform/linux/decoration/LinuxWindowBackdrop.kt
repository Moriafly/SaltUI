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

package com.moriafly.salt.ui.platform.linux.decoration

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.material.GlassStyles
import com.moriafly.salt.ui.thenIf
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.glass.hazeGlass

@OptIn(UnstableSaltUiApi::class)
@Composable
internal fun Modifier.linuxWindowBackground(
    shadowMargin: Dp,
    clientShadow: Boolean,
    blurEnabled: Boolean
): Modifier = this
    .thenIf(shadowMargin > 0.dp) {
        linuxClientShadow(
            isBackgroundOpaque = !blurEnabled && SaltTheme.colors.background.alpha == 1f
        )
    }
    .thenIf(clientShadow) { clipToBounds() }
    .thenIf(clientShadow && !blurEnabled) { background(SaltTheme.colors.background) }

@OptIn(UnstableSaltUiApi::class)
@Composable
internal fun LinuxWindowBackdropOverlay(
    isDarkTheme: Boolean,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier
) {
    val tint = if (isDarkTheme) {
        GlassStyles.RegularDarkBackdrop
    } else {
        GlassStyles.RegularLightBackdrop
    }
    val style = remember(isDarkTheme, shape) {
        GlassStyles.transparent(isDarkTheme).then {
            shape(shape)
            fallbackColor(tint)
            rimHighlight(
                intensity = 0f,
                width = 0.dp,
                sides = 0f
            )
        }
    }
    // Only the translucent material is input to the shader. Window content is drawn above it.
    Spacer(
        modifier = modifier
            .hazeGlass(
                input = HazeInput.Content,
                style = style,
                expandLayerBounds = false
            )
            .background(color = tint, shape = shape)
    )
}
