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

@file:Suppress("unused")

package com.moriafly.salt.ui.platform.linux.x11

import com.moriafly.salt.core.os.OS
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.unix.X11
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.NativeLongByReference
import com.sun.jna.ptr.PointerByReference
import java.awt.Toolkit

/**
 * Shared Xlib binding, extending JNA with the functions used by Linux window and input support.
 */
@Suppress("ktlint:standard:function-naming", "FunctionName")
internal interface LinuxX11 : X11 {
    // XInternAtom needs the X11 Bool value 1 for an existing-only lookup; JNA maps true to -1.
    fun XInternAtom(
        display: X11.Display,
        name: String,
        onlyIfExists: Int
    ): X11.Atom?

    fun XGetSelectionOwner(
        display: X11.Display,
        selection: X11.Atom
    ): X11.Window?

    fun XListProperties(
        display: X11.Display,
        window: X11.Window,
        count: IntByReference
    ): Pointer?

    fun XUngrabPointer(
        display: X11.Display,
        time: NativeLong
    ): Int

    fun XFreeCursor(
        display: X11.Display,
        cursor: NativeLong
    ): Int

    fun XConnectionNumber(
        display: X11.Display
    ): Int

    fun XGetEventData(
        display: X11.Display,
        cookie: EventCookie
    ): Int

    fun XFreeEventData(
        display: X11.Display,
        cookie: EventCookie
    )

    @Structure.FieldOrder(
        "type",
        "serial",
        "sendEvent",
        "display",
        "extension",
        "eventType",
        "cookie",
        "data"
    )
    class EventCookie(
        pointer: Pointer
    ) : Structure(pointer) {
        @JvmField
        var type: Int = 0

        @JvmField
        var serial: NativeLong = NativeLong()

        @JvmField
        var sendEvent: Int = 0

        @JvmField
        var display: Pointer? = null

        @JvmField
        var extension: Int = 0

        @JvmField
        var eventType: Int = 0

        @JvmField
        var cookie: Int = 0

        @JvmField
        var data: Pointer? = null

        init {
            read()
        }
    }

    companion object {
        const val BLUR_BEHIND_REGION = "_KDE_NET_WM_BLUR_BEHIND_REGION"

        val INSTANCE: LinuxX11 = Native.load("X11", LinuxX11::class.java)
    }
}

internal val usesX11Toolkit: Boolean
    get() = Toolkit.getDefaultToolkit().javaClass.name == "sun.awt.X11.XToolkit"

/**
 * Whether the current Linux X11 compositor advertises blur behind windows. A compositor can
 * also apply blur through its own window rules without advertising this property.
 */
@UnstableSaltUiApi
fun isX11BlurBehindAdvertised(): Boolean {
    if (!OS.isLinux() || !usesX11Toolkit) {
        return false
    }
    val x11 = try {
        LinuxX11.INSTANCE
    } catch (_: LinkageError) {
        return false
    }
    val display = x11.XOpenDisplay(null) ?: return false
    try {
        val screen = x11.XDefaultScreen(display)
        val selection = x11.XInternAtom(display, "_NET_WM_CM_S$screen", onlyIfExists = 1)
            ?: return false
        if (x11.XGetSelectionOwner(display, selection) == null) {
            return false
        }
        val blur = x11.XInternAtom(display, LinuxX11.BLUR_BEHIND_REGION, onlyIfExists = 1)
            ?: return false
        val count = IntByReference()
        val properties = x11.XListProperties(display, x11.XDefaultRootWindow(display), count)
            ?: return false
        try {
            return (0 until count.value).any { index ->
                properties.getNativeLong(index.toLong() * NativeLong.SIZE).toLong() == blur.toLong()
            }
        } finally {
            x11.XFree(properties)
        }
    } finally {
        x11.XCloseDisplay(display)
    }
}

internal fun x11WindowManagerName(
    display: X11.Display,
    root: X11.Window
): String? {
    val x11 = LinuxX11.INSTANCE
    val wm = readX11Property(
        display,
        root,
        "_NET_SUPPORTING_WM_CHECK",
        X11.XA_WINDOW,
        32
    ) { data, count ->
        if (count == 1) data.getNativeLong(0).toLong() else null
    } ?: return null

    val utf8 = x11.XInternAtom(display, "UTF8_STRING", false)
    return readX11Property(
        display,
        X11.Window(wm),
        "_NET_WM_NAME",
        utf8,
        8
    ) { data, count ->
        String(data.getByteArray(0, count), Charsets.UTF_8).lowercase()
    }
}

internal fun <T> readX11Property(
    display: X11.Display,
    window: X11.Window,
    name: String,
    expectedType: X11.Atom,
    expectedFormat: Int,
    read: (Pointer, Int) -> T
): T? {
    val x11 = LinuxX11.INSTANCE
    val type = X11.AtomByReference()
    val format = IntByReference()
    val count = NativeLongByReference()
    val remaining = NativeLongByReference()
    val data = PointerByReference()
    val result = x11.XGetWindowProperty(
        display,
        window,
        x11.XInternAtom(display, name, false),
        NativeLong(0),
        NativeLong(4096),
        false,
        expectedType,
        type,
        format,
        count,
        remaining,
        data
    )

    try {
        if (result != X11.Success || type.value != expectedType ||
            format.value != expectedFormat || remaining.value.toLong() != 0L
        ) {
            return null
        }
        return data.value?.let { read(it, count.value.toInt()) }
    } finally {
        data.value?.let { x11.XFree(it) }
    }
}
