package com.lolacam

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val THUMB_WIDTH = 58.dp
private const val THUMB_RATIO = 58f / 62f
private val PRINT_EDGE = 4.dp
private val THUMB_SHAPE = RoundedCornerShape(8.dp)
private val CARD_WIDTH = 190.dp
private val CARD_HEIGHT = 58.dp
private val HOLDER_EDGE = 5.dp
private val HOLDER_METAL = Color(0xFFC9CCC6)

/** One thing to pick in the film row. */
private class FilmChoice(val label: String, val film: FilmFilter?, val strength: Float, val preset: LookPreset? = null)

/** Every film to pick from, with the user's saved looks first. Each theme has its own way of showing them. */
@Composable
fun FilmStrip(
    sample: ImageBitmap,
    selected: FilmFilter,
    presets: List<LookPreset>,
    onFilm: (FilmFilter) -> Unit,
    onPreset: (LookPreset) -> Unit,
    onSaveLook: (() -> Unit)? = null,
) {
    val looks = presets.toList()
    val choices = remember(looks, onSaveLook != null) {
        looks.map { FilmChoice("★ ${it.name}", Filters.byName(it.filterName), it.filterStrength, it) } +
            Filters.all.map { FilmChoice(it.name, it, 1f) } +
            listOfNotNull(FilmChoice("Save look", film = null, strength = 1f).takeIf { onSaveLook != null })
    }
    fun pick(choice: FilmChoice) = when {
        choice.preset != null -> onPreset(choice.preset)
        choice.film != null -> onFilm(choice.film)
        else -> onSaveLook?.invoke() ?: Unit
    }
    if (ActiveTheme.current == AppTheme.FilmBox) {
        BoxCards(choices, selected, ::pick)
    } else {
        Thumbnails(sample, choices, selected, ::pick)
    }
}

@Composable
private fun Thumbnails(sample: ImageBitmap, choices: List<FilmChoice>, selected: FilmFilter, onPick: (FilmChoice) -> Unit) {
    val firstShown = remember { (choices.indexOfFirst { it.isFilm(selected) } - 1).coerceAtLeast(0) }
    LazyRow(
        state = rememberLazyListState(firstShown),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        itemsIndexed(choices) { _, choice ->
            val chosen = choice.isFilm(selected)
            ThemedThumb(choice.label, chosen, Modifier.width(thumbWidth()), { onPick(choice) }) {
                if (choice.film == null) {
                    Box(Modifier.fillMaxSize().background(Panel), contentAlignment = Alignment.Center) {
                        Icon(LolaIcons.Bookmark, contentDescription = null, tint = OnGround)
                    }
                } else {
                    FilmSample(sample, choice.film, choice.strength)
                }
            }
        }
    }
}

/** Every ready-made camera, each shown as the photo it would really take. */
@Composable
fun CameraStrip(sample: ImageBitmap, isChosen: (FilmCamera) -> Boolean, onPick: (FilmCamera) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
        itemsIndexed(FilmCameras.all) { _, camera ->
            ThemedThumb(camera.name, isChosen(camera), Modifier.width(thumbWidth()), { onPick(camera) }) {
                RenderedSample("camera ${camera.name}") { cameraSample(sample, camera) }
            }
        }
    }
}

private val renderedSamples = mutableMapOf<String, ImageBitmap>()

/** A preview that is drawn once in the background and then kept under [key]. */
@Composable
fun RenderedSample(key: String, draw: () -> Bitmap) {
    val result by produceState(renderedSamples[key], key) {
        value = renderedSamples[key] ?: withContext(Dispatchers.Default) { draw().asImageBitmap() }.also { renderedSamples[key] = it }
    }
    Box(Modifier.fillMaxSize().background(Panel)) {
        result?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
    }
}

fun cameraSample(sample: ImageBitmap, camera: FilmCamera): Bitmap {
    val photo = sample.asAndroidBitmap()
    val source = if (camera.pair == PairMode.Single) photo else PairedShots.combine(photo, photo.mirrored(), camera.pair)
    return Processor.render(source, camera.applyTo(EditParams()).copy(stamp = false))
}

