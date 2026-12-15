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

private class EditSession(val photo: Bitmap, val params: EditParams)

@Composable
private fun App() {
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    var editing by remember { mutableStateOf<EditSession?>(null) }
    var showingSettings by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val params = settings.startingParams(Filters.all.first()).copy(takenAt = Storage.takenAt(context, uri))
            editing = EditSession(Storage.loadFromUri(context, uri), params)
        }
    }

    val session = editing
    when {
        showingSettings -> {
            BackHandler { showingSettings = false }
            SettingsScreen(settings = settings, onClose = { showingSettings = false })
        }
        session == null -> CameraScreen(
            settings = settings,
            onCaptured = { photo, params -> editing = EditSession(photo, params) },
            onOpenGallery = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onOpenSettings = { showingSettings = true },
        )
        else -> {
            BackHandler { editing = null }
            EditorScreen(photo = session.photo, initialParams = session.params, settings = settings, onClose = { editing = null })
        }
    }
}
