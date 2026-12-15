package com.juniorbp20.reproductor

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.provider.MediaStore
import android.util.Log
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

/** Escribe las etiquetas de una canción con jaudiotagger. */
object TagEditor {

    init {
        TagOptionSingleton.getInstance().isAndroid = true
        Logger.getLogger("org.jaudiotagger").level = Level.OFF
    }

    /**
     * Copia el archivo a la caché, cambia sus etiquetas y lo vuelve a escribir
     * en su sitio (el usuario ya concedió el permiso de escritura).
     */
    fun write(context: Context, op: FileOp.EditTags): Boolean {
        val song = op.song
        val resolver = context.contentResolver
        val ext = song.fileName.substringAfterLast('.', "mp3").lowercase()
        val dir = File(context.cacheDir, "etiquetas").apply { mkdirs() }
        val temp = File(dir, "cancion_${song.id}.$ext")
        return runCatching {
            resolver.openInputStream(song.uri).use { input ->
                temp.outputStream().use { requireNotNull(input).copyTo(it) }
            }
            val audio = AudioFileIO.read(temp)
            val tag = audio.tagOrCreateAndSetDefault
            tag.setField(FieldKey.TITLE, op.title)
            tag.setField(FieldKey.ARTIST, op.artist)
            tag.setField(FieldKey.ALBUM, op.album)
            audio.commit()
            resolver.openOutputStream(song.uri, "wt").use { output ->
                temp.inputStream().use { it.copyTo(requireNotNull(output)) }
            }
            // Se actualiza también la base de datos de Android para verlo al momento.
            runCatching {
                resolver.update(song.uri, ContentValues().apply {
                    put(MediaStore.Audio.Media.TITLE, op.title)
                    put(MediaStore.Audio.Media.ARTIST, op.artist)
                    put(MediaStore.Audio.Media.ALBUM, op.album)
                }, null, null)
            }
            dataPath(context, song)?.let { MediaScannerConnection.scanFile(context, arrayOf(it), null, null) }
            true
        }.onFailure { Log.w("TagEditor", "No se pudieron cambiar las etiquetas", it) }
            .also { dir.listFiles()?.forEach { it.delete() } }
            .getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun dataPath(context: Context, song: Song): String? = runCatching {
        context.contentResolver.query(song.uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()
}
