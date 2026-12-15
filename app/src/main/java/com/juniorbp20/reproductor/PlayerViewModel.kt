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

    private val _sharedUrl = MutableStateFlow<String?>(null)
    /** Enlace recibido con «Compartir», pendiente de abrir en Descargar. */
    val sharedUrl: StateFlow<String?> = _sharedUrl.asStateFlow()

    fun setSharedUrl(url: String?) {
        _sharedUrl.value = url
    }

    fun updateSettings(settings: AppSettings) {
        _settings.value = settings
        settingsRepo.save(settings)
    }

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _player = MutableStateFlow(PlayerState())
    val player: StateFlow<PlayerState> = _player.asStateFlow()

    private var controller: MediaController? = null
    private var progressJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refreshState()
        }
    }

    init {
        viewModelScope.launch {
            val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
            val c = MediaController.Builder(app, token).buildAsync().await()
            c.addListener(listener)
            c.setPlaybackSpeed(settingsRepo.loadSpeed())
            controller = c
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

    private fun refreshState() {
        val c = controller ?: return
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
        progressJob?.cancel()
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}

private fun Song.toMediaItem(): MediaItem =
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
                .build()
        )
        .build()
