package com.juniorbp20.reproductor

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

/**
 * Árbol de navegación para Android Auto (y otros navegadores multimedia):
 * Carpetas, Listas, Artistas, Álbumes y Todas las canciones.
 *
 * Los ids de las canciones dentro de una sección son "<sección>|<idCanción>",
 * para poder reproducir la sección entera a partir de la canción elegida.
 */
class BrowseTree(private val context: Context) {

    @Volatile
    private var cache: List<Song>? = null

    /** Canciones con los mismos ajustes (duración mínima y orden) que la app. */
    fun songs(): List<Song> =
        cache ?: reload()

    fun reload(): List<Song> =
        SongRepository.loadSongs(context)
            .applySettings(SettingsRepository(context).load())
            .also { cache = it }

    fun rootItem(): MediaItem = folder(ROOT, "Reproductor", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    fun item(id: String): MediaItem? {
        return when {
            id == ROOT -> rootItem()
            '|' in id -> songItem(id.substringAfterLast('|').toLongOrNull() ?: return null, id)
            id.toLongOrNull() != null -> songItem(id.toLong(), id)
            else -> children(ROOT).firstOrNull { it.mediaId == id }
                ?: folder(id, titleOf(id), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
        }
    }

    fun children(parentId: String): List<MediaItem> {
        val all = songs()
        return when {
            parentId == ROOT -> listOf(
                folder(FOLDERS, "Carpetas", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                folder(PLAYLISTS, "Listas", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                folder(ARTISTS, "Artistas", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
                folder(ALBUMS, "Álbumes", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
                folder(ALL_SONGS, "Todas las canciones", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
            )
            parentId == FOLDERS -> all.map { it.folder }.distinct().sortedBy { it.lowercase() }
                .map { folder(FOLDER + it, it.substringAfterLast('/'), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED) }
            parentId == PLAYLISTS -> buildList {
                add(folder(PLAYLIST + FAVORITES, "Favoritas", MediaMetadata.MEDIA_TYPE_PLAYLIST))
                LibraryStore(context).loadPlaylists().forEach {
                    add(folder(PLAYLIST + it.id, it.name, MediaMetadata.MEDIA_TYPE_PLAYLIST))
                }
            }
            parentId == ARTISTS -> all.map { it.artist }.distinct().sortedBy { it.lowercase() }
                .map { folder(ARTIST + it, it, MediaMetadata.MEDIA_TYPE_ARTIST) }
            parentId == ALBUMS -> all.map { it.album.ifBlank { UNKNOWN_ALBUM } }.distinct().sortedBy { it.lowercase() }
                .map { folder(ALBUM + it, it, MediaMetadata.MEDIA_TYPE_ALBUM) }
            else -> songsOf(parentId).map { it.toBrowseItem(parentId) }
        }
    }

    /** Canciones de una sección (carpeta, lista, artista, álbum o todas). */
    fun songsOf(sectionId: String): List<Song> {
        val all = songs()
        return when {
            sectionId == ALL_SONGS -> all
            sectionId.startsWith(FOLDER) -> all.filter { it.folder == sectionId.removePrefix(FOLDER) }
            sectionId.startsWith(ARTIST) -> all.filter { it.artist == sectionId.removePrefix(ARTIST) }
            sectionId.startsWith(ALBUM) -> all.filter { it.album.ifBlank { UNKNOWN_ALBUM } == sectionId.removePrefix(ALBUM) }
            sectionId == PLAYLIST + FAVORITES -> {
                val fav = LibraryStore(context).loadFavorites()
                all.filter { it.id in fav }
            }
            sectionId.startsWith(PLAYLIST) -> {
                val p = LibraryStore(context).loadPlaylists().firstOrNull { it.id == sectionId.removePrefix(PLAYLIST) }
                    ?: return emptyList()
                val byId = all.associateBy { it.id }
                p.songIds.mapNotNull { byId[it] }
            }
            else -> emptyList()
        }
    }

    fun songById(id: Long): Song? = songs().firstOrNull { it.id == id }
        ?: reload().firstOrNull { it.id == id }

    private fun songItem(songId: Long, mediaId: String): MediaItem? =
        songById(songId)?.toBrowseItem(mediaId.substringBeforeLast('|', ""))

    private fun Song.toBrowseItem(sectionId: String): MediaItem {
        val base = toMediaItem()
        return if (sectionId.isEmpty()) base else base.buildUpon().setMediaId("$sectionId|$id").build()
    }

    private fun titleOf(id: String): String = id.substringAfter(':').substringAfterLast('/')

    private fun folder(id: String, title: String, type: Int): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(type)
                    .build()
            )
            .build()

    companion object {
        const val ROOT = "raiz"
        const val FOLDERS = "carpetas"
        const val PLAYLISTS = "listas"
        const val ARTISTS = "artistas"
        const val ALBUMS = "albumes"
        const val ALL_SONGS = "canciones"
        const val FOLDER = "carpeta:"
        const val PLAYLIST = "lista:"
        const val ARTIST = "artista:"
        const val ALBUM = "album:"
        const val FAVORITES = "@favoritas"
    }
}
