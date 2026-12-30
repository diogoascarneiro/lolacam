package com.lolacam

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val THUMBNAIL_SIDE = 360

/** Larger than the screen, so zooming in still shows detail. */
private const val VIEWER_MAX_SIDE = 4096
private val FILM_BASE = Color(0xFF0B0D0D)
private val FILM_HOLE = Color(0xFFF3E7CC)
private val FILM_PRINT = Color(0xFFFFB54A)

private enum class LibraryFilter(val label: String) {
    All("All"), Photos("Photos"), Videos("Videos");

    fun shows(item: SavedMedia) = this == All || item.isVideo == (this == Videos)
}

/** Everything lolacam has saved, with a full view to play, edit, share or delete it. */
@Composable
fun LibraryScreen(onClose: () -> Unit, onImport: () -> Unit, onEdit: (SavedMedia) -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf<SavedMedia?>(null) }
    var filter by remember { mutableStateOf(LibraryFilter.All) }
    val media by produceState<List<SavedMedia>?>(null, Darkroom.revision) {
        value = withContext(Dispatchers.IO) { Storage.listSaved(context) }
    }

    open?.let { item ->
        BackHandler { open = null }
        MediaViewer(
            item = item,
            onClose = { open = null },
            onEdit = { onEdit(item) },
            onDeleted = {
                open = null
                Darkroom.libraryChanged()
            },
        )
        return
    }

    val saved = media
    val days = remember(saved, filter) { saved.orEmpty().filter(filter::shows).groupBy { it.day() } }

    Column(Modifier.fillMaxSize()) {
        TopBar(title = "Library", onClose = onClose) { IconAction(LolaIcons.Add, "Import a photo", onClick = onImport) }
        TextSwitch(LibraryFilter.entries, filter, { it.label }, Modifier.padding(horizontal = 4.dp)) { filter = it }
        if (saved != null && days.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        saved.isEmpty() -> "Nothing here yet. Take a photo or import one."
                        filter == LibraryFilter.Videos -> "No videos yet."
                        else -> "No photos yet."
                    },
                    color = Muted,
                )
            }
        }
        when (ActiveTheme.current) {
            AppTheme.Darkroom -> ShotGrid(days, gap = 2.dp) { item -> Thumbnail(item, Modifier.aspectRatio(0.8f).clickable { open = item }) }
            AppTheme.Instant -> ShotGrid(days, gap = 10.dp) { item -> InstantPrint(item) { open = item } }
            AppTheme.FilmBox -> FilmRolls(days) { open = it }
        }
    }
}

@Composable
private fun ShotGrid(days: Map<LocalDate, List<SavedMedia>>, gap: Dp, shot: @Composable (SavedMedia) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(105.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = if (gap > 4.dp) gap else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        days.forEach { (day, shots) ->
            item(key = day.toString(), span = { GridItemSpan(maxLineSpan) }) { DayHeader(day, shots.size) }
            items(shots, key = { it.uri.toString() }) { shot(it) }
        }
    }
}

@Composable
private fun InstantPrint(item: SavedMedia, onClick: () -> Unit) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        Modifier
            .shadow(2.dp, shape)
            .background(PrintPaper)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 22.dp),
    ) { Thumbnail(item, Modifier.aspectRatio(0.86f)) }
}

