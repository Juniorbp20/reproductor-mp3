package com.juniorbp20.reproductor.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.juniorbp20.reproductor.MainActivity
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Estado visible de una descarga, para la pantalla de Descargas. */
data class DownloadTask(
    val id: Int,
    val title: String,
    val format: DownloadFormat,
    val progress: Float = 0f,
    val status: Status = Status.QUEUED,
    val message: String? = null,
) {
    enum class Status { QUEUED, RUNNING, DONE, FAILED, CANCELLED }
}

/**
 * Servicio en primer plano: las descargas siguen aunque se minimice la app o
 * se apague la pantalla, y el progreso se muestra en la notificación.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Mutex()
    private val active = AtomicInteger(0)
    private lateinit var notifications: NotificationManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notifications = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notifications.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Descargas", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            val id = intent.getIntExtra(EXTRA_ID, -1)
            YoutubeDL.getInstance().destroyProcessById(processId(id))
            update(id) { it.copy(status = DownloadTask.Status.CANCELLED, message = "Cancelada") }
            return START_NOT_STICKY
        }
        val url = intent?.getStringExtra(EXTRA_URL) ?: return START_NOT_STICKY
        val title = intent.getStringExtra(EXTRA_TITLE) ?: url
        val format = DownloadFormat.valueOf(intent.getStringExtra(EXTRA_FORMAT) ?: DownloadFormat.MP3_320.name)
        val id = nextId.incrementAndGet()

        _tasks.value = listOf(DownloadTask(id, title, format)) + _tasks.value
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, buildNotification(title, 0f, id, indeterminate = true),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        active.incrementAndGet()
        scope.launch {
            queue.withLock { runDownload(id, url, title, format) }
            if (active.decrementAndGet() == 0) {
                ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_DETACH)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun runDownload(id: Int, url: String, title: String, format: DownloadFormat) {
        if (_tasks.value.firstOrNull { it.id == id }?.status == DownloadTask.Status.CANCELLED) return
        update(id) { it.copy(status = DownloadTask.Status.RUNNING) }
        val workDir = File(cacheDir, "descargas/$id").apply { deleteRecursively(); mkdirs() }
        try {
            if (MediaDownloader.isBlocked(url)) throw BlockedSiteException()
            MediaDownloader.ensureInit(this)
            val request = MediaDownloader.buildRequest(url, format, workDir)
            YoutubeDL.getInstance().execute(request, processId = processId(id)) { progress, _, _ ->
                val p = (progress / 100f).coerceIn(0f, 1f)
                update(id) { it.copy(progress = p) }
                notifications.notify(NOTIFICATION_ID, buildNotification(title, p, id))
            }
            // yt-dlp deja el archivo final (ya convertido por FFmpeg) en workDir.
            val output = workDir.listFiles()
                ?.filter { it.isFile && it.extension !in listOf("part", "ytdl", "jpg", "webp", "png") }
                ?.maxByOrNull { it.length() }
                ?: error("No se encontró el archivo descargado")
            val saved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaDownloader.saveToMediaStore(this, output, format.kind)
            } else {
                null
            }
            if (saved == null) error("No se pudo guardar el archivo (requiere Android 10 o superior)")
            val folder = if (format.kind == MediaKind.AUDIO) "Music/Reproductor" else "Movies/Reproductor"
            update(id) { it.copy(status = DownloadTask.Status.DONE, progress = 1f, message = "Guardado en $folder") }
            notifyFinished(id, title, "Guardado en $folder")
        } catch (e: Exception) {
            if (_tasks.value.firstOrNull { it.id == id }?.status == DownloadTask.Status.CANCELLED) return
            val msg = (e.message ?: e.javaClass.simpleName).lineSequence().lastOrNull { it.isNotBlank() }
                ?.take(200) ?: "Error desconocido"
            update(id) { it.copy(status = DownloadTask.Status.FAILED, message = msg) }
            notifyFinished(id, title, "Error: $msg")
        } finally {
            workDir.deleteRecursively()
        }
    }

    private fun buildNotification(title: String, progress: Float, id: Int, indeterminate: Boolean = false) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(if (indeterminate) "Preparando…" else "${(progress * 100).toInt()} %")
            .setProgress(100, (progress * 100).toInt(), indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel, "Cancelar",
                PendingIntent.getService(
                    this, id,
                    Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_ID, id),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()

    private fun notifyFinished(id: Int, title: String, text: String) {
        notifications.notify(
            NOTIFICATION_ID + id,
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent())
                .build(),
        )
    }

    private fun openAppIntent() = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "descargas"
        private const val NOTIFICATION_ID = 4200
        private const val ACTION_CANCEL = "cancelar"
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "titulo"
        private const val EXTRA_FORMAT = "formato"
        private const val EXTRA_ID = "id"
        private val nextId = AtomicInteger(0)

        private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
        /** Descargas de esta sesión (la pantalla de Descargas las muestra). */
        val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

        private fun processId(id: Int) = "descarga-$id"

        private fun update(id: Int, change: (DownloadTask) -> DownloadTask) {
            _tasks.value = _tasks.value.map { if (it.id == id) change(it) else it }
        }

        fun start(context: Context, url: String, title: String, format: DownloadFormat) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, DownloadService::class.java)
                    .putExtra(EXTRA_URL, url)
                    .putExtra(EXTRA_TITLE, title)
                    .putExtra(EXTRA_FORMAT, format.name),
            )
        }

        fun cancel(context: Context, id: Int) {
            context.startService(
                Intent(context, DownloadService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_ID, id)
            )
        }
    }
}
