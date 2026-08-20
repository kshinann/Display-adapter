package com.displaycast.adapter.data.display

import android.view.Display
import com.displaycast.adapter.data.model.DisplayAdapterType

/**
 * There is no public API to ask a [Display] how it's physically connected (the
 * `Display.getType()`/`TYPE_*` constants that would answer that are hidden system APIs, not part
 * of the public SDK). The one connection medium apps *can* legitimately detect is Wi-Fi Display
 * (Miracast): the platform surfaces it as an [android.media.MediaRouter] route whose
 * [android.media.MediaRouter.RouteInfo.getPresentationDisplay] happens to be this same [Display].
 * A plain wired HDMI/USB-C monitor never registers a route -- it only ever shows up via
 * [android.hardware.display.DisplayManager] -- so "does some route claim this display id" is
 * exactly the wired-vs-wireless signal this app needs.
 */
object DisplayCategorizer {
    fun classify(display: Display, wirelessDisplayIds: Set<Int>): DisplayAdapterType =
        if (display.displayId in wirelessDisplayIds) DisplayAdapterType.WIRELESS else DisplayAdapterType.WIRED
}
