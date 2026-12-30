package com.lolacam

import androidx.camera.core.ImageCapture
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random

enum class CaptureMode(val label: String) { Photo("Photo"), Video("Video") }

enum class FlashMode(val label: String, val badge: String?, val captureMode: Int) {
    Off("Flash off", null, ImageCapture.FLASH_MODE_OFF),
    Auto("Flash auto", "A", ImageCapture.FLASH_MODE_AUTO),
    On("Flash on", null, ImageCapture.FLASH_MODE_ON),
    ;

    /** Video only has a steady light, so there is no automatic mode there. */
    fun next(mode: CaptureMode): FlashMode = when {
        mode == CaptureMode.Video -> if (this == On) Off else On
        else -> entries[(ordinal + 1) % entries.size]
    }
}

enum class SelfTimer(val seconds: Int) {
    Off(0), Short(3), Long(10);

    fun next(): SelfTimer = entries[(ordinal + 1) % entries.size]
}

/** The camera's choices. Held above the screen so they survive a trip to the editor or library. */
class CameraState(private val settings: AppSettings) {
    var look by mutableStateOf(settings.startingParams().copy(dustSeed = Random.nextInt()))
    var mode by mutableStateOf(CaptureMode.Photo)
    var useFrontCamera by mutableStateOf(false)
    var levelEnabled by mutableStateOf(false)
    var flash by mutableStateOf(FlashMode.Off)
    var timer by mutableStateOf(SelfTimer.Off)

    /** New specks for the next shot, so two photos never carry identical dust. */
    fun reshuffleDust() {
        look = look.copy(dustSeed = Random.nextInt())
    }

    fun applyDefaults() {
        look = look.copy(
            grain = settings.defaultGrain,
            vignette = settings.defaultVignette,
            stamp = settings.stampByDefault,
            stampFormat = settings.stampFormat,
            frameColor = settings.frameColor,
        )
    }
}