private fun Bitmap.mirrored() = Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postScale(-1f, 1f) }, true)

private fun FilmChoice.isFilm(film: FilmFilter) = preset == null && this.film == film

@Composable
private fun FilmSample(sample: ImageBitmap, film: FilmFilter, strength: Float) {
    val filter = remember(film, strength) { ColorFilter.colorMatrix(ColorMatrix(film.matrix(strength).array)) }
    Image(
        sample,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        colorFilter = filter,
        modifier = Modifier.fillMaxSize(),
    )
}

/** Instant prints have a white edge around the picture, so they are a little wider. */
private fun thumbWidth() = if (ActiveTheme.current == AppTheme.Instant) THUMB_WIDTH + PRINT_EDGE * 2 else THUMB_WIDTH

/** A small picture with its name, in the style of the theme. [modifier] sets the width. */
@Composable
fun ThemedThumb(label: String, chosen: Boolean, modifier: Modifier, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit) {
    val tap = Modifier.clickable(role = Role.Button, onClick = onClick).semantics { selected = chosen }
    if (ActiveTheme.current == AppTheme.Instant) {
        InstantPrint(label, chosen, modifier, tap, picture)
    } else {
        PlainThumb(label, chosen, modifier.then(tap), picture)
    }
}

@Composable
private fun PlainThumb(label: String, chosen: Boolean, modifier: Modifier, picture: @Composable BoxScope.() -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(THUMB_RATIO)
                .clip(THUMB_SHAPE)
                .then(if (chosen) Modifier.border(2.dp, Accent, THUMB_SHAPE) else Modifier),
            content = picture,
        )
        ThumbLabel(label, if (chosen) Accent else Muted)
    }
}

/** A small instant photo with the film's name on its white edge. The chosen one is lifted out of the row. */
@Composable
private fun InstantPrint(label: String, chosen: Boolean, modifier: Modifier, tap: Modifier, picture: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(3.dp)
    Column(
        modifier
            .padding(top = if (chosen) 2.dp else 8.dp, bottom = if (chosen) 8.dp else 2.dp)
            .rotate(if (chosen) -3f else 0f)
            .shadow(if (chosen) 6.dp else 1.dp, shape)
            .background(PrintPaper)
            .then(tap)
            .padding(start = PRINT_EDGE, end = PRINT_EDGE, top = PRINT_EDGE),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(THUMB_RATIO), content = picture)
        Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) {
            ThumbLabel(label, if (chosen) Accent else OnGround)
        }
    }
}

@Composable
private fun ThumbLabel(label: String, color: Color) {
    Text(
        label,
        color = color,
        style = MaterialTheme.typography.labelSmall,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Film box flaps that slide through a metal holder. Whatever stops in the holder is loaded. */
@Composable
private fun BoxCards(choices: List<FilmChoice>, selected: FilmFilter, onPick: (FilmChoice) -> Unit) {
    val row = rememberLazyListState(remember { choices.indexOfFirst { it.isFilm(selected) }.coerceAtLeast(0) })
    val scope = rememberCoroutineScope()
    val pick by rememberUpdatedState(onPick)
    val currentChoices by rememberUpdatedState(choices)
    val currentFilm by rememberUpdatedState(selected)

    fun held(): Int {
        val layout = row.layoutInfo
        val middle = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
        return layout.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - middle) }?.index ?: 0
    }

    LaunchedEffect(row) {
        snapshotFlow { row.isScrollInProgress }.distinctUntilChanged().drop(1).filterNot { it }.collect {
            val choice = currentChoices.getOrNull(held())
            // The save card only works by tapping it, or sliding to the end would open a dialog.
            if (choice?.film != null && !choice.isFilm(currentFilm)) pick(choice)
        }
    }
    LaunchedEffect(selected) {
        // A film chosen some other way, such as a saved look, still ends up in the holder.
        val inHolder = choices.getOrNull(held())
        val index = choices.indexOfFirst { it.isFilm(selected) }
        if (index >= 0 && inHolder?.preset == null && inHolder?.film != selected) row.animateScrollToItem(index)
    }

    BoxWithConstraints(Modifier.fillMaxWidth().height(CARD_HEIGHT + HOLDER_EDGE * 2), contentAlignment = Alignment.Center) {
        LazyRow(
            state = row,
            flingBehavior = rememberSnapFlingBehavior(row, SnapPosition.Center),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = (maxWidth - CARD_WIDTH) / 2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(choices) { index, choice ->
                BoxCard(choice, inHolder = choice.isFilm(selected) || (choice.preset != null && index == held())) {
                    if (choice.film == null) onPick(choice) else scope.launch { row.animateScrollToItem(index) }
                }
            }
        }
        Box(
            Modifier
                .size(CARD_WIDTH + HOLDER_EDGE * 2, CARD_HEIGHT + HOLDER_EDGE * 2)
                .border(HOLDER_EDGE, HOLDER_METAL, RoundedCornerShape(6.dp)),
        )
    }
}

