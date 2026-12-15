package com.juniorbp20.reproductor

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: Uri,
    val artworkUri: Uri,
    /** Carpeta donde está el archivo, p. ej. "Music/Rock". */
    val folder: String,
    val dateAddedSec: Long,
    /** Nombre del archivo, p. ej. "cancion.mp3". */
    val fileName: String,
)

object SongRepository {

    private val albumArtBase: Uri = Uri.parse("content://media/external/audio/albumart")

    /** Lee todas las canciones guardadas en el teléfono desde MediaStore. */
    @Suppress("DEPRECATION")
    fun loadSongs(context: Context): List<Song> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DISPLAY_NAME,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.RELATIVE_PATH
            } else {
                MediaStore.Audio.Media.DATA
            },
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val songs = mutableListOf<Song>()
        context.contentResolver.query(collection, projection, selection, null, sortOrder)
            ?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val pathCol = cursor.getColumnIndexOrThrow(projection.last())
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val artist = cursor.getString(artistCol)
                    songs += Song(
                        id = id,
                        title = cursor.getString(titleCol) ?: "Sin título",
                        artist = if (artist.isNullOrBlank() || artist == MediaStore.UNKNOWN_STRING) {
                            "Artista desconocido"
                        } else artist,
                        album = cursor.getString(albumCol) ?: "",
                        durationMs = cursor.getLong(durationCol),
                        uri = ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
                        ),
                        artworkUri = ContentUris.withAppendedId(
                            albumArtBase, cursor.getLong(albumIdCol)
                        ),
                        folder = folderOf(cursor.getString(pathCol)),
                        dateAddedSec = cursor.getLong(dateCol),
                        fileName = cursor.getString(nameCol) ?: "",
                    )
                }
            }
        return songs
    }

    /** Convierte RELATIVE_PATH ("Music/Rock/") o la ruta completa antigua en "Music/Rock". */
    private fun folderOf(path: String?): String {
        if (path.isNullOrBlank()) return "Otros"
        val dir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            path
        } else {
            path.substringBeforeLast('/', "")
                .removePrefix("/storage/emulated/0")
        }
        return dir.trim('/').ifEmpty { "Almacenamiento interno" }
    }
}
