package com.juniorbp20.reproductor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juniorbp20.reproductor.Album
import com.juniorbp20.reproductor.EqInfo
import com.juniorbp20.reproductor.EqSettings
import com.juniorbp20.reproductor.Song

/** Prefijos de los ids de lista para abrir un artista o un álbum. */
object BrowseList {
    const val ARTIST = "@artista:"
    const val ALBUM = "@album:"
}

@Composable
internal fun ArtistsScreen(
    artists: List<Pair<String, List<Song>>>,
    menu: MenuActions,
    miniPlayer: @Composable () -> Unit,
    onOpen: (String) -> Unit,
) {
    Scaffold(
        topBar = { MainTopBar("Artistas", "${artists.size} artistas", menu) },
        bottomBar = miniPlayer,
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            items(artists, key = { it.first }) { (name, list) ->
                val albums = list.map { it.album }.distinct().size
                ListItem(
                    modifier = Modifier.clickable { onOpen(name) },
                    leadingContent = {
                        Artwork(
                            list.first().artworkUri,
                            size = null,
                            modifier = Modifier
                                .width(52.dp)
                                .aspectRatio(1f)
                                .clip(CircleShape),
                        )
                    },
                    headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            (if (albums == 1) "1 álbum" else "$albums álbumes") + " · " +
                                if (list.size == 1) "1 canción" else "${list.size} canciones"
                        )
                    },
                )
            }
        }
    }
}

@Composable
internal fun AlbumsScreen(
    albums: List<Album>,
    menu: MenuActions,
    miniPlayer: @Composable () -> Unit,
    onOpen: (String) -> Unit,
) {
    Scaffold(
        topBar = { MainTopBar("Álbumes", "${albums.size} álbumes", menu) },
        bottomBar = miniPlayer,
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(albums, key = { it.name }) { album ->
                Column(Modifier.clickable { onOpen(album.name) }) {
                    Artwork(
                        album.artworkUri,
                        size = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        corner = 12.dp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        album.name,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        album.artist + " · " + album.songs.size,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EqualizerScreen(
    info: EqInfo?,
    eq: EqSettings,
    onChange: (EqSettings) -> Unit,
    onRefreshInfo: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { onRefreshInfo() }
    SubScreen("Ecualizador", onBack) {
        ListItem(
            modifier = Modifier.clickable { onChange(eq.copy(enabled = !eq.enabled)) },
            headlineContent = { Text("Activar ecualizador", fontWeight = FontWeight.SemiBold) },
            supportingContent = { Text("Se aplica a la música de esta app.") },
            trailingContent = { Switch(checked = eq.enabled, onCheckedChange = { onChange(eq.copy(enabled = it)) }) },
        )
        HorizontalDivider()
        if (info == null) {
            Text(
                "Reproduzca una canción y vuelva a abrir esta pantalla para cargar el ecualizador del teléfono.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
            )
            OutlinedButton(onClick = onRefreshInfo, modifier = Modifier.padding(horizontal = 32.dp)) {
                Text("Volver a cargar")
            }
            return@SubScreen
        }
        val levels = if (eq.levelsMb.size == info.bandFreqsHz.size) eq.levelsMb
        else List(info.bandFreqsHz.size) { 0 }
        val enabled = eq.enabled

        Text(
            "Preajustes",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
        )
        FlowRow(
            Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = eq.preset == -1,
                onClick = { onChange(eq.copy(preset = -1, levelsMb = levels)) },
                label = { Text("Personalizado") },
                enabled = enabled,
            )
            info.presets.forEachIndexed { i, (name, presetLevels) ->
                FilterChip(
                    selected = eq.preset == i,
                    onClick = { onChange(eq.copy(preset = i, levelsMb = presetLevels)) },
                    label = { Text(presetName(name)) },
                    enabled = enabled,
                )
            }
        }

        Text(
            "Bandas",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
        )
        info.bandFreqsHz.forEachIndexed { i, hz ->
            Row(
                Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(formatHz(hz), modifier = Modifier.width(64.dp), style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = levels[i].toFloat(),
                    onValueChange = { v ->
                        val newLevels = levels.toMutableList().also { it[i] = v.toInt() }
                        onChange(eq.copy(preset = -1, levelsMb = newLevels))
                    },
                    valueRange = info.minLevelMb.toFloat()..info.maxLevelMb.toFloat(),
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "%+.1f dB".format(levels[i] / 100f),
                    modifier = Modifier.width(72.dp),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        if (info.bassSupported) {
            Text(
                "Refuerzo de graves",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
            )
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = eq.bassStrength.toFloat(),
                    onValueChange = { onChange(eq.copy(bassStrength = it.toInt())) },
                    valueRange = 0f..1000f,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${eq.bassStrength / 10} %",
                    modifier = Modifier.width(56.dp),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { onChange(eq.copy(preset = -1, levelsMb = List(info.bandFreqsHz.size) { 0 }, bassStrength = 0)) },
            enabled = enabled,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) { Text("Restablecer") }
        Spacer(Modifier.height(32.dp))
    }
}

private fun formatHz(hz: Int): String =
    if (hz >= 1000) {
        val k = hz / 1000f
        if (k == k.toInt().toFloat()) "${k.toInt()} kHz" else "%.1f kHz".format(k)
    } else "$hz Hz"

/** Traduce los nombres de los preajustes estándar de Android. */
private fun presetName(name: String): String = when (name.lowercase()) {
    "normal" -> "Normal"
    "classical" -> "Clásica"
    "dance" -> "Dance"
    "flat" -> "Plano"
    "folk" -> "Folk"
    "heavy metal" -> "Heavy metal"
    "hip hop" -> "Hip hop"
    "jazz" -> "Jazz"
    "pop" -> "Pop"
    "rock" -> "Rock"
    else -> name
}
