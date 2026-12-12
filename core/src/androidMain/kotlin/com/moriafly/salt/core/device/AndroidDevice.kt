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

import com.moriafly.salt.core.UnstableSaltCoreApi

/**
 * The product brand and installed ROM of an Android device.
 *
 * @property brand The product brand, or [AndroidBrand.Unknown] if unrecognized.
 * @property rom The installed ROM, or [AndroidRom.Unknown] if unrecognized.
 */
@UnstableSaltCoreApi
data class AndroidDevice(
    val brand: AndroidBrand,
    val rom: AndroidRom
) {
    companion object {
        /**
         * Reads the device brand on first access and caches the result.
         * The ROM remains [AndroidRom.Unknown] until it can be identified reliably.
         */
        val current: AndroidDevice by lazy {
            AndroidDevice(
                brand = AndroidBrand.detect(),
                rom = AndroidRom.Unknown
            )
        }
    }
}
