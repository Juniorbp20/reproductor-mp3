package com.juniorbp20.reproductor.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.annotation.RequiresApi
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

enum class MediaKind { AUDIO, VIDEO }

/** Formatos que el usuario puede elegir y las opciones de yt-dlp correspondientes. */
enum class DownloadFormat(val label: String, val kind: MediaKind) {
    MP3_320("MP3 · 320 kbps", MediaKind.AUDIO),
    M4A("M4A (AAC)", MediaKind.AUDIO),
    FLAC("FLAC · sin pérdida", MediaKind.AUDIO),
    OPUS("OPUS", MediaKind.AUDIO),
    WAV("WAV", MediaKind.AUDIO),
    MP4_BEST("MP4 · mejor calidad", MediaKind.VIDEO),
    MP4_720("MP4 · 720p", MediaKind.VIDEO),
    MP4_480("MP4 · 480p", MediaKind.VIDEO),
}

/** Metadatos obtenidos con yt-dlp antes de descargar. */
data class MediaPreview(
    val url: String,
    val title: String,
    val uploader: String?,
    val durationSec: Int,
    val thumbnail: String?,
    val site: String?,
)

class BlockedSiteException : Exception("Las descargas de YouTube y YouTube Music no están permitidas en esta app.")

object MediaDownloader {

    /**
     * Sitios bloqueados: sus condiciones de uso prohíben descargar el contenido
     * fuera de su propia app.
     */
    private val blockedHosts = listOf(
        "youtube.com", "youtu.be", "youtube-nocookie.com", "youtubekids.com", "googlevideo.com",
    )

    fun isBlocked(url: String): Boolean {
        val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: return false
        return blockedHosts.any { host == it || host.endsWith(".$it") }
    }

    /** Extrae el primer enlace de un texto (útil con el menú «Compartir»). */
    fun extractUrl(text: String?): String? =
        text?.let { Regex("""https?://\S+""").find(it)?.value?.trimEnd('.', ',', ')', '"', '\'') }

    @Volatile
    private var initialized = false

    /** Prepara Python, yt-dlp y FFmpeg (la primera vez tarda unos segundos). */
    @Synchronized
    fun ensureInit(context: Context) {
        if (initialized) return
        YoutubeDL.getInstance().init(context.applicationContext)
        FFmpeg.getInstance().init(context.applicationContext)
        initialized = true
    }

    /** Consulta rápida con yt-dlp: título, miniatura y duración, sin descargar. */
    fun fetchInfo(context: Context, url: String): MediaPreview {
        if (isBlocked(url)) throw BlockedSiteException()
        ensureInit(context)
        val info = YoutubeDL.getInstance().getInfo(
            YoutubeDLRequest(url).addOption("--no-playlist")
        )
        if (isBlocked(info.webpageUrl ?: url)) throw BlockedSiteException()
        return MediaPreview(
            url = url,
            title = info.title ?: info.fulltitle ?: "Sin título",
            uploader = info.uploader,
            durationSec = info.duration,
            thumbnail = info.thumbnail,
            site = info.extractorKey,
        )
    }

    /** Construye la orden de yt-dlp para el formato elegido; el resultado va a [outDir]. */
    fun buildRequest(url: String, format: DownloadFormat, outDir: File): YoutubeDLRequest {
        val request = YoutubeDLRequest(url)
            .addOption("--no-playlist")
            .addOption("--no-mtime")
            .addOption("--embed-metadata")
            .addOption("-o", File(outDir, "%(title).150B.%(ext)s").absolutePath)
        when (format) {
            DownloadFormat.MP3_320 -> request
                .addOption("-x").addOption("--audio-format", "mp3").addOption("--audio-quality", "320K")
                .addOption("--embed-thumbnail")
            DownloadFormat.M4A -> request
                .addOption("-x").addOption("--audio-format", "m4a").addOption("--audio-quality", "0")
                .addOption("--embed-thumbnail")
            DownloadFormat.FLAC -> request.addOption("-x").addOption("--audio-format", "flac")
            DownloadFormat.OPUS -> request.addOption("-x").addOption("--audio-format", "opus")
            DownloadFormat.WAV -> request.addOption("-x").addOption("--audio-format", "wav")
            DownloadFormat.MP4_BEST -> request
                .addOption("-f", "bv*+ba/b").addOption("--merge-output-format", "mp4")
            DownloadFormat.MP4_720 -> request
                .addOption("-f", "bv*[height<=720]+ba/b[height<=720]/b").addOption("--merge-output-format", "mp4")
            DownloadFormat.MP4_480 -> request
                .addOption("-f", "bv*[height<=480]+ba/b[height<=480]/b").addOption("--merge-output-format", "mp4")
        }
        return request
    }

    /**
     * Copia el archivo descargado a la carpeta pública Music/Reproductor (audio)
     * o Movies/Reproductor (vídeo) mediante MediaStore. Devuelve la URI creada.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun saveToMediaStore(context: Context, file: File, kind: MediaKind): Uri? {
        val resolver = context.contentResolver
        val ext = file.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: if (kind == MediaKind.AUDIO) "audio/mpeg" else "video/mp4"
        val (collection, folder) = when (kind) {
            MediaKind.AUDIO -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                "${Environment.DIRECTORY_MUSIC}/Reproductor/"
            MediaKind.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                "${Environment.DIRECTORY_MOVIES}/Reproductor/"
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return null
        return try {
            resolver.openOutputStream(uri).use { out -> file.inputStream().use { it.copyTo(requireNotNull(out)) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    /** Actualiza yt-dlp a la última versión estable (los sitios cambian a menudo). */
    fun updateEngine(context: Context): String {
        ensureInit(context)
        val status = YoutubeDL.getInstance().updateYoutubeDL(
            context.applicationContext, YoutubeDL.UpdateChannel.STABLE
        )
        val version = YoutubeDL.getInstance().version(context.applicationContext)
        return when (status?.name) {
            "ALREADY_UP_TO_DATE" -> "yt-dlp ya está al día ($version)"
            "DONE" -> "yt-dlp actualizado a $version"
            else -> "yt-dlp: $version"
        }
    }
}
