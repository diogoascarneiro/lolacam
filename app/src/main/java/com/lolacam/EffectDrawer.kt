package com.lolacam

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

const val MEDIUM_EFFECT = 0.5f
const val STRONG_EFFECT = 0.8f

/** The slider stops here: at 0 the effect counts as off, and the slider would vanish mid-drag. */
private const val WEAKEST_EFFECT = 0.03f
private val CLOSING_DRAG = 6.dp

/** Effects are previewed on one warm film, so only the effect differs between them. */
private val SAMPLE_FILM = Filters.byName("Gold 200")

enum class EffectGroup(val label: String) { Cameras("Cameras"), Film("Film"), Light("Light"), Lens("Lens"), Finish("Finish") }

/** One effect that can be switched on and off, with a strength when it has one. */
private class DrawerEffect(
    val label: String,
    val group: EffectGroup,
    val isOn: (EditParams) -> Boolean,
    val turnOn: (EditParams) -> EditParams,
    val turnOff: (EditParams) -> EditParams,
    val photoOnly: Boolean = false,
    val strength: ((EditParams) -> Float)? = null,
    val withStrength: (EditParams, Float) -> EditParams = { look, _ -> look },
)

private fun amountEffect(
    label: String,
    group: EffectGroup,
    startAt: Float,
    get: (EditParams) -> Float,
    photoOnly: Boolean = false,
    set: (EditParams, Float) -> EditParams,
) = DrawerEffect(
    label,
    group,
    isOn = { get(it) > 0f },
    turnOn = { set(it, startAt) },
    turnOff = { set(it, 0f) },
    photoOnly = photoOnly,
    strength = get,
    withStrength = set,
)

private fun leakEffect(style: LeakStyle) = DrawerEffect(
    "${style.label} leak",
    EffectGroup.Light,
    isOn = { it.leakStyle == style },
    turnOn = { it.copy(leakStyle = style) },
    turnOff = { it.copy(leakStyle = LeakStyle.Off) },
    strength = { it.leakStrength },
    withStrength = { look, amount -> look.copy(leakStrength = amount) },
)

private fun lensEffect(lens: Lens) =
    DrawerEffect(lens.label, EffectGroup.Lens, { it.lens == lens }, { it.copy(lens = lens) }, { it.copy(lens = Lens.Normal) })

private fun eraEffect(era: Era, label: String) =
    DrawerEffect(label, EffectGroup.Finish, { it.era == era }, { it.copy(era = era) }, { it.copy(era = Era.Film) })

private fun frameEffect(frame: FrameStyle) =
    DrawerEffect(frame.label, EffectGroup.Finish, { it.frame == frame }, { it.copy(frame = frame) }, { it.copy(frame = FrameStyle.None) })

private val lookEffects = listOf(
    amountEffect("Halation", EffectGroup.Light, STRONG_EFFECT, { it.halation }) { look, amount -> look.copy(halation = amount) },
    amountEffect("Soft glow", EffectGroup.Light, STRONG_EFFECT, { it.glow }) { look, amount -> look.copy(glow = amount) },
    amountEffect("Party flash", EffectGroup.Light, STRONG_EFFECT, { it.party }) { look, amount -> look.copy(party = amount) },
    amountEffect("Sparkle", EffectGroup.Light, STRONG_EFFECT, { it.sparkle }, photoOnly = true) { look, amount -> look.copy(sparkle = amount) },
    amountEffect("Film burn", EffectGroup.Light, STRONG_EFFECT, { it.burn }) { look, amount -> look.copy(burn = amount) },
    leakEffect(LeakStyle.Warm),
    leakEffect(LeakStyle.Red),
    leakEffect(LeakStyle.Amber),
    lensEffect(Lens.Fisheye),
    lensEffect(Lens.Toy),
    lensEffect(Lens.Fringe),
    amountEffect("Vignette", EffectGroup.Lens, MEDIUM_EFFECT, { it.vignette }) { look, amount -> look.copy(vignette = amount) },
    amountEffect("Grain", EffectGroup.Finish, MEDIUM_EFFECT, { it.grain }) { look, amount -> look.copy(grain = amount) },
    amountEffect("Dust", EffectGroup.Finish, MEDIUM_EFFECT, { it.dust }) { look, amount -> look.copy(dust = amount) },
    eraEffect(Era.Digicam, "Digicam"),
    eraEffect(Era.Tape, "Video tape"),
    eraEffect(Era.Print, "Old print"),
    frameEffect(FrameStyle.Polaroid),
    frameEffect(FrameStyle.Film35),
    DrawerEffect("Date", EffectGroup.Finish, { it.stamp }, { it.copy(stamp = true) }, { it.copy(stamp = false) }, photoOnly = true),
)

