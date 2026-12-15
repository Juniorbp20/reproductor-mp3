package com.juniorbp20.reproductor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juniorbp20.reproductor.Playlist
import com.juniorbp20.reproductor.QueueEntry
import com.juniorbp20.reproductor.Song
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Listas automáticas que se muestran junto a las del usuario. */
object SmartList {
    const val FAVORITES = "@favoritas"
    const val RECENT = "@recientes"
    const val MOST_PLAYED = "@mas_escuchadas"
}

/** Pantalla «Listas»: favoritas, recientes, más escuchadas y las listas propias. */
@Composable
internal fun PlaylistsScreen(
    playlists: List<Playlist>,
    favoriteCount: Int,
    recentCount: Int,
    mostPlayedCount: Int,
    menu: MenuActions,
    miniPlayer: @Composable () -> Unit,
    onOpen: (String) -> Unit,
    onNewPlaylist: () -> Unit,
    onRename: (Playlist) -> Unit,
    onDelete: (Playlist) -> Unit,
) {
    Scaffold(
        topBar = { MainTopBar("Listas", "${playlists.size} listas propias", menu) },
        bottomBar = miniPlayer,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewPlaylist,
                icon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
                text = { Text("Nueva lista") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            item {
                ListTile(Icons.Filled.Favorite, "Favoritas", countLabel(favoriteCount)) {
                    onOpen(SmartList.FAVORITES)
                }
            }
            item {
                ListTile(Icons.Filled.History, "Recientes", countLabel(recentCount)) {
                    onOpen(SmartList.RECENT)
                }
            }
            item {
                ListTile(Icons.AutoMirrored.Filled.TrendingUp, "Más escuchadas", countLabel(mostPlayedCount)) {
                    onOpen(SmartList.MOST_PLAYED)
                }
            }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
            if (playlists.isEmpty()) {
                item {
                    Text(
                        "Aún no tiene listas. Cree una con «Nueva lista» o mantenga pulsadas " +
                            "varias canciones y elija «Añadir a una lista».",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(32.dp),
                    )
                }
            }
            items(playlists, key = { it.id }) { p ->
                var menuOpen by remember { mutableStateOf(false) }
                ListTile(
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    title = p.name,
                    subtitle = countLabel(p.songIds.size),
                    onClick = { onOpen(p.id) },
                    trailing = {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Opciones de la lista")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Renombrar") },
                                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                    onClick = { menuOpen = false; onRename(p) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Eliminar lista") },
                                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                    onClick = { menuOpen = false; onDelete(p) },
                                )
                            }
                        }
                    },
                )
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
    }
}

@Composable
private fun ListTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        },
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(subtitle) },
        trailingContent = trailing,
    )
}

private fun countLabel(n: Int) = if (n == 1) "1 canción" else "$n canciones"

