package com.lolacam

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Size
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val THUMBNAIL_SIDE = 360

/** Everything lolacam has saved, with a full view to play, edit, share or delete it. */
@Composable
fun LibraryScreen(onClose: () -> Unit, onImport: () -> Unit, onEdit: (SavedMedia) -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf<SavedMedia?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    val media by produceState<List<SavedMedia>?>(null, revision) {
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
                revision++
            },
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(title = "LIBRARY", onClose = onClose) {
            TextButton(onClick = onImport) { Text("IMPORT", color = Amber) }
        }
        val saved = media
        if (saved != null && saved.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nothing saved yet.", color = Cream) }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(saved.orEmpty(), key = { it.uri.toString() }) { item -> Thumbnail(item) { open = item } }
        }
    }
}

@Composable
private fun Thumbnail(item: SavedMedia, onClick: () -> Unit) {
    val context = LocalContext.current
    val thumbnail by produceState<Bitmap?>(null, item.uri) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.loadThumbnail(item.uri, Size(THUMBNAIL_SIDE, THUMBNAIL_SIDE), null) }.getOrNull()
        }
    }
    Box(Modifier.aspectRatio(1f).background(Panel).clickable(onClick = onClick)) {
        thumbnail?.let {
            Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (item.isVideo) Text("▶", color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp))
    }
}

@Composable
private fun MediaViewer(item: SavedMedia, onClose: () -> Unit, onEdit: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    var confirmingDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        // No title: three actions need the whole width.
        TopBar(title = "", onClose = onClose) {
            Row {
                if (!item.isVideo) TextButton(onClick = onEdit) { Text("EDIT", color = Amber) }
                TextButton(onClick = { share(context, item) }) { Text("SHARE", color = Amber) }
                TextButton(onClick = { confirmingDelete = true }) { Text("DELETE", color = Amber) }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            if (item.isVideo) VideoPlayer(item) else Photo(item)
        }
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(if (item.isVideo) "Delete this video?" else "Delete this photo?") },
            text = { Text("It is removed from the phone, not only from lolacam.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = false
                        if (Storage.delete(context, item)) onDeleted()
                        else Toast.makeText(context, "Could not delete it", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("DELETE", color = Amber) }
            },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text("CANCEL", color = Amber) } },
        )
    }
}

@Composable
private fun Photo(item: SavedMedia) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, item.uri) {
        value = withContext(Dispatchers.IO) { runCatching { Storage.loadFromUri(context, item.uri) }.getOrNull() }
    }
    bitmap?.let {
        Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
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
