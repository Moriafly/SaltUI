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

package com.moriafly.salt.ui.popup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.takeOrElse
import com.moriafly.salt.core.os.OS
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.internal.glass.GlassDefaults
import com.moriafly.salt.ui.material.GlassEffect
import com.moriafly.salt.ui.material.GlassStyles
import com.moriafly.salt.ui.material.LocalGlassEffect

/**
 * Appearance shared by a menu and its submenus.
 *
 * [glassEffect] selects how the menu draws over its backdrop.
 * [containerColor] fills solid menus and provides the fallback without a sampled backdrop.
 * [tintColor] colors the sampled backdrop. Use its alpha to control the tint strength.
 * [borderColor] draws the outline. Use [Color.Transparent] to hide it.
 * [backdropColor] is composited behind the sampled backdrop, including its alpha.
 */
@Immutable
@UnstableSaltUiApi
data class PopupMenuStyle(
    val glassEffect: GlassEffect,
    val containerColor: Color,
    val tintColor: Color,
    val borderColor: Color,
    val backdropColor: Color
)

@UnstableSaltUiApi
object PopupMenuDefaults {
    /**
     * Resolves a menu style using [LocalGlassEffect] by default. Solid uses its theme color and
     * Transparent uses a clear container and backdrop. Regular combines menu-specific colors with
     * any custom tint or backdrop colors from the effect. Explicit style colors take precedence.
     */
    @Composable
    @ReadOnlyComposable
    fun style(
        glassEffect: GlassEffect = LocalGlassEffect.current,
        containerColor: Color = defaultContainerColor(glassEffect),
        tintColor: Color = defaultTintColor(
            glassEffect = glassEffect,
            containerColor = containerColor
        ),
        borderColor: Color = when {
            SaltTheme.configs.isDarkTheme -> Color.White.copy(alpha = 0.16f)
            glassEffect is GlassEffect.Regular -> Color.Transparent
            else -> SaltTheme.colors.stroke
        },
        backdropColor: Color = defaultBackdropColor(
            glassEffect = glassEffect,
            containerColor = containerColor,
            tintColor = tintColor
        )
    ): PopupMenuStyle = PopupMenuStyle(
        glassEffect = glassEffect,
        containerColor = containerColor,
        tintColor = tintColor,
        borderColor = borderColor,
        backdropColor = backdropColor
    )

    @Composable
    @ReadOnlyComposable
    internal fun defaultContainerColor(glassEffect: GlassEffect): Color = when (glassEffect) {
        is GlassEffect.Solid -> if (SaltTheme.configs.isDarkTheme) {
            glassEffect.darkColor
        } else {
            glassEffect.lightColor
        }
        GlassEffect.Transparent -> Color.Transparent
        else -> SaltTheme.colors.popup
    }

    @Composable
    @ReadOnlyComposable
    private fun defaultTintColor(
        glassEffect: GlassEffect,
        containerColor: Color
    ): Color {
        if (glassEffect == GlassEffect.Transparent) {
            return Color.Transparent
        }
        val isDarkTheme = SaltTheme.configs.isDarkTheme
        if (glassEffect is GlassEffect.Regular) {
            val tint = if (isDarkTheme) glassEffect.darkTint else glassEffect.lightTint
            val defaultTint = if (isDarkTheme) {
                GlassStyles.RegularDarkTint
            } else {
                GlassStyles.RegularLightTint
            }
            if (tint != defaultTint) {
                return tint
            }
        }
        val maxTintAlpha = when {
            isDarkTheme -> 0.78f
            glassEffect is GlassEffect.Regular &&
                OS.isDesktop() &&
                containerColor == Color.White -> 0.10f
            else -> 0.60f
        }
        val tint = containerColor.withMaxAlpha(maxTintAlpha)
        val preferredAlpha = 0.10f
        if (!isDarkTheme || glassEffect !is GlassEffect.Regular || tint.alpha <= preferredAlpha) {
            return tint
        }

        val backgroundColor = SaltTheme.colors.background
        if (!backgroundColor.isSpecified) {
            return tint
        }

        val page = backgroundColor.convert(tint.colorSpace)
        val contrast = 1f + GlassStyles.DARK_CONTRAST

        fun shaded(channel: Float): Float =
            ((channel - 0.5f) * contrast + 0.5f).coerceIn(0f, 1f)

        // Use the previous composite on the theme page as the reference tone.
        val target = tint.compositeOver(
            page.copy(
                red = shaded(page.red),
                green = shaded(page.green),
                blue = shaded(page.blue),
                alpha = 1f
            )
        )

        // Use enough opacity to represent the target with an in-gamut tint.
        fun minimumAlpha(pageChannel: Float, targetChannel: Float): Float = when {
            targetChannel > pageChannel -> (targetChannel - pageChannel) / (1f - pageChannel)
            targetChannel < pageChannel -> (pageChannel - targetChannel) / pageChannel
            else -> 0f
        }

        val alpha = maxOf(
            preferredAlpha,
            minimumAlpha(page.red, target.red),
            minimumAlpha(page.green, target.green),
            minimumAlpha(page.blue, target.blue)
        ).coerceAtMost(1f)

        fun tintChannel(pageChannel: Float, targetChannel: Float): Float =
            (pageChannel + (targetChannel - pageChannel) / alpha).coerceIn(0f, 1f)

        return page.copy(
            red = tintChannel(page.red, target.red),
            green = tintChannel(page.green, target.green),
            blue = tintChannel(page.blue, target.blue),
            alpha = alpha
        )
    }

    @Composable
    @ReadOnlyComposable
    private fun defaultBackdropColor(
        glassEffect: GlassEffect,
        containerColor: Color,
        tintColor: Color
    ): Color {
        if (glassEffect == GlassEffect.Transparent) {
            return Color.Transparent
        }
        val isDarkTheme = SaltTheme.configs.isDarkTheme
        if (glassEffect !is GlassEffect.Regular) {
            return containerColor.withMaxAlpha(if (isDarkTheme) 0.34f else 0.26f)
        }

        val color = if (isDarkTheme) glassEffect.darkColor else glassEffect.lightColor
        val defaultColor = if (isDarkTheme) {
            GlassStyles.RegularDarkBackdrop
        } else {
            GlassStyles.RegularLightBackdrop
        }
        if (color != defaultColor) {
            return color
        }
        val tint = tintColor.takeOrElse { Color.Transparent }
        return if (isDarkTheme) {
            tint
        } else {
            tint.compositeOver(Color.White.copy(alpha = GlassDefaults.whitePoint))
        }
    }
}

private fun Color.withMaxAlpha(maxAlpha: Float): Color =
    if (isSpecified) copy(alpha = minOf(alpha, maxAlpha)) else Color.Transparent
