package com.no_cap.ui.share

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.no_cap.ui.common.motion.animationsRemoved
import androidx.compose.runtime.withFrameNanos

@Composable
fun rememberTilt(): State<Tilt> {
    val removed = animationsRemoved()
    if (removed) return remember { mutableStateOf(Tilt.Pleasant) }

    val context = LocalContext.current
    val sensorState = remember { TiltSensorState() }
    var elapsed by remember { mutableLongStateOf(0L) }
    var startedAt by remember { mutableLongStateOf(0L) }

    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = sensorState.listener
        if (sensor != null) {
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose { manager.unregisterListener(listener) }
    }

    LaunchedEffect(sensorState.hasReading) {
        if (startedAt == 0L) startedAt = android.os.SystemClock.elapsedRealtime()
        while (true) {
            withFrameNanos { }
            elapsed = android.os.SystemClock.elapsedRealtime() - startedAt
            sensorState.tick(elapsed)
        }
    }

    return sensorState.tilt
}

private class TiltSensorState {
    private val _tilt = mutableStateOf(Tilt.Zero)
    val tilt: State<Tilt> = _tilt

    var hasReading by mutableStateOf(false)
        private set

    private var filteredRoll = 0f
    private var filteredPitch = 0f
    private var neutralRoll = 0f
    private var neutralPitch = 0f
    private var neutralLocked = false
    private var firstAt = 0L
    private var useIdle = false

    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
            val (roll, pitch) = ShareTiltMath.accelerometerTilt(event.values[0], event.values[1], event.values[2])
            filteredRoll = ShareTiltMath.lowPass(filteredRoll, roll)
            filteredPitch = ShareTiltMath.lowPass(filteredPitch, pitch)
            if (firstAt == 0L) firstAt = android.os.SystemClock.elapsedRealtime()
            hasReading = true
            if (!neutralLocked && android.os.SystemClock.elapsedRealtime() - firstAt >= ShareTiltMath.NEUTRAL_SETTLE_MS) {
                neutralRoll = filteredRoll
                neutralPitch = filteredPitch
                neutralLocked = true
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun tick(elapsedMs: Long) {
        if (!hasReading && elapsedMs >= 1_000L) useIdle = true
        val value = when {
            useIdle -> ShareTiltMath.idleTilt(elapsedMs)
            neutralLocked -> ShareTiltMath.subtractNeutral(filteredRoll, filteredPitch, neutralRoll, neutralPitch)
            else -> Tilt.Zero
        }
        _tilt.value = value
    }
}