// Copyright 2025, Christopher Banes and the Haze project contributors
// SPDX-License-Identifier: Apache-2.0
// Adapted by SaltUI from Haze Glass 2.2.0.

package com.moriafly.salt.ui.internal.glass

/**
 * Controls the quality and appearance of chromatic aberration (color dispersion)
 * at the refraction edges.
 *
 * Future minor releases may add entries. Keep an `else` branch when you match exhaustively with `when`.
 */
internal enum class ChromaticAberrationMode {
    /**
     * Three-sample split: red shifted forward, green centered, blue shifted backward.
     * Fast and suitable for most use cases.
     */
    Simple,

    /**
     * Seven-sample spectral decomposition with position-dependent intensity.
     * More physically realistic but significantly more expensive.
     */
    Full,
}