/**
 * Canciones de una lista. Si [editable], se pueden reordenar arrastrando
 * el asa de la derecha y quitar de la lista.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistDetailScreen(
    title: String,
    songs: List<Song>,
    editable: Boolean,
    currentSongId: Long?,
    favorites: Set<Long>,
    supporting: (Song) -> String? = { null },
    emptyText: String,
    miniPlayer: @Composable () -> Unit,
    onBack: () -> Unit,
    onPlayAll: (shuffle: Boolean) -> Unit,
    onSongClick: (Song) -> Unit,
    onSongAction: (Song, SongAction) -> Unit,
    onReorder: (List<Long>) -> Unit = {},
    onRemove: (Song) -> Unit = {},
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onClearHistory: (() -> Unit)? = null,
) {
    BackHandler(onBack = onBack)
    var menuOpen by remember { mutableStateOf(false) }
    // Copia local para que el arrastre sea fluido; se sincroniza al soltar.
    var items by remember { mutableStateOf(songs) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(songs, dragging) { if (!dragging) items = songs }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        items = items.toMutableList().apply { add(to.index, removeAt(from.index)) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                    }
                },
                title = {
                    Column {
                        Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            countLabel(songs.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onPlayAll(true) }, enabled = songs.isNotEmpty()) {
                        Icon(Icons.Filled.Shuffle, contentDescription = "Reproducir en aleatorio")
                    }
                    IconButton(onClick = { onPlayAll(false) }, enabled = songs.isNotEmpty()) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Reproducir todo")
                    }
                    if (onRename != null || onDelete != null || onClearHistory != null) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Más opciones")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                onRename?.let {
                                    DropdownMenuItem(
                                        text = { Text("Renombrar lista") },
                                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                        onClick = { menuOpen = false; it() },
                                    )
                                }
                                onDelete?.let {
                                    DropdownMenuItem(
                                        text = { Text("Eliminar lista") },
                                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                        onClick = { menuOpen = false; it() },
                                    )
                                }
                                onClearHistory?.let {
                                    DropdownMenuItem(
                                        text = { Text("Borrar historial") },
                                        leadingIcon = { Icon(Icons.Filled.ClearAll, contentDescription = null) },
                                        onClick = { menuOpen = false; it() },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
        bottomBar = miniPlayer,
    ) { padding ->
        if (songs.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(emptyText, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            items(items, key = { it.id }) { song ->
                ReorderableItem(reorderState, key = song.id, enabled = editable) { isDragging ->
                    Surface(tonalElevation = if (isDragging) 8.dp else 0.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                SongRow(
                                    song = song,
                                    isCurrent = song.id == currentSongId,
                                    selecting = false,
                                    selected = false,
                                    onClick = { onSongClick(song) },
                                    onLongClick = {},
                                    onAction = { onSongAction(song, it) },
                                    isFavorite = song.id in favorites,
                                    supporting = supporting(song),
                                    extraMenu = { close ->
                                        if (editable) {
                                            DropdownMenuItem(
                                                text = { Text("Quitar de esta lista") },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.RemoveCircleOutline, contentDescription = null)
                                                },
                                                onClick = { close(); onRemove(song) },
                                            )
                                        }
                                    },
                                )
                            }
                            if (editable) {
                                IconButton(
                                    onClick = {},
                                    modifier = Modifier.draggableHandle(
                                        onDragStarted = { dragging = true },
                                        onDragStopped = {
                                            onReorder(items.map { it.id })
                                            dragging = false
                                        },
                                    ),
                                ) {
                                    Icon(Icons.Filled.DragHandle, contentDescription = "Arrastrar para reordenar")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Cola de reproducción: lo que suena y lo que viene, reordenable. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QueueScreen(
    queue: List<QueueEntry>,
    currentIndex: Int,
    /** En aleatorio no se puede reordenar: el orden lo decide el reproductor. */
    reorderable: Boolean,
    onClose: () -> Unit,
    onPlay: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
) {
    BackHandler(onBack = onClose)
    var items by remember { mutableStateOf(queue) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(queue, dragging) { if (!dragging) items = queue }
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { if (currentIndex > 0) listState.scrollToItem(currentIndex) }
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        // Solo se reordena sin aleatorio, donde la posición mostrada es la del reproductor.
        items = items.toMutableList().apply { add(to.index, removeAt(from.index)) }
        onMove(from.index, to.index)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                    }
                },
                title = {
                    Column {
                        Text("Cola de reproducción", fontWeight = FontWeight.Bold)
                        Text(
                            "${(currentIndex + 1).coerceAtLeast(0)} de ${queue.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = onClearUpcoming,
                        enabled = currentIndex + 1 < queue.size,
                    ) { Text("Vaciar siguientes") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            itemsIndexed(items, key = { _, e -> e.key }) { index, entry ->
                ReorderableItem(reorderState, key = entry.key, enabled = reorderable) { isDragging ->
                    val isCurrent = index == currentIndex
                    Surface(tonalElevation = if (isDragging) 8.dp else 0.dp) {
                        ListItem(
                            modifier = Modifier.clickable { onPlay(entry.index) },
                            colors = ListItemDefaults.colors(
                                containerColor = if (isCurrent) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surface,
                            ),
                            leadingContent = {
                                Box(contentAlignment = Alignment.Center) {
                                    Artwork(entry.artworkUri, 44.dp)
                                    if (isCurrent) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Sonando",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(MaterialTheme.colorScheme.surface)
                                                .padding(2.dp)
                                                .size(18.dp),
                                        )
                                    }
                                }
                            },
                            headlineContent = {
                                Text(
                                    entry.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (isCurrent) FontWeight.Bold else null,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            supportingContent = {
                                Text(entry.artist, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            trailingContent = {
                                Row(horizontalArrangement = Arrangement.End) {
                                    if (!isCurrent) {
                                        IconButton(onClick = { onRemove(entry.index) }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Quitar de la cola")
                                        }
                                    }
                                    if (reorderable) {
                                        IconButton(
                                            onClick = {},
                                            modifier = Modifier.draggableHandle(
                                                onDragStarted = { dragging = true },
                                                onDragStopped = { dragging = false },
                                            ),
                                        ) {
                                            Icon(Icons.Filled.DragHandle, contentDescription = "Arrastrar para reordenar")
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Elegir a qué lista añadir canciones, o crear una nueva. */
@Composable
internal fun AddToPlaylistDialog(
    count: Int,
    playlists: List<Playlist>,
    onPick: (Playlist) -> Unit,
    onNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (count == 1) "Añadir a una lista" else "Añadir $count canciones a…") },
        text = {
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                item {
                    ListItem(
                        modifier = Modifier.clickable(onClick = onNew),
                        leadingContent = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
                        headlineContent = { Text("Nueva lista…") },
                    )
                }
                items(playlists, key = { it.id }) { p ->
                    ListItem(
                        modifier = Modifier.clickable { onPick(p) },
                        leadingContent = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                        headlineContent = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(countLabel(p.songIds.size)) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
internal fun ConfirmDeletePlaylistDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("¿Eliminar la lista?") },
        text = { Text("Se eliminará «$name». Las canciones no se borran del teléfono.") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
