package com.displaycast.adapter.stream

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Turns the live screen into a stream of JPEG frames.
 *
 * The capture chain is [MediaProjection] -> [VirtualDisplay] -> [ImageReader]: the virtual display
 * is created at the *already downscaled* size so the compositor does the scaling in hardware,
 * which is dramatically cheaper than capturing full resolution and shrinking each bitmap in Java.
 */
class ScreenFrameSource(
    private val broadcaster: FrameBroadcaster,
    private val jpegQuality: Int = DEFAULT_JPEG_QUALITY,
    private val maxFps: Int = DEFAULT_MAX_FPS,
) {

    private var handlerThread: HandlerThread? = null
    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null

    // Reused across frames so a 15 fps stream doesn't allocate (and then collect) several
    // megabytes of bitmap every second.
    private var paddedBitmap: Bitmap? = null
    private var croppedBitmap: Bitmap? = null
    private val jpegBuffer = ByteArrayOutputStream(DEFAULT_JPEG_BUFFER_BYTES)

    private var lastFrameUptimeMs = 0L
    private val minFrameIntervalMs: Long get() = 1000L / maxFps.coerceAtLeast(1)

    /** Width/height the stream is actually being produced at, once [start] has run. */
    var streamWidth: Int = 0
        private set
    var streamHeight: Int = 0
        private set

    fun start(
        projection: MediaProjection,
        sourceWidth: Int,
        sourceHeight: Int,
        densityDpi: Int,
    ) {
        stop()

        val scale = min(1f, MAX_STREAM_DIMENSION.toFloat() / max(sourceWidth, sourceHeight))
        // Some hardware encoders and image formats dislike odd dimensions, so round to even.
        streamWidth = ((sourceWidth * scale).toInt() / 2) * 2
        streamHeight = ((sourceHeight * scale).toInt() / 2) * 2

        val thread = HandlerThread("ScreenFrameSource").also { it.start() }
        handlerThread = thread
        val handler = Handler(thread.looper)

        val reader = ImageReader.newInstance(
            streamWidth,
            streamHeight,
            PixelFormat.RGBA_8888,
            IMAGE_READER_MAX_IMAGES,
        )
        imageReader = reader
        reader.setOnImageAvailableListener({ onImageAvailable(it) }, handler)

        virtualDisplay = projection.createVirtualDisplay(
            VIRTUAL_DISPLAY_NAME,
            streamWidth,
            streamHeight,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler,
        )
    }

    fun stop() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close()
        imageReader = null
        handlerThread?.quitSafely()
        handlerThread = null
        paddedBitmap?.recycle()
        paddedBitmap = null
        croppedBitmap?.recycle()
        croppedBitmap = null
        lastFrameUptimeMs = 0L
    }

    private fun onImageAvailable(reader: ImageReader) {
        // Always acquire and close, even for frames we then drop -- an unreleased image
        // permanently consumes one of the reader's few buffers and capture stalls.
        val image = try {
            reader.acquireLatestImage()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Could not acquire frame", e)
            null
        } ?: return

        try {
            val now = SystemClock.uptimeMillis()
            if (now - lastFrameUptimeMs < minFrameIntervalMs) return
            lastFrameUptimeMs = now

            val plane = image.planes.firstOrNull() ?: return
            val pixelStride = plane.pixelStride
            if (pixelStride == 0) return
            val paddedWidth = plane.rowStride / pixelStride
            if (paddedWidth <= 0 || image.height <= 0) return

            val padded = paddedBitmap.takeIf { it != null && it.width == paddedWidth && it.height == image.height }
                ?: Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
                    .also {
                        paddedBitmap?.recycle()
                        paddedBitmap = it
                    }

            plane.buffer.rewind()
            padded.copyPixelsFromBuffer(plane.buffer)

            // A row stride wider than the image means the buffer carries padding pixels on the
            // right edge; draw the real region into a correctly-sized bitmap to drop them.
            val frameBitmap = if (paddedWidth == image.width) {
                padded
            } else {
                val cropped = croppedBitmap.takeIf { it != null && it.width == image.width && it.height == image.height }
                    ?: Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
                        .also {
                            croppedBitmap?.recycle()
                            croppedBitmap = it
                        }
                Canvas(cropped).drawBitmap(padded, 0f, 0f, null)
                cropped
            }

            jpegBuffer.reset()
            frameBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, jpegBuffer)
            broadcaster.publish(jpegBuffer.toByteArray())
        } catch (e: Exception) {
            Log.w(TAG, "Dropped a frame while encoding", e)
        } finally {
            image.close()
        }
    }

    companion object {
        private const val TAG = "ScreenFrameSource"
        private const val VIRTUAL_DISPLAY_NAME = "DisplayCastStream"
        private const val IMAGE_READER_MAX_IMAGES = 2
        private const val DEFAULT_JPEG_BUFFER_BYTES = 256 * 1024

        /** Longest edge of the streamed image; 1280 keeps a phone screen readable at ~720p. */
        const val MAX_STREAM_DIMENSION = 1280
        const val DEFAULT_JPEG_QUALITY = 65
        const val DEFAULT_MAX_FPS = 15
    }
}
