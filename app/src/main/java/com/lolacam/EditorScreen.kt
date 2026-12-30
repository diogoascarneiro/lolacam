package com.lolacam

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class EditTab(val label: String) {
    Filter("Filter"),
    Grain("Grain"),
    Vignette("Vignette"),
    Dust("Dust"),
    Leak("Leak"),
    Frame("Frame"),
    Stamp("Stamp"),
    Crop("Crop"),
    Looks("Looks"),
}

private const val PREVIEW_MAX_SIDE = 1200
private val LANDSCAPE_CONTROLS_WIDTH = 320.dp

@Composable
fun EditorScreen(photo: Bitmap, initialParams: EditParams, settings: AppSettings, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var params by remember { mutableStateOf(initialParams) }
    var tab by remember { mutableStateOf(EditTab.Filter) }
    var saving by remember { mutableStateOf(false) }
    var showOriginal by remember { mutableStateOf(false) }
    var savingLook by remember { mutableStateOf(false) }

    val previewSource = remember(photo) { photo.downscaled(PREVIEW_MAX_SIDE) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var original by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(params) {
        preview = withContext(Dispatchers.Default) { Processor.render(previewSource, params) }
    }
    LaunchedEffect(params.crop, params.rotationQuarterTurns) {
        original = withContext(Dispatchers.Default) { Processor.render(previewSource, params.withoutLook()) }
    }

    val topBar: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onClose) { Text("BACK", color = Amber) }
            Text(if (showOriginal) "ORIGINAL" else "EDIT", color = Cream)
            TextButton(
                enabled = !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        val saved = withContext(Dispatchers.Default) {
                            Storage.saveToGallery(context, Processor.render(photo, params))
                        }
                        saving = false
                        Toast.makeText(context, if (saved) "Saved to Pictures/lolacam" else "Save failed", Toast.LENGTH_SHORT).show()
                    }
                },
            ) { Text(if (saving) "SAVING" else "SAVE", color = Amber) }
        }
    }

    val picture: @Composable (Modifier) -> Unit = { modifier ->
        Box(
            modifier.pointerInput(Unit) {
                detectTapGestures(onPress = {
                    showOriginal = true
                    tryAwaitRelease()
                    showOriginal = false
                })
            },
            contentAlignment = Alignment.Center,
        ) {
            val shown = if (showOriginal) original ?: preview else preview
            shown?.let {
                Image(bitmap = it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
            }
        }
    }

    val options: @Composable ColumnScope.() -> Unit = {
        when (tab) {
            EditTab.Filter -> {
                ChipRow(Filters.all, params.filter, { it.name }) { params = params.copy(filter = it) }
                LabeledSlider("Intensity", params.filterStrength) { params = params.copy(filterStrength = it) }
            }
            EditTab.Grain -> LabeledSlider("Grain", params.grain) { params = params.copy(grain = it) }
            EditTab.Vignette -> LabeledSlider("Vignette", params.vignette) { params = params.copy(vignette = it) }
            EditTab.Dust -> {
                LabeledSlider("Dust and scratches", params.dust) { params = params.copy(dust = it) }
                TextButton(onClick = { params = params.copy(dustSeed = params.dustSeed + 1) }) { Text("SHUFFLE", color = Amber) }
            }
            EditTab.Leak -> {
                ChipRow(LeakStyle.entries, params.leakStyle, { it.label }) { params = params.copy(leakStyle = it) }
                LabeledSlider("Light leak", params.leakStrength) { params = params.copy(leakStrength = it) }
            }
            EditTab.Frame -> {
                ChipRow(FrameStyle.entries, params.frame, { it.label }) { params = params.copy(frame = it) }
                ChipRow(FrameColor.entries, params.frameColor, { it.label }) { params = params.copy(frameColor = it) }
            }
            EditTab.Stamp -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Date stamp", color = Cream)
                    Switch(checked = params.stamp, onCheckedChange = { params = params.copy(stamp = it) })
                }
                ChipRow(StampFormat.entries, params.stampFormat, { it.label }) { params = params.copy(stampFormat = it) }
            }
            EditTab.Crop -> {
                ChipRow(CropRatio.entries, params.crop, { it.label }) { params = params.copy(crop = it) }
                TextButton(onClick = { params = params.copy(rotationQuarterTurns = (params.rotationQuarterTurns + 1) % 4) }) {
                    Text("ROTATE 90°", color = Amber)
                }
            }
            EditTab.Looks -> {
                if (settings.presets.isNotEmpty()) {
                    ChipRow(settings.presets.toList(), null, { "★ ${it.name}" }) { params = it.applyTo(params) }
                } else {
                    Text("No saved looks yet.", color = Cream)
                }
                TextButton(onClick = { savingLook = true }) { Text("SAVE CURRENT LOOK", color = Amber) }
            }
        }
    }

    val tabs: @Composable () -> Unit = { ChipRow(EditTab.entries, tab, { it.label }) { tab = it } }

    if (isLandscape()) {
        Row(Modifier.fillMaxSize()) {
            picture(Modifier.weight(1f).fillMaxHeight())
            Column(
                Modifier.width(LANDSCAPE_CONTROLS_WIDTH).fillMaxHeight().padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                topBar()
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { options() }
                tabs()
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            topBar()
            picture(Modifier.weight(1f).fillMaxWidth())
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    Modifier.fillMaxWidth().height(130.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { options() }
                tabs()
            }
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
}

private fun Bitmap.downscaled(maxSide: Int): Bitmap {
    val longest = maxOf(width, height)
    if (longest <= maxSide) return this
    val scale = maxSide.toFloat() / longest
    return Bitmap.createScaledBitmap(this, (width * scale).toInt(), (height * scale).toInt(), true)
}
