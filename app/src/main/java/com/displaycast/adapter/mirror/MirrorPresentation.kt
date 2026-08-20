package com.displaycast.adapter.mirror

import android.app.Presentation
import android.content.Context
import android.os.Bundle
import android.view.Display
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup

/**
 * A full-bleed [SurfaceView] shown on an external [Display]. [onSurfaceReady] fires once the
 * surface actually exists, which is when the caller should start feeding frames into it (e.g. via
 * [android.media.projection.MediaProjection.createVirtualDisplay]).
 */
class MirrorPresentation(
    context: Context,
    display: Display,
    private val onSurfaceReady: (SurfaceHolder) -> Unit,
) : Presentation(context, display) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val surfaceView = SurfaceView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        setContentView(surfaceView)
        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) = onSurfaceReady(holder)
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
            override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
        })
    }
}
