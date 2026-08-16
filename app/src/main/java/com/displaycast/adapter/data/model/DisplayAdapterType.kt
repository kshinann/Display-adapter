package com.displaycast.adapter.data.model

/** How a target [android.view.Display] is physically connected to this phone. */
enum class DisplayAdapterType {
    /** Connected by a physical cable: HDMI, USB-C/DisplayPort-alt-mode, or a dock. */
    WIRED,

    /** Connected over Wi-Fi Direct (Miracast) after pairing in system Cast settings. */
    WIRELESS,

    /** Present but not a case we distinguish (e.g. an overlay/virtual display). */
    UNKNOWN,
}
