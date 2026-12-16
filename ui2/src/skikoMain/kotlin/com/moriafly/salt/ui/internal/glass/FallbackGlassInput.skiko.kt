// Copyright 2026, Christopher Banes and the Haze project contributors
// SPDX-License-Identifier: Apache-2.0
// Adapted by SaltUI from Haze Glass 2.2.0.

@file:OptIn(dev.chrisbanes.haze.InternalHazeApi::class)

package com.moriafly.salt.ui.internal.glass

import androidx.compose.ui.graphics.drawscope.DrawScope
import dev.chrisbanes.haze.PlatformRenderEffect

internal actual fun DrawScope.supportsFallbackGlassBlur(): Boolean = false

internal actual fun createFallbackGlassInputEffect(
    style: ResolvedGlassStyle
): PlatformRenderEffect? = null
