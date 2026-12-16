// Copyright 2026, Christopher Banes and the Haze project contributors
// SPDX-License-Identifier: Apache-2.0
// Adapted by SaltUI from Haze Glass 2.2.0.

package com.moriafly.salt.ui.internal.glass

import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.layer.GraphicsLayer

internal class RetainedGlassGroupAlphaLayer {
    var layer: GraphicsLayer? = null
        private set

    /** The context that created [layer], which alone can release it. */
    private var owner: GraphicsContext? = null

    val isAvailable: Boolean get() = layer?.isReleased == false

    fun prepare(required: Boolean, graphicsContext: GraphicsContext) {
        if (required) {
            if (layer?.isReleased != false) {
                layer = graphicsContext.createGraphicsLayer()
                owner = graphicsContext
            }
        } else {
            release(graphicsContext)
        }
    }

    fun release(graphicsContext: GraphicsContext?) {
        releaseLayer(layer, owner ?: graphicsContext)
        layer = null
        owner = null
    }
}

internal fun requiresGlassGroupAlpha(alpha: Float): Boolean = alpha > 0f && alpha < 1f
