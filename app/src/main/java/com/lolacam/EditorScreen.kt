package com.lolacam

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class EditTab(val label: String, val icon: ImageVector) {
    Film("Film", LolaIcons.Film),
    Adjust("Adjust", LolaIcons.Adjust),
    Light("Light", LolaIcons.Sun),
    Effects("Effects", LolaIcons.Effects),
    Frame("Frame", LolaIcons.Frame),
    Crop("Crop", LolaIcons.Crop),
    Looks("Looks", LolaIcons.Bookmark),
}

private const val PREVIEW_MAX_SIDE = 1200
private const val THUMB_MAX_SIDE = 240
private val LANDSCAPE_CONTROLS_WIDTH = 330.dp
private val OPTIONS_HEIGHT = 216.dp

/** Saving writes over [savedAs], or adds a new photo when it is null. */
@Composable
fun EditorScreen(photo: Bitmap, initialParams: EditParams, savedAs: Uri?, settings: AppSettings, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var params by remember { mutableStateOf(initialParams) }
    var tab by remember { mutableStateOf(EditTab.Film) }
    var saving by remember { mutableStateOf(false) }
    var showOriginal by remember { mutableStateOf(false) }
    var savingLook by remember { mutableStateOf(false) }
    var confirmingDiscard by remember { mutableStateOf(false) }

    val previewSource = remember(photo) { photo.downscaled(PREVIEW_MAX_SIDE) }
    val filmSample = remember(photo) { previewSource.downscaled(THUMB_MAX_SIDE).asImageBitmap() }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var original by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(previewSource) {
        // One render at a time, always of the newest settings, however fast a slider moves.
        snapshotFlow { params }.conflate().collect {
            preview = withContext(Dispatchers.Default) { Processor.render(previewSource, it) }
        }
    }
    LaunchedEffect(params.crop, params.rotationQuarterTurns) {
        original = withContext(Dispatchers.Default) { Processor.render(previewSource, params.withoutLook()) }
    }

    fun leave() {
        when {
            saving -> Unit
            params != initialParams -> confirmingDiscard = true
            else -> onClose()
        }
    }
    BackHandler { leave() }

    fun save() {
        saving = true
        scope.launch {
            val saved = runCatching { Darkroom.savePhoto(context, photo, params, savedAs) }.getOrNull()
            saving = false
            Toast.makeText(context, if (saved != null) "Photo saved" else "Could not save the photo", Toast.LENGTH_SHORT).show()
            if (saved != null) onClose()
        }
    }

    val topBar: @Composable () -> Unit = {
        TopBar(title = if (showOriginal) "Original" else "Edit", onClose = { leave() }) {
            Button(
                enabled = !saving,
                onClick = { save() },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 18.dp),
                modifier = Modifier.padding(end = 8.dp),
            ) { Text(if (saving) "Saving" else "Save") }
        }
    }

    val picture: @Composable (Modifier) -> Unit = { modifier ->
        ZoomBox(modifier, resetKey = Triple(params.crop, params.rotationQuarterTurns, params.frame), onHold = { showOriginal = it }) {
            val shown = if (showOriginal) original ?: preview else preview
            shown?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = "Photo being edited",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                )
            }
        }
    }

    val options: @Composable ColumnScope.() -> Unit = {
        when (tab) {
            EditTab.Film -> {
                FilmStrip(
                    sample = filmSample,
                    selected = params.filter,
                    presets = emptyList(),
                    onFilm = { params = params.copy(filter = it) },
                    onPreset = {},
                )
                LabeledSlider("Strength", params.filterStrength) { params = params.copy(filterStrength = it) }
            }
            EditTab.Adjust -> {
                LabeledSlider("Brightness", params.brightness, -1f..1f) { params = params.copy(brightness = it.snappedToZero()) }
                LabeledSlider("Contrast", params.contrast, -1f..1f) { params = params.copy(contrast = it.snappedToZero()) }
                LabeledSlider("Warmth", params.warmth, -1f..1f) { params = params.copy(warmth = it.snappedToZero()) }
                LabeledSlider("Fade", params.fade) { params = params.copy(fade = it) }
            }
            EditTab.Effects -> {
                ChipRow(Lens.entries, params.lens, { if (it == Lens.Normal) "Normal lens" else it.label }) { params = params.copy(lens = it) }
                ChipRow(Era.entries, params.era, { it.label }) { params = params.copy(era = it) }
                LabeledSlider("Grain", params.grain) { params = params.copy(grain = it) }
                LabeledSlider("Vignette", params.vignette) { params = params.copy(vignette = it) }
                LabeledSlider("Dust", params.dust) { params = params.copy(dust = it) }
                if (params.dust > 0f || params.era == Era.Print) {
                    TextButton(onClick = { params = params.copy(dustSeed = params.dustSeed + 1) }, Modifier.padding(horizontal = 4.dp)) {
                        Text("Shuffle dust")
                    }
                }
            }
            EditTab.Light -> {
                LabeledSlider("Light leak", if (params.leakStyle == LeakStyle.Off) 0f else params.leakStrength) {
                    val style = if (params.leakStyle == LeakStyle.Off) LeakStyle.Warm else params.leakStyle
                    params = params.copy(leakStyle = style, leakStrength = it)
                }
                ChipRow(LeakStyle.entries, params.leakStyle, { if (it == LeakStyle.Off) "No leak" else it.label }) {
                    params = params.copy(leakStyle = it)
                }
                LabeledSlider("Film burn", params.burn) { params = params.copy(burn = it) }
                LabeledSlider("Halation", params.halation) { params = params.copy(halation = it) }
                LabeledSlider("Soft glow", params.glow) { params = params.copy(glow = it) }
                LabeledSlider("Party flash", params.party) { params = params.copy(party = it) }
                LabeledSlider("Sparkle", params.sparkle) { params = params.copy(sparkle = it) }
                if (params.burn > 0f) {
                    TextButton(onClick = { params = params.copy(dustSeed = params.dustSeed + 1) }, Modifier.padding(horizontal = 4.dp)) {
                        Text("Shuffle burn")
                    }
                }
            }
            EditTab.Frame -> {
                ChipRow(FrameStyle.entries, params.frame, { if (it == FrameStyle.None) "No frame" else it.label }) {
                    params = params.copy(frame = it)
                }
                if (params.frame == FrameStyle.Polaroid) {
                    ChipRow(FrameColor.entries, params.frameColor, { it.label }) { params = params.copy(frameColor = it) }
                }
                SwitchRow("Date stamp", params.stamp) { params = params.copy(stamp = it) }
                if (params.stamp) {
                    ChipRow(StampFormat.entries, params.stampFormat, { it.label }) { params = params.copy(stampFormat = it) }
                }
            }
            EditTab.Crop -> {
                ChipRow(CropRatio.entries, params.crop, { it.label }) { params = params.copy(crop = it) }
                TextButton(
                    onClick = { params = params.copy(rotationQuarterTurns = (params.rotationQuarterTurns + 1) % 4) },
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Icon(LolaIcons.Rotate, contentDescription = null)
                    Text("Rotate", Modifier.padding(start = 8.dp))
                }
            }
            EditTab.Looks -> {
                CameraStrip(filmSample, isChosen = { it.applyTo(params) == params }) { params = it.applyTo(params) }
                if (settings.presets.isEmpty()) {
                    Text("Save a mix of film and effects to use it again.", color = Muted, modifier = Modifier.padding(horizontal = 16.dp))
                } else {
                    ChipRow(settings.presets.toList(), null, { "★ ${it.name}" }) { params = it.applyTo(params) }
                }
                TextButton(onClick = { savingLook = true }, Modifier.padding(horizontal = 4.dp)) { Text("Save this look") }
            }
        }
    }

    val tabs: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 6.dp)) {
            EditTab.entries.forEach { IconTab(it.icon, it.label, active = it == tab, Modifier.weight(1f)) { tab = it } }
        }
    }

    val scrollingOptions: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = options,
        )
    }

    if (isLandscape()) {
        Row(Modifier.fillMaxSize()) {
            picture(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.width(LANDSCAPE_CONTROLS_WIDTH).fillMaxHeight()) {
                topBar()
                scrollingOptions(Modifier.weight(1f))
                tabs()
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            topBar()
            picture(Modifier.weight(1f).fillMaxWidth())
            scrollingOptions(Modifier.height(OPTIONS_HEIGHT))
            tabs()
        }
    }

    if (savingLook) {
        NameDialog(
            title = "Name this look",
            onConfirm = {
                settings.savePreset(LookPreset.from(params, it))
                savingLook = false
            },
            onDismiss = { savingLook = false },
        )
    }

    if (confirmingDiscard) {
        ConfirmDialog(
            title = "Discard your changes?",
            message = "The photo goes back to how it was.",
            confirm = "Discard",
            cancel = "Keep editing",
            onConfirm = onClose,
            onDismiss = { confirmingDiscard = false },
        )
    }
}

/** Makes it easy to put a slider back in the middle. */
private fun Float.snappedToZero(): Float = if (kotlin.math.abs(this) < 0.04f) 0f else this

private fun Bitmap.downscaled(maxSide: Int): Bitmap {
    val longest = maxOf(width, height)
    if (longest <= maxSide) return this
    val scale = maxSide.toFloat() / longest
    return Bitmap.createScaledBitmap(this, (width * scale).toInt(), (height * scale).toInt(), true)
}
