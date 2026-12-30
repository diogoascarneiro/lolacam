package com.lolacam

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val TAB_SHAPE = RoundedCornerShape(8.dp)

@Composable
fun <T> ChipRow(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
        items(options) { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}

/** A round touch target with an icon. [badge] is a short value shown beside it, like "3s". */
@Composable
fun IconAction(icon: ImageVector, label: String, active: Boolean = false, badge: String? = null, onClick: () -> Unit) {
    val color = if (active) Accent else OnGround
    Row(
        Modifier
            .sizeIn(minWidth = 44.dp, minHeight = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                selected = active
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = color)
        if (badge != null) Text(badge, color = color, style = MaterialTheme.typography.labelMedium)
    }
}

/** An icon over its name; used for the effect switches and the editor tabs. */
@Composable
fun IconTab(icon: ImageVector, label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val color = if (active) Accent else Muted
    Column(
        modifier
            .clip(TAB_SHAPE)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = active }
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color)
        Text(label, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Plain words side by side with the chosen one in amber. */
@Composable
fun <T> TextSwitch(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(modifier) {
        options.forEach { option ->
            val chosen = option == selected
            Text(
                label(option),
                color = if (chosen) Accent else Muted,
                fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Tab) { onSelect(option) }
                    .semantics { this.selected = chosen }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

/** Name, slider and a 0 to 100 value on one line. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float> = 0f..1f, onChange: (Float) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = OnGround, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.width(76.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
            thumb = { Box(Modifier.size(20.dp).background(OnGround, CircleShape)) },
            track = { state ->
                Box(
                    Modifier.fillMaxWidth().height(4.dp).drawBehind {
                        fun line(color: Color, end: Float) =
                            drawLine(color, Offset(0f, center.y), Offset(end, center.y), size.height, StrokeCap.Round)
                        line(Track, size.width)
                        fun place(position: Float) = size.width * (position - range.start) / (range.endInclusive - range.start)
                        if (state.value != 0f) {
                            drawLine(Accent, Offset(place(0f), center.y), Offset(place(state.value), center.y), size.height, StrokeCap.Round)
                        }
                    },
                )
            },
        )
        Text(
            "${(value * 100).roundToInt()}",
            color = Muted,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.End,
            modifier = Modifier.width(30.dp),
        )
    }
}

/** Back on the left, the screen's name in the middle, its actions on the right. */
@Composable
fun TopBar(title: String, onClose: () -> Unit, actions: @Composable () -> Unit = {}) {
    Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { IconAction(LolaIcons.Back, "Back", onClick = onClose) }
        Text(title, color = OnGround, style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.Center))
        Box(Modifier.align(Alignment.CenterEnd)) { actions() }
    }
}

@Composable
fun NameDialog(title: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it.take(24) }, singleLine = true) },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name.trim()) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, cancel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(cancel) } },
    )
}
