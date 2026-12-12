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

package com.moriafly.salt.core.device

import android.os.Build
import com.moriafly.salt.core.UnstableSaltCoreApi

/**
 * The consumer-facing brand reported by [Build.BRAND].
 * A device marketed as iQOO can still report [Vivo].
 */
@UnstableSaltCoreApi
enum class AndroidBrand {
    Vivo,
    IQOO,
    Unknown;

    internal companion object {
        private const val VIVO_NAME = "vivo"
        private const val IQOO_NAME = "iQOO"

        fun detect(): AndroidBrand {
            val brand = Build.BRAND
            return when {
                brand.equals(VIVO_NAME, ignoreCase = true) -> Vivo
                brand.equals(IQOO_NAME, ignoreCase = true) -> IQOO
                else -> Unknown
            }
        }
    }
}