/** Each day is cut into strips that fit the screen, with the frame number and film name printed along them. */
@Composable
private fun FilmRolls(days: Map<LocalDate, List<SavedMedia>>, onOpen: (SavedMedia) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val framesPerStrip = (maxWidth / 120.dp).toInt().coerceAtLeast(2)
        var newest = days.values.sumOf { it.size }
        val firstNumbers = days.mapValues { (_, shots) -> newest.also { newest -= shots.size } }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            days.forEach { (day, shots) ->
                item(key = day.toString()) { DayHeader(day, shots.size) }
                itemsIndexed(shots.chunked(framesPerStrip), key = { _, strip -> strip.first().uri.toString() }) { stripIndex, strip ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(FILM_BASE)
                            .drawBehind { drawSprocketHoles() }
                            .padding(horizontal = 12.dp, vertical = 15.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        strip.forEachIndexed { index, item ->
                            val number = firstNumbers.getValue(day) - stripIndex * framesPerStrip - index
                            FilmFrame(item, number, Modifier.weight(1f)) { onOpen(item) }
                        }
                        repeat(framesPerStrip - strip.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilmFrame(item: SavedMedia, number: Int, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val film by produceState("", item.uri, Darkroom.revision) {
        value = withContext(Dispatchers.IO) { Originals.filmName(context, item.uri).orEmpty() }
    }
    Column(modifier.clickable(onClick = onClick)) {
        Text(
            "$number $film".trim(),
            color = FILM_PRINT,
            fontFamily = BoxLettering,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Thumbnail(item, Modifier.padding(top = 2.dp).aspectRatio(0.78f).clip(RoundedCornerShape(2.dp)))
    }
}

private fun DrawScope.drawSprocketHoles() {
    val hole = Size(10.dp.toPx(), 7.dp.toPx())
    val corner = CornerRadius(1.5.dp.toPx())
    val edge = 4.dp.toPx()
    var x = 5.dp.toPx()
    while (x < size.width) {
        drawRoundRect(FILM_HOLE, Offset(x, edge), hole, corner)
        drawRoundRect(FILM_HOLE, Offset(x, size.height - edge - hole.height), hole, corner)
        x += 19.dp.toPx()
    }
}

@Composable
private fun DayHeader(day: LocalDate, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(day.title(), color = OnGround, style = MaterialTheme.typography.titleMedium)
        Text(if (count == 1) "1 shot" else "$count shots", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

private fun SavedMedia.day(): LocalDate = Instant.ofEpochSecond(addedAt).atZone(ZoneId.systemDefault()).toLocalDate()

private fun LocalDate.title(): String {
    val today = LocalDate.now()
    return when {
        this == today -> "Today"
        this == today.minusDays(1) -> "Yesterday"
        year == today.year -> format(DateTimeFormatter.ofPattern("d MMMM"))
        else -> format(DateTimeFormatter.ofPattern("d MMMM yyyy"))
    }
}

@Composable
fun Thumbnail(item: SavedMedia, modifier: Modifier = Modifier, showDuration: Boolean = true) {
    val context = LocalContext.current
    val thumbnail by produceState<Bitmap?>(null, item.uri, Darkroom.revision) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.loadThumbnail(item.uri, android.util.Size(THUMBNAIL_SIDE, THUMBNAIL_SIDE), null) }.getOrNull()
        }
    }
    Box(modifier.background(Panel).semantics { contentDescription = if (item.isVideo) "Video" else "Photo" }) {
        thumbnail?.let {
            Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (showDuration && item.isVideo && item.durationMs > 0) {
            Text(
                "%d:%02d".format(item.durationMs / 60_000, item.durationMs / 1000 % 60),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                    .padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun MediaViewer(item: SavedMedia, onClose: () -> Unit, onEdit: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    var confirmingDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        // No title: the actions need the width.
        TopBar(title = "", onClose = onClose) {
            Row {
                if (!item.isVideo) IconAction(LolaIcons.Edit, "Edit", onClick = onEdit)
                IconAction(LolaIcons.Share, "Share") { share(context, item) }
                IconAction(LolaIcons.Delete, "Delete") { confirmingDelete = true }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            if (item.isVideo) VideoPlayer(item) else Photo(item)
        }
    }

    if (confirmingDelete) {
        ConfirmDialog(
            title = if (item.isVideo) "Delete this video?" else "Delete this photo?",
            message = "It is removed from the phone, not only from lolacam.",
            confirm = "Delete",
            cancel = "Cancel",
            onConfirm = {
                confirmingDelete = false
                if (Storage.delete(context, item)) onDeleted()
                else Toast.makeText(context, "Could not delete it", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { confirmingDelete = false },
        )
    }
}

@Composable
private fun Photo(item: SavedMedia) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, item.uri) {
        value = withContext(Dispatchers.IO) { runCatching { Storage.loadFromUri(context, item.uri, VIEWER_MAX_SIDE) }.getOrNull() }
    }
    bitmap?.let {
        ZoomBox(Modifier.fillMaxSize()) {
            Image(it.asImageBitmap(), contentDescription = "Saved photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun VideoPlayer(item: SavedMedia) {
    AndroidView(
        factory = { context ->
            VideoView(context).apply {
                val controls = MediaController(context)
                controls.setAnchorView(this)
                setMediaController(controls)
                setVideoURI(item.uri)
                setOnPreparedListener { player ->
                    player.isLooping = true
                    start()
                }
            }
        },
        onRelease = { it.stopPlayback() },
    )
}

private fun share(context: Context, item: SavedMedia) {
    val send = Intent(Intent.ACTION_SEND)
        .setType(if (item.isVideo) "video/mp4" else "image/jpeg")
        .putExtra(Intent.EXTRA_STREAM, item.uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share"))
}
