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

package com.moriafly.salt.ui.platform.linux.decoration

import com.moriafly.salt.ui.platform.linux.x11.LinuxX11
import com.moriafly.salt.ui.platform.linux.x11.x11WindowManagerName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.FileTime

/**
 * KWin 6.8.0–6.8.4 interprets CSD blur rectangles relative to the frame (KDE bug 529559).
 * A surface-local region would count the shadow inset twice on these releases.
 */
internal object KWinBlurCoordinates {
    private val cachedFrameRelative = lazy { detectFrameRelative() }

    suspend fun frameRelative(): Boolean? = if (cachedFrameRelative.isInitialized()) {
        cachedFrameRelative.value
    } else {
        withContext(Dispatchers.IO) { cachedFrameRelative.value }
    }

    private fun detectFrameRelative(): Boolean? {
        val waylandDisplay = System.getenv("WAYLAND_DISPLAY") ?: return null
        val runtimeDirectory = System.getenv("XDG_RUNTIME_DIR") ?: return null
        val displayName = System.getenv("DISPLAY").orEmpty()
        if (!displayName.startsWith(":") && !displayName.startsWith("unix:")) {
            return null
        }
        val x11 = try {
            LinuxX11.INSTANCE
        } catch (_: LinkageError) {
            return null
        }
        val display = x11.XOpenDisplay(null) ?: return null
        try {
            if (x11WindowManagerName(display, x11.XDefaultRootWindow(display)) != "kwin") {
                return null
            }
        } finally {
            x11.XCloseDisplay(display)
        }
        // Steam Runtime exposes the host's libraries under /run/host.
        val host = Path.of("/run/host/usr").takeIf { Files.isDirectory(it) } ?: Path.of("/usr")
        val architecture = when (val arch = System.getProperty("os.arch")) {
            "amd64" -> "x86_64"
            else -> arch
        }
        val socket = Path.of(runtimeDirectory).resolve(waylandDisplay)
        val directories = listOf("lib/$architecture-linux-gnu", "lib64", "lib")
        return try {
            val library = directories.map { host.resolve(it).resolve("libkwin.so.6") }
                .firstOrNull(Files::isSymbolicLink) ?: return null
            val target = Files.readSymbolicLink(library)
            // After a package update the installed library may belong to the next session.
            // Keep the aligned whole-window hint until a new compositor owns the socket.
            val sessionTime = Files.getAttribute(socket, "unix:ctime") as FileTime
            val linkTime = Files.getAttribute(
                library,
                "unix:ctime",
                LinkOption.NOFOLLOW_LINKS
            ) as FileTime
            val fileTime = Files.getAttribute(library, "unix:ctime") as FileTime
            if (linkTime > sessionTime || fileTime > sessionTime) {
                return null
            }
            val version = Regex("""libkwin\.so\.6\.(\d+)\.(\d+)""")
                .matchEntire(target.fileName.toString()) ?: return null
            val minor = version.groupValues[1].toIntOrNull() ?: return null
            val patch = version.groupValues[2].toIntOrNull() ?: return null
            (minor == 7 && patch == 6) || (minor == 8 && patch <= 4)
        } catch (_: IOException) {
            null
        }
    }
}
