package com.lolacam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(settings: AppSettings, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onClose) { Text("BACK", color = Amber) }
            Text("SETTINGS", color = Cream)
            Text("      ")
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LabeledSlider("Default grain", settings.defaultGrain) { settings.updateDefaultGrain(it) }
            LabeledSlider("Default vignette", settings.defaultVignette) { settings.updateDefaultVignette(it) }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Date stamp on new photos", color = Cream)
                Switch(checked = settings.stampByDefault, onCheckedChange = { settings.updateStampByDefault(it) })
            }
            Text("Stamp format", color = Cream)
            ChipRow(StampFormat.entries, settings.stampFormat, { it.label }) { settings.updateStampFormat(it) }

            Text("Polaroid frame color", color = Cream)
            ChipRow(FrameColor.entries, settings.frameColor, { it.label }) { settings.updateFrameColor(it) }

            Text("Saved looks", color = Cream)
            if (settings.presets.isEmpty()) {
                Text("None yet. Use SAVE LOOK on the camera or the Looks tab in the editor.", color = Cream)
            }
            settings.presets.toList().forEach { preset ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("★ ${preset.name}  (${preset.filterName})", color = Cream)
                    TextButton(onClick = { settings.deletePreset(preset) }) { Text("DELETE", color = Amber) }
                }
            }
        }
    }
}
