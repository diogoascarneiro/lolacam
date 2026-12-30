package com.lolacam

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val SIDE = 16.dp

@Composable
fun SettingsScreen(settings: AppSettings, onClose: () -> Unit) {
    var deleting by remember { mutableStateOf<LookPreset?>(null) }

    Column(Modifier.fillMaxSize()) {
        TopBar(title = "Settings", onClose = onClose)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionTitle("Theme")
            Row(Modifier.fillMaxWidth().padding(horizontal = SIDE), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppTheme.entries.forEach { theme ->
                    ThemeCard(theme, chosen = theme == settings.theme, Modifier.weight(1f)) { settings.updateTheme(theme) }
                }
            }

            SectionTitle("New shots start with")
            LabeledSlider("Grain", settings.defaultGrain) { settings.updateDefaultGrain(it) }
            LabeledSlider("Vignette", settings.defaultVignette) { settings.updateDefaultVignette(it) }
            SwitchRow("Date stamp", settings.stampByDefault) { settings.updateStampByDefault(it) }

            SectionTitle("Date format")
            ChipRow(StampFormat.entries, settings.stampFormat, { it.label }) { settings.updateStampFormat(it) }

            SectionTitle("Polaroid frame color")
            ChipRow(FrameColor.entries, settings.frameColor, { it.label }) { settings.updateFrameColor(it) }

            SectionTitle("When you take a photo")
            SwitchRow("Sound", settings.shutterSound) { settings.updateShutterSound(it) }
            SwitchRow("Vibration", settings.shutterVibration) { settings.updateShutterVibration(it) }
            SwitchRow("Screen blink", settings.shutterBlink) { settings.updateShutterBlink(it) }

            SectionTitle("Saved looks")
            if (settings.presets.isEmpty()) {
                Text(
                    "None yet. Tap Save look at the end of the film row on the camera.",
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = SIDE),
                )
            }
            settings.presets.toList().forEach { preset ->
                Row(
                    Modifier.fillMaxWidth().padding(start = SIDE, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(preset.name, color = OnGround, style = MaterialTheme.typography.bodyLarge)
                        Text(preset.filterName, color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    IconAction(LolaIcons.Delete, "Delete ${preset.name}") { deleting = preset }
                }
            }
        }
    }

    deleting?.let { preset ->
        ConfirmDialog(
            title = "Delete ${preset.name}?",
            message = "Photos you took with this look stay as they are.",
            confirm = "Delete",
            cancel = "Cancel",
            onConfirm = {
                settings.deletePreset(preset)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}

/** A tiny camera in the theme's own colors, with its name below. */
@Composable
private fun ThemeCard(theme: AppTheme, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .clip(shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = chosen },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(theme.ground, shape)
                .border(if (chosen) 3.dp else 1.dp, if (chosen) Accent else Track, shape)
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(44.dp).background(theme.panel, RoundedCornerShape(4.dp)))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val dots = if (theme == AppTheme.Instant) listOf(InstantYellow, InstantRed, InstantBlue) else listOf(theme.accent, theme.onGround, theme.track)
                dots.forEachIndexed { index, color -> Box(Modifier.size(if (index == 1) 20.dp else 12.dp).background(color, CircleShape)) }
            }
        }
        Text(theme.label, color = if (chosen) Accent else OnGround, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 4.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = OnGround,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = SIDE, end = SIDE, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = SIDE),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = OnGround, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
