package com.displaycast.adapter.data.model

/** Lifecycle of the current casting session, if any. Only one can be active at a time. */
sealed interface MirrorSessionState {

    data object Idle : MirrorSessionState

    /** Screen-capture consent has been asked for, but the user hasn't answered yet. */
    data object Requesting : MirrorSessionState

    /** Mirroring onto an external display the OS has already connected (HDMI/USB-C or Miracast). */
    data class MirroringToDisplay(val target: DisplayAdapterDevice) : MirrorSessionState

    /** Serving the screen over the local network; [url] is what a PC or TV browser should open. */
    data class StreamingToBrowser(val url: String) : MirrorSessionState

    data class Error(val message: String) : MirrorSessionState
}
