package com.displaycast.adapter.mirror

import com.displaycast.adapter.data.model.MirrorSessionState
import com.displaycast.adapter.stream.FrameBroadcaster
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared state for the one casting session the app can have at a time.
 *
 * A process-wide singleton is the honest model here rather than a shortcut: Android permits a
 * single [android.media.projection.MediaProjection] per app, so there is genuinely only ever one
 * session. [ScreenMirrorService] drives this state; the UI only ever observes it.
 */
object MirrorSessionBus {

    private val _state = MutableStateFlow<MirrorSessionState>(MirrorSessionState.Idle)
    val state: StateFlow<MirrorSessionState> = _state.asStateFlow()

    /** Carries captured frames from the service to connected browser clients. */
    val frameBroadcaster = FrameBroadcaster()

    fun update(newState: MirrorSessionState) {
        _state.value = newState
    }
}
