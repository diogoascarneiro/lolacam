package com.lolacam

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.media.AudioManager
import android.media.MediaActionSound
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private const val LEVEL_TOLERANCE_DEGREES = 1.5f
private val LANDSCAPE_CONTROLS_WIDTH = 330.dp
private const val GRAIN_TICK_MS = 90L
private const val SHUTTER_BLINK_MS = 90L
private const val FOCUS_MARK_MS = 3000L
private const val EFFECT_ON_AMOUNT = 0.5f
private val BRIGHTNESS_TRACK = 130.dp

@Composable
fun CameraScreen(settings: AppSettings, camera: CameraState, onOpenLibrary: () -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(context.isGranted(Manifest.permission.CAMERA)) }
    var refused by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
        refused = !it
    }
    LaunchedEffect(Unit) { if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA) }

    if (!hasPermission) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("lolacam needs the camera to shoot photos.", color = Paper)
            TextButton(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
            // Android stops showing its question after two refusals, so offer the way in by hand.
            if (refused) TextButton(onClick = { openAppSettings(context) }) { Text("Open phone settings") }
            TextButton(onClick = onOpenLibrary) { Text("Open library instead") }
        }
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val shutterSound = remember { MediaActionSound().apply { load(MediaActionSound.SHUTTER_CLICK) } }
    var device by remember { mutableStateOf<Camera?>(null) }
    var zoom by remember { mutableStateOf<ZoomState?>(null) }
    var focusMark by remember { mutableStateOf<Offset?>(null) }
    var brightness by remember { mutableIntStateOf(0) }
    var hasFrontCamera by remember { mutableStateOf(false) }
    var showOriginal by remember { mutableStateOf(false) }
    var savingLook by remember { mutableStateOf(false) }
    var blink by remember { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(0) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var recordedSeconds by remember { mutableIntStateOf(0) }
    var grainPhase by remember { mutableIntStateOf(0) }
    val look = camera.look
    val mode = camera.mode
    val useFrontCamera = camera.useFrontCamera
    val landscape = isLandscape()
    val displayRotation by rememberDisplayRotation()
    val roll by rememberRollDegrees(camera.levelEnabled, displayRotation)
    val filmSample = ImageBitmap.imageResource(R.drawable.film_sample)
    val lastShot by produceState<SavedMedia?>(null, Darkroom.revision) {
        value = withContext(Dispatchers.IO) { Storage.listSaved(context).firstOrNull() }
    }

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
        device = null
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = providerFuture.get()
            hasFrontCamera = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
            val selector = if (useFrontCamera && hasFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            val capture = if (mode == CaptureMode.Photo) imageCapture else videoCapture
            provider.unbindAll()
            runCatching { device = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture) }.onFailure {
                Log.e("lolacam", "Camera bind failed", it)
                Toast.makeText(context, "The camera did not start: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    DisposableEffect(device) {
        brightness = 0
        focusMark = null
        val state = device?.cameraInfo?.zoomState
        val observer = Observer<ZoomState> { zoom = it }
        state?.observeForever(observer)
        onDispose { state?.removeObserver(observer) }
    }

    LaunchedEffect(device, camera.flash, mode) {
        imageCapture.flashMode = camera.flash.captureMode
        device?.takeIf { it.cameraInfo.hasFlashUnit() }
            ?.cameraControl?.enableTorch(mode == CaptureMode.Video && camera.flash == FlashMode.On)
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

    LaunchedEffect(blink) {
        if (blink) {
            delay(SHUTTER_BLINK_MS)
            blink = false
        }
    }

    LaunchedEffect(focusMark, brightness) {
        if (focusMark != null) {
            delay(FOCUS_MARK_MS)
            focusMark = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            recording?.stop()
            shutterSound.release()
        }
    }

    fun shotParams() = camera.look.copy(takenAt = System.currentTimeMillis())

    fun takePhoto() {
        if (!Darkroom.canTakePhoto || device == null) return
        val params = shotParams()
        val mirror = useFrontCamera && hasFrontCamera
        camera.reshuffleDust()
        if (settings.shutterVibration) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        blink = settings.shutterBlink
        if (settings.shutterSound && context.ringerIsOn()) shutterSound.play(MediaActionSound.SHUTTER_CLICK)
        imageCapture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) = Darkroom.developPhoto(context, image, mirror, params)

                override fun onError(exception: ImageCaptureException) {
                    Log.e("lolacam", "Capture failed", exception)
                    Toast.makeText(context, "The photo was not taken: ${exception.message}", Toast.LENGTH_LONG).show()
                }
            },
        )
    }

    @SuppressLint("MissingPermission")
    fun startRecording() {
        if (device == null) return
        if (Darkroom.videoProgress != null) {
            Toast.makeText(context, "Still developing the last video", Toast.LENGTH_SHORT).show()
            return
        }
        val params = shotParams()
        camera.reshuffleDust()
        if (settings.shutterVibration) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val raw = Darkroom.newRecording(context, params)
        var pending = recorder.prepareRecording(context, FileOutputOptions.Builder(raw).build())
        if (context.isGranted(Manifest.permission.RECORD_AUDIO)) pending = pending.withAudioEnabled()
        recording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                if (event.hasPlayableFile(raw)) {
                    Darkroom.developVideo(context, raw, params)
                } else {
                    Log.e("lolacam", "Recording failed: ${event.error}", event.cause)
                    Darkroom.discardRecording(raw)
                    Toast.makeText(context, "Recording failed", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun shoot() = if (mode == CaptureMode.Photo) takePhoto() else startRecording()

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        countdown = 0
    }

    fun onShutter() {
        when {
            recording != null -> recording?.stop()
            countdown > 0 -> cancelCountdown()
            camera.timer == SelfTimer.Off -> shoot()
            else -> countdownJob = scope.launch {
                for (second in camera.timer.seconds downTo 1) {
                    countdown = second
                    delay(1000)
                }
                countdown = 0
                shoot()
            }
        }
    }

    fun switchMode(target: CaptureMode) {
        if (recording != null || target == mode) return
        cancelCountdown()
        camera.mode = target
        if (target == CaptureMode.Video && camera.flash == FlashMode.Auto) camera.flash = FlashMode.Off
        if (target == CaptureMode.Video && !context.isGranted(Manifest.permission.RECORD_AUDIO)) {
            audioLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun flip() {
        if (recording != null) return
        cancelCountdown()
        camera.useFrontCamera = !camera.useFrontCamera
    }

    fun changeBrightness(index: Int) {
        brightness = index
        device?.cameraControl?.setExposureCompensationIndex(index)
    }

    /** A new focus point also starts again from normal brightness. */
    fun focusAt(position: Offset) {
        val control = device?.cameraControl ?: return
        if (brightness != 0) changeBrightness(0)
        focusMark = position
        control.startFocusAndMetering(
            FocusMeteringAction.Builder(previewView.meteringPointFactory.createPoint(position.x, position.y)).build(),
        )
    }

    fun zoomBy(change: Float) {
        val state = zoom ?: return
        device?.cameraControl?.setZoomRatio((state.zoomRatio * change).coerceIn(state.minZoomRatio, state.maxZoomRatio))
    }

    val topActions: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (device?.cameraInfo?.hasFlashUnit() == true) {
                IconAction(LolaIcons.Flash, camera.flash.label, active = camera.flash != FlashMode.Off, badge = camera.flash.badge) {
                    camera.flash = camera.flash.next(mode)
                }
            }
            val seconds = camera.timer.seconds
            IconAction(
                LolaIcons.Timer,
                label = if (seconds == 0) "Timer off" else "Timer $seconds seconds",
                active = seconds > 0,
                badge = if (seconds > 0) "${seconds}s" else null,
            ) { camera.timer = camera.timer.next() }
            IconAction(LolaIcons.Grid, "Grid", active = settings.showGrid) { settings.updateShowGrid(!settings.showGrid) }
            IconAction(LolaIcons.Level, "Level", active = camera.levelEnabled) { camera.levelEnabled = !camera.levelEnabled }
            IconAction(LolaIcons.Settings, "Settings", onClick = onOpenSettings)
        }
    }

    val viewport: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier, contentAlignment = Alignment.Center) {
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
                    focusMark?.let { FocusMark(it) }
                    if (blink) Box(Modifier.fillMaxSize().background(Color.Black))
                    Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) { detectTransformGestures { _, _, change, _ -> if (change != 1f) zoomBy(change) } }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { focusAt(it) },
                                    onLongPress = { showOriginal = true },
                                    onPress = {
                                        tryAwaitRelease()
                                        showOriginal = false
                                    },
                                )
                            },
                    )
                    val exposure = device?.cameraInfo?.exposureState
                    if (focusMark != null && exposure?.isExposureCompensationSupported == true) {
                        val range = exposure.exposureCompensationRange
                        BrightnessSlider(brightness, range.lower..range.upper, Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)) {
                            changeBrightness(it)
                        }
                    }
                    zoom?.let { state ->
                        ZoomSwitch(state, Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) {
                            device?.cameraControl?.setZoomRatio(it)
                        }
                    }
                },
            )
            Column(
                Modifier.align(Alignment.TopCenter).padding(top = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showOriginal) PreviewLabel("Original")
                if (recording != null) PreviewLabel("%d:%02d".format(recordedSeconds / 60, recordedSeconds % 60), dot = true)
                Darkroom.videoProgress?.let { PreviewLabel("Developing video ${(it * 100).toInt()}%") }
            }
            if (countdown > 0) Text("$countdown", color = Color.White, fontSize = 120.sp)
        }
    }

    val controls: @Composable ColumnScope.() -> Unit = {
        FilmStrip(
            sample = filmSample,
            selected = look.filter,
            presets = settings.presets,
            onFilm = { camera.look = look.copy(filter = it) },
            onPreset = { camera.look = it.applyTo(look) },
            onSaveLook = { savingLook = true },
        )
        EffectSwitches(look, settings, canStamp = mode == CaptureMode.Photo) { camera.look = it }
        TextSwitch(CaptureMode.entries, mode, { it.label }) { switchMode(it) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Panel)
                        .clickable(role = Role.Button, onClick = onOpenLibrary)
                        .semantics { contentDescription = "Open library" },
                ) { lastShot?.let { Thumbnail(it, Modifier.fillMaxSize(), showDuration = false) } }
            }
            ShutterButton(mode, isRecording = recording != null, ready = device != null && Darkroom.canTakePhoto) { onShutter() }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (hasFrontCamera) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Panel)
                            .clickable(role = Role.Button) { flip() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(LolaIcons.Flip, contentDescription = "Switch camera", tint = Paper) }
                }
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
                topActions()
                controls()
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            topActions()
            viewport(Modifier.fillMaxWidth().weight(1f))
            Column(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = controls,
            )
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

