package com.juniorbp20.reproductor

import android.content.Context

enum class SortOrder(val label: String) {
    TITLE("Título"),
    ARTIST("Artista"),
    RECENT("Añadidas recientemente"),
}

data class AppSettings(
    val sortOrder: SortOrder = SortOrder.TITLE,
    /** Oculta audios de menos de 30 segundos (tonos, notas de voz…). */
    val hideShortAudio: Boolean = true,
)

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        sortOrder = prefs.getString(KEY_SORT, null)
            ?.let { name -> SortOrder.entries.firstOrNull { it.name == name } }
            ?: SortOrder.TITLE,
        hideShortAudio = prefs.getBoolean(KEY_HIDE_SHORT, true),
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_SORT, settings.sortOrder.name)
            .putBoolean(KEY_HIDE_SHORT, settings.hideShortAudio)
            .apply()
    }

    /** Carpetas creadas desde la app que todavía no tienen canciones. */
    fun loadEmptyFolders(): Set<String> = prefs.getStringSet(KEY_EMPTY_FOLDERS, emptySet()).orEmpty().toSet()

    fun saveEmptyFolders(folders: Set<String>) {
        prefs.edit().putStringSet(KEY_EMPTY_FOLDERS, folders).apply()
    }

    /** Carpetas elegidas como filtro de la lista de canciones (vacío = todas). */
    fun loadFolderFilter(): Set<String> = prefs.getStringSet(KEY_FOLDER_FILTER, emptySet()).orEmpty().toSet()

    fun saveFolderFilter(folders: Set<String>) {
        prefs.edit().putStringSet(KEY_FOLDER_FILTER, folders).apply()
    }

    fun loadSpeed(): Float = prefs.getFloat(KEY_SPEED, 1f)

    fun saveSpeed(speed: Float) {
        prefs.edit().putFloat(KEY_SPEED, speed).apply()
    }

    private companion object {
        const val KEY_FOLDER_FILTER = "filtro_carpetas"
        const val KEY_SPEED = "velocidad"
        const val KEY_EMPTY_FOLDERS = "carpetas_vacias"
        const val KEY_SORT = "orden"
        const val KEY_HIDE_SHORT = "ocultar_cortos"
    }
}

const val SHORT_AUDIO_MS = 30_000L

/** Aplica los ajustes (filtro y orden) a la lista completa de canciones. */
fun List<Song>.applySettings(settings: AppSettings): List<Song> {
    val filtered = if (settings.hideShortAudio) filter { it.durationMs >= SHORT_AUDIO_MS } else this
    return when (settings.sortOrder) {
        SortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
        SortOrder.ARTIST -> filtered.sortedWith(
            compareBy<Song>({ it.artist.lowercase() }, { it.title.lowercase() })
        )
        SortOrder.RECENT -> filtered.sortedByDescending { it.dateAddedSec }
    }
}
