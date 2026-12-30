package com.lolacam

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

private const val LEVEL_TOLERANCE_DEGREES = 1.5f
private val LANDSCAPE_CONTROLS_WIDTH = 300.dp
private const val GRAIN_TICK_MS = 90L
private const val EFFECT_ON_AMOUNT = 0.5f

@Composable
fun CameraScreen(
    settings: AppSettings,
    camera: CameraState,
    onCaptured: (Bitmap, EditParams) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
    }
    LaunchedEffect(Unit) { if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA) }

    if (!hasPermission) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("lolacam needs the camera to shoot photos.")
            TextButton(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
            TextButton(onClick = onOpenLibrary) { Text("Open library instead") }
        }
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var hasFrontCamera by remember { mutableStateOf(false) }
    var showOriginal by remember { mutableStateOf(false) }
    var savingLook by remember { mutableStateOf(false) }
    var processingVideo by remember { mutableStateOf(false) }
    var videoProgress by remember { mutableFloatStateOf(0f) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var recordedSeconds by remember { mutableIntStateOf(0) }
    var grainPhase by remember { mutableIntStateOf(0) }
    val look = camera.look
    val mode = camera.mode
    val useFrontCamera = camera.useFrontCamera
    val landscape = isLandscape()
    val displayRotation by rememberDisplayRotation()
    val roll by rememberRollDegrees(camera.levelEnabled, displayRotation)

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val preview = remember { Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) } }
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    val recorder = remember {
        Recorder.Builder()
            .setAspectRatio(AspectRatio.RATIO_4_3)
            .setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
            .build()
    }
    val videoCapture = remember {
        VideoCapture.Builder(recorder).setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY).build()
    }

    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // The activity is not recreated on rotation, so the use cases have to be told.
    LaunchedEffect(displayRotation) {
        preview.targetRotation = displayRotation
        imageCapture.targetRotation = displayRotation
        videoCapture.targetRotation = displayRotation
    }

    LaunchedEffect(useFrontCamera, mode) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = providerFuture.get()
            hasFrontCamera = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
            val selector = if (useFrontCamera && hasFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            val capture = if (mode == CaptureMode.Photo) imageCapture else videoCapture
            provider.unbindAll()
            runCatching { provider.bindToLifecycle(lifecycleOwner, selector, preview, capture) }.onFailure {
                android.util.Log.e("lolacam", "Camera bind failed", it)
                Toast.makeText(context, "Camera failed to start: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    LaunchedEffect(look.filter, look.filterStrength, showOriginal) {
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(look.filter.matrix(look.filterStrength)) }
        previewView.setLayerType(View.LAYER_TYPE_HARDWARE, if (showOriginal) null else paint)
    }

    LaunchedEffect(look.filter) { settings.rememberFilter(look.filter) }

    LaunchedEffect(look.grain > 0f) {
        while (look.grain > 0f) {
            delay(GRAIN_TICK_MS)
            grainPhase++
        }
    }

    LaunchedEffect(recording) {
        recordedSeconds = 0
        while (recording != null) {
            delay(1000)
            recordedSeconds++
        }
    }

    DisposableEffect(Unit) { onDispose { recording?.stop() } }

    fun shotParams() = camera.look.copy(takenAt = System.currentTimeMillis())

    fun takePhoto() {
        val params = shotParams()
        imageCapture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val upright = image.toBitmap().rotated(image.imageInfo.rotationDegrees)
                    image.close()
                    val shot = if (useFrontCamera && hasFrontCamera) upright.mirrored() else upright
                    camera.reshuffleDust()
                    onCaptured(shot, params)
                }

                override fun onError(exception: ImageCaptureException) {
                    android.util.Log.e("lolacam", "Capture failed", exception)
                    Toast.makeText(context, "Capture failed: ${exception.message}", Toast.LENGTH_LONG).show()
                }
            },
        )
    }

    fun processAndSaveVideo(raw: File, params: EditParams) {
        processingVideo = true
        videoProgress = 0f
        scope.launch {
            val rendered = runCatching { VideoProcessor.render(context, raw, params) { videoProgress = it } }
            val saved = rendered.getOrNull()?.let { Storage.saveVideoToGallery(context, it) } ?: false
            rendered.getOrNull()?.delete()
            raw.delete()
            rendered.exceptionOrNull()?.let { android.util.Log.e("lolacam", "Video render failed", it) }
            processingVideo = false
            Toast.makeText(context, if (saved) "Video saved to Movies/lolacam" else "Video failed", Toast.LENGTH_LONG).show()
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording() {
        val params = shotParams()
        camera.reshuffleDust()
        val raw = File(context.cacheDir, "lolacam_raw_${System.currentTimeMillis()}.mp4")
        var pending = recorder.prepareRecording(context, FileOutputOptions.Builder(raw).build())
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            pending = pending.withAudioEnabled()
        }
        recording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                if (event.hasError()) {
                    raw.delete()
                    Toast.makeText(context, "Recording failed", Toast.LENGTH_LONG).show()
                } else {
                    processAndSaveVideo(raw, params)
                }
            }
        }
    }

    fun onShutter() {
        when {
            processingVideo -> Unit
            mode == CaptureMode.Photo -> takePhoto()
            recording != null -> recording?.stop()
            else -> startRecording()
        }
    }

    fun switchMode(target: CaptureMode) {
        if (recording != null || processingVideo) return
        camera.mode = target
        val audioGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (target == CaptureMode.Video && !audioGranted) audioLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val toggles: @Composable () -> Unit = {
        ToggleChip("GRID", settings.showGrid) { settings.updateShowGrid(!settings.showGrid) }
        ToggleChip("LEVEL", camera.levelEnabled) { camera.levelEnabled = !camera.levelEnabled }
        if (hasFrontCamera) ToggleChip("FLIP", useFrontCamera) { if (recording == null) camera.useFrontCamera = !camera.useFrontCamera }
        ToggleChip("SETTINGS", false, onOpenSettings)
    }

    val viewport: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            val shownLook = when {
                showOriginal -> look.withoutLook()
                mode == CaptureMode.Video -> look.copy(stamp = false)
                else -> look
            }
            LivePreview(
                look = shownLook,
                landscape = landscape,
                grainPhase = grainPhase,
                modifier = Modifier.fillMaxSize(),
                camera = {
                    AndroidView(
                        // The same view moves between the portrait and landscape layouts.
                        factory = { previewView.also { (it.parent as? ViewGroup)?.removeView(it) } },
                        modifier = Modifier.fillMaxSize(),
                    )
                },
                guides = {
                    if (settings.showGrid) GridOverlay()
                    if (camera.levelEnabled) LevelOverlay(roll)
                },
            )
            if (showOriginal) Text("ORIGINAL", color = Cream, modifier = Modifier.align(Alignment.TopCenter).padding(8.dp))
            if (recording != null) Text("● REC %d:%02d".format(recordedSeconds / 60, recordedSeconds % 60), color = Color.Red, modifier = Modifier.align(Alignment.TopStart).padding(8.dp).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp))
            if (processingVideo) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Developing video… ${(videoProgress * 100).toInt()}%", color = Cream)
                        LinearProgressIndicator(progress = { videoProgress }, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        showOriginal = true
                        tryAwaitRelease()
                        showOriginal = false
                    })
                },
            )
        }
    }

    val controls: @Composable ColumnScope.() -> Unit = {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(settings.presets.toList()) { preset ->
                FilterChip(selected = false, onClick = { camera.look = preset.applyTo(look) }, label = { Text("★ ${preset.name}") })
            }
            items(Filters.all) { option ->
                FilterChip(selected = option == look.filter, onClick = { camera.look = look.copy(filter = option) }, label = { Text(option.name) })
            }
        }
        EffectToggles(
            look = look,
            settings = settings,
            canStamp = mode == CaptureMode.Photo,
            onChange = { camera.look = it },
            onSaveLook = { savingLook = true },
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onOpenLibrary) { Text("LIBRARY", color = Amber) }
            Box(
                Modifier
                    .size(64.dp)
                    .border(BorderStroke(3.dp, if (recording != null) Color.Red else Amber), CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(if (mode == CaptureMode.Video) Color(0xFFD94A3A) else Cream)
                    .clickable { onShutter() },
            )
            TextButton(onClick = { switchMode(if (mode == CaptureMode.Photo) CaptureMode.Video else CaptureMode.Photo) }) {
                Text(mode.label, color = Amber)
            }
        }
    }

    if (landscape) {
        Row(Modifier.fillMaxSize()) {
            viewport(Modifier.weight(1f).fillMaxHeight())
            Column(
                Modifier.width(LANDSCAPE_CONTROLS_WIDTH).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.horizontalScroll(rememberScrollState())) { toggles() }
                controls()
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("LOLACAM", color = Amber)
                Row { toggles() }
            }
            viewport(Modifier.fillMaxWidth().aspectRatio(3f / 4f))
            Column(
                Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { controls() }
        }
    }

    if (savingLook) {
        NameDialog(
            title = "Name this look",
            onConfirm = {
                settings.savePreset(LookPreset.from(look, it))
                savingLook = false
            },
            onDismiss = { savingLook = false },
        )
    }
}

