package com.displaycast.adapter.data.model

/** A candidate screen this phone can mirror onto, derived from an Android [android.view.Display]. */
data class DisplayAdapterDevice(
    val displayId: Int,
    val name: String,
    val type: DisplayAdapterType,
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val isSecure: Boolean,
)
