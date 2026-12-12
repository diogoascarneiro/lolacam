package com.lolacam

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class EditTab(val label: String) { Filter("Filter"), Grain("Grain"), Leak("Leak"), Frame("Frame"), Crop("Crop") }

private const val PREVIEW_MAX_SIDE = 1200

@Composable
fun EditorScreen(photo: Bitmap, initialFilter: FilmFilter, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var params by remember { mutableStateOf(EditParams(filter = initialFilter)) }
    var tab by remember { mutableStateOf(EditTab.Filter) }
    var saving by remember { mutableStateOf(false) }

    val previewSource = remember(photo) { photo.downscaled(PREVIEW_MAX_SIDE) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(params) {
        preview = withContext(Dispatchers.Default) { Processor.render(previewSource, params) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onClose) { Text("BACK", color = Amber) }
            Text("EDIT", color = Cream)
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

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            preview?.let {
                Image(bitmap = it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
            }
        }

        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxWidth().height(130.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (tab) {
                EditTab.Filter -> {
                    ChipRow(Filters.all, params.filter, { it.name }) { params = params.copy(filter = it) }
                    LabeledSlider("Intensity", params.filterStrength) { params = params.copy(filterStrength = it) }
                }
                EditTab.Grain -> LabeledSlider("Grain", params.grain) { params = params.copy(grain = it) }
                EditTab.Leak -> {
                    ChipRow(LeakStyle.entries, params.leakStyle, { it.label }) { params = params.copy(leakStyle = it) }
                    LabeledSlider("Light leak", params.leakStrength) { params = params.copy(leakStrength = it) }
                }
                EditTab.Frame -> ChipRow(FrameStyle.entries, params.frame, { it.label }) { params = params.copy(frame = it) }
                EditTab.Crop -> {
                    ChipRow(CropRatio.entries, params.crop, { it.label }) { params = params.copy(crop = it) }
                    TextButton(onClick = { params = params.copy(rotationQuarterTurns = (params.rotationQuarterTurns + 1) % 4) }) {
                        Text("ROTATE 90°", color = Amber)
                    }
                }
            }
            }
            ChipRow(EditTab.entries, tab, { it.label }) { tab = it }
        }
    }
}

@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(0.dp)) {
        items(options) { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Column {
        Text(label, color = Cream)
        Slider(value = value, onValueChange = onChange)
    }
}

private fun Bitmap.downscaled(maxSide: Int): Bitmap {
    val longest = maxOf(width, height)
    if (longest <= maxSide) return this
    val scale = maxSide.toFloat() / longest
    return Bitmap.createScaledBitmap(this, (width * scale).toInt(), (height * scale).toInt(), true)
}
