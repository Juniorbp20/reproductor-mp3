package com.juniorbp20.reproductor

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors

/**
 * Widget de la pantalla de inicio: carátula, título y botones anterior,
 * reproducir/pausar y siguiente.
 */
class WidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, loadState(context), artwork = null)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != ACTION_PREVIOUS && action != ACTION_TOGGLE && action != ACTION_NEXT) {
            super.onReceive(context, intent)
            return
        }
        // Se conecta al servicio de reproducción y le envía la orden.
        val pending = goAsync()
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            val controller = runCatching { future.get() }.getOrNull()
            if (controller != null) {
                when (action) {
                    ACTION_PREVIOUS -> controller.seekToPrevious()
                    ACTION_NEXT -> controller.seekToNext()
                    ACTION_TOGGLE -> if (controller.isPlaying) controller.pause() else {
                        // Con la cola vacía, el servicio continúa la última canción.
                        if (controller.playbackState == Player.STATE_IDLE) controller.prepare()
                        controller.play()
                    }
                }
                controller.release()
            }
            pending.finish()
        }, MoreExecutors.directExecutor())
    }

    private data class State(val title: String, val artist: String, val playing: Boolean, val artworkUri: String?)

    companion object {
        private const val ACTION_PREVIOUS = "com.juniorbp20.reproductor.widget.ANTERIOR"
        private const val ACTION_TOGGLE = "com.juniorbp20.reproductor.widget.PLAY_PAUSA"
        private const val ACTION_NEXT = "com.juniorbp20.reproductor.widget.SIGUIENTE"
        private const val PREFS = "widget"
        private val artworkLoader = Executors.newSingleThreadExecutor()

        /** Lo llama el servicio cuando cambia la canción o el estado; [player] null = detenido. */
        fun update(context: Context, player: Player?) {
            val meta = player?.mediaMetadata
            val state = State(
                title = meta?.title?.toString().orEmpty(),
                artist = meta?.artist?.toString().orEmpty(),
                playing = player?.isPlaying == true,
                artworkUri = meta?.artworkUri?.toString(),
            )
            val previous = loadState(context)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("titulo", state.title.ifEmpty { previous.title })
                .putString("artista", state.artist.ifEmpty { previous.artist })
                .putBoolean("sonando", state.playing)
                .putString("caratula", state.artworkUri ?: previous.artworkUri)
                .apply()
            val merged = loadState(context).copy(playing = state.playing)
            if (!hasWidgets(context)) return
            val app = context.applicationContext
            artworkLoader.execute {
                render(app, merged, merged.artworkUri?.let { loadArtwork(app, Uri.parse(it)) })
            }
        }

        private fun hasWidgets(context: Context): Boolean =
            AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, WidgetProvider::class.java)).isNotEmpty()

        private fun loadState(context: Context): State {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return State(
                title = p.getString("titulo", "").orEmpty(),
                artist = p.getString("artista", "").orEmpty(),
                playing = p.getBoolean("sonando", false),
                artworkUri = p.getString("caratula", null),
            )
        }

        private fun loadArtwork(context: Context, uri: Uri): Bitmap? = runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 256 && bounds.outHeight / (sample * 2) >= 256) sample *= 2
            resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }.getOrNull()

        private fun render(context: Context, state: State, artwork: Bitmap?) {
            val views = RemoteViews(context.packageName, R.layout.widget_reproductor)
            views.setTextViewText(R.id.widget_titulo, state.title.ifEmpty { "Reproductor" })
            views.setTextViewText(R.id.widget_artista, state.artist.ifEmpty { "Toque para abrir" })
            if (artwork != null) {
                views.setImageViewBitmap(R.id.widget_caratula, artwork)
            } else {
                views.setImageViewResource(R.id.widget_caratula, R.drawable.widget_nota)
            }
            views.setImageViewResource(
                R.id.widget_play,
                if (state.playing) R.drawable.widget_pausa else R.drawable.widget_play,
            )
            views.setContentDescription(R.id.widget_play, if (state.playing) "Pausar" else "Reproducir")
            views.setOnClickPendingIntent(R.id.widget_anterior, action(context, ACTION_PREVIOUS, 1))
            views.setOnClickPendingIntent(R.id.widget_play, action(context, ACTION_TOGGLE, 2))
            views.setOnClickPendingIntent(R.id.widget_siguiente, action(context, ACTION_NEXT, 3))
            views.setOnClickPendingIntent(
                R.id.widget_raiz,
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            views.setViewVisibility(R.id.widget_artista, View.VISIBLE)
            val manager = AppWidgetManager.getInstance(context)
            manager.updateAppWidget(ComponentName(context, WidgetProvider::class.java), views)
        }

        private fun action(context: Context, action: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context, code,
                Intent(context, WidgetProvider::class.java).setAction(action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
    }
}
