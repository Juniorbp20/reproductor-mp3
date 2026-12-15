package com.juniorbp20.reproductor

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.util.Log

/** Lo que admite el ecualizador del teléfono (lo publica el servicio al arrancar). */
data class EqInfo(
    val bandFreqsHz: List<Int>,
    val minLevelMb: Int,
    val maxLevelMb: Int,
    /** Preajustes del sistema con los niveles de cada banda, en milibelios. */
    val presets: List<Pair<String, List<Int>>>,
    val bassSupported: Boolean,
)

/** Ajustes del ecualizador elegidos por el usuario. */
data class EqSettings(
    val enabled: Boolean = false,
    /** Índice del preajuste elegido, o -1 si es personalizado. */
    val preset: Int = -1,
    val levelsMb: List<Int> = emptyList(),
    /** Refuerzo de graves, de 0 a 1000. */
    val bassStrength: Int = 0,
)

/** Guarda la configuración del ecualizador; la app la escribe y el servicio la aplica. */
class EqStore(context: Context) {
    val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadInfo(): EqInfo? {
        val freqs = prefs.getString(KEY_FREQS, null)?.split(',')?.mapNotNull { it.toIntOrNull() }
        if (freqs.isNullOrEmpty()) return null
        val presets = prefs.getString(KEY_PRESETS, "").orEmpty()
            .split(';').filter { it.isNotBlank() }
            .mapNotNull { entry ->
                val name = entry.substringBefore('=')
                val levels = entry.substringAfter('=').split(',').mapNotNull { it.toIntOrNull() }
                if (levels.size == freqs.size) name to levels else null
            }
        return EqInfo(
            bandFreqsHz = freqs,
            minLevelMb = prefs.getInt(KEY_MIN, -1500),
            maxLevelMb = prefs.getInt(KEY_MAX, 1500),
            presets = presets,
            bassSupported = prefs.getBoolean(KEY_BASS_SUPPORTED, false),
        )
    }

    fun saveInfo(info: EqInfo) {
        prefs.edit()
            .putString(KEY_FREQS, info.bandFreqsHz.joinToString(","))
            .putInt(KEY_MIN, info.minLevelMb)
            .putInt(KEY_MAX, info.maxLevelMb)
            .putString(
                KEY_PRESETS,
                info.presets.joinToString(";") { (name, levels) ->
                    name.replace(Regex("[;=]"), " ") + "=" + levels.joinToString(",")
                }
            )
            .putBoolean(KEY_BASS_SUPPORTED, info.bassSupported)
            .apply()
    }

    fun load(): EqSettings = EqSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        preset = prefs.getInt(KEY_PRESET, -1),
        levelsMb = prefs.getString(KEY_LEVELS, "").orEmpty().split(',').mapNotNull { it.toIntOrNull() },
        bassStrength = prefs.getInt(KEY_BASS, 0),
    )

    fun save(s: EqSettings) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, s.enabled)
            .putInt(KEY_PRESET, s.preset)
            .putString(KEY_LEVELS, s.levelsMb.joinToString(","))
            .putInt(KEY_BASS, s.bassStrength)
            .apply()
    }

    companion object {
        const val PREFS_NAME = "ecualizador"
        private const val KEY_FREQS = "bandas_hz"
        private const val KEY_MIN = "nivel_min"
        private const val KEY_MAX = "nivel_max"
        private const val KEY_PRESETS = "preajustes"
        private const val KEY_BASS_SUPPORTED = "graves_disponible"
        const val KEY_ENABLED = "activado"
        const val KEY_PRESET = "preajuste"
        const val KEY_LEVELS = "niveles"
        const val KEY_BASS = "graves"
    }
}

/** Ecualizador y refuerzo de graves conectados a la sesión de audio del reproductor. */
class AudioEffects(private val store: EqStore) {
    private var equalizer: Equalizer? = null
    private var bass: BassBoost? = null

    fun attach(audioSessionId: Int) {
        release()
        if (audioSessionId == 0) return
        equalizer = runCatching { Equalizer(0, audioSessionId) }
            .onFailure { Log.w(TAG, "Ecualizador no disponible", it) }.getOrNull()
        bass = runCatching { BassBoost(0, audioSessionId) }
            .onFailure { Log.w(TAG, "Refuerzo de graves no disponible", it) }.getOrNull()
        publishInfo()
        apply()
    }

    private fun publishInfo() {
        val eq = equalizer ?: return
        runCatching {
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val freqs = (0 until bands).map { eq.getCenterFreq(it.toShort()) / 1000 }
            val presets = (0 until eq.numberOfPresets.toInt()).map { p ->
                eq.usePreset(p.toShort())
                eq.getPresetName(p.toShort()) to (0 until bands).map { eq.getBandLevel(it.toShort()).toInt() }
            }
            store.saveInfo(
                EqInfo(
                    bandFreqsHz = freqs,
                    minLevelMb = range[0].toInt(),
                    maxLevelMb = range[1].toInt(),
                    presets = presets,
                    bassSupported = bass?.strengthSupported == true,
                )
            )
        }.onFailure { Log.w(TAG, "No se pudo leer el ecualizador", it) }
    }

    /** Aplica los ajustes guardados. */
    fun apply() {
        val s = store.load()
        equalizer?.let { eq ->
            runCatching {
                val bands = eq.numberOfBands.toInt()
                s.levelsMb.take(bands).forEachIndexed { i, level ->
                    eq.setBandLevel(i.toShort(), level.toShort())
                }
                if (s.levelsMb.isEmpty()) {
                    (0 until bands).forEach { eq.setBandLevel(it.toShort(), 0) }
                }
                eq.enabled = s.enabled
            }
        }
        bass?.let { b ->
            runCatching {
                if (b.strengthSupported) b.setStrength(s.bassStrength.coerceIn(0, 1000).toShort())
                b.enabled = s.enabled && s.bassStrength > 0
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bass?.release() }
        equalizer = null
        bass = null
    }

    private companion object {
        const val TAG = "AudioEffects"
    }
}
