package com.displaycast.adapter

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.displaycast.adapter.data.model.DisplayAdapterDevice
import com.displaycast.adapter.data.model.MirrorSessionState
import com.displaycast.adapter.di.appContainer
import com.displaycast.adapter.mirror.MirrorSessionBus
import com.displaycast.adapter.mirror.ScreenMirrorService
import com.displaycast.adapter.ui.devices.DeviceListScreen
import com.displaycast.adapter.ui.devices.DeviceListViewModel
import com.displaycast.adapter.ui.theme.DisplayCastTheme

class MainActivity : ComponentActivity() {

    private var pendingDevice: DisplayAdapterDevice? = null

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* no-op either way */ }

    private val projectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val device = pendingDevice
            pendingDevice = null
            val data = result.data
            if (device != null && result.resultCode == Activity.RESULT_OK && data != null) {
                MirrorSessionBus.update(MirrorSessionState.Mirroring(device))
                ContextCompat.startForegroundService(
                    this,
                    ScreenMirrorService.startIntent(this, device.displayId, device.name, result.resultCode, data),
                )
            } else {
                MirrorSessionBus.update(MirrorSessionState.Idle)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()

        setContent {
            DisplayCastTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val container = appContainer()
                    val viewModel: DeviceListViewModel = viewModel(
                        factory = viewModelFactory {
                            initializer {
                                DeviceListViewModel(container.displayAdapterRepository, container.mirrorSessionState)
                            }
                        },
                    )
                    DeviceListScreen(
                        viewModel = viewModel,
                        onCast = ::requestProjection,
                        onStopCasting = { startService(ScreenMirrorService.stopIntent(this)) },
                        onPairWireless = { startActivity(viewModel.wirelessPairingIntent()) },
                    )
                }
            }
        }
    }

    private fun requestProjection(device: DisplayAdapterDevice) {
        pendingDevice = device
        MirrorSessionBus.update(MirrorSessionState.Requesting(device))
        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
