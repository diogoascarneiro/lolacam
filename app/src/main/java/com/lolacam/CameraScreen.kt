package com.lolacam

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs

private const val LEVEL_TOLERANCE_DEGREES = 1.5f

@Composable
fun CameraScreen(
    onCaptured: (Bitmap, FilmFilter) -> Unit,
    onOpenGallery: () -> Unit,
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
            TextButton(onClick = onOpenGallery) { Text("Open gallery instead") }
        }
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var filter by remember { mutableStateOf(Filters.all[1]) }
    var showGrid by remember { mutableStateOf(true) }
    var levelEnabled by remember { mutableStateOf(false) }
    val roll by rememberRollDegrees(levelEnabled)

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }

    LaunchedEffect(Unit) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
        }, ContextCompat.getMainExecutor(context))
    }

    LaunchedEffect(filter) {
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(filter.matrix(1f)) }
        previewView.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
    }

    fun takePhoto() {
        imageCapture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val upright = image.toBitmap().rotated(image.imageInfo.rotationDegrees)
                    image.close()
                    onCaptured(upright, filter)
                }

                override fun onError(exception: ImageCaptureException) {
                    android.util.Log.e("lolacam", "Capture failed", exception)
                    android.widget.Toast.makeText(context, "Capture failed: ${exception.message}", android.widget.Toast.LENGTH_LONG).show()
                }
            },
        )
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("LOLACAM", color = Amber)
            Row {
                ToggleChip("GRID", showGrid) { showGrid = !showGrid }
                ToggleChip("LEVEL", levelEnabled) { levelEnabled = !levelEnabled }
            }
        }

        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            if (showGrid) GridOverlay()
            if (levelEnabled) LevelOverlay(roll)
        }

        Column(
            Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
                items(Filters.all) { option ->
                    FilterChip(selected = option == filter, onClick = { filter = option }, label = { Text(option.name) })
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onOpenGallery) { Text("GALLERY", color = Amber) }
                Box(
                    Modifier
                        .size(64.dp)
                        .border(BorderStroke(3.dp, Amber), CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Cream)
                        .clickable { takePhoto() },
                )
                Box(Modifier.size(64.dp))
            }
        }
    }
}

@Composable
private fun ToggleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label, color = if (selected) Amber else Color.Gray) }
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
            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
        )
    }
}

private fun Bitmap.rotated(degrees: Int): Bitmap {
    if (degrees == 0) return this
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}
