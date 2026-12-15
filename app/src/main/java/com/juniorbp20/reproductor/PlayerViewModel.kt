package com.juniorbp20.reproductor

import android.app.Application
import android.content.ComponentName
import android.content.IntentSender
import android.net.Uri
import android.os.Bundle
import androidx.media3.session.SessionCommand
import android.os.Build
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlayerState(
    val currentSongId: Long? = null,
    val title: String = "",
    val artist: String = "",
    val artworkUri: android.net.Uri? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val speed: Float = 1f,
)

/** Una canción de la cola de reproducción. [key] es único aunque la canción se repita. */
data class QueueEntry(
    val key: String,
    /** Posición real en la lista del reproductor (puede diferir del orden mostrado en aleatorio). */
    val index: Int,
    val songId: Long?,
    val title: String,
    val artist: String,
    val artworkUri: Uri?,
)

/** Álbum agrupado a partir de las etiquetas de las canciones. */
data class Album(val name: String, val artist: String, val artworkUri: Uri?, val songs: List<Song>)

/** Temporizador de apagado: [endAtMs] es la hora de parada, o null si es "al terminar la canción". */
data class SleepTimer(val endAtMs: Long?)

class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private val _songs = MutableStateFlow<List<Song>>(emptyList())

    private val settingsRepo = SettingsRepository(app)
    private val _settings = MutableStateFlow(settingsRepo.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    /** Canciones ya filtradas y ordenadas según los ajustes. */
    val songs: StateFlow<List<Song>> = combine(_songs, _settings) { all, s -> all.applySettings(s) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // ---- Favoritas, listas e historial ----

    private val library = LibraryStore(app)

    private val _favorites = MutableStateFlow(library.loadFavorites())
    val favorites: StateFlow<Set<Long>> = _favorites.asStateFlow()

    private val _playlists = MutableStateFlow(library.loadPlaylists())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _stats = MutableStateFlow(library.loadStats())

    // El servicio apunta las escuchas aunque la app esté cerrada; aquí se recogen.
    private val libraryListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == LibraryStore.KEY_STATS || key == null) _stats.value = library.loadStats()
    }

    // Solo canciones visibles: así las listas respetan la duración mínima de los ajustes.
    private val songsById: StateFlow<Map<Long, Song>> = songs
        .map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Canciones favoritas, en el orden de la biblioteca. */
    val favoriteSongs: StateFlow<List<Song>> = combine(songs, _favorites) { list, fav ->
        list.filter { it.id in fav }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Últimas canciones escuchadas, de la más reciente a la más antigua. */
    val recentSongs: StateFlow<List<Song>> = combine(songsById, _stats) { byId, stats ->
        stats.entries.sortedByDescending { it.value.lastPlayedMs }
            .mapNotNull { byId[it.key] }
            .take(SMART_LIST_SIZE)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Canciones más escuchadas, con su número de escuchas. */
    val mostPlayed: StateFlow<List<Pair<Song, Int>>> = combine(songsById, _stats) { byId, stats ->
        stats.entries.sortedWith(
            compareByDescending<Map.Entry<Long, PlayStat>> { it.value.count }
                .thenByDescending { it.value.lastPlayedMs }
        ).mapNotNull { e -> byId[e.key]?.let { it to e.value.count } }
            .take(SMART_LIST_SIZE)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Artistas con sus canciones, por orden alfabético. */
    val artists: StateFlow<List<Pair<String, List<Song>>>> = songs.map { list ->
        list.groupBy { it.artist.ifBlank { "Artista desconocido" } }
            .toList()
            .sortedBy { it.first.lowercase() }
            .map { (name, s) -> name to s.sortedWith(compareBy({ it.album.lowercase() }, { it.title.lowercase() })) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Álbumes con sus canciones, por orden alfabético. */
    val albums: StateFlow<List<Album>> = songs.map { list ->
        list.groupBy { it.album.ifBlank { UNKNOWN_ALBUM } }
            .map { (name, s) ->
                val byArtist = s.groupingBy { it.artist }.eachCount()
                val artist = if (byArtist.size == 1) byArtist.keys.first() else "Varios artistas"
                Album(name, artist, s.first().artworkUri, s.sortedBy { it.title.lowercase() })
            }
            .sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // ---- Letras ----

    /** Letra de la canción [songId]; null mientras se lee, [Lyrics] vacía si no tiene. */
    data class LyricsState(val songId: Long, val lyrics: Lyrics?, val loading: Boolean)

    private val _lyrics = MutableStateFlow<LyricsState?>(null)
    val lyrics: StateFlow<LyricsState?> = _lyrics.asStateFlow()

    fun loadLyrics(songId: Long) {
        if (_lyrics.value?.songId == songId) return
        // Sin filtrar: la canción que suena puede estar oculta por la duración mínima.
        val song = _songs.value.firstOrNull { it.id == songId }
        _lyrics.value = LyricsState(songId, null, loading = song != null)
        if (song == null) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { LyricsReader.read(getApplication(), song.uri) }
            if (_lyrics.value?.songId == songId) _lyrics.value = LyricsState(songId, result, loading = false)
        }
    }

    // ---- Ecualizador ----

    private val eqStore = EqStore(app)
    private val _eqInfo = MutableStateFlow(eqStore.loadInfo())
    /** Bandas y preajustes del teléfono (null hasta que el servicio los publique). */
    val eqInfo: StateFlow<EqInfo?> = _eqInfo.asStateFlow()
    private val _eq = MutableStateFlow(eqStore.load())
    val eq: StateFlow<EqSettings> = _eq.asStateFlow()

    fun refreshEqInfo() {
        _eqInfo.value = eqStore.loadInfo()
    }

    fun setEq(settings: EqSettings) {
        _eq.value = settings
        eqStore.save(settings)
    }

    fun songsOf(playlist: Playlist): List<Song> {
        val byId = songsById.value
        return playlist.songIds.mapNotNull { byId[it] }
    }

    fun toggleFavorite(songId: Long) {
        val fav = _favorites.value
        setFavorites(if (songId in fav) fav - songId else fav + songId)
    }

    /** Marca o desmarca varias canciones como favoritas. */
    fun setFavorite(list: List<Song>, favorite: Boolean) {
        val ids = list.map { it.id }.toSet()
        setFavorites(if (favorite) _favorites.value + ids else _favorites.value - ids)
        _messages.tryEmit(
            if (favorite) "Añadidas a Favoritas" else "Quitadas de Favoritas"
        )
    }

    private fun setFavorites(ids: Set<Long>) {
        _favorites.value = ids
        library.saveFavorites(ids)
    }

    /** Crea una lista (opcionalmente con canciones) y devuelve su id. */
    fun createPlaylist(name: String, initial: List<Song> = emptyList()): String? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val p = Playlist(library.newPlaylistId(), clean, initial.map { it.id }.distinct())
        setPlaylists(_playlists.value + p)
        _messages.tryEmit(
            if (initial.isEmpty()) "Lista «$clean» creada"
            else "Lista «$clean» creada con ${initial.size} canciones"
        )
        return p.id
    }

    fun renamePlaylist(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        setPlaylists(_playlists.value.map { if (it.id == id) it.copy(name = clean) else it })
    }

    fun deletePlaylist(id: String) {
        setPlaylists(_playlists.value.filterNot { it.id == id })
        _messages.tryEmit("Lista eliminada")
    }

    fun addToPlaylist(id: String, list: List<Song>) {
        val target = _playlists.value.firstOrNull { it.id == id } ?: return
        val newIds = list.map { it.id }.filterNot { it in target.songIds }.distinct()
        setPlaylists(_playlists.value.map {
            if (it.id == id) it.copy(songIds = it.songIds + newIds) else it
        })
        _messages.tryEmit(
            when {
                newIds.isEmpty() -> "Ya estaban en «${target.name}»"
                newIds.size == 1 -> "Añadida a «${target.name}»"
                else -> "${newIds.size} canciones añadidas a «${target.name}»"
            }
        )
    }

    fun removeFromPlaylist(id: String, songIds: Set<Long>) {
        setPlaylists(_playlists.value.map {
            if (it.id == id) it.copy(songIds = it.songIds.filterNot { s -> s in songIds }) else it
        })
    }

    /** Guarda el nuevo orden de una lista tras arrastrar sus canciones. */
    fun reorderPlaylist(id: String, orderedIds: List<Long>) {
        setPlaylists(_playlists.value.map { p ->
            if (p.id != id) p else {
                // Se conservan las canciones que no se ven (p. ej. ocultas por duración).
                val hidden = p.songIds.filterNot { it in orderedIds }
                p.copy(songIds = orderedIds + hidden)
            }
        })
    }

    private fun setPlaylists(lists: List<Playlist>) {
        _playlists.value = lists
        library.savePlaylists(lists)
    }

    fun clearHistory() {
        library.clearStats()
        _stats.value = emptyMap()
        _messages.tryEmit("Historial borrado")
    }

    private val _update = MutableStateFlow<UpdateInfo?>(null)
    /** Actualización pendiente de ofrecer al usuario (null si no hay). */
    val update: StateFlow<UpdateInfo?> = _update.asStateFlow()
    private var dismissedUpdateCode = 0

    /** Comprueba si hay versión nueva. Si [manual] es false, no repite una ya descartada. */
    suspend fun checkForUpdate(manual: Boolean): UpdateInfo? {
        val info = Updater.check()
        _update.value = info?.takeIf { manual || it.versionCode != dismissedUpdateCode }
        return info
    }

    fun dismissUpdate() {
        dismissedUpdateCode = _update.value?.versionCode ?: dismissedUpdateCode
        _update.value = null
    }

    // ---- Gestión de archivos y carpetas ----

    private val _emptyFolders = MutableStateFlow(settingsRepo.loadEmptyFolders())

    /** Todas las carpetas: las que tienen canciones y las creadas vacías. */
    val folders: StateFlow<List<Pair<String, Int>>> = combine(songs, _emptyFolders) { list, empty ->
        val counts = list.groupingBy { it.folder }.eachCount()
        (counts.keys + empty).distinct()
            .map { it to (counts[it] ?: 0) }
            .sortedBy { it.first.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var pendingOp: FileOp? = null

    fun createFolder(name: String) {
        val clean = name.trim().trim('/').replace(Regex("[\\\\:*?\"<>|]"), "")
        if (clean.isEmpty()) return
        val folder = "${Environment.DIRECTORY_MUSIC}/$clean"
        @Suppress("DEPRECATION")
        runCatching {
            java.io.File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), clean)
                .mkdirs()
        }
        setEmptyFolders(_emptyFolders.value + folder)
        _messages.tryEmit("Carpeta creada: $folder")
    }

    fun importFiles(sources: List<Uri>, targetFolder: String) {
        if (sources.isEmpty()) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _messages.tryEmit("Esta función requiere Android 10 o superior")
            return
        }
        if (!FileOps.isMovableTarget(targetFolder)) {
            _messages.tryEmit("Android no permite guardar música en esa carpeta")
            return
        }
        _messages.tryEmit(if (sources.size == 1) "Importando 1 archivo…" else "Importando ${sources.size} archivos…")
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { FileOps.importFiles(getApplication(), sources, targetFolder) }
            removeEmptyFolder(targetFolder)
            val failed = sources.size - ok
            _messages.tryEmit(
                if (failed == 0) "Importadas $ok canciones en $targetFolder"
                else "Importadas $ok canciones; $failed no se pudieron copiar"
            )
            loadSongs()
        }
    }

    fun removeEmptyFolder(folder: String) = setEmptyFolders(_emptyFolders.value - folder)

    private fun setEmptyFolders(set: Set<String>) {
        _emptyFolders.value = set
        settingsRepo.saveEmptyFolders(set)
    }

    /**
     * Prepara una operación sobre archivos y devuelve el diálogo de confirmación
     * del sistema que la interfaz debe mostrar.
     */
    fun requestFileOp(op: FileOp): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            _messages.tryEmit("Esta función requiere Android 11 o superior")
            return null
        }
        if (op is FileOp.MoveSongs && !FileOps.isMovableTarget(op.targetFolder) ||
            op is FileOp.RenameFolder && !FileOps.isMovableTarget(op.to)
        ) {
            _messages.tryEmit("Android no permite guardar música en esa carpeta")
            return null
        }
        pendingOp = op
        return FileOps.permissionRequest(getApplication(), op).intentSender
    }

    fun onFileOpResult(approved: Boolean) {
        val op = pendingOp ?: return
        pendingOp = null
        if (!approved || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        viewModelScope.launch {
            val failures = withContext(Dispatchers.IO) { FileOps.apply(getApplication(), op) }
            when (op) {
                is FileOp.MoveSongs -> removeEmptyFolder(op.targetFolder)
                is FileOp.RenameFolder -> removeEmptyFolder(op.to)
                else -> Unit
            }
            _messages.tryEmit(
                if (failures == 0) {
                    when (op) {
                        is FileOp.DeleteSongs -> "Eliminado"
                        is FileOp.RenameSong -> "Nombre cambiado"
                        is FileOp.MoveSongs -> "Movido a ${op.targetFolder}"
                        is FileOp.RenameFolder -> "Carpeta renombrada"
                        is FileOp.EditTags -> "Etiquetas guardadas"
                    }
                } else {
                    "No se pudieron modificar $failures archivo(s)"
                }
            )
            loadSongs()
        }
    }

    private val _folderFilter = MutableStateFlow(settingsRepo.loadFolderFilter())
    /** Carpetas elegidas como filtro; se guarda y se conserva al cerrar la app. */
    val folderFilter: StateFlow<Set<String>> = _folderFilter.asStateFlow()

    fun setFolderFilter(folders: Set<String>) {
        _folderFilter.value = folders
        settingsRepo.saveFolderFilter(folders)
    }

    fun updateSettings(settings: AppSettings) {
        _settings.value = settings
        settingsRepo.save(settings)
    }

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _player = MutableStateFlow(PlayerState())
    val player: StateFlow<PlayerState> = _player.asStateFlow()

    private val _queue = MutableStateFlow<List<QueueEntry>>(emptyList())
    /** Cola de reproducción actual, en su orden. */
    val queue: StateFlow<List<QueueEntry>> = _queue.asStateFlow()

    private val _queueIndex = MutableStateFlow(-1)
    /** Posición de la canción que suena dentro de [queue]. */
    val queueIndex: StateFlow<Int> = _queueIndex.asStateFlow()

    private var controller: MediaController? = null
    private var progressJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refreshState()
        }
    }

    init {
        library.prefs.registerOnSharedPreferenceChangeListener(libraryListener)
        viewModelScope.launch {
            val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
            val c = MediaController.Builder(app, token).buildAsync().await()
            c.addListener(listener)
            c.setPlaybackSpeed(settingsRepo.loadSpeed())
            controller = c
            tryResume()
            refreshState()
            startProgressUpdates()
        }
    }

    fun loadSongs() {
        viewModelScope.launch {
            _loading.value = true
            _songs.value = withContext(Dispatchers.IO) {
                SongRepository.loadSongs(getApplication())
            }
            _loading.value = false
            tryResume()
        }
    }

    /** Reproduce [song] dentro de la lista [queue] (la lista visible). */
    fun play(song: Song, queue: List<Song>) {
        val c = controller ?: return
        val startIndex = queue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        c.setMediaItems(queue.map { it.toMediaItem() }, startIndex, 0L)
        c.prepare()
        c.play()
    }

    private var resumeAttempted = false

    /**
     * Al abrir la app, deja preparada la última canción en el punto donde se
     * quedó (sin empezar a sonar). Solo si el reproductor está vacío.
     */
    private fun tryResume() {
        val c = controller ?: return
        if (resumeAttempted || _songs.value.isEmpty()) return
        resumeAttempted = true
        if (!_settings.value.resumeLast || c.mediaItemCount > 0) return
        val (ids, index, position) = library.loadResume() ?: return
        val byId = _songs.value.associateBy { it.id }
        val target = ids.getOrNull(index)
        val found = ids.mapNotNull { byId[it] }
        if (found.isEmpty()) return
        val start = found.indexOfFirst { it.id == target }
        c.setMediaItems(
            found.map { it.toMediaItem() },
            start.coerceAtLeast(0),
            if (start >= 0) position else 0L,
        )
        c.prepare()
    }

    /** Reproduce toda [list] desde el principio, o en orden aleatorio. */
    fun playAll(list: List<Song>, shuffle: Boolean) {
        val c = controller ?: return
        if (list.isEmpty()) return
        c.shuffleModeEnabled = shuffle
        play(if (shuffle) list.random() else list.first(), list)
    }

    /** Pone [list] justo después de la canción actual. */
    fun playNext(list: List<Song>) {
        val c = controller ?: return
        if (list.isEmpty()) return
        if (c.mediaItemCount == 0) {
            play(list.first(), list)
            return
        }
        c.addMediaItems(c.currentMediaItemIndex + 1, list.map { it.toMediaItem() })
        _messages.tryEmit(if (list.size == 1) "Sonará a continuación" else "${list.size} canciones sonarán a continuación")
    }

    /** Añade [list] al final de la cola. */
    fun addToQueue(list: List<Song>) {
        val c = controller ?: return
        if (list.isEmpty()) return
        if (c.mediaItemCount == 0) {
            play(list.first(), list)
            return
        }
        c.addMediaItems(list.map { it.toMediaItem() })
        _messages.tryEmit(if (list.size == 1) "Añadida a la cola" else "${list.size} canciones añadidas a la cola")
    }

    fun moveQueueItem(from: Int, to: Int) {
        val c = controller ?: return
        if (from !in 0 until c.mediaItemCount || to !in 0 until c.mediaItemCount) return
        c.moveMediaItem(from, to)
    }

    fun removeQueueItem(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) c.removeMediaItem(index)
    }

    fun playQueueItem(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.seekTo(index, 0L)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    /** Vacía la cola salvo la canción que suena. */
    fun clearUpcoming() {
        val c = controller ?: return
        val order = playOrder(c)
        val pos = order.indexOf(c.currentMediaItemIndex)
        // De mayor a menor para que los índices pendientes no se desplacen.
        order.drop(pos + 1).sortedDescending().forEach { c.removeMediaItem(it) }
    }

    /** Índices en el orden en que sonarán (tiene en cuenta el modo aleatorio). */
    private fun playOrder(c: MediaController): List<Int> {
        val timeline = c.currentTimeline
        if (timeline.isEmpty) return emptyList()
        if (!c.shuffleModeEnabled) return (0 until timeline.windowCount).toList()
        val order = ArrayList<Int>(timeline.windowCount)
        var i = timeline.getFirstWindowIndex(true)
        while (i != androidx.media3.common.C.INDEX_UNSET && order.size < timeline.windowCount) {
            order += i
            i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
        }
        return order
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun next() = controller?.seekToNextMediaItem()

    /** Canción anterior sin reiniciar la actual (para el gesto de deslizar). */
    fun previousTrack() = controller?.seekToPreviousMediaItem()

    private val _sleepTimer = MutableStateFlow<SleepTimer?>(null)
    /** Temporizador de apagado activo (null si no hay). */
    val sleepTimer: StateFlow<SleepTimer?> = _sleepTimer.asStateFlow()

    /** [minutes] > 0 para un tiempo, [PlaybackService.END_OF_TRACK] para el final de la canción, 0 para cancelar. */
    fun setSleepTimer(minutes: Int) {
        val c = controller ?: return
        c.sendCustomCommand(
            SessionCommand(PlaybackService.CMD_SLEEP_TIMER, Bundle.EMPTY),
            Bundle().apply { putInt(PlaybackService.ARG_MINUTES, minutes) },
        )
        _sleepTimer.value = when {
            minutes > 0 -> SleepTimer(endAtMs = System.currentTimeMillis() + minutes * 60_000L)
            minutes == PlaybackService.END_OF_TRACK -> SleepTimer(endAtMs = null)
            else -> null
        }
    }

    fun setSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
        settingsRepo.saveSpeed(speed)
    }
    fun previous() = controller?.seekToPrevious()
    fun seekTo(positionMs: Long) = controller?.seekTo(positionMs)

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                _sleepTimer.value?.let { t ->
                    val expired = t.endAtMs?.let { System.currentTimeMillis() >= it }
                        ?: (controller?.isPlaying == false)
                    if (expired) _sleepTimer.value = null
                }
                controller?.let { c ->
                    _player.update {
                        it.copy(
                            positionMs = c.currentPosition.coerceAtLeast(0L),
                            durationMs = c.duration.coerceAtLeast(0L),
                        )
                    }
                }
                delay(500)
            }
        }
    }

    private fun refreshQueue(c: MediaController) {
        val seen = HashMap<String, Int>()
        val order = playOrder(c)
        _queue.value = order.map { i ->
            val item = c.getMediaItemAt(i)
            val n = seen.merge(item.mediaId, 1, Int::plus)!!
            QueueEntry(
                key = "${item.mediaId}#$n",
                index = i,
                songId = item.mediaId.toLongOrNull(),
                title = item.mediaMetadata.title?.toString() ?: "",
                artist = item.mediaMetadata.artist?.toString() ?: "",
                artworkUri = item.mediaMetadata.artworkUri,
            )
        }
        _queueIndex.value = order.indexOf(c.currentMediaItemIndex)
    }

    private fun refreshState() {
        val c = controller ?: return
        refreshQueue(c)
        val item = c.currentMediaItem
        val meta = c.mediaMetadata
        _player.value = PlayerState(
            currentSongId = item?.mediaId?.toLongOrNull(),
            title = meta.title?.toString() ?: "",
            artist = meta.artist?.toString() ?: "",
            artworkUri = meta.artworkUri,
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.coerceAtLeast(0L),
            shuffle = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            speed = c.playbackParameters.speed,
        )
    }

    override fun onCleared() {
        library.prefs.unregisterOnSharedPreferenceChangeListener(libraryListener)
        progressJob?.cancel()
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}

private const val SMART_LIST_SIZE = 100
const val UNKNOWN_ALBUM = "Álbum desconocido"

internal fun Song.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setRequestMetadata(
            MediaItem.RequestMetadata.Builder()
                .setMediaUri(uri)
                .build()
        )
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(artworkUri)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build()
        )
        .build()
