// Copyright 2025, Christopher Banes and the Haze project contributors
// SPDX-License-Identifier: Apache-2.0
// Adapted by SaltUI from Haze Glass 2.2.0.

package com.moriafly.salt.ui.internal.glass

import androidx.compose.ui.graphics.drawscope.DrawScope

internal actual fun isRuntimeShaderGlassSupported(): Boolean = true

internal actual fun DrawScope.isGlassHardwareCanvas(): Boolean = true
