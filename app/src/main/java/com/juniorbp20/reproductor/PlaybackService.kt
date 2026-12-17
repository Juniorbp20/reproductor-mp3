package com.juniorbp20.reproductor

import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Servicio que mantiene la música sonando en segundo plano y muestra los
 * controles en la notificación y en la pantalla de bloqueo.
 */
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private lateinit var tree: BrowseTree
    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private var exoPlayer: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val sleepRunnable = Runnable { mediaSession?.player?.pause() }
    private lateinit var prefs: SharedPreferences
    private lateinit var library: LibraryStore
    private lateinit var eqStore: EqStore
    private lateinit var effects: AudioEffects

    // El ecualizador se cambia desde la app; aquí se aplica al momento.
    private val eqListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> effects.apply() }

    // Guarda periódicamente la posición para poder continuar al reabrir.
    private val saveRunnable = object : Runnable {
        override fun run() {
            saveResumeState()
            if (exoPlayer?.isPlaying == true) handler.postDelayed(this, 15_000L)
        }
    }

    private fun saveResumeState() {
        val player = exoPlayer ?: return
        val ids = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).mediaId.toLongOrNull() }
        if (ids.isEmpty()) return
        library.saveResume(ids, player.currentMediaItemIndex, player.currentPosition)
    }

    // Aplica en vivo los ajustes que afectan al reproductor.
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null ||
            key == SettingsRepository.KEY_PAUSE_UNPLUG ||
            key == SettingsRepository.KEY_SKIP_SILENCE
        ) {
            applyPlayerSettings()
        }
    }

    private fun applyPlayerSettings() {
        val player = exoPlayer ?: return
        player.setHandleAudioBecomingNoisy(prefs.getBoolean(SettingsRepository.KEY_PAUSE_UNPLUG, true))
        player.skipSilenceEnabled = prefs.getBoolean(SettingsRepository.KEY_SKIP_SILENCE, false)
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar auriculares
            .build()
        exoPlayer = player
        library = LibraryStore(this)
        eqStore = EqStore(this)
        effects = AudioEffects(eqStore)
        effects.attach(player.audioSessionId)
        eqStore.prefs.registerOnSharedPreferenceChangeListener(eqListener)
        prefs = getSharedPreferences(SettingsRepository.PREFS_NAME, MODE_PRIVATE)
        prefs.edit().putBoolean(SettingsRepository.KEY_PLAYING, false).apply()
        applyPlayerSettings()
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        // "Al terminar la canción": una vez en pausa, se desactiva.
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                prefs.edit().putBoolean(SettingsRepository.KEY_PLAYING, isPlaying).apply()
                if (!isPlaying && player.pauseAtEndOfMediaItems) player.pauseAtEndOfMediaItems = false
                handler.removeCallbacks(saveRunnable)
                if (isPlaying) handler.postDelayed(saveRunnable, 15_000L) else saveResumeState()
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                effects.attach(audioSessionId)
            }

            override fun onEvents(p: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_MEDIA_METADATA_CHANGED,
                        Player.EVENT_TIMELINE_CHANGED,
                    )
                ) WidgetProvider.update(this@PlaybackService, p)
            }

            // Historial para «Recientes» y «Más escuchadas».
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val id = mediaItem?.mediaId?.toLongOrNull() ?: return
                if (player.playWhenReady) library.recordPlay(id)
                saveResumeState()
            }
        })

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        tree = BrowseTree(this)
        mediaSession = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(openApp)
            .build()
        WidgetProvider.update(this, player)
    }

    /** Resuelve los elementos que llegan sin archivo (desde Android Auto o la cola guardada). */
    private fun resolve(items: List<MediaItem>): MutableList<MediaItem> = items.mapNotNull { item ->
        val uri = item.localConfiguration?.uri ?: item.requestMetadata.mediaUri
        if (uri != null) return@mapNotNull item.buildUpon().setUri(uri).build()
        val songId = item.mediaId.substringAfterLast('|').toLongOrNull() ?: return@mapNotNull null
        tree.songById(songId)?.toMediaItem()
    }.toMutableList()

    private inner class LibraryCallback : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(SessionCommand(CMD_SLEEP_TIMER, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == CMD_SLEEP_TIMER) {
                setSleepTimer(args.getInt(ARG_MINUTES, 0))
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = executor.submit(Callable {
            tree.reload()
            LibraryResult.ofItem(tree.rootItem(), params)
        })

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = executor.submit(Callable {
            tree.item(mediaId)?.let { LibraryResult.ofItem(it, null) }
                ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        })

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = executor.submit(Callable {
            val all = tree.children(parentId)
            val from = (page.toLong() * pageSize).coerceAtMost(all.size.toLong()).toInt()
            val to = (from.toLong() + pageSize).coerceAtMost(all.size.toLong()).toInt()
            LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params)
        })

        // Las canciones llegan desde la app sin URI local; se reconstruye aquí.
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = executor.submit(Callable { resolve(mediaItems) })

        // Al elegir una canción en Android Auto se reproduce toda su sección.
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = executor.submit(Callable {
            val single = mediaItems.singleOrNull()?.mediaId
            if (single != null && '|' in single) {
                val songId = single.substringAfterLast('|').toLongOrNull()
                val list = tree.songsOf(single.substringBeforeLast('|'))
                val index = list.indexOfFirst { it.id == songId }
                if (index >= 0) {
                    return@Callable MediaSession.MediaItemsWithStartPosition(
                        list.map { it.toMediaItem() }, index, startPositionMs,
                    )
                }
            }
            MediaSession.MediaItemsWithStartPosition(resolve(mediaItems), startIndex, startPositionMs)
        })

        // Pulsar «Reproducir» con la cola vacía (auriculares, widget, coche): continuar la última.
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = executor.submit(Callable {
            val (ids, index, position) = library.loadResume()
                ?: throw IllegalStateException("No hay nada que continuar")
            val target = ids.getOrNull(index)
            val songs = ids.mapNotNull { tree.songById(it) }
            check(songs.isNotEmpty()) { "Las canciones ya no existen" }
            val start = songs.indexOfFirst { it.id == target }
            MediaSession.MediaItemsWithStartPosition(
                songs.map { it.toMediaItem() },
                start.coerceAtLeast(0),
                if (start >= 0) position else 0L,
            )
        })
    }

    /** minutos > 0: pausa tras ese tiempo; END_OF_TRACK: al terminar la canción; 0: cancela. */
    private fun setSleepTimer(minutes: Int) {
        handler.removeCallbacks(sleepRunnable)
        val player = exoPlayer ?: return
        player.pauseAtEndOfMediaItems = minutes == END_OF_TRACK
        if (minutes > 0) handler.postDelayed(sleepRunnable, minutes * 60_000L)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        saveResumeState()
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(SettingsRepository.KEY_PLAYING, false).apply()
        }
        saveResumeState()
        handler.removeCallbacks(sleepRunnable)
        handler.removeCallbacks(saveRunnable)
        eqStore.prefs.unregisterOnSharedPreferenceChangeListener(eqListener)
        effects.release()
        prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        exoPlayer = null
        executor.shutdown()
        WidgetProvider.update(this, null)
        super.onDestroy()
    }

    companion object {
        const val CMD_SLEEP_TIMER = "temporizador_apagado"
        const val ARG_MINUTES = "minutos"
        const val END_OF_TRACK = -1
    }
}
