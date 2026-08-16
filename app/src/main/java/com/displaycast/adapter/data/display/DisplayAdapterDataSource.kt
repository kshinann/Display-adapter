package com.displaycast.adapter.data.display

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Wraps [DisplayManager] so the rest of the app deals only in the platform's own notion of
 * "displays suitable for use as a secondary screen" -- [DisplayManager.DISPLAY_CATEGORY_PRESENTATION]
 * already excludes this phone's own built-in screen, so every entry it returns is a real external
 * target, whether that arrived over a cable or Wi-Fi Direct.
 */
class DisplayAdapterDataSource(context: Context) {

    private val appContext = context.applicationContext
    private val displayManager = appContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

    fun presentationDisplaysFlow(): Flow<List<Display>> = callbackFlow {
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                trySend(readPresentationDisplays())
            }
            override fun onDisplayRemoved(displayId: Int) {
                trySend(readPresentationDisplays())
            }
            override fun onDisplayChanged(displayId: Int) {
                trySend(readPresentationDisplays())
            }
        }
        displayManager.registerDisplayListener(listener, null)
        trySend(readPresentationDisplays())
        awaitClose { displayManager.unregisterDisplayListener(listener) }
    }

    fun findDisplay(displayId: Int): Display? =
        readPresentationDisplays().firstOrNull { it.displayId == displayId }

    private fun readPresentationDisplays(): List<Display> =
        displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).toList()
}
