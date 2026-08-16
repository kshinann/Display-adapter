package com.displaycast.adapter.data.model

/** Lifecycle of the current screen-mirroring session, if any. */
sealed interface MirrorSessionState {
    data object Idle : MirrorSessionState
    data class Requesting(val target: DisplayAdapterDevice) : MirrorSessionState
    data class Mirroring(val target: DisplayAdapterDevice) : MirrorSessionState
    data class Error(val message: String) : MirrorSessionState
}