private fun Context.isGranted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun Context.ringerIsOn() =
    (getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode == AudioManager.RINGER_MODE_NORMAL

private fun openAppSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
}

/** A recording cut short, for example by leaving the app, still leaves a good clip behind. */
private fun VideoRecordEvent.Finalize.hasPlayableFile(file: File): Boolean = when (error) {
    VideoRecordEvent.Finalize.ERROR_INVALID_OUTPUT_OPTIONS,
    VideoRecordEvent.Finalize.ERROR_ENCODING_FAILED,
    VideoRecordEvent.Finalize.ERROR_RECORDER_ERROR,
    VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA,
    -> false
    else -> file.length() > 0
}

@Composable
private fun EffectSwitches(look: EditParams, settings: AppSettings, canStamp: Boolean, onChange: (EditParams) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        val cell = Modifier.weight(1f)
        IconTab(LolaIcons.Grain, "Grain", look.grain > 0f, cell) {
            onChange(look.copy(grain = if (look.grain > 0f) 0f else settings.defaultGrain.takeIf { it > 0f } ?: 0.3f))
        }
        IconTab(LolaIcons.Vignette, "Vignette", look.vignette > 0f, cell) {
            onChange(look.copy(vignette = if (look.vignette > 0f) 0f else settings.defaultVignette.takeIf { it > 0f } ?: EFFECT_ON_AMOUNT))
        }
        IconTab(LolaIcons.Dust, "Dust", look.dust > 0f, cell) {
            onChange(look.copy(dust = if (look.dust > 0f) 0f else EFFECT_ON_AMOUNT))
        }
        val leaking = look.leakStyle != LeakStyle.Off
        IconTab(LolaIcons.Leak, if (leaking) look.leakStyle.label else "Leak", leaking, cell) {
            onChange(look.copy(leakStyle = look.leakStyle.next()))
        }
        val framed = look.frame != FrameStyle.None
        IconTab(LolaIcons.Frame, if (framed) look.frame.label else "Frame", framed, cell) {
            onChange(look.copy(frame = look.frame.next()))
        }
        if (canStamp) IconTab(LolaIcons.Date, "Date", look.stamp, cell) { onChange(look.copy(stamp = !look.stamp)) }
    }
}

