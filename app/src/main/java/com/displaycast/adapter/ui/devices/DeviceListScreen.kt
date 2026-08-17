package com.displaycast.adapter.ui.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.displaycast.adapter.R
import com.displaycast.adapter.data.model.DisplayAdapterDevice
import com.displaycast.adapter.data.model.DisplayAdapterType
import com.displaycast.adapter.data.model.MirrorSessionState
import com.displaycast.adapter.ui.components.DeviceCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceListScreen(
    viewModel: DeviceListViewModel,
    onCast: (DisplayAdapterDevice) -> Unit,
    onStopCasting: () -> Unit,
    onPairWireless: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val activeDisplayId = (sessionState as? MirrorSessionState.MirroringToDisplay)?.target?.displayId

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.devices_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        val wired = devices.filter { it.type == DisplayAdapterType.WIRED }
        val wireless = devices.filter { it.type == DisplayAdapterType.WIRELESS }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            if (devices.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.devices_empty),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (wired.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.devices_section_wired),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                items(wired, key = { it.displayId }) { device ->
                    DeviceCard(
                        device = device,
                        isActive = device.displayId == activeDisplayId,
                        onCast = { onCast(device) },
                        onStopCasting = onStopCasting,
                    )
                }
            }

            if (wireless.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.devices_section_wireless),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                items(wireless, key = { it.displayId }) { device ->
                    DeviceCard(
                        device = device,
                        isActive = device.displayId == activeDisplayId,
                        onCast = { onCast(device) },
                        onStopCasting = onStopCasting,
                    )
                }
            }

            item {
                Column(modifier = Modifier.padding(top = 16.dp)) {
                    Button(onClick = onPairWireless) {
                        Text(stringResource(R.string.devices_pair_wireless))
                    }
                }
            }
        }
    }
}