@Composable
private fun EffectToggles(
    look: EditParams,
    settings: AppSettings,
    canStamp: Boolean,
    onChange: (EditParams) -> Unit,
    onSaveLook: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        ToggleChip("GRAIN", look.grain > 0f) {
            onChange(look.copy(grain = if (look.grain > 0f) 0f else settings.defaultGrain.takeIf { it > 0f } ?: 0.3f))
        }
        ToggleChip("VIGNETTE", look.vignette > 0f) {
            onChange(look.copy(vignette = if (look.vignette > 0f) 0f else settings.defaultVignette.takeIf { it > 0f } ?: EFFECT_ON_AMOUNT))
        }
        ToggleChip("DUST", look.dust > 0f) { onChange(look.copy(dust = if (look.dust > 0f) 0f else EFFECT_ON_AMOUNT)) }
        ToggleChip(if (look.leakStyle == LeakStyle.Off) "LEAK" else "LEAK ${look.leakStyle.label}", look.leakStyle != LeakStyle.Off) {
            onChange(look.copy(leakStyle = look.leakStyle.next()))
        }
        ToggleChip(if (look.frame == FrameStyle.None) "FRAME" else "FRAME ${look.frame.label}", look.frame != FrameStyle.None) {
            onChange(look.copy(frame = look.frame.next()))
        }
        if (canStamp) ToggleChip("STAMP", look.stamp) { onChange(look.copy(stamp = !look.stamp)) }
        ToggleChip("SAVE LOOK", false, onSaveLook)
    }
}

