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
class LookPreset(val name: String, private val look: EditParams) {
    val filterName: String get() = look.filter.name
    val filterStrength: Float get() = look.filterStrength

    fun applyTo(params: EditParams) = params.withLookOf(look)

    fun toJson(): JSONObject = look.lookToJson().put("name", name)

    companion object {
        fun from(params: EditParams, name: String) = LookPreset(name, params)

        fun fromJson(json: JSONObject) = LookPreset(json.getString("name"), lookFromJson(json))
    }
}

fun EditParams.lookToJson(): JSONObject = JSONObject()
    .put("filter", filter.name)
    .put("strength", filterStrength.toDouble())
    .put("brightness", brightness.toDouble())
    .put("contrast", contrast.toDouble())
    .put("warmth", warmth.toDouble())
    .put("fade", fade.toDouble())
    .put("grain", grain.toDouble())
    .put("vignette", vignette.toDouble())
    .put("dust", dust.toDouble())
    .put("leak", leakStyle.name)
    .put("leakStrength", leakStrength.toDouble())
    .put("burn", burn.toDouble())
    .put("halation", halation.toDouble())
    .put("glow", glow.toDouble())
    .put("party", party.toDouble())
    .put("sparkle", sparkle.toDouble())
    .put("lens", lens.name)
    .put("era", era.name)
    .put("frame", frame.name)

/** Anything missing, such as an effect newer than the file, counts as off. */
fun lookFromJson(json: JSONObject): EditParams {
    fun number(key: String, default: Double = 0.0) = json.optDouble(key, default).toFloat()
    return EditParams(
        filter = Filters.byName(json.optString("filter")),
        filterStrength = number("strength", 1.0),
        brightness = number("brightness"),
        contrast = number("contrast"),
        warmth = number("warmth"),
        fade = number("fade"),
        grain = number("grain", 0.3),
        vignette = number("vignette"),
        dust = number("dust"),
        leakStyle = enumOrDefault(json.optString("leak"), LeakStyle.Off),
        leakStrength = number("leakStrength", 0.6),
        burn = number("burn"),
        halation = number("halation"),
        glow = number("glow"),
        party = number("party"),
        sparkle = number("sparkle"),
        lens = enumOrDefault(json.optString("lens"), Lens.Normal),
        era = enumOrDefault(json.optString("era"), Era.Film),
        frame = enumOrDefault(json.optString("frame"), FrameStyle.None),
    )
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

    var theme by mutableStateOf(enumOrDefault(prefs.getString("theme", "").orEmpty(), AppTheme.Darkroom))
        private set
    var shutterSound by mutableStateOf(prefs.getBoolean("shutter_sound", true))
        private set
    var shutterVibration by mutableStateOf(prefs.getBoolean("shutter_vibration", true))
        private set
    var shutterBlink by mutableStateOf(prefs.getBoolean("shutter_blink", true))
        private set

    val presets: SnapshotStateList<LookPreset> = mutableStateListOf<LookPreset>().apply { addAll(readPresets()) }

    init {
        ActiveTheme.current = theme
    }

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

    fun updateTheme(value: AppTheme) {
        theme = value
        ActiveTheme.current = value
        prefs.edit().putString("theme", value.name).apply()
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
