package com.displaycast.adapter.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.displaycast.adapter.R
import com.displaycast.adapter.ui.components.FeatureTile

/** What a home tile does when tapped. */
enum class HomeAction { CAST_TO_BROWSER, MIRROR_TO_DISPLAY }

private data class Tile(
    val icon: ImageVector,
    val accent: Color,
    val titleRes: Int,
    val descriptionRes: Int,
    val action: HomeAction?,
)

@Composable
fun HomeScreen(
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Tiles without an action are features not built yet; they render dimmed and unclickable
    // rather than pretending to work.
    val tiles = listOf(
        Tile(
            icon = Icons.Filled.ScreenShare,
            accent = Color(0xFF4FC3F7),
            titleRes = R.string.tile_mirror_browser,
            descriptionRes = R.string.tile_mirror_browser_desc,
            action = HomeAction.CAST_TO_BROWSER,
        ),
        Tile(
            icon = Icons.Filled.Cast,
            accent = Color(0xFF9575CD),
            titleRes = R.string.tile_mirror_display,
            descriptionRes = R.string.tile_mirror_display_desc,
            action = HomeAction.MIRROR_TO_DISPLAY,
        ),
        Tile(
            icon = Icons.Filled.PhotoLibrary,
            accent = Color(0xFFF06292),
            titleRes = R.string.tile_cast_media,
            descriptionRes = R.string.tile_cast_media_desc,
            action = null,
        ),
        Tile(
            icon = Icons.Filled.SettingsRemote,
            accent = Color(0xFF4DB6AC),
            titleRes = R.string.tile_tv_remote,
            descriptionRes = R.string.tile_tv_remote_desc,
            action = null,
        ),
        Tile(
            icon = Icons.Filled.Public,
            accent = Color(0xFFFFB74D),
            titleRes = R.string.tile_cast_web,
            descriptionRes = R.string.tile_cast_web_desc,
            action = null,
        ),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.home_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 32.dp),
        )
        Text(
            text = stringResource(R.string.home_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 24.dp),
        )

        // Laid out as chunked rows rather than a lazy grid: the tile count is small and fixed,
        // so a scrolling Column keeps the whole page one simple scroll container.
        tiles.chunked(COLUMNS).forEach { rowTiles ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowTiles.forEach { tile ->
                    FeatureTile(
                        icon = tile.icon,
                        accent = tile.accent,
                        title = stringResource(tile.titleRes),
                        description = stringResource(tile.descriptionRes),
                        enabled = tile.action != null,
                        onClick = { tile.action?.let(onAction) },
                        modifier = Modifier.weight(1f),
                    )
                }
                // Keeps a trailing odd tile at half width instead of stretching it across the row.
                repeat(COLUMNS - rowTiles.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            Spacer(modifier = Modifier.size(12.dp))
        }

        Spacer(modifier = Modifier.size(24.dp))
    }
}

private const val COLUMNS = 2