private fun LeakStyle.next(): LeakStyle = LeakStyle.entries[(ordinal + 1) % LeakStyle.entries.size]

private fun FrameStyle.next(): FrameStyle = FrameStyle.entries[(ordinal + 1) % FrameStyle.entries.size]

@Composable
private fun GridOverlay() {
    Canvas(Modifier.fillMaxSize()) {
        val lineColor = Color.White.copy(alpha = 0.35f)
        for (i in 1..2) {
            val x = size.width * i / 3f
            val y = size.height * i / 3f
            drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5f)
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
        }
    }
}

@Composable
private fun LevelOverlay(rollDegrees: Float) {
    val isLevel = abs(rollDegrees) < LEVEL_TOLERANCE_DEGREES
    val color = if (isLevel) LevelGreen else Amber
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val centerY = size.height / 2f
            drawLine(Color.White.copy(alpha = 0.5f), Offset(size.width * 0.05f, centerY), Offset(size.width * 0.15f, centerY), strokeWidth = 3f)
            drawLine(Color.White.copy(alpha = 0.5f), Offset(size.width * 0.85f, centerY), Offset(size.width * 0.95f, centerY), strokeWidth = 3f)
            rotate(degrees = if (isLevel) 0f else rollDegrees) {
                drawLine(color, Offset(size.width * 0.2f, centerY), Offset(size.width * 0.8f, centerY), strokeWidth = 4f)
            }
            drawCircle(color, radius = 6f, center = Offset(size.width / 2f, centerY), style = Stroke(width = 3f))
        }
        Text(
            "%.1f°".format(rollDegrees),
            color = color,
            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
        )
    }
}

private fun Bitmap.rotated(degrees: Int): Bitmap {
    if (degrees == 0) return this
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}

private fun Bitmap.mirrored(): Bitmap {
    val matrix = Matrix().apply { postScale(-1f, 1f) }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}
