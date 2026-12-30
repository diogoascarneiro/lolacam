package com.lolacam

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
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
        setContent { LolaTheme { Box(Modifier.fillMaxSize().safeDrawingPadding()) { App() } } }
    }
}

private class EditSession(val photo: Bitmap, val params: EditParams)

@Composable
private fun App() {
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    val camera = remember { CameraState(settings) }
    var editing by remember { mutableStateOf<EditSession?>(null) }
    var showingSettings by remember { mutableStateOf(false) }
    var showingLibrary by remember { mutableStateOf(false) }

    fun edit(uri: Uri) {
        val params = settings.startingParams(Filters.all.first()).copy(takenAt = Storage.takenAt(context, uri))
        editing = EditSession(Storage.loadFromUri(context, uri), params)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) edit(uri)
    }

    val session = editing
    when {
        showingSettings -> {
            val close = {
                camera.applyDefaults()
                showingSettings = false
            }
            BackHandler(onBack = close)
            SettingsScreen(settings = settings, onClose = close)
        }
        session != null -> {
            BackHandler { editing = null }
            EditorScreen(photo = session.photo, initialParams = session.params, settings = settings, onClose = { editing = null })
        }
        showingLibrary -> {
            BackHandler { showingLibrary = false }
            LibraryScreen(
                onClose = { showingLibrary = false },
                onImport = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onEdit = { edit(it.uri) },
            )
        }
        else -> CameraScreen(
            settings = settings,
            camera = camera,
            onCaptured = { photo, params -> editing = EditSession(photo, params) },
            onOpenLibrary = { showingLibrary = true },
            onOpenSettings = { showingSettings = true },
        )
    }
}
