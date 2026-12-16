// Copyright 2026, Christopher Banes and the Haze project contributors
// SPDX-License-Identifier: Apache-2.0
// Adapted by SaltUI from Haze Glass 2.2.0.

@file:OptIn(InternalHazeApi::class)

package com.moriafly.salt.ui.internal.glass

import dev.chrisbanes.haze.HazeEffectLifecycleScope
import dev.chrisbanes.haze.InternalHazeApi

/** Reads the appearance supplied by the current platform host during the observed node update. */
internal expect fun readPlatformGlassSystemAppearance(
    scope: HazeEffectLifecycleScope
): GlassSystemAppearance