@Composable
private fun BoxCard(choice: FilmChoice, inHolder: Boolean, onClick: () -> Unit) {
    val colors = boxColors(choice.film)
    Column(
        Modifier
            .size(CARD_WIDTH, CARD_HEIGHT)
            .alpha(if (inHolder) 1f else 0.55f)
            .clip(RoundedCornerShape(2.dp))
            .background(colors.box)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = inHolder },
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            choice.label,
            color = colors.lettering,
            fontFamily = BoxLettering,
            fontWeight = FontWeight.SemiBold,
            fontSize = 27.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 7.dp),
        )
        Row(Modifier.fillMaxWidth().height(12.dp)) {
            Box(Modifier.weight(0.62f).fillMaxHeight().background(colors.stripe))
            Box(Modifier.weight(0.14f).fillMaxHeight().background(colors.lettering))
            Box(Modifier.weight(0.24f).fillMaxHeight().background(colors.stripe))
        }
    }
}

private class BoxColors(box: Long, stripe: Long, lettering: Long) {
    val box = Color(box)
    val stripe = Color(stripe)
    val lettering = Color(lettering)
}

private val plainBox = BoxColors(0xFFE9E6DF, 0xFF8D8A84, 0xFF2A2A2A)

private val boxesByFilm = mapOf(
    "Gold 200" to BoxColors(0xFFF0B429, 0xFFC8372D, 0xFF2A1A08),
    "Fuji C" to BoxColors(0xFF2B7D50, 0xFFE9EFE6, 0xFFF4FFF6),
    "Portra" to BoxColors(0xFFE9C9B0, 0xFF7A4B8C, 0xFF3A2230),
    "Cine" to BoxColors(0xFF26364F, 0xFFD8734A, 0xFFE8EEF8),
    "Faded" to BoxColors(0xFFCFC7B6, 0xFF8FA3A0, 0xFF3B3A36),
    "B&W" to BoxColors(0xFFF2F2EF, 0xFF6B6B6B, 0xFF1B1B1B),
    "Ektar" to BoxColors(0xFFC93A28, 0xFFF3C74C, 0xFFFFF4E6),
    "Velvia" to BoxColors(0xFF5B2F87, 0xFF3FAE6A, 0xFFF6ECFF),
    "Kodachrome" to BoxColors(0xFFB92B27, 0xFFF0B429, 0xFFFFF1DC),
    "800T" to BoxColors(0xFF1E4B8F, 0xFFF08A3C, 0xFFEAF3FF),
    "Lomo" to BoxColors(0xFF1D1D1D, 0xFFE23B3B, 0xFFFFE9D6),
    "Cross" to BoxColors(0xFFA9C93A, 0xFF235A63, 0xFF1C2A10),
    "Instant" to BoxColors(0xFFF3EAD6, 0xFF3F9EC4, 0xFF2C3A40),
    "Sepia" to BoxColors(0xFF8A5A2D, 0xFFF0DCB8, 0xFFFFF3DD),
    "Tri-X" to BoxColors(0xFF2B2B2B, 0xFFF1C232, 0xFFF5F5F0),
    "HP5" to BoxColors(0xFFE4E4E0, 0xFF4B6B4B, 0xFF222222),
)

private fun boxColors(film: FilmFilter?): BoxColors = boxesByFilm[film?.name] ?: plainBox
