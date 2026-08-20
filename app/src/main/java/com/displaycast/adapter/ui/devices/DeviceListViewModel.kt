package com.displaycast.adapter.ui.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.displaycast.adapter.data.model.DisplayAdapterDevice
import com.displaycast.adapter.data.model.MirrorSessionState
import com.displaycast.adapter.data.repository.DisplayAdapterRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class DeviceListViewModel(
    private val repository: DisplayAdapterRepository,
    val sessionState: StateFlow<MirrorSessionState>,
) : ViewModel() {

    val devices: StateFlow<List<DisplayAdapterDevice>> = repository.observeDevices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun wirelessPairingIntent() = repository.wirelessPairingSettingsIntent()
}
