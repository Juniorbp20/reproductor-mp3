@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.juniorbp20.reproductor.ui

import android.Manifest
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import com.juniorbp20.reproductor.ThemeMode
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.runtime.mutableLongStateOf
import com.juniorbp20.reproductor.PlaybackService
import com.juniorbp20.reproductor.SleepTimer
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import android.app.Activity
import androidx.activity.result.IntentSenderRequest
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExtendedFloatingActionButton
import com.juniorbp20.reproductor.FileOp
import android.widget.Toast
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.juniorbp20.reproductor.Updater
import androidx.compose.ui.platform.LocalContext
import android.net.Uri
import android.os.Build
import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import coil.compose.AsyncImage
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.InputChip
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import com.juniorbp20.reproductor.AppSettings
import com.juniorbp20.reproductor.BuildConfig
import com.juniorbp20.reproductor.SortOrder
import kotlinx.coroutines.launch
import com.juniorbp20.reproductor.PlayerState
import com.juniorbp20.reproductor.PlayerViewModel
import com.juniorbp20.reproductor.Song

private enum class Screen { SONGS, FOLDERS, PLAYLISTS, ARTISTS, ALBUMS, PLAYLIST, SETTINGS, ABOUT }

/** Pantallas que se abren desde el menú lateral y muestran el reproductor mini. */
private val MAIN_SCREENS = setOf(Screen.SONGS, Screen.FOLDERS, Screen.PLAYLISTS, Screen.ARTISTS, Screen.ALBUMS)

