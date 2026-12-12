package com.lolacam

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LolaTheme { Box(Modifier.fillMaxSize().systemBarsPadding()) { App() } } }
    }
}

private class EditSession(val photo: Bitmap, val filter: FilmFilter)

@Composable
private fun App() {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<EditSession?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) editing = EditSession(Storage.loadFromUri(context, uri), Filters.all.first())
    }

    val session = editing
    if (session == null) {
        CameraScreen(
            onCaptured = { photo, filter -> editing = EditSession(photo, filter) },
            onOpenGallery = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        )
    } else {
        BackHandler { editing = null }
        EditorScreen(photo = session.photo, initialFilter = session.filter, onClose = { editing = null })
    }
}