/** Something to tap in the drawer, shown as the photo it would make. */
private class DrawerItem(val key: String, val label: String, val chosen: Boolean, val preview: () -> Bitmap, val onTap: () -> Unit)

/** Every camera, film and effect with a preview, under the live picture. [shutter] keeps shooting possible meanwhile. */
@Composable
fun EffectDrawer(
    sample: ImageBitmap,
    camera: CameraState,
    presets: List<LookPreset>,
    onPair: (PairMode) -> Unit,
    modifier: Modifier = Modifier,
    shutter: @Composable () -> Unit,
) {
    val look = camera.look
    val group = camera.effectGroup
    var lastTapped by remember { mutableStateOf<DrawerEffect?>(null) }
    val slide = remember { Animatable(1f) }
    LaunchedEffect(Unit) { slide.animateTo(0f) }

    fun close() {
        camera.drawerOpen = false
    }
    BackHandler { close() }

    fun clear() {
        onPair(PairMode.Single)
        camera.surprise = false
        camera.look = look.withLookOf(EditParams(grain = 0f)).copy(stamp = false)
    }

    fun sampleWith(params: EditParams) = Processor.render(sample.asAndroidBitmap(), params)

    val groupEffects = lookEffects.filter { it.group == group && !(it.photoOnly && camera.mode == CaptureMode.Video) }
    val drawerItems = when (group) {
        EffectGroup.Cameras -> FilmCameras.all.map { ready ->
            val chosen = ready.applyTo(look) == look && ready.pair == camera.pair
            DrawerItem("camera ${ready.name}", ready.name, chosen, { cameraSample(sample, ready) }) {
                if (chosen) {
                    clear()
                } else {
                    onPair(ready.pair)
                    camera.look = ready.applyTo(look)
                }
            }
        } + presets.map { preset ->
            DrawerItem("look ${preset.toJson()}", "★ ${preset.name}", preset.applyTo(look) == look, { sampleWith(preset.applyTo(EditParams())) }) {
                camera.look = preset.applyTo(look)
            }
        }
        EffectGroup.Film -> Filters.all.map { film ->
            DrawerItem("film ${film.name}", film.name, film == look.filter, { sampleWith(EditParams(filter = film, grain = 0f)) }) {
                camera.look = look.copy(filter = film)
            }
        }
        else -> groupEffects.map { effect ->
            val chosen = effect.isOn(look)
            DrawerItem("effect ${effect.label}", effect.label, chosen, { sampleWith(effect.turnOn(EditParams(filter = SAMPLE_FILM, grain = 0f))) }) {
                camera.look = if (chosen) effect.turnOff(look) else effect.turnOn(look)
                if (!chosen) lastTapped = effect
            }
        }
    }

    Column(
        modifier
            .graphicsLayer { translationY = size.height * slide.value }
            .background(Ground, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                .pointerInput(Unit) { detectVerticalDragGestures { _, drag -> if (drag > CLOSING_DRAG.toPx()) close() } }
                .clickable(role = Role.Button) { close() }
                .semantics { contentDescription = "Close effects" },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(36.dp, 4.dp).background(Muted, CircleShape)) }
        TextSwitch(EffectGroup.entries, group, { it.label }) { camera.effectGroup = it }
        // A fresh grid for each group, so it opens at the top.
        key(group) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(76.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(drawerItems, key = { it.key }) { item ->
                    ThemedThumb(item.label, item.chosen, Modifier.fillMaxWidth(), item.onTap) {
                        RenderedSample(item.key, item.preview)
                        if (item.chosen) CheckBadge(Modifier.align(Alignment.TopEnd).padding(5.dp))
                    }
                }
            }
        }
        // Always the same height, so the grid does not jump when a slider comes or goes.
        Box(Modifier.fillMaxWidth().height(40.dp)) {
            val adjustable = groupEffects.filter { it.strength != null && it.isOn(look) }
            val effect = adjustable.find { it == lastTapped } ?: adjustable.lastOrNull()
            if (group == EffectGroup.Film) {
                LabeledSlider("Strength", look.filterStrength) { camera.look = look.copy(filterStrength = it) }
            } else if (effect?.strength != null) {
                LabeledSlider(effect.label, effect.strength.invoke(look)) {
                    camera.look = effect.withStrength(look, it.coerceAtLeast(WEAKEST_EFFECT))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { TextButton(onClick = { clear() }) { Text("Clear all") } }
            shutter()
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { TextButton(onClick = { close() }) { Text("Done") } }
        }
    }
}

@Composable
private fun CheckBadge(modifier: Modifier) {
    Box(modifier.size(20.dp).background(Accent, CircleShape), contentAlignment = Alignment.Center) {
        Icon(LolaIcons.Check, contentDescription = null, tint = ActiveTheme.current.onAccent, modifier = Modifier.size(14.dp))
    }
}
