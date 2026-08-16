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
import androidx.core.app.NotificationCompat
import com.displaycast.adapter.MainActivity
import com.displaycast.adapter.R
import com.displaycast.adapter.data.model.MirrorSessionState

/**
 * Owns the MediaProjection capture -> VirtualDisplay -> [MirrorPresentation] pipeline that mirrors
 * this phone's screen onto a chosen external [android.view.Display], wired or wireless. Runs as a
 * foreground service because [MediaProjection] capture is not allowed from the background.
 */
class ScreenMirrorService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: MirrorPresentation? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_STOP -> handleStop()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun handleStart(intent: Intent) {
        val displayId = intent.getIntExtra(EXTRA_DISPLAY_ID, -1)
        val displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME) ?: getString(R.string.app_name)
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        @Suppress("DEPRECATION")
        val resultData: Intent? = intent.getParcelableExtra(EXTRA_RESULT_DATA)

        val displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val targetDisplay = if (displayId != -1) displayManager.getDisplay(displayId) else null

        if (targetDisplay == null || resultData == null) {
            Log.w(TAG, "Missing target display or projection consent; stopping.")
            MirrorSessionBus.update(MirrorSessionState.Error("Could not start mirroring: no target display."))
            stopSelf()
            return
        }

        startForeground(NOTIFICATION_ID, buildNotification(displayName))

        val projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = projectionManager.getMediaProjection(resultCode, resultData)
        mediaProjection = projection
        projection.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    // Fires if the user revokes capture permission from the system UI directly.
                    MirrorSessionBus.update(MirrorSessionState.Idle)
                    handleStop()
                }
            },
            null,
        )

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

    private fun handleStop() {
        virtualDisplay?.release()
        virtualDisplay = null
        presentation?.dismiss()
        presentation = null
        mediaProjection?.stop()
        mediaProjection = null
        MirrorSessionBus.update(MirrorSessionState.Idle)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        virtualDisplay?.release()
        presentation?.dismiss()
        mediaProjection?.stop()
        super.onDestroy()
    }

    private fun buildNotification(displayName: String): android.app.Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.mirror_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            )
            (getSystemService(NotificationManager::class.java)).createNotificationChannel(channel)
        }

        val stopIntent = Intent(this, ScreenMirrorService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val contentIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.mirror_notification_title))
            .setContentText(getString(R.string.mirror_notification_text, displayName))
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

        const val ACTION_START = "com.displaycast.adapter.action.START_MIRROR"
        const val ACTION_STOP = "com.displaycast.adapter.action.STOP_MIRROR"
        const val EXTRA_DISPLAY_ID = "extra_display_id"
        const val EXTRA_DISPLAY_NAME = "extra_display_name"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun startIntent(
            context: Context,
            displayId: Int,
            displayName: String,
            resultCode: Int,
            resultData: Intent,
        ): Intent = Intent(context, ScreenMirrorService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_DISPLAY_ID, displayId)
            putExtra(EXTRA_DISPLAY_NAME, displayName)
            putExtra(EXTRA_RESULT_CODE, resultCode)
            putExtra(EXTRA_RESULT_DATA, resultData)
        }

        fun stopIntent(context: Context): Intent =
            Intent(context, ScreenMirrorService::class.java).setAction(ACTION_STOP)
    }
}
