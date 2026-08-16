package com.displaycast.adapter.data.display

import android.view.Display
import com.displaycast.adapter.data.model.DisplayAdapterType

/**
 * Maps a platform [Display.getType] to the wired-vs-wireless distinction this app cares about.
 *
 * [Display.TYPE_EXTERNAL] covers displays attached by a physical cable (HDMI, USB-C/DP-alt-mode,
 * a dock). [Display.TYPE_WIFI] covers a Miracast (Wi-Fi Display) screen the user has already
 * paired from system Cast settings -- third-party apps cannot initiate that pairing themselves,
 * only present content to it once it exists.
 */
object DisplayCategorizer {
    fun classify(display: Display): DisplayAdapterType = when (display.type) {
        Display.TYPE_EXTERNAL -> DisplayAdapterType.WIRED
        Display.TYPE_WIFI -> DisplayAdapterType.WIRELESS
        else -> DisplayAdapterType.UNKNOWN
    }
}
