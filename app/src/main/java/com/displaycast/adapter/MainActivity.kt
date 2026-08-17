package com.displaycast.adapter

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.displaycast.adapter.ui.browser.BrowserCastScreen
import com.displaycast.adapter.ui.devices.DeviceListScreen
import com.displaycast.adapter.ui.devices.DeviceListViewModel
import com.displaycast.adapter.ui.home.HomeAction
import com.displaycast.adapter.ui.home.HomeScreen
import com.displaycast.adapter.ui.theme.DisplayCastTheme
import com.displaycast.adapter.util.NetworkUtils

/** Which cast the user asked for, remembered across the screen-capture consent dialog. */
private sealed interface PendingCast {
    data object ToBrowser : PendingCast
    data class ToDisplay(val device: DisplayAdapterDevice) : PendingCast
}

private enum class Screen { HOME, BROWSER_CAST, DISPLAYS }

class MainActivity : ComponentActivity() {

    private var pendingCast: PendingCast? = null

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* casting works either way */ }

    private val projectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val pending = pendingCast
            pendingCast = null
            val data = result.data

            if (pending == null || result.resultCode != Activity.RESULT_OK || data == null) {
                MirrorSessionBus.update(MirrorSessionState.Idle)
                return@registerForActivityResult
            }

            when (pending) {
                is PendingCast.ToBrowser -> {
                    // The service publishes StreamingToBrowser itself once it knows the URL.
                    ContextCompat.startForegroundService(
                        this,
                        ScreenMirrorService.startBrowserIntent(this, result.resultCode, data),
                    )
                }

                is PendingCast.ToDisplay -> {
                    MirrorSessionBus.update(MirrorSessionState.MirroringToDisplay(pending.device))
                    ContextCompat.startForegroundService(
                        this,
                        ScreenMirrorService.startDisplayIntent(
                            this,
                            pending.device.displayId,
                            pending.device.name,
                            result.resultCode,
                            data,
                        ),
                    )
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()

        setContent {
            DisplayCastTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AppContent()
                }
            }
        }
    }

    @Composable
    private fun AppContent() {
        var screen by remember { mutableStateOf(Screen.HOME) }
        val container = appContainer()

        BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }

        when (screen) {
            Screen.HOME -> HomeScreen(
                onAction = { action ->
                    screen = when (action) {
                        HomeAction.CAST_TO_BROWSER -> Screen.BROWSER_CAST
                        HomeAction.MIRROR_TO_DISPLAY -> Screen.DISPLAYS
                    }
                },
            )

            Screen.BROWSER_CAST -> BrowserCastScreen(
                sessionState = container.mirrorSessionState,
                clientCount = container.browserClientCount,
                // Re-read on each entry to this screen rather than once per process, so toggling
                // Wi-Fi and coming back reflects reality.
                hasNetwork = remember(screen) { NetworkUtils.isOnLocalNetwork(this@MainActivity) },
                onStart = { requestProjection(PendingCast.ToBrowser) },
                onStop = { stopCasting() },
                onBack = { screen = Screen.HOME },
            )

            Screen.DISPLAYS -> {
                val viewModel: DeviceListViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            DeviceListViewModel(
                                container.displayAdapterRepository,
                                container.mirrorSessionState,
                            )
                        }
                    },
                )
                DeviceListScreen(
                    viewModel = viewModel,
                    onCast = { device -> requestProjection(PendingCast.ToDisplay(device)) },
                    onStopCasting = { stopCasting() },
                    onPairWireless = { startActivity(viewModel.wirelessPairingIntent()) },
                    onBack = { screen = Screen.HOME },
                )
            }
        }
    }

    private fun requestProjection(request: PendingCast) {
        pendingCast = request
        MirrorSessionBus.update(MirrorSessionState.Requesting)
        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    private fun stopCasting() {
        startService(ScreenMirrorService.stopIntent(this))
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
