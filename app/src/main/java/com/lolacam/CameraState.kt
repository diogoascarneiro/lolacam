package com.lolacam

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random

enum class CaptureMode(val label: String) { Photo("PHOTO"), Video("VIDEO") }

/** The camera's choices. Held above the screen so they survive a trip to the editor or library. */
class CameraState(private val settings: AppSettings) {
    var look by mutableStateOf(settings.startingParams().copy(dustSeed = Random.nextInt()))
    var mode by mutableStateOf(CaptureMode.Photo)
    var useFrontCamera by mutableStateOf(false)
    var levelEnabled by mutableStateOf(false)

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
