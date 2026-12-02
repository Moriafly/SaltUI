/*
 * SaltUI
 * Copyright (C) 2025 Moriafly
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

package com.moriafly.salt.ui.sample.ui.theme

import androidx.compose.runtime.Composable
import com.moriafly.salt.ui.SaltConfigs
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.sample.util.AppConfig
import com.moriafly.salt.ui.screen.BasicScreenStyle

@OptIn(UnstableSaltUiApi::class)
@Composable
fun AppTheme(
    isDarkTheme: Boolean = AppConfig.isDarkTheme,
    content: @Composable () -> Unit
) {
    SaltTheme(
        configs = SaltConfigs.default(
            isDarkTheme = isDarkTheme
        ),
        basicScreenStyle = BasicScreenStyle.default(
            titleBarBackdropType = AppConfig.titleBarBackdropType
        ),
        glassEffect = AppConfig.glassStyle.effect,
        content = content
    )
}
