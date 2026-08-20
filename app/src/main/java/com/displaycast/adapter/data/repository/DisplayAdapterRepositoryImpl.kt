package com.displaycast.adapter.data.repository

import android.content.Intent
import android.provider.Settings
import com.displaycast.adapter.data.display.DisplayAdapterDataSource
import com.displaycast.adapter.data.model.DisplayAdapterDevice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DisplayAdapterRepositoryImpl(
    private val dataSource: DisplayAdapterDataSource,
) : DisplayAdapterRepository {

    override fun observeDevices(): Flow<List<DisplayAdapterDevice>> =
        dataSource.devicesFlow().map { devices ->
            devices.sortedWith(compareBy({ it.type }, { it.name }))
        }

    override fun findDevice(displayId: Int): DisplayAdapterDevice? =
        dataSource.findDevice(displayId)

    override fun wirelessPairingSettingsIntent(): Intent =
        Intent(Settings.ACTION_CAST_SETTINGS)
}
