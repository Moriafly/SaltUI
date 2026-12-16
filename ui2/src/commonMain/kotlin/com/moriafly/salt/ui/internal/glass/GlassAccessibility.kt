// Copyright 2026, Christopher Banes and the Haze project contributors
// SPDX-License-Identifier: Apache-2.0
// Adapted by SaltUI from Haze Glass 2.2.0.

@file:OptIn(InternalHazeApi::class)

package com.moriafly.salt.ui.internal.glass

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import dev.chrisbanes.haze.InternalHazeApi

/**
 * Semantic accessibility preferences that change how Glass separates itself from its content.
 *
 * Haze deliberately does not read platform accessibility services from common code. Hosts map
 * their platform settings to this value and provide it to the subtree that renders Glass.
 */
@Immutable
internal data class GlassAccessibilitySettings(
    /**
     * Makes Glass materials more opaque by fully diffusing a stronger blur, so content behind them
     * is less legible. Fallback rendering uses an opaque base that follows the system appearance
     * supplied by the Compose host, not `MaterialTheme` or other in-app theme state. Set
     * [reducedTransparencyFallbackColor] to match an in-app theme.
     */
    val reduceTransparency: Boolean = false,
    /**
     * Enforces minimum tone contrast and edge separation. Tone contrast applies only to full
     * rendering; fallback rendering omits color adjustments, so it gets the stronger edge alone.
     */
    val increaseContrast: Boolean = false,
    /** Enforces a visible edge without changing tone contrast. */
    val showBorders: Boolean = false,
    /**
     * Opaque base for reduced-transparency fallback, or null for white in light and black in dark
     * host appearance. Set it when the app theme differs from the host appearance. `Color.Unspecified`
     * is rejected, not treated as null: pass null to select the default.
     */
    val reducedTransparencyFallbackColor: Color? = null,
) {
    init {
        require(
            reducedTransparencyFallbackColor == null ||
                (
                    reducedTransparencyFallbackColor.isSpecified &&
                        reducedTransparencyFallbackColor.alpha == 1f
                ),
        ) {
            "reducedTransparencyFallbackColor must be specified and opaque"
        }
    }
}

/** Accessibility preferences inherited by Glass nodes in this composition subtree. */
internal val LocalGlassAccessibilitySettings = compositionLocalOf { GlassAccessibilitySettings() }
