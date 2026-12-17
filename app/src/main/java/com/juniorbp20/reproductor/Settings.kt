package com.juniorbp20.reproductor

import android.content.Context
import android.content.SharedPreferences

enum class SortOrder(val label: String) {
    TITLE("Título"),
    ARTIST("Artista"),
    RECENT("Añadidas recientemente"),
}

enum class ThemeMode(val label: String) {
    SYSTEM("Según el sistema"),
    LIGHT("Claro"),
    DARK("Oscuro"),
}

data class AppSettings(
    val sortOrder: SortOrder = SortOrder.TITLE,
    /** Oculta audios más cortos que esto (tonos, notas de voz…). 0 = mostrar todos. */
    val minDurationSec: Int = 30,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** Colores Material You tomados del fondo de pantalla. */
    val dynamicColor: Boolean = true,
    /** Pausar al desconectar los auriculares o el Bluetooth. */
    val pauseOnUnplug: Boolean = true,
    /** Saltar los silencios dentro de las canciones. */
    val skipSilence: Boolean = false,
    /** Buscar una versión nueva cada vez que se abre la app. */
    val autoCheckUpdates: Boolean = true,
    /** Mantener la pantalla encendida en la pantalla de reproducción. */
    val keepScreenOn: Boolean = false,
    /** Al abrir la app, preparar la última canción en el punto donde se quedó. */
    val resumeLast: Boolean = true,
    /** Cambiar de canción con una pulsación larga de los botones de volumen. */
    val volumeButtonTrackControl: Boolean = false,
)

class SettingsRepository(context: Context) {
    val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        sortOrder = prefs.getString(KEY_SORT, null)
            ?.let { name -> SortOrder.entries.firstOrNull { it.name == name } }
            ?: SortOrder.TITLE,
        // Compatibilidad con la versión anterior, que solo tenía "ocultar audios cortos".
        minDurationSec = prefs.getInt(
            KEY_MIN_DURATION,
            if (prefs.getBoolean(KEY_HIDE_SHORT, true)) 30 else 0,
        ),
        theme = prefs.getString(KEY_THEME, null)
            ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
            ?: ThemeMode.SYSTEM,
        dynamicColor = prefs.getBoolean(KEY_DYNAMIC, true),
        pauseOnUnplug = prefs.getBoolean(KEY_PAUSE_UNPLUG, true),
        skipSilence = prefs.getBoolean(KEY_SKIP_SILENCE, false),
        autoCheckUpdates = prefs.getBoolean(KEY_AUTO_UPDATES, true),
        keepScreenOn = prefs.getBoolean(KEY_SCREEN_ON, false),
        resumeLast = prefs.getBoolean(KEY_RESUME, true),
        volumeButtonTrackControl = prefs.getBoolean(KEY_VOLUME_TRACKS, false),
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_SORT, settings.sortOrder.name)
            .putInt(KEY_MIN_DURATION, settings.minDurationSec)
            .putString(KEY_THEME, settings.theme.name)
            .putBoolean(KEY_DYNAMIC, settings.dynamicColor)
            .putBoolean(KEY_PAUSE_UNPLUG, settings.pauseOnUnplug)
            .putBoolean(KEY_SKIP_SILENCE, settings.skipSilence)
            .putBoolean(KEY_AUTO_UPDATES, settings.autoCheckUpdates)
            .putBoolean(KEY_SCREEN_ON, settings.keepScreenOn)
            .putBoolean(KEY_RESUME, settings.resumeLast)
            .putBoolean(KEY_VOLUME_TRACKS, settings.volumeButtonTrackControl)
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

    companion object {
        const val PREFS_NAME = "ajustes"
        const val KEY_PAUSE_UNPLUG = "pausar_auriculares"
        const val KEY_SKIP_SILENCE = "saltar_silencios"
        const val KEY_VOLUME_TRACKS = "control_canciones_botones_volumen"
        const val KEY_PLAYING = "reproduccion_activa"
        private const val KEY_MIN_DURATION = "duracion_minima"
        private const val KEY_THEME = "tema"
        private const val KEY_DYNAMIC = "colores_dinamicos"
        private const val KEY_AUTO_UPDATES = "buscar_actualizaciones"
        private const val KEY_SCREEN_ON = "pantalla_encendida"
        private const val KEY_RESUME = "continuar_ultima"
        private const val KEY_FOLDER_FILTER = "filtro_carpetas"
        private const val KEY_SPEED = "velocidad"
        private const val KEY_EMPTY_FOLDERS = "carpetas_vacias"
        private const val KEY_SORT = "orden"
        private const val KEY_HIDE_SHORT = "ocultar_cortos"
    }
}

/** Aplica los ajustes (filtro y orden) a la lista completa de canciones. */
fun List<Song>.applySettings(settings: AppSettings): List<Song> {
    val minMs = settings.minDurationSec * 1000L
    val filtered = if (minMs > 0) filter { it.durationMs >= minMs } else this
    return when (settings.sortOrder) {
        SortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
        SortOrder.ARTIST -> filtered.sortedWith(
            compareBy<Song>({ it.artist.lowercase() }, { it.title.lowercase() })
        )
        SortOrder.RECENT -> filtered.sortedByDescending { it.dateAddedSec }
    }
}
