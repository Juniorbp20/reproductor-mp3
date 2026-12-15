package com.juniorbp20.reproductor

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.RequiresApi

/** Operaciones sobre archivos de música que Android pide confirmar al usuario. */
sealed interface FileOp {
    data class DeleteSongs(val songs: List<Song>) : FileOp
    data class RenameSong(val song: Song, val newName: String) : FileOp
    data class MoveSongs(val songs: List<Song>, val targetFolder: String) : FileOp

    /** Mueve todas las canciones de [from] a la carpeta [to] (renombrar carpeta). */
    data class RenameFolder(val songs: List<Song>, val from: String, val to: String) : FileOp

    /** Cambia las etiquetas título, artista y álbum dentro del archivo. */
    data class EditTags(val song: Song, val title: String, val artist: String, val album: String) : FileOp
}

object FileOps {

    /**
     * Carpetas raíz donde Android permite guardar audio. Las carpetas nuevas se
     * crean dentro de "Music".
     */
    val allowedRoots = listOf(
        "Music", "Download", "Podcasts", "Audiobooks", "Recordings",
        "Ringtones", "Alarms", "Notifications",
    )

    fun isMovableTarget(folder: String): Boolean =
        folder.substringBefore('/') in allowedRoots

    /**
     * Copia los archivos de audio elegidos (de Descargas, Drive, un USB…) a la
     * carpeta [targetFolder] del almacenamiento compartido, para que aparezcan
     * en la biblioteca. Devuelve cuántos se copiaron bien.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun importFiles(context: Context, sources: List<Uri>, targetFolder: String): Int {
        val resolver = context.contentResolver
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        var ok = 0
        sources.forEach { source ->
            val name = displayName(context, source) ?: "cancion_${System.currentTimeMillis()}.mp3"
            val mime = resolver.getType(source)?.takeIf { it.startsWith("audio/") } ?: "audio/mpeg"
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${targetFolder.trim('/')}/")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val target = runCatching { resolver.insert(collection, values) }.getOrNull() ?: return@forEach
            val copied = runCatching {
                resolver.openInputStream(source).use { input ->
                    resolver.openOutputStream(target).use { output ->
                        requireNotNull(input).copyTo(requireNotNull(output))
                    }
                }
            }.isSuccess
            if (copied) {
                resolver.update(target, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
                ok++
            } else {
                runCatching { resolver.delete(target, null, null) }
            }
        }
        return ok
    }

    private fun displayName(context: Context, uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()

    private fun FileOp.songs(): List<Song> = when (this) {
        is FileOp.DeleteSongs -> songs
        is FileOp.RenameSong -> listOf(song)
        is FileOp.MoveSongs -> songs
        is FileOp.RenameFolder -> songs
        is FileOp.EditTags -> listOf(song)
    }

    /** Diálogo del sistema que pide permiso para modificar o borrar los archivos. */
    @RequiresApi(Build.VERSION_CODES.R)
    fun permissionRequest(context: Context, op: FileOp): PendingIntent {
        val uris = op.songs().map { it.uri }
        val resolver = context.contentResolver
        return if (op is FileOp.DeleteSongs) {
            MediaStore.createDeleteRequest(resolver, uris)
        } else {
            MediaStore.createWriteRequest(resolver, uris)
        }
    }

    /**
     * Aplica el cambio una vez que el usuario lo aprobó. El borrado lo hace el
     * propio sistema al aprobarlo. Devuelve el número de archivos que fallaron.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    fun apply(context: Context, op: FileOp): Int {
        val resolver = context.contentResolver
        var failures = 0
        fun update(song: Song, values: ContentValues) {
            val ok = runCatching { resolver.update(song.uri, values, null, null) > 0 }
                .getOrDefault(false)
            if (!ok) failures++
        }
        when (op) {
            is FileOp.DeleteSongs -> Unit

            is FileOp.RenameSong -> {
                val ext = op.song.fileName.substringAfterLast('.', "")
                val base = op.newName.trim()
                update(op.song, ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, if (ext.isEmpty()) base else "$base.$ext")
                    put(MediaStore.Audio.Media.TITLE, base)
                })
            }

            is FileOp.MoveSongs -> op.songs.forEach { song ->
                update(song, ContentValues().apply {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${op.targetFolder.trim('/')}/")
                })
            }

            is FileOp.EditTags -> if (!TagEditor.write(context, op)) failures++

            is FileOp.RenameFolder -> op.songs.forEach { song ->
                // Mantiene las subcarpetas: "Music/Rock/80s" -> "Music/Clásicos/80s"
                val newPath = op.to + song.folder.removePrefix(op.from)
                update(song, ContentValues().apply {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${newPath.trim('/')}/")
                })
            }
        }
        return failures
    }
}
