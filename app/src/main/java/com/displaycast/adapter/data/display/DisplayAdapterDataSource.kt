package com.displaycast.adapter.data.display

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaRouter
import android.util.DisplayMetrics
import android.view.Display
import com.displaycast.adapter.data.model.DisplayAdapterDevice
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Wraps [DisplayManager] (which displays -- wired or wireless -- can be presented on) and
 * [MediaRouter] (which of those are reachable over Wi-Fi Display / Miracast) so the rest of the
 * app deals only in classified [DisplayAdapterDevice]s.
 */
class DisplayAdapterDataSource(context: Context) {

    private val appContext = context.applicationContext
    private val displayManager = appContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private val mediaRouter = appContext.getSystemService(Context.MEDIA_ROUTER_SERVICE) as MediaRouter

    fun devicesFlow(): Flow<List<DisplayAdapterDevice>> = callbackFlow {
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                trySend(readDevices())
            }
            override fun onDisplayRemoved(displayId: Int) {
                trySend(readDevices())
            }
            override fun onDisplayChanged(displayId: Int) {
                trySend(readDevices())
            }
        }
        val routeCallback = object : MediaRouter.SimpleCallback() {
            override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) {
                trySend(readDevices())
            }
            override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) {
                trySend(readDevices())
            }
            override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) {
                trySend(readDevices())
            }
        }

        displayManager.registerDisplayListener(displayListener, null)
        mediaRouter.addCallback(MediaRouter.ROUTE_TYPE_LIVE_VIDEO, routeCallback)
        trySend(readDevices())

        awaitClose {
            displayManager.unregisterDisplayListener(displayListener)
            mediaRouter.removeCallback(routeCallback)
        }
    }

    fun findDevice(displayId: Int): DisplayAdapterDevice? =
        readDevices().firstOrNull { it.displayId == displayId }

    private fun readDevices(): List<DisplayAdapterDevice> {
        val wirelessDisplayIds = (0 until mediaRouter.routeCount)
            .mapNotNull { mediaRouter.getRouteAt(it).presentationDisplay?.displayId }
            .toSet()

        return displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .map { it.toDisplayAdapterDevice(wirelessDisplayIds) }
    }

    private fun Display.toDisplayAdapterDevice(wirelessDisplayIds: Set<Int>): DisplayAdapterDevice {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        getRealMetrics(metrics)
        return DisplayAdapterDevice(
            displayId = displayId,
            name = name ?: "Display $displayId",
            type = DisplayCategorizer.classify(this, wirelessDisplayIds),
            widthPx = metrics.widthPixels,
            heightPx = metrics.heightPixels,
            densityDpi = metrics.densityDpi,
            isSecure = flags and Display.FLAG_SECURE != 0,
        )
    }
}
