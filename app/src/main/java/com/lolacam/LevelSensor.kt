package com.lolacam

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlin.math.atan2

/** Roll away from level for the way the screen is turned. Only listens to the sensor while [enabled]. */
@Composable
fun rememberRollDegrees(enabled: Boolean, displayRotation: Int): FloatState {
    val context = LocalContext.current
    val roll = remember { mutableFloatStateOf(0f) }

    DisposableEffect(enabled, displayRotation) {
        if (!enabled) return@DisposableEffect onDispose { }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val turned = surfaceRotationDegrees(displayRotation)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val measured = Math.toDegrees(atan2(event.values[0].toDouble(), event.values[1].toDouble())).toFloat() - turned
                val change = wrapDegrees(measured - roll.floatValue)
                roll.floatValue = wrapDegrees(roll.floatValue + change * 0.15f)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sensorManager.unregisterListener(listener) }
    }
    return roll
}

private fun wrapDegrees(degrees: Float) = ((degrees + 540f) % 360f) - 180f