private fun LeakStyle.next(): LeakStyle = LeakStyle.entries[(ordinal + 1) % LeakStyle.entries.size]

private fun FrameStyle.next(): FrameStyle = FrameStyle.entries[(ordinal + 1) % FrameStyle.entries.size]

@Composable
private fun ShutterButton(mode: CaptureMode, isRecording: Boolean, ready: Boolean, onClick: () -> Unit) {
    val label = when {
        isRecording -> "Stop recording"
        mode == CaptureMode.Video -> "Start recording"
        else -> "Take photo"
    }
    Box(
        Modifier
            .size(70.dp)
            .alpha(if (ready || isRecording) 1f else 0.5f)
            .border(3.dp, Paper, CircleShape)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(if (isRecording) 28.dp else 56.dp)
                .background(if (mode == CaptureMode.Video) RecordRed else Paper, if (isRecording) RoundedCornerShape(6.dp) else CircleShape),
        )
    }
}

/** The zoom steps this camera can reach; the nearest one shows the exact zoom after a pinch. */
@Composable
private fun ZoomSwitch(state: ZoomState, modifier: Modifier, onZoom: (Float) -> Unit) {
    val steps = listOfNotNull(state.minZoomRatio.takeIf { it < 0.95f }, 1f, 2f.takeIf { state.maxZoomRatio >= 2f })
    if (steps.size < 2) return
    val nearest = steps.lastOrNull { state.zoomRatio >= it - 0.01f } ?: steps.first()
    Row(modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(3.dp)) {
        steps.forEach { step ->
            val chosen = step == nearest
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (chosen) Paper else Color.Transparent)
                    .clickable(role = Role.Button) { onZoom(step) }
                    .semantics { contentDescription = "Zoom ${zoomText(step)}" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (chosen) "${zoomText(state.zoomRatio)}×" else zoomText(step),
                    color = if (chosen) Ink else Color.White,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/** Drag up for a brighter picture and down for a darker one. Shown for a moment after tapping to focus. */
@Composable
private fun BrightnessSlider(value: Int, range: IntRange, modifier: Modifier, onChange: (Int) -> Unit) {
    val currentValue by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Column(
        modifier
            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
            .pointerInput(range) {
                var position = 0f
                detectVerticalDragGestures(onDragStart = { position = currentValue.toFloat() }) { _, drag ->
                    val perPixel = (range.last - range.first) / BRIGHTNESS_TRACK.toPx()
                    position = (position - drag * perPixel).coerceIn(range.first.toFloat(), range.last.toFloat())
                    if (position.roundToInt() != currentValue) change(position.roundToInt())
                }
            }
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(LolaIcons.Sun, contentDescription = "Brightness", tint = Amber)
        Canvas(Modifier.size(24.dp, BRIGHTNESS_TRACK)) {
            val y = size.height * (range.last - value) / (range.last - range.first)
            drawLine(Color.White.copy(alpha = 0.5f), Offset(center.x, 0f), Offset(center.x, size.height), strokeWidth = 2.dp.toPx())
            drawCircle(Paper, radius = 9.dp.toPx(), center = Offset(center.x, y))
        }
    }
}

private fun zoomText(ratio: Float): String = "%.1f".format(java.util.Locale.US, ratio).removeSuffix(".0")

@Composable
private fun PreviewLabel(text: String, dot: Boolean = false) {
    Row(
        Modifier.background(Color.Black.copy(alpha = 0.6f), CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot) Box(Modifier.size(8.dp).background(RecordRed, CircleShape))
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun FocusMark(position: Offset) {
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(Amber, radius = 30.dp.toPx(), center = position, style = Stroke(width = 1.5.dp.toPx()))
    }
}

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
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
        )
    }
}
