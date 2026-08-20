package com.displaycast.adapter.mirror

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.displaycast.adapter.MainActivity
import com.displaycast.adapter.R
import com.displaycast.adapter.data.model.MirrorSessionState
import com.displaycast.adapter.stream.MjpegStreamServer
import com.displaycast.adapter.stream.ScreenFrameSource
import com.displaycast.adapter.util.NetworkUtils

/**
 * Owns every screen-capture session, in either of the two modes the app supports:
 *
 *  - **Display mode** -- `MediaProjection` -> `VirtualDisplay` -> [MirrorPresentation] shown on an
 *    external [android.view.Display] the OS already connected (HDMI/USB-C or Miracast).
 *  - **Browser mode** -- `MediaProjection` -> [ScreenFrameSource] -> [MjpegStreamServer], so any
 *    PC, TV or tablet on the same network can watch by opening a URL. This is the mode that works
 *    on phones whose USB-C port has no DisplayPort Alt Mode, which is most of them.
 *
 * Runs in the foreground because [MediaProjection] capture is not permitted from the background.
 */
class ScreenMirrorService : Service() {

    private var mediaProjection: MediaProjection? = null

    // Display-mode state.
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: MirrorPresentation? = null

    // Browser-mode state.
    private var streamServer: MjpegStreamServer? = null
    private var frameSource: ScreenFrameSource? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            // Promote to foreground before anything that can fail: the platform kills an app that
            // was launched with startForegroundService and doesn't call startForeground promptly.
            ACTION_START_DISPLAY -> {
                startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.notification_text_preparing)))
                handleStartDisplay(intent)
            }

            ACTION_START_BROWSER -> {
                startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.notification_text_preparing)))
                handleStartBrowser(intent)
            }

            ACTION_STOP -> handleStop()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    // ---------------------------------------------------------------- display mode

    private fun handleStartDisplay(intent: Intent) {
        val displayId = intent.getIntExtra(EXTRA_DISPLAY_ID, -1)
        val displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME) ?: getString(R.string.app_name)

        val displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val targetDisplay = if (displayId != -1) displayManager.getDisplay(displayId) else null
        if (targetDisplay == null) {
            failSession(getString(R.string.error_no_target_display))
            return
        }

        val projection = obtainProjection(intent) ?: return
        updateNotification(getString(R.string.notification_text_display, displayName))

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        targetDisplay.getRealMetrics(metrics)

        presentation = MirrorPresentation(applicationContext, targetDisplay) { surfaceHolder ->
            virtualDisplay = projection.createVirtualDisplay(
                VIRTUAL_DISPLAY_NAME,
                metrics.widthPixels,
                metrics.heightPixels,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC,
                surfaceHolder.surface,
                null,
                null,
            )
        }.also { it.show() }
    }

    // ---------------------------------------------------------------- browser mode

    private fun handleStartBrowser(intent: Intent) {
        val ipAddress = NetworkUtils.localIpAddress(this)
        if (ipAddress == null) {
            failSession(getString(R.string.error_no_network))
            return
        }

        val projection = obtainProjection(intent) ?: return

        val server = MjpegStreamServer(MirrorSessionBus.frameBroadcaster)
        val port = server.start()
        if (port == null) {
            server.stop()
            failSession(getString(R.string.error_no_port))
            return
        }
        streamServer = server

        val screenSize = readScreenSize()
        frameSource = ScreenFrameSource(MirrorSessionBus.frameBroadcaster).also {
            it.start(projection, screenSize.width, screenSize.height, screenSize.densityDpi)
        }

        val url = "http://$ipAddress:$port"
        updateNotification(getString(R.string.notification_text_browser, url))
        MirrorSessionBus.update(MirrorSessionState.StreamingToBrowser(url))
    }

    private data class ScreenSize(val width: Int, val height: Int, val densityDpi: Int)

    private fun readScreenSize(): ScreenSize {
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val densityDpi = resources.configuration.densityDpi

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            ScreenSize(bounds.width(), bounds.height(), densityDpi)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            ScreenSize(metrics.widthPixels, metrics.heightPixels, metrics.densityDpi)
        }
    }

    // ---------------------------------------------------------------- shared

    /**
     * Rebuilds the [MediaProjection] from the consent result the activity captured. Must be called
     * only after [startForeground]: since Android 14 the platform rejects a projection started
     * before its foreground service is running.
     */
    private fun obtainProjection(intent: Intent): MediaProjection? {
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        @Suppress("DEPRECATION")
        val resultData: Intent? = intent.getParcelableExtra(EXTRA_RESULT_DATA)
        if (resultData == null) {
            failSession(getString(R.string.error_no_consent))
            return null
        }

        val projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            projectionManager.getMediaProjection(resultCode, resultData)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "MediaProjection rejected", e)
            null
        }
        if (projection == null) {
            failSession(getString(R.string.error_no_consent))
            return null
        }

        mediaProjection = projection
        projection.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    // Fires when the user revokes capture from the system UI directly.
                    handleStop()
                }
            },
            null,
        )
        return projection
    }

    private fun failSession(message: String) {
        Log.w(TAG, message)
        MirrorSessionBus.update(MirrorSessionState.Error(message))
        releaseResources()
        stopForegroundCompat()
        stopSelf()
    }

    private fun handleStop() {
        releaseResources()
        MirrorSessionBus.update(MirrorSessionState.Idle)
        stopForegroundCompat()
        stopSelf()
    }

    private fun releaseResources() {
        frameSource?.stop()
        frameSource = null
        streamServer?.stop()
        streamServer = null

        virtualDisplay?.release()
        virtualDisplay = null
        presentation?.dismiss()
        presentation = null

        mediaProjection?.stop()
        mediaProjection = null
    }

    // STOP_FOREGROUND_REMOVE has existed since API 24, well below this app's minSdk of 26.
    private fun stopForegroundCompat() = stopForeground(STOP_FOREGROUND_REMOVE)

    override fun onDestroy() {
        releaseResources()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- notification

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): android.app.Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.mirror_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, ScreenMirrorService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.mirror_notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .addAction(0, getString(R.string.mirror_notification_stop), stopPendingIntent)
            .build()
    }

    companion object {
        private const val TAG = "ScreenMirrorService"
        private const val CHANNEL_ID = "screen_mirroring"
        private const val NOTIFICATION_ID = 42
        private const val VIRTUAL_DISPLAY_NAME = "DisplayCastMirror"

        const val ACTION_START_DISPLAY = "com.displaycast.adapter.action.START_DISPLAY"
        const val ACTION_START_BROWSER = "com.displaycast.adapter.action.START_BROWSER"
        const val ACTION_STOP = "com.displaycast.adapter.action.STOP"

        private const val EXTRA_DISPLAY_ID = "extra_display_id"
        private const val EXTRA_DISPLAY_NAME = "extra_display_name"
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"

        fun startDisplayIntent(
            context: Context,
            displayId: Int,
            displayName: String,
            resultCode: Int,
            resultData: Intent,
        ): Intent = Intent(context, ScreenMirrorService::class.java).apply {
            action = ACTION_START_DISPLAY
            putExtra(EXTRA_DISPLAY_ID, displayId)
            putExtra(EXTRA_DISPLAY_NAME, displayName)
            putExtra(EXTRA_RESULT_CODE, resultCode)
            putExtra(EXTRA_RESULT_DATA, resultData)
        }

        fun startBrowserIntent(
            context: Context,
            resultCode: Int,
            resultData: Intent,
        ): Intent = Intent(context, ScreenMirrorService::class.java).apply {
            action = ACTION_START_BROWSER
            putExtra(EXTRA_RESULT_CODE, resultCode)
            putExtra(EXTRA_RESULT_DATA, resultData)
        }

        fun stopIntent(context: Context): Intent =
            Intent(context, ScreenMirrorService::class.java).setAction(ACTION_STOP)
    }
}
