package com.lolacam

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) Darkroom.finishLeftoverVideos(this)
        val settings = AppSettings(this)
        setContent {
            val theme = ActiveTheme.current
            LaunchedEffect(theme) { colorSystemBars(theme) }
            LolaTheme { Box(Modifier.fillMaxSize().background(Ground).safeDrawingPadding()) { App(settings) } }
        }
    }

    /** Android 15 ignores the bar colors and shows the app's own background there instead. */
    @Suppress("DEPRECATION")
    private fun colorSystemBars(theme: AppTheme) {
        window.statusBarColor = theme.ground.toArgb()
        window.navigationBarColor = theme.ground.toArgb()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = theme.isLight
            isAppearanceLightNavigationBars = theme.isLight
        }
    }
}

/** [savedAs] is the shot that saving writes over, or null when saving should add a new photo. */
private class EditSession(val photo: Bitmap, val params: EditParams, val savedAs: Uri?)

@Composable
private fun App(settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val camera = remember { CameraState(settings) }
    var editing by remember { mutableStateOf<EditSession?>(null) }
    var showingSettings by remember { mutableStateOf(false) }
    var showingLibrary by remember { mutableStateOf(false) }

    fun openEditor(load: () -> EditSession) {
        scope.launch {
            val session = runCatching { withContext(Dispatchers.IO) { load() } }.getOrNull()
            if (session != null) editing = session
            else Toast.makeText(context, "Could not open that photo", Toast.LENGTH_LONG).show()
        }
    }

    fun import(uri: Uri) = openEditor {
        val params = settings.startingParams(Filters.all.first()).copy(takenAt = Storage.takenAt(context, uri))
        EditSession(Storage.loadFromUri(context, uri), params, savedAs = null)
    }

    fun edit(item: SavedMedia) = openEditor {
        val original = Originals.load(context, item.uri)
        if (original != null) {
            EditSession(original.first, original.second, savedAs = item.uri)
        } else {
            // No clean copy: the look is already in the picture, so start with no effects and save separately.
            val params = EditParams(grain = 0f, takenAt = Storage.takenAt(context, item.uri))
            EditSession(Storage.loadFromUri(context, item.uri), params, savedAs = null)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) import(uri)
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
        session != null -> EditorScreen(
            photo = session.photo,
            initialParams = session.params,
            savedAs = session.savedAs,
            settings = settings,
            onClose = { editing = null },
        )
        showingLibrary -> {
            BackHandler { showingLibrary = false }
            LibraryScreen(
                onClose = { showingLibrary = false },
                onImport = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onEdit = { edit(it) },
            )
        }
        else -> CameraScreen(
            settings = settings,
            camera = camera,
            onOpenLibrary = { showingLibrary = true },
            onOpenSettings = { showingSettings = true },
        )
    }
}