@Composable
fun ReproductorApp(
    audioPermission: String,
    hasAudioPermission: () -> Boolean,
    vm: PlayerViewModel = viewModel(),
) {
    var granted by remember { mutableStateOf(hasAudioPermission()) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result -> granted = result[audioPermission] == true || hasAudioPermission() }

    val permissionsToAsk = remember(audioPermission) {
        buildList {
            add(audioPermission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    LaunchedEffect(Unit) { if (!granted) launcher.launch(permissionsToAsk) }
    val context = LocalContext.current
    val updateScope = rememberCoroutineScope()
    // Al volver a la app: detecta si el permiso se concedió desde Ajustes y
    // vuelve a leer la biblioteca por si se añadieron o borraron canciones.
    LifecycleResumeEffect(Unit) {
        granted = hasAudioPermission()
        if (granted) vm.loadSongs()
        // Cada vez que se entra en la app se busca una versión nueva.
        if (vm.settings.value.autoCheckUpdates) {
            updateScope.launch { vm.checkForUpdate(manual = false) }
        }
        onPauseOrDispose { }
    }

    val update by vm.update.collectAsStateWithLifecycle()
    update?.let { info ->
        AlertDialog(
            onDismissRequest = vm::dismissUpdate,
            title = { Text("Nueva versión disponible") },
            text = {
                Text(
                    "Hay una versión nueva del Reproductor (${info.name}). " +
                        "¿Desea descargarla e instalarla ahora?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Updater.downloadAndInstall(context, info)
                    vm.dismissUpdate()
                }) { Text("Actualizar") }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissUpdate) { Text("Más tarde") }
            },
        )
    }

    if (!granted) {
        PermissionScreen(onRequest = { launcher.launch(permissionsToAsk) })
        return
    }

    val songs by vm.songs.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val state by vm.player.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val folderFilter by vm.folderFilter.collectAsStateWithLifecycle()
    val sleepTimer by vm.sleepTimer.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val favoriteSongs by vm.favoriteSongs.collectAsStateWithLifecycle()
    val recentSongs by vm.recentSongs.collectAsStateWithLifecycle()
    val mostPlayed by vm.mostPlayed.collectAsStateWithLifecycle()
    val queue by vm.queue.collectAsStateWithLifecycle()
    val queueIndex by vm.queueIndex.collectAsStateWithLifecycle()
    val artists by vm.artists.collectAsStateWithLifecycle()
    val albums by vm.albums.collectAsStateWithLifecycle()
    val eqInfo by vm.eqInfo.collectAsStateWithLifecycle()
    val eq by vm.eq.collectAsStateWithLifecycle()
    var fileDialog by remember { mutableStateOf<FileDialog?>(null) }

    // Diálogo del sistema que confirma borrar o modificar archivos.
    val fileOpLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result -> vm.onFileOpResult(result.resultCode == Activity.RESULT_OK) }
    val runFileOp: (FileOp) -> Unit = { op ->
        fileDialog = null
        vm.requestFileOp(op)?.let { fileOpLauncher.launch(IntentSenderRequest.Builder(it).build()) }
    }
    // Importar música: selector de archivos del sistema (Descargas, Drive, USB…).
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) fileDialog = FileDialog.ImportTo(uris) }

    LaunchedEffect(Unit) {
        vm.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    when (val d = fileDialog) {
        null -> Unit
        is FileDialog.RenameSong -> TextInputDialog(
            title = "Cambiar nombre",
            initial = d.song.fileName.substringBeforeLast('.'),
            label = "Nombre",
            confirmLabel = "Guardar",
            onConfirm = { runFileOp(FileOp.RenameSong(d.song, it)) },
            onDismiss = { fileDialog = null },
        )
        is FileDialog.MoveSongs -> MoveDialog(
            folders = folders.map { it.first },
            currentFolder = d.songs.map { it.folder }.distinct().singleOrNull() ?: "",
            onPick = { runFileOp(FileOp.MoveSongs(d.songs, it)) },
            onDismiss = { fileDialog = null },
        )
        is FileDialog.ImportTo -> MoveDialog(
            title = if (d.sources.size == 1) "Importar 1 archivo a…" else "Importar ${d.sources.size} archivos a…",
            folders = (listOf("Music") + folders.map { it.first }).distinct(),
            currentFolder = "",
            onPick = {
                vm.importFiles(d.sources, it)
                fileDialog = null
            },
            onDismiss = { fileDialog = null },
        )
        FileDialog.NewFolder -> TextInputDialog(
            title = "Nueva carpeta en Música",
            initial = "",
            label = "Nombre de la carpeta",
            confirmLabel = "Crear",
            onConfirm = {
                vm.createFolder(it)
                fileDialog = null
            },
            onDismiss = { fileDialog = null },
        )
        is FileDialog.RenameFolder -> TextInputDialog(
            title = "Renombrar carpeta",
            initial = d.folder.substringAfterLast('/'),
            label = "Nombre",
            confirmLabel = "Guardar",
            onConfirm = { name ->
                val parent = d.folder.substringBeforeLast('/', "")
                val target = if (parent.isEmpty()) name else "$parent/$name"
                val inFolder = songs.filter {
                    it.folder == d.folder || it.folder.startsWith(d.folder + "/")
                }
                if (inFolder.isEmpty()) {
                    vm.removeEmptyFolder(d.folder)
                    vm.createFolder(target.removePrefix("Music/"))
                    fileDialog = null
                } else {
                    runFileOp(FileOp.RenameFolder(inFolder, d.folder, target))
                }
            },
            onDismiss = { fileDialog = null },
        )
        is FileDialog.AddToPlaylist -> AddToPlaylistDialog(
            count = d.songs.size,
            playlists = playlists,
            onPick = {
                vm.addToPlaylist(it.id, d.songs)
                fileDialog = null
            },
            onNew = { fileDialog = FileDialog.NewPlaylist(d.songs) },
            onDismiss = { fileDialog = null },
        )
        is FileDialog.EditTags -> EditTagsDialog(
            song = d.song,
            onConfirm = { title, artist, album -> runFileOp(FileOp.EditTags(d.song, title, artist, album)) },
            onDismiss = { fileDialog = null },
        )
        is FileDialog.NewPlaylist -> TextInputDialog(
            title = "Nueva lista",
            initial = "",
            label = "Nombre de la lista",
            confirmLabel = "Crear",
            onConfirm = {
                vm.createPlaylist(it, d.songs)
                fileDialog = null
            },
            onDismiss = { fileDialog = null },
        )
        is FileDialog.RenamePlaylist -> TextInputDialog(
            title = "Renombrar lista",
            initial = d.name,
            label = "Nombre",
            confirmLabel = "Guardar",
            onConfirm = {
                vm.renamePlaylist(d.id, it)
                fileDialog = null
            },
            onDismiss = { fileDialog = null },
        )
        is FileDialog.DeletePlaylist -> ConfirmDeletePlaylistDialog(
            name = d.name,
            onConfirm = {
                vm.deletePlaylist(d.id)
                fileDialog = null
            },
            onDismiss = { fileDialog = null },
        )
        is FileDialog.DeleteFolders -> ConfirmDeleteFolderDialog(
            folders = d.folders,
            count = d.count,
            onConfirm = {
                val inFolder = songs.filter { it.folder in d.folders }
                d.folders.forEach { vm.removeEmptyFolder(it) }
                vm.setFolderFilter(folderFilter - d.folders.toSet())
                if (inFolder.isEmpty()) {
                    fileDialog = null
                } else {
                    runFileOp(FileOp.DeleteSongs(inFolder))
                }
            },
            onDismiss = { fileDialog = null },
        )
    }
    val onSongAction: (Song, SongAction) -> Unit = { song, action ->
        when (action) {
            SongAction.PLAY_NEXT -> vm.playNext(listOf(song))
            SongAction.ADD_QUEUE -> vm.addToQueue(listOf(song))
            SongAction.ADD_PLAYLIST -> fileDialog = FileDialog.AddToPlaylist(listOf(song))
            SongAction.FAVORITE -> vm.toggleFavorite(song.id)
            SongAction.EDIT_TAGS -> fileDialog = FileDialog.EditTags(song)
            SongAction.RENAME -> fileDialog = FileDialog.RenameSong(song)
            SongAction.MOVE -> fileDialog = FileDialog.MoveSongs(listOf(song))
            SongAction.DELETE -> runFileOp(FileOp.DeleteSongs(listOf(song)))
        }
    }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showEq by rememberSaveable { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    // Lista abierta en la pantalla PLAYLIST (id propio o una de SmartList).
    var openList by rememberSaveable { mutableStateOf<String?>(null) }
    // La pantalla principal es Carpetas.
    var screen by rememberSaveable { mutableStateOf(Screen.FOLDERS) }
    // Última pantalla principal (Carpetas o Canciones), para volver desde Ajustes.
    var lastMain by rememberSaveable { mutableStateOf(Screen.FOLDERS) }
    LaunchedEffect(screen) {
        if (screen in MAIN_SCREENS) lastMain = screen
    }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    if (showEq) {
        EqualizerScreen(
            info = eqInfo,
            eq = eq,
            onChange = vm::setEq,
            onRefreshInfo = vm::refreshEqInfo,
            onBack = { showEq = false },
        )
        return
    }
    if (showPlayer && state.currentSongId != null && showLyrics) {
        LyricsScreen(
            state = state,
            lyrics = lyrics,
            onLoad = vm::loadLyrics,
            onSeek = { vm.seekTo(it) },
            onClose = { showLyrics = false },
        )
        return
    }
    if (showPlayer && state.currentSongId != null && showQueue) {
        QueueScreen(
            queue = queue,
            currentIndex = queueIndex,
            reorderable = !state.shuffle,
            onClose = { showQueue = false },
            onPlay = vm::playQueueItem,
            onMove = vm::moveQueueItem,
            onRemove = vm::removeQueueItem,
            onClearUpcoming = vm::clearUpcoming,
        )
        return
    }
    if (showPlayer && state.currentSongId != null) {
        BackHandler { showPlayer = false }
        NowPlayingScreen(
            state = state,
            isFavorite = state.currentSongId in favorites,
            onToggleFavorite = { state.currentSongId?.let(vm::toggleFavorite) },
            onOpenQueue = { showQueue = true },
            onOpenEqualizer = { showEq = true },
            onOpenLyrics = { showLyrics = true },
            onAddToPlaylist = {
                songs.firstOrNull { it.id == state.currentSongId }?.let {
                    fileDialog = FileDialog.AddToPlaylist(listOf(it))
                }
            },
            onClose = { showPlayer = false },
            onPlayPause = vm::togglePlayPause,
            onNext = { vm.next() },
            onPrevious = { vm.previous() },
            onSwipeNext = { vm.next() },
            onSwipePrevious = { vm.previousTrack() },
            onSpeed = vm::setSpeed,
            keepScreenOn = settings.keepScreenOn,
            sleepTimer = sleepTimer,
            onSleepTimer = vm::setSleepTimer,
            onSeek = { vm.seekTo(it) },
            onShuffle = vm::toggleShuffle,
            onRepeat = vm::cycleRepeat,
        )
        return
    }

    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    // El filtro de carpetas solo cambia cuando el usuario lo quita; Atrás no lo borra.
    BackHandler(enabled = !drawerState.isOpen && screen != Screen.FOLDERS) {
        screen = when (screen) {
            Screen.SONGS, Screen.PLAYLISTS, Screen.ARTISTS, Screen.ALBUMS -> Screen.FOLDERS
            Screen.PLAYLIST -> lastMain
            else -> lastMain
        }
    }

    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
    val menuActions = MenuActions(
        onMenu = openDrawer,
        onRefresh = vm::loadSongs,
        onSettings = { screen = Screen.SETTINGS },
        onAbout = { screen = Screen.ABOUT },
        onImport = { importLauncher.launch(arrayOf("audio/*")) },
        onCheckUpdates = {
            updateScope.launch {
                if (vm.checkForUpdate(manual = true) == null) {
                    Toast.makeText(context, "Ya tiene la última versión", Toast.LENGTH_SHORT).show()
                }
            }
        },
    )
    val miniPlayer: @Composable () -> Unit = {
        if (state.currentSongId != null) {
            MiniPlayer(state, vm::togglePlayPause, { vm.next() }, { showPlayer = true })
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = screen in MAIN_SCREENS,
        drawerContent = {
            AppDrawer(
                current = screen,
                songCount = songs.size,
                folderCount = folders.size,
                playlistCount = playlists.size,
                artistCount = artists.size,
                albumCount = albums.size,
                onSelect = { target ->
                    screen = target
                    scope.launch { drawerState.close() }
                },
                onImport = {
                    scope.launch { drawerState.close() }
                    menuActions.onImport()
                },
            )
        },
    ) {
        when (screen) {
            Screen.SONGS -> LibraryScreen(
                songs = if (folderFilter.isEmpty()) songs else songs.filter { it.folder in folderFilter },
                totalSongs = songs.size,
                folderFilter = folderFilter,
                loading = loading,
                state = state,
                menu = menuActions,
                miniPlayer = miniPlayer,
                onClearFolder = { vm.setFolderFilter(emptySet()) },
                onSongClick = { song, queue -> vm.play(song, queue) },
                onSongAction = onSongAction,
                onMoveSongs = { fileDialog = FileDialog.MoveSongs(it) },
                onDeleteSongs = { runFileOp(FileOp.DeleteSongs(it)) },
                favorites = favorites,
                onAddToPlaylist = { fileDialog = FileDialog.AddToPlaylist(it) },
                onPlayNext = vm::playNext,
                onAddToQueue = vm::addToQueue,
                onFavorite = { list -> vm.setFavorite(list, favorite = !list.all { it.id in favorites }) },
            )

            Screen.PLAYLISTS -> PlaylistsScreen(
                playlists = playlists,
                favoriteCount = favoriteSongs.size,
                recentCount = recentSongs.size,
                mostPlayedCount = mostPlayed.size,
                menu = menuActions,
                miniPlayer = miniPlayer,
                onOpen = {
                    openList = it
                    screen = Screen.PLAYLIST
                },
                onNewPlaylist = { fileDialog = FileDialog.NewPlaylist(emptyList()) },
                onRename = { fileDialog = FileDialog.RenamePlaylist(it.id, it.name) },
                onDelete = { fileDialog = FileDialog.DeletePlaylist(it.id, it.name) },
            )

            Screen.PLAYLIST -> {
                val id = openList
                val own = playlists.firstOrNull { it.id == id }
                val back = { screen = lastMain }
                val listSongs = when {
                    id == SmartList.FAVORITES -> favoriteSongs
                    id == SmartList.RECENT -> recentSongs
                    id == SmartList.MOST_PLAYED -> mostPlayed.map { it.first }
                    id?.startsWith(BrowseList.ARTIST) == true ->
                        artists.firstOrNull { it.first == id.removePrefix(BrowseList.ARTIST) }?.second.orEmpty()
                    id?.startsWith(BrowseList.ALBUM) == true ->
                        albums.firstOrNull { it.name == id.removePrefix(BrowseList.ALBUM) }?.songs.orEmpty()
                    else -> own?.let { vm.songsOf(it) } ?: emptyList()
                }
                if (id == null || (own == null && !id.startsWith("@"))) {
                    LaunchedEffect(Unit) { back() }
                } else {
                    val plays = remember(mostPlayed) { mostPlayed.associate { it.first.id to it.second } }
                    PlaylistDetailScreen(
                        title = when {
                            id == SmartList.FAVORITES -> "Favoritas"
                            id == SmartList.RECENT -> "Recientes"
                            id == SmartList.MOST_PLAYED -> "Más escuchadas"
                            id.startsWith(BrowseList.ARTIST) -> id.removePrefix(BrowseList.ARTIST)
                            id.startsWith(BrowseList.ALBUM) -> id.removePrefix(BrowseList.ALBUM)
                            else -> own?.name ?: ""
                        },
                        songs = listSongs,
                        editable = own != null,
                        currentSongId = state.currentSongId,
                        favorites = favorites,
                        supporting = { song ->
                            when {
                                id == SmartList.MOST_PLAYED -> {
                                    val n = plays[song.id] ?: 0
                                    "${song.artist} · " + if (n == 1) "1 escucha" else "$n escuchas"
                                }
                                id.startsWith(BrowseList.ARTIST) -> "${song.album} · ${formatTime(song.durationMs)}"
                                else -> null
                            }
                        },
                        emptyText = when (id) {
                            SmartList.FAVORITES -> "Aún no tiene favoritas. Pulse el corazón en la pantalla de reproducción o use el menú de una canción."
                            SmartList.RECENT, SmartList.MOST_PLAYED -> "Aquí aparecerán las canciones que vaya escuchando."
                            else -> if (id.startsWith("@")) "No hay canciones." else "Esta lista está vacía. Mantenga pulsadas canciones en «Canciones» y elija «Añadir a una lista»."
                        },
                        miniPlayer = miniPlayer,
                        onBack = back,
                        onPlayAll = { shuffle -> vm.playAll(listSongs, shuffle) },
                        onSongClick = { song -> vm.play(song, listSongs) },
                        onSongAction = onSongAction,
                        onReorder = { ids -> own?.let { vm.reorderPlaylist(it.id, ids) } },
                        onRemove = { song -> own?.let { vm.removeFromPlaylist(it.id, setOf(song.id)) } },
                        onRename = own?.let { p -> { fileDialog = FileDialog.RenamePlaylist(p.id, p.name) } },
                        onDelete = own?.let { p -> { fileDialog = FileDialog.DeletePlaylist(p.id, p.name) } },
                        onClearHistory = if (id == SmartList.RECENT || id == SmartList.MOST_PLAYED) vm::clearHistory else null,
                    )
                }
            }

            Screen.FOLDERS -> FoldersScreen(
                folders = folders,
                onNewFolder = { fileDialog = FileDialog.NewFolder },
                onRenameFolder = { fileDialog = FileDialog.RenameFolder(it) },
                onDeleteFolders = { list ->
                    val count = folders.filter { it.first in list }.sumOf { it.second }
                    fileDialog = FileDialog.DeleteFolders(list, count)
                },
                menu = menuActions,
                miniPlayer = miniPlayer,
                activeFilter = folderFilter,
                onShowFolders = {
                    vm.setFolderFilter(it)
                    screen = Screen.SONGS
                },
            )

            Screen.SETTINGS -> SettingsScreen(
                settings = settings,
                onChange = vm::updateSettings,
                onCheckUpdates = menuActions.onCheckUpdates,
                onOpenEqualizer = { showEq = true },
                onBack = { screen = lastMain },
            )

            Screen.ARTISTS -> ArtistsScreen(
                artists = artists,
                menu = menuActions,
                miniPlayer = miniPlayer,
                onOpen = {
                    openList = BrowseList.ARTIST + it
                    screen = Screen.PLAYLIST
                },
            )

            Screen.ALBUMS -> AlbumsScreen(
                albums = albums,
                menu = menuActions,
                miniPlayer = miniPlayer,
                onOpen = {
                    openList = BrowseList.ALBUM + it
                    screen = Screen.PLAYLIST
                },
            )

            Screen.ABOUT -> AboutScreen(onBack = { screen = lastMain })
        }
    }
}

internal class MenuActions(
    val onMenu: () -> Unit,
    val onRefresh: () -> Unit,
    val onSettings: () -> Unit,
    val onAbout: () -> Unit,
    val onImport: () -> Unit,
    val onCheckUpdates: () -> Unit,
)

@Composable
private fun AppDrawer(
    current: Screen,
    songCount: Int,
    folderCount: Int,
    playlistCount: Int,
    artistCount: Int,
    albumCount: Int,
    onSelect: (Screen) -> Unit,
    onImport: () -> Unit,
) {
    ModalDrawerSheet {
        Text(
            "Reproductor",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
        )
        NavigationDrawerItem(
            label = { Text("Carpetas") },
            badge = { Text("$folderCount") },
            icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
            selected = current == Screen.FOLDERS,
            onClick = { onSelect(Screen.FOLDERS) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
        NavigationDrawerItem(
            label = { Text("Canciones") },
            badge = { Text("$songCount") },
            icon = { Icon(Icons.Filled.MusicNote, contentDescription = null) },
            selected = current == Screen.SONGS,
            onClick = { onSelect(Screen.SONGS) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
        NavigationDrawerItem(
            label = { Text("Listas y favoritas") },
            badge = { Text("$playlistCount") },
            icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
            selected = current == Screen.PLAYLISTS,
            onClick = { onSelect(Screen.PLAYLISTS) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
        NavigationDrawerItem(
            label = { Text("Artistas") },
            badge = { Text("$artistCount") },
            icon = { Icon(Icons.Filled.Person, contentDescription = null) },
            selected = current == Screen.ARTISTS,
            onClick = { onSelect(Screen.ARTISTS) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
        NavigationDrawerItem(
            label = { Text("Álbumes") },
            badge = { Text("$albumCount") },
            icon = { Icon(Icons.Filled.Album, contentDescription = null) },
            selected = current == Screen.ALBUMS,
            onClick = { onSelect(Screen.ALBUMS) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
        NavigationDrawerItem(
            label = { Text("Importar música") },
            icon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
            selected = false,
            onClick = onImport,
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
        HorizontalDivider(Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
        NavigationDrawerItem(
            label = { Text("Ajustes") },
            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
            selected = current == Screen.SETTINGS,
            onClick = { onSelect(Screen.SETTINGS) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
        NavigationDrawerItem(
            label = { Text("Acerca de") },
            icon = { Icon(Icons.Filled.Info, contentDescription = null) },
            selected = current == Screen.ABOUT,
            onClick = { onSelect(Screen.ABOUT) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
    }
}

/** Barra superior común: botón de menú, título y menú de tres puntos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainTopBar(title: String, subtitle: String, menu: MenuActions) {
    var overflowOpen by remember { mutableStateOf(false) }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = menu.onMenu) {
                Icon(Icons.Filled.Menu, contentDescription = "Menú")
            }
        },
        title = {
            Column {
                Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        actions = {
            Box {
                IconButton(onClick = { overflowOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Más opciones")
                }
                DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Importar música") },
                        leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
                        onClick = { overflowOpen = false; menu.onImport() },
                    )
                    DropdownMenuItem(
                        text = { Text("Actualizar biblioteca") },
                        leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                        onClick = { overflowOpen = false; menu.onRefresh() },
                    )
                    DropdownMenuItem(
                        text = { Text("Ajustes") },
                        leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        onClick = { overflowOpen = false; menu.onSettings() },
                    )
                    DropdownMenuItem(
                        text = { Text("Buscar actualizaciones") },
                        leadingIcon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
                        onClick = { overflowOpen = false; menu.onCheckUpdates() },
                    )
                    DropdownMenuItem(
                        text = { Text("Acerca de") },
                        leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                        onClick = { overflowOpen = false; menu.onAbout() },
                    )
                }
            }
        },
    )
}

@Composable
private fun PermissionScreen(onRequest: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.MusicNote,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Para mostrar su música, la aplicación necesita permiso para leer los archivos de audio del teléfono.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRequest) { Text("Conceder permiso") }
        Spacer(Modifier.height(12.dp))
        Text(
            "Si lo rechazó antes, actívelo en Ajustes › Aplicaciones › Reproductor › Permisos › Música y audio.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LibraryScreen(
    songs: List<Song>,
    totalSongs: Int,
    folderFilter: Set<String>,
    loading: Boolean,
    state: PlayerState,
    menu: MenuActions,
    miniPlayer: @Composable () -> Unit,
    onClearFolder: () -> Unit,
    onSongClick: (Song, List<Song>) -> Unit,
    onSongAction: (Song, SongAction) -> Unit,
    onMoveSongs: (List<Song>) -> Unit,
    onDeleteSongs: (List<Song>) -> Unit,
    favorites: Set<Long>,
    onAddToPlaylist: (List<Song>) -> Unit,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onFavorite: (List<Song>) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(songs, query) {
        if (query.isBlank()) songs else songs.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
        }
    }
    // Selección múltiple: se activa manteniendo pulsada una canción.
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val selecting = selectedIds.isNotEmpty()
    val selectedSongs = filtered.filter { it.id in selectedIds }
    BackHandler(enabled = selecting) { selectedIds = emptySet() }

    Scaffold(
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
                if (selecting) {
                    SelectionTopBar(
                        count = selectedIds.size,
                        onClose = { selectedIds = emptySet() },
                        onSelectAll = { selectedIds = filtered.map { it.id }.toSet() },
                    ) {
                        IconButton(onClick = {
                            selectedSongs.firstOrNull()?.let { onSongClick(it, selectedSongs) }
                            selectedIds = emptySet()
                        }) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Reproducir selección")
                        }
                        IconButton(onClick = {
                            onAddToPlaylist(selectedSongs)
                            selectedIds = emptySet()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Añadir a una lista")
                        }
                        Box {
                            var more by remember { mutableStateOf(false) }
                            IconButton(onClick = { more = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Más acciones")
                            }
                            val act: (action: (List<Song>) -> Unit) -> Unit = { action ->
                                more = false
                                action(selectedSongs)
                                selectedIds = emptySet()
                            }
                            DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                                DropdownMenuItem(
                                    text = { Text("Reproducir a continuación") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null) },
                                    onClick = { act(onPlayNext) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Añadir a la cola") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                                    onClick = { act(onAddToQueue) },
                                )
                                val allFav = selectedSongs.isNotEmpty() && selectedSongs.all { it.id in favorites }
                                DropdownMenuItem(
                                    text = { Text(if (allFav) "Quitar de Favoritas" else "Añadir a Favoritas") },
                                    leadingIcon = {
                                        Icon(
                                            if (allFav) Icons.Filled.FavoriteBorder else Icons.Filled.Favorite,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = { act(onFavorite) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Mover a carpeta") },
                                    leadingIcon = { Icon(Icons.Filled.DriveFileMove, contentDescription = null) },
                                    onClick = { act(onMoveSongs) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Eliminar") },
                                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                    onClick = { act(onDeleteSongs) },
                                )
                            }
                        }
                    }
                } else {
                    MainTopBar(
                        title = when (folderFilter.size) {
                            0 -> "Mi música"
                            1 -> folderFilter.first().substringAfterLast('/')
                            else -> "${folderFilter.size} carpetas"
                        },
                        subtitle = "${songs.size} canciones",
                        menu = menu,
                    )
                }
                if (folderFilter.isNotEmpty()) {
                    InputChip(
                        selected = true,
                        onClick = onClearFolder,
                        label = {
                            Text(
                                folderFilter.joinToString(", ") { it.substringAfterLast('/') },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Quitar filtro") },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    placeholder = { Text("Buscar canción, artista o álbum") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Borrar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                )
            }
        },
        bottomBar = miniPlayer,
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                loading && totalSongs == 0 ->
                    CircularProgressIndicator(Modifier.align(Alignment.Center))

                totalSongs == 0 -> Column(
                    Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "No se encontró música en el teléfono.\nCopie archivos MP3 a la carpeta Música o Descargas.",
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = menu.onRefresh) { Text("Volver a buscar") }
                }

                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(filtered, key = { it.id }) { song ->
                        val isSelected = song.id in selectedIds
                        SongRow(
                            song = song,
                            isCurrent = song.id == state.currentSongId,
                            selecting = selecting,
                            selected = isSelected,
                            onClick = {
                                if (selecting) {
                                    selectedIds = if (isSelected) selectedIds - song.id else selectedIds + song.id
                                } else {
                                    onSongClick(song, filtered)
                                }
                            },
                            onLongClick = { selectedIds = selectedIds + song.id },
                            onAction = { onSongAction(song, it) },
                            isFavorite = song.id in favorites,
                        )
                    }
                }
            }
        }
    }
}

/** Barra superior que se muestra mientras hay elementos seleccionados. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Cancelar selección")
            }
        },
        title = { Text("$count seleccionadas") },
        actions = {
            IconButton(onClick = onSelectAll) {
                Icon(Icons.Filled.SelectAll, contentDescription = "Seleccionar todo")
            }
            actions()
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    )
}

@Composable
private fun FoldersScreen(
    folders: List<Pair<String, Int>>,
    menu: MenuActions,
    miniPlayer: @Composable () -> Unit,
    activeFilter: Set<String>,
    onShowFolders: (Set<String>) -> Unit,
    onNewFolder: () -> Unit,
    onRenameFolder: (String) -> Unit,
    onDeleteFolders: (List<String>) -> Unit,
) {
    var selected by remember { mutableStateOf(emptySet<String>()) }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }

    Scaffold(
        topBar = {
            if (selecting) {
                SelectionTopBar(
                    count = selected.size,
                    onClose = { selected = emptySet() },
                    onSelectAll = { selected = folders.map { it.first }.toSet() },
                ) {
                    IconButton(onClick = {
                        onShowFolders(selected)
                        selected = emptySet()
                    }) {
                        Icon(Icons.Filled.FilterList, contentDescription = "Mostrar sus canciones")
                    }
                    IconButton(onClick = {
                        onDeleteFolders(selected.toList())
                        selected = emptySet()
                    }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Eliminar carpetas")
                    }
                }
            } else {
                MainTopBar("Carpetas", "${folders.size} carpetas", menu)
            }
        },
        bottomBar = miniPlayer,
        floatingActionButton = {
            if (!selecting) {
                ExtendedFloatingActionButton(
                    onClick = onNewFolder,
                    icon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                    text = { Text("Nueva carpeta") },
                )
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            items(folders, key = { it.first }) { (path, count) ->
                var menuOpen by remember { mutableStateOf(false) }
                val isSelected = path in selected
                val isActive = path in activeFilter
                ListItem(
                    modifier = Modifier.combinedClickable(
                        onClick = {
                            if (selecting) {
                                selected = if (isSelected) selected - path else selected + path
                            } else {
                                onShowFolders(setOf(path))
                            }
                        },
                        onLongClick = { selected = selected + path },
                    ),
                    colors = ListItemDefaults.colors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    ),
                    leadingContent = {
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.tertiaryContainer
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (isSelected) Icons.Filled.Check else Icons.Filled.Folder,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    },
                    headlineContent = {
                        Text(
                            path.substringAfterLast('/'),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (isActive) MaterialTheme.colorScheme.primary else Color.Unspecified,
                            fontWeight = if (isActive) FontWeight.Bold else null,
                        )
                    },
                    supportingContent = {
                        Text(
                            "$path · " + if (count == 1) "1 canción" else "$count canciones",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        if (!selecting) {
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "Opciones de carpeta")
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Renombrar") },
                                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                        enabled = '/' in path || count == 0,
                                        onClick = { menuOpen = false; onRenameFolder(path) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Eliminar") },
                                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                        onClick = { menuOpen = false; onDeleteFolders(listOf(path)) },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubScreen(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) { content() }
    }
}

@Composable
private fun SettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onBack: () -> Unit,
) {
    SubScreen("Ajustes", onBack) {
        SettingsSection("Apariencia")
        ThemeMode.entries.forEach { mode ->
            RadioRow(mode.label, settings.theme == mode) { onChange(settings.copy(theme = mode)) }
        }
        SwitchRow(
            title = "Colores dinámicos",
            subtitle = "Usa los colores de su fondo de pantalla (Material You).",
            checked = settings.dynamicColor,
        ) { onChange(settings.copy(dynamicColor = it)) }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SettingsSection("Ordenar canciones por")
        SortOrder.entries.forEach { order ->
            RadioRow(order.label, settings.sortOrder == order) { onChange(settings.copy(sortOrder = order)) }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SettingsSection("Ocultar audios cortos")
        listOf(0 to "Mostrar todos", 15 to "Menos de 15 segundos", 30 to "Menos de 30 segundos", 60 to "Menos de 1 minuto")
            .forEach { (sec, label) ->
                RadioRow(label, settings.minDurationSec == sec) { onChange(settings.copy(minDurationSec = sec)) }
            }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SettingsSection("Reproducción")
        SwitchRow(
            title = "Pausar al desconectar auriculares",
            subtitle = "También al desconectar el Bluetooth.",
            checked = settings.pauseOnUnplug,
        ) { onChange(settings.copy(pauseOnUnplug = it)) }
        SwitchRow(
            title = "Saltar silencios",
            subtitle = "Omite las partes en silencio de las canciones.",
            checked = settings.skipSilence,
        ) { onChange(settings.copy(skipSilence = it)) }
        SwitchRow(
            title = "Controlar canciones con botones de volumen",
            subtitle = "Mantenga Vol+ o Vol− 600 ms mientras suena música. Las pulsaciones breves ajustan el volumen.",
            checked = settings.volumeButtonTrackControl,
        ) { onChange(settings.copy(volumeButtonTrackControl = it)) }
        val context = LocalContext.current
        ListItem(
            modifier = Modifier.clickable {
                context.startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            headlineContent = { Text("Autorizar el control de teclas") },
            supportingContent = {
                Text(
                    "Para usar esta función en segundo plano, active «Control de canciones con botones de volumen» " +
                        "en Accesibilidad. Android requiere su autorización explícita; el servicio solo filtra " +
                        "Vol+ y Vol− y no lee el contenido de la pantalla."
                )
            },
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ListItem(
                modifier = Modifier.clickable {
                    val intent = Intent(
                        AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                },
                headlineContent = { Text("Permitir ajustes restringidos") },
                supportingContent = {
                    Text(
                        "Si Android mostró «A la app se le negó el acceso», abra la ficha de la app, " +
                            "pulse el menú ⋮ y elija «Permitir ajustes restringidos». Android puede pedir " +
                            "confirmación; no es posible conceder este permiso automáticamente."
                    )
                },
            )
        }
        ListItem(
            modifier = Modifier.clickable(onClick = onOpenEqualizer),
            leadingContent = { Icon(Icons.Filled.GraphicEq, contentDescription = null) },
            headlineContent = { Text("Ecualizador") },
            supportingContent = { Text("Preajustes, bandas y refuerzo de graves.") },
        )
        SwitchRow(
            title = "Continuar donde lo dejó",
            subtitle = "Al abrir la app, deja preparada la última canción en el mismo punto.",
            checked = settings.resumeLast,
        ) { onChange(settings.copy(resumeLast = it)) }
        SwitchRow(
            title = "Mantener la pantalla encendida",
            subtitle = "Mientras está abierta la pantalla de reproducción.",
            checked = settings.keepScreenOn,
        ) { onChange(settings.copy(keepScreenOn = it)) }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SettingsSection("Actualizaciones")
        SwitchRow(
            title = "Buscar actualizaciones al abrir",
            subtitle = "Comprueba si hay una versión nueva cada vez que entra en la app.",
            checked = settings.autoCheckUpdates,
        ) { onChange(settings.copy(autoCheckUpdates = it)) }
        ListItem(
            modifier = Modifier.clickable(onClick = onCheckUpdates),
            leadingContent = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
            headlineContent = { Text("Buscar actualizaciones ahora") },
            supportingContent = { Text("Versión instalada: ${BuildConfig.VERSION_NAME}") },
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsSection(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onSelect),
        headlineContent = { Text(label) },
        leadingContent = { RadioButton(selected = selected, onClick = onSelect) },
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.clickable { onChange(!checked) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
    )
}

@Composable
private fun AboutScreen(onBack: () -> Unit) {
    SubScreen("Acerca de", onBack) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(12.dp))
            Text("Reproductor", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Versión ${BuildConfig.VERSION_NAME}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Text(
                "Reproductor de música local para Android, hecho en Kotlin con Jetpack Compose y Media3.",
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun SongRow(
    song: Song,
    isCurrent: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAction: (SongAction) -> Unit,
    isFavorite: Boolean = false,
    supporting: String? = null,
    extraMenu: @Composable (closeMenu: () -> Unit) -> Unit = {},
) {
    val accent = if (isCurrent) MaterialTheme.colorScheme.primary else Color.Unspecified
    var menuOpen by remember { mutableStateOf(false) }
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = ListItemDefaults.colors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        leadingContent = {
            if (selected) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                }
            } else {
                Artwork(song.artworkUri, 48.dp)
            }
        },
        headlineContent = {
            Text(
                song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = accent,
                fontWeight = if (isCurrent) FontWeight.Bold else null,
            )
        },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isFavorite) {
                    Icon(
                        Icons.Filled.Favorite,
                        contentDescription = "Favorita",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp).padding(end = 2.dp),
                    )
                }
                Text(
                    supporting ?: "${song.artist} · ${formatTime(song.durationMs)}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        trailingContent = {
            if (!selecting) {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Opciones de la canción")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Reproducir a continuación") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null) },
                            onClick = { menuOpen = false; onAction(SongAction.PLAY_NEXT) },
                        )
                        DropdownMenuItem(
                            text = { Text("Añadir a la cola") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                            onClick = { menuOpen = false; onAction(SongAction.ADD_QUEUE) },
                        )
                        DropdownMenuItem(
                            text = { Text("Añadir a una lista…") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
                            onClick = { menuOpen = false; onAction(SongAction.ADD_PLAYLIST) },
                        )
                        DropdownMenuItem(
                            text = { Text(if (isFavorite) "Quitar de Favoritas" else "Añadir a Favoritas") },
                            leadingIcon = {
                                Icon(
                                    if (isFavorite) Icons.Filled.FavoriteBorder else Icons.Filled.Favorite,
                                    contentDescription = null,
                                )
                            },
                            onClick = { menuOpen = false; onAction(SongAction.FAVORITE) },
                        )
                        extraMenu { menuOpen = false }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Editar etiquetas") },
                            leadingIcon = { Icon(Icons.Filled.Sell, contentDescription = null) },
                            onClick = { menuOpen = false; onAction(SongAction.EDIT_TAGS) },
                        )
                        DropdownMenuItem(
                            text = { Text("Cambiar nombre") },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = { menuOpen = false; onAction(SongAction.RENAME) },
                        )
                        DropdownMenuItem(
                            text = { Text("Mover a carpeta") },
                            leadingIcon = { Icon(Icons.Filled.DriveFileMove, contentDescription = null) },
                            onClick = { menuOpen = false; onAction(SongAction.MOVE) },
                        )
                        DropdownMenuItem(
                            text = { Text("Eliminar") },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            onClick = { menuOpen = false; onAction(SongAction.DELETE) },
                        )
                    }
                }
            }
        },
    )
}

@Composable
internal fun MiniPlayer(
    state: PlayerState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
) {
    Surface(tonalElevation = 6.dp, modifier = Modifier.clickable(onClick = onOpen)) {
        Column(Modifier.navigationBarsPadding()) {
            LinearProgressIndicator(
                progress = {
                    if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(state.artworkUri, 44.dp)
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                ) {
                    Text(state.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(
                        state.artist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = onPlayPause) {
                    Icon(
                        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pausar" else "Reproducir",
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Siguiente")
                }
            }
        }
    }
}

@Composable
private fun NowPlayingScreen(
    state: PlayerState,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenLyrics: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    onSpeed: (Float) -> Unit,
    keepScreenOn: Boolean,
    sleepTimer: SleepTimer?,
    onSleepTimer: (Int) -> Unit,
    onSeek: (Long) -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val swipeOffset = remember { Animatable(0f) }
    val swipeThreshold = with(LocalDensity.current) { 96.dp.toPx() }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var sleepMenuOpen by remember { mutableStateOf(false) }
    val view = LocalView.current
    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
    // Reloj para la cuenta atrás del temporizador.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sleepTimer) {
        while (sleepTimer?.endAtMs != null) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Cerrar")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                // Temporizador de apagado
                Box {
                    TextButton(onClick = { sleepMenuOpen = true }) {
                        Icon(
                            Icons.Filled.Bedtime,
                            contentDescription = "Temporizador de apagado",
                            modifier = Modifier.size(18.dp),
                            tint = if (sleepTimer != null) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val label = when {
                            sleepTimer == null -> null
                            sleepTimer.endAtMs == null -> "Fin canción"
                            else -> formatTime((sleepTimer.endAtMs - now).coerceAtLeast(0L) + 999)
                        }
                        if (label != null) {
                            Spacer(Modifier.size(6.dp))
                            Text(label)
                        }
                    }
                    DropdownMenu(expanded = sleepMenuOpen, onDismissRequest = { sleepMenuOpen = false }) {
                        Text(
                            "Detener la música en…",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        listOf(5, 10, 15, 30, 45, 60, 90).forEach { minutes ->
                            DropdownMenuItem(
                                text = { Text("$minutes minutos") },
                                onClick = {
                                    sleepMenuOpen = false
                                    onSleepTimer(minutes)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Al terminar la canción") },
                            onClick = {
                                sleepMenuOpen = false
                                onSleepTimer(PlaybackService.END_OF_TRACK)
                            },
                        )
                        if (sleepTimer != null) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Desactivar temporizador") },
                                leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null) },
                                onClick = {
                                    sleepMenuOpen = false
                                    onSleepTimer(0)
                                },
                            )
                        }
                    }
                }
                // Velocidad de reproducción
                Box {
                    TextButton(onClick = { speedMenuOpen = true }) {
                        Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(formatSpeed(state.speed))
                    }
                    DropdownMenu(expanded = speedMenuOpen, onDismissRequest = { speedMenuOpen = false }) {
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { speed ->
                            DropdownMenuItem(
                                text = { Text(if (speed == 1f) "Normal (1x)" else formatSpeed(speed)) },
                                trailingIcon = {
                                    if (speed == state.speed) Icon(Icons.Filled.Check, contentDescription = null)
                                },
                                onClick = {
                                    speedMenuOpen = false
                                    onSpeed(speed)
                                },
                            )
                        }
                    }
                }
                }
            }
            Spacer(Modifier.weight(1f))
            // Deslizar la carátula a la izquierda o la derecha cambia de canción.
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = swipeOffset.value
                        alpha = 1f - (kotlin.math.abs(swipeOffset.value) / (size.width.coerceAtLeast(1f))) * 0.6f
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val offset = swipeOffset.value
                                scope.launch {
                                    when {
                                        offset < -swipeThreshold -> {
                                            swipeOffset.animateTo(-size.width.toFloat())
                                            onSwipeNext()
                                            swipeOffset.snapTo(size.width.toFloat())
                                        }
                                        offset > swipeThreshold -> {
                                            swipeOffset.animateTo(size.width.toFloat())
                                            onSwipePrevious()
                                            swipeOffset.snapTo(-size.width.toFloat())
                                        }
                                    }
                                    swipeOffset.animateTo(0f)
                                }
                            },
                            onDragCancel = { scope.launch { swipeOffset.animateTo(0f) } },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                scope.launch { swipeOffset.snapTo(swipeOffset.value + dragAmount) }
                            },
                        )
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Artwork(
                    state.artworkUri,
                    size = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    corner = 24.dp,
                )
                Spacer(Modifier.height(32.dp))
                Text(
                    state.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    state.artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(24.dp))

            var dragPosition by remember { mutableStateOf<Float?>(null) }
            val duration = state.durationMs.coerceAtLeast(1L).toFloat()
            Slider(
                value = (dragPosition ?: state.positionMs.toFloat()).coerceIn(0f, duration),
                onValueChange = { dragPosition = it },
                onValueChangeFinished = {
                    dragPosition?.let { onSeek(it.toLong()) }
                    dragPosition = null
                },
                valueRange = 0f..duration,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(dragPosition?.toLong() ?: state.positionMs), style = MaterialTheme.typography.bodySmall)
                Text(formatTime(state.durationMs), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(16.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val active = MaterialTheme.colorScheme.primary
                val inactive = MaterialTheme.colorScheme.onSurfaceVariant
                IconButton(onClick = onShuffle) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = "Aleatorio",
                        tint = if (state.shuffle) active else inactive,
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "Anterior", modifier = Modifier.size(36.dp))
                }
                FilledIconButton(
                    onClick = onPlayPause,
                    modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(),
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pausar" else "Reproducir",
                        modifier = Modifier.size(40.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Siguiente", modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = onRepeat) {
                    Icon(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = "Repetir",
                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) active else inactive,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isFavorite) "Quitar de Favoritas" else "Añadir a Favoritas",
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onAddToPlaylist) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Añadir a una lista")
                }
                IconButton(onClick = onOpenLyrics) {
                    Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = "Letra")
                }
                IconButton(onClick = onOpenEqualizer) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = "Ecualizador")
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Cola de reproducción")
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun Artwork(
    uri: Uri?,
    size: Dp?,
    modifier: Modifier = Modifier,
    corner: Dp = 8.dp,
) {
    val sized = if (size != null) modifier.size(size) else modifier
    Box(
        sized
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.fillMaxSize(0.5f),
        )
        if (uri != null) {
            AsyncImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun formatSpeed(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}x" else "${speed}x"

internal fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
