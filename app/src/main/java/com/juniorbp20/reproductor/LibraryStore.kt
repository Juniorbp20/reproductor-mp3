package com.juniorbp20.reproductor

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Lista de reproducción creada por el usuario. */
data class Playlist(val id: String, val name: String, val songIds: List<Long>)

/** Veces que se ha escuchado una canción y cuándo fue la última. */
data class PlayStat(val count: Int, val lastPlayedMs: Long)

/**
 * Guarda en el teléfono las listas de reproducción, las favoritas y el
 * historial de escucha. Lo usan la app y el servicio de reproducción.
 */
class LibraryStore(context: Context) {

    val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ---- Favoritas ----

    fun loadFavorites(): Set<Long> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()

    fun saveFavorites(ids: Set<Long>) {
        prefs.edit().putStringSet(KEY_FAVORITES, ids.map { it.toString() }.toSet()).apply()
    }

    // ---- Listas de reproducción ----

    fun loadPlaylists(): List<Playlist> = runCatching {
        val arr = JSONArray(prefs.getString(KEY_PLAYLISTS, "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val ids = o.getJSONArray("canciones")
            Playlist(
                id = o.getString("id"),
                name = o.getString("nombre"),
                songIds = (0 until ids.length()).map { ids.getLong(it) },
            )
        }
    }.getOrDefault(emptyList())

    fun savePlaylists(lists: List<Playlist>) {
        val arr = JSONArray()
        lists.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("nombre", p.name)
                    .put("canciones", JSONArray(p.songIds))
            )
        }
        prefs.edit().putString(KEY_PLAYLISTS, arr.toString()).apply()
    }

    fun newPlaylistId(): String = UUID.randomUUID().toString()

    // ---- Historial de escucha ----

    fun loadStats(): Map<Long, PlayStat> = runCatching {
        val o = JSONObject(prefs.getString(KEY_STATS, "{}"))
        o.keys().asSequence().mapNotNull { key ->
            val id = key.toLongOrNull() ?: return@mapNotNull null
            val s = o.getJSONArray(key)
            id to PlayStat(s.getInt(0), s.getLong(1))
        }.toMap()
    }.getOrDefault(emptyMap())

    /** Suma una escucha a [songId]. Lo llama el servicio al empezar cada canción. */
    fun recordPlay(songId: Long) {
        val stats = loadStats().toMutableMap()
        val old = stats[songId]
        stats[songId] = PlayStat((old?.count ?: 0) + 1, System.currentTimeMillis())
        // Se conserva un historial razonable: las 500 más recientes.
        val kept = stats.entries.sortedByDescending { it.value.lastPlayedMs }.take(MAX_STATS)
        val o = JSONObject()
        kept.forEach { (id, s) -> o.put(id.toString(), JSONArray().put(s.count).put(s.lastPlayedMs)) }
        prefs.edit().putString(KEY_STATS, o.toString()).apply()
    }

    fun clearStats() {
        prefs.edit().remove(KEY_STATS).apply()
    }

    // ---- Continuar donde se quedó ----

    fun saveResume(songIds: List<Long>, index: Int, positionMs: Long) {
        prefs.edit()
            .putString(KEY_RESUME_IDS, songIds.joinToString(","))
            .putInt(KEY_RESUME_INDEX, index)
            .putLong(KEY_RESUME_POS, positionMs)
            .apply()
    }

    /** Última cola, canción y posición guardadas, o null si no hay. */
    fun loadResume(): Triple<List<Long>, Int, Long>? {
        val ids = prefs.getString(KEY_RESUME_IDS, null)?.split(',')?.mapNotNull { it.toLongOrNull() }
        if (ids.isNullOrEmpty()) return null
        return Triple(ids, prefs.getInt(KEY_RESUME_INDEX, 0), prefs.getLong(KEY_RESUME_POS, 0L))
    }

    companion object {
        const val KEY_RESUME_IDS = "continuar_cola"
        const val KEY_RESUME_INDEX = "continuar_indice"
        const val KEY_RESUME_POS = "continuar_posicion"
        const val PREFS_NAME = "biblioteca"
        const val KEY_FAVORITES = "favoritas"
        const val KEY_PLAYLISTS = "listas"
        const val KEY_STATS = "escuchas"
        private const val MAX_STATS = 500
    }
}
