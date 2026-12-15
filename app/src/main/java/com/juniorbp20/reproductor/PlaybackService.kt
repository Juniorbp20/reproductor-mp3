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
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Servicio que mantiene la música sonando en segundo plano y muestra los
 * controles en la notificación y en la pantalla de bloqueo.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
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
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        applyPlayerSettings()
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
        applyPlayerSettings()
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        // "Al terminar la canción": una vez en pausa, se desactiva.
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying && player.pauseAtEndOfMediaItems) player.pauseAtEndOfMediaItems = false
                handler.removeCallbacks(saveRunnable)
                if (isPlaying) handler.postDelayed(saveRunnable, 15_000L) else saveResumeState()
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                effects.attach(audioSessionId)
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

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): MediaSession.ConnectionResult {
                    val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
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

                // Las canciones llegan desde la app sin URI local; se reconstruye aquí.
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>
                ): ListenableFuture<MutableList<MediaItem>> {
                    val resolved = mediaItems.map { item ->
                        val uri = item.localConfiguration?.uri ?: item.requestMetadata.mediaUri
                        if (uri == null) item else item.buildUpon().setUri(uri).build()
                    }.toMutableList()
                    return Futures.immediateFuture(resolved)
                }
            })
            .build()
    }

    /** minutos > 0: pausa tras ese tiempo; END_OF_TRACK: al terminar la canción; 0: cancela. */
    private fun setSleepTimer(minutes: Int) {
        handler.removeCallbacks(sleepRunnable)
        val player = exoPlayer ?: return
        player.pauseAtEndOfMediaItems = minutes == END_OF_TRACK
        if (minutes > 0) handler.postDelayed(sleepRunnable, minutes * 60_000L)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        saveResumeState()
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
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
        super.onDestroy()
    }

    companion object {
        const val CMD_SLEEP_TIMER = "temporizador_apagado"
        const val ARG_MINUTES = "minutos"
        const val END_OF_TRACK = -1
    }
}
