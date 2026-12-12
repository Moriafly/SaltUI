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

@file:OptIn(UnstableSaltAdaptiveWindowApi::class)

package com.moriafly.salt.adaptive.window

internal object VivoDeviceFormFactor {
    private const val DEVICE_INFO_CLASS = "android.util.FtDeviceInfo"
    private const val GET_DEVICE_TYPE_METHOD = "getDeviceType"

    val current: DeviceFormFactor? =
        when (readDeviceType()) {
            "phone" -> DeviceFormFactor.Phone
            "tablet" -> DeviceFormFactor.Tablet
            "foldable" -> DeviceFormFactor.Foldable
            else -> null
        }

    // Custom ROMs on vivo and iQOO devices may not provide this API.
    // https://dev.vivo.com.cn/documentCenter/doc/616#s-jkg9vnt6
    private fun readDeviceType(): String? =
        try {
            val deviceInfo = Class.forName(DEVICE_INFO_CLASS)
            val getDeviceType = deviceInfo.getMethod(GET_DEVICE_TYPE_METHOD)
            getDeviceType.invoke(deviceInfo) as? String
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            null
        }
}
