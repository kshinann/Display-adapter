package com.displaycast.adapter.mirror

import com.displaycast.adapter.data.model.MirrorSessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Bridges mirroring state from [ScreenMirrorService] (which owns the MediaProjection/Presentation
 * lifecycle) back to the UI layer, which only ever observes -- it never touches the service's
 * internals directly.
 */
object MirrorSessionBus {
    private val _state = MutableStateFlow<MirrorSessionState>(MirrorSessionState.Idle)
    val state: StateFlow<MirrorSessionState> = _state.asStateFlow()

    fun update(newState: MirrorSessionState) {
        _state.value = newState
    }
}
