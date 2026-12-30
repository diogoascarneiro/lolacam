package com.lolacam

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

/** A look the user saved: the effects of an [EditParams], without crop, rotation or date. */
data class LookPreset(
    val name: String,
    val filterName: String,
    val filterStrength: Float,
    val grain: Float,
    val vignette: Float,
    val dust: Float,
    val leakStyle: LeakStyle,
    val leakStrength: Float,
    val frame: FrameStyle,
) {
    fun applyTo(params: EditParams) = params.copy(
        filter = Filters.byName(filterName),
        filterStrength = filterStrength,
        grain = grain,
        vignette = vignette,
        dust = dust,
        leakStyle = leakStyle,
        leakStrength = leakStrength,
        frame = frame,
    )

    fun toJson() = JSONObject()
        .put("name", name)
        .put("filter", filterName)
        .put("strength", filterStrength.toDouble())
        .put("grain", grain.toDouble())
        .put("vignette", vignette.toDouble())
        .put("dust", dust.toDouble())
        .put("leak", leakStyle.name)
        .put("leakStrength", leakStrength.toDouble())
        .put("frame", frame.name)

    companion object {
        fun from(params: EditParams, name: String) = LookPreset(
            name = name,
            filterName = params.filter.name,
            filterStrength = params.filterStrength,
            grain = params.grain,
            vignette = params.vignette,
            dust = params.dust,
            leakStyle = params.leakStyle,
            leakStrength = params.leakStrength,
            frame = params.frame,
        )

        fun fromJson(json: JSONObject) = LookPreset(
            name = json.getString("name"),
            filterName = json.getString("filter"),
            filterStrength = json.optDouble("strength", 1.0).toFloat(),
            grain = json.optDouble("grain", 0.3).toFloat(),
            vignette = json.optDouble("vignette", 0.0).toFloat(),
            dust = json.optDouble("dust", 0.0).toFloat(),
            leakStyle = enumOrDefault(json.optString("leak"), LeakStyle.Off),
            leakStrength = json.optDouble("leakStrength", 0.6).toFloat(),
            frame = enumOrDefault(json.optString("frame"), FrameStyle.None),
        )
    }
}

inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default

/** User settings, saved on every change. Reads are Compose state, so screens update on their own. */
class AppSettings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("lolacam", Context.MODE_PRIVATE)

    var lastFilterName by mutableStateOf(prefs.getString("last_filter", Filters.default.name) ?: Filters.default.name)
        private set
    var showGrid by mutableStateOf(prefs.getBoolean("grid", true))
        private set
    var defaultGrain by mutableStateOf(prefs.getFloat("default_grain", 0.3f))
        private set
    var defaultVignette by mutableStateOf(prefs.getFloat("default_vignette", 0f))
        private set
    var stampByDefault by mutableStateOf(prefs.getBoolean("stamp_default", false))
        private set
    var stampFormat by mutableStateOf(enumOrDefault(prefs.getString("stamp_format", "").orEmpty(), StampFormat.ShortYearFirst))
        private set
    var frameColor by mutableStateOf(enumOrDefault(prefs.getString("frame_color", "").orEmpty(), FrameColor.Cream))
        private set

    var shutterSound by mutableStateOf(prefs.getBoolean("shutter_sound", true))
        private set
    var shutterVibration by mutableStateOf(prefs.getBoolean("shutter_vibration", true))
        private set
    var shutterBlink by mutableStateOf(prefs.getBoolean("shutter_blink", true))
        private set

    val presets: SnapshotStateList<LookPreset> = mutableStateListOf<LookPreset>().apply { addAll(readPresets()) }

    val lastFilter: FilmFilter get() = Filters.byName(lastFilterName)

    fun rememberFilter(filter: FilmFilter) {
        lastFilterName = filter.name
        prefs.edit().putString("last_filter", filter.name).apply()
    }

    fun updateShowGrid(value: Boolean) {
        showGrid = value
        prefs.edit().putBoolean("grid", value).apply()
    }

    fun updateDefaultGrain(value: Float) {
        defaultGrain = value
        prefs.edit().putFloat("default_grain", value).apply()
    }

    fun updateDefaultVignette(value: Float) {
        defaultVignette = value
        prefs.edit().putFloat("default_vignette", value).apply()
    }

    fun updateStampByDefault(value: Boolean) {
        stampByDefault = value
        prefs.edit().putBoolean("stamp_default", value).apply()
    }

    fun updateStampFormat(value: StampFormat) {
        stampFormat = value
        prefs.edit().putString("stamp_format", value.name).apply()
    }

    fun updateFrameColor(value: FrameColor) {
        frameColor = value
        prefs.edit().putString("frame_color", value.name).apply()
    }

    fun updateShutterSound(value: Boolean) {
        shutterSound = value
        prefs.edit().putBoolean("shutter_sound", value).apply()
    }

    fun updateShutterVibration(value: Boolean) {
        shutterVibration = value
        prefs.edit().putBoolean("shutter_vibration", value).apply()
    }

    fun updateShutterBlink(value: Boolean) {
        shutterBlink = value
        prefs.edit().putBoolean("shutter_blink", value).apply()
    }

    fun savePreset(preset: LookPreset) {
        val existing = presets.indexOfFirst { it.name.equals(preset.name, ignoreCase = true) }
        if (existing >= 0) presets[existing] = preset else presets.add(preset)
        writePresets()
    }

    fun deletePreset(preset: LookPreset) {
        presets.remove(preset)
        writePresets()
    }

    /** Starting point for a new shot: last filter plus the user's defaults. */
    fun startingParams(filter: FilmFilter = lastFilter) = EditParams(
        filter = filter,
        grain = defaultGrain,
        vignette = defaultVignette,
        stamp = stampByDefault,
        stampFormat = stampFormat,
        frameColor = frameColor,
    )

    private fun readPresets(): List<LookPreset> {
        val raw = prefs.getString("presets", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { LookPreset.fromJson(array.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    private fun writePresets() {
        val array = JSONArray()
        presets.forEach { array.put(it.toJson()) }
        prefs.edit().putString("presets", array.toString()).apply()
    }
}
