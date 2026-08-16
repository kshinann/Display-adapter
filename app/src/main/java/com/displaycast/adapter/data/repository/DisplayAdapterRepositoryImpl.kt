package com.displaycast.adapter.data.repository

import android.content.Intent
import android.provider.Settings
import android.view.Display
import com.displaycast.adapter.data.display.DisplayAdapterDataSource
import com.displaycast.adapter.data.display.DisplayCategorizer
import com.displaycast.adapter.data.model.DisplayAdapterDevice
import com.displaycast.adapter.data.model.DisplayAdapterType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DisplayAdapterRepositoryImpl(
    private val dataSource: DisplayAdapterDataSource,
) : DisplayAdapterRepository {

    override fun observeDevices(): Flow<List<DisplayAdapterDevice>> =
        dataSource.presentationDisplaysFlow().map { displays ->
            displays
                .map { it.toDisplayAdapterDevice() }
                .filter { it.type != DisplayAdapterType.UNKNOWN }
                .sortedWith(compareBy({ it.type }, { it.name }))
        }

    override fun findDevice(displayId: Int): DisplayAdapterDevice? =
        dataSource.findDisplay(displayId)?.toDisplayAdapterDevice()

    override fun wirelessPairingSettingsIntent(): Intent =
        Intent(Settings.ACTION_CAST_SETTINGS)

    private fun Display.toDisplayAdapterDevice(): DisplayAdapterDevice {
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        getRealMetrics(metrics)
        return DisplayAdapterDevice(
            displayId = displayId,
            name = name ?: "Display $displayId",
            type = DisplayCategorizer.classify(this),
            widthPx = metrics.widthPixels,
            heightPx = metrics.heightPixels,
            densityDpi = metrics.densityDpi,
            isSecure = flags and Display.FLAG_SECURE != 0,
        )
    }
}
