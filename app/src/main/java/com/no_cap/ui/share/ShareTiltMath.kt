package com.no_cap.ui.share

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object ShareTiltMath {
    const val LOW_PASS_ALPHA = 0.12f
    const val MAX_TILT_DEG = 30f
    const val MAX_CARD_ROT_DEG = 6f
    const val NEUTRAL_SETTLE_MS = 900L
    const val IDLE_PERIOD_X_MS = 1100f
    const val IDLE_PERIOD_Y_MS = 1700f
    const val IDLE_AMP_X = 0.42f
    const val IDLE_AMP_Y = 0.3f

    fun lowPass(previous: Float, sample: Float, alpha: Float = LOW_PASS_ALPHA): Float =
        alpha * sample + (1f - alpha) * previous

    fun accelerometerTilt(ax: Float, ay: Float, az: Float): Pair<Float, Float> {
        val pitch = Math.toDegrees(atan2(-ax.toDouble(), sqrt((ay * ay + az * az).toDouble()))).toFloat()
        val roll = Math.toDegrees(atan2(ay.toDouble(), az.toDouble())).toFloat()
        return roll to pitch
    }

    fun subtractNeutral(roll: Float, pitch: Float, neutralRoll: Float, neutralPitch: Float): Tilt {
        val x = degreesToAxis(roll - neutralRoll)
        val y = degreesToAxis(pitch - neutralPitch)
        return Tilt(clampAxis(x), clampAxis(y))
    }

    fun idleTilt(elapsedMs: Long): Tilt {
        val t = elapsedMs.coerceAtLeast(0L).toFloat()
        val x = sin(t / IDLE_PERIOD_X_MS * 2f * PI.toFloat()) * IDLE_AMP_X
        val y = cos(t / IDLE_PERIOD_Y_MS * 2f * PI.toFloat()) * IDLE_AMP_Y
        return Tilt(clampAxis(x), clampAxis(y))
    }

    fun cardRotation(tilt: Tilt): Pair<Float, Float> {
        val x = clampAxis(tilt.x)
        val y = clampAxis(tilt.y)
        val rotY = x * MAX_CARD_ROT_DEG
        val rotX = -y * MAX_CARD_ROT_DEG
        return rotX to rotY
    }

    fun shadowOffsetDp(tilt: Tilt, shadowDp: Float): Pair<Float, Float> {
        val dx = -clampAxis(tilt.x) * shadowDp
        val dy = -clampAxis(tilt.y) * shadowDp
        return dx to dy
    }

    data class FoilParams(
        val gradientAngleDeg: Float,
        val shiftX: Float,
        val shiftY: Float,
        val streakPhase: Float,
    )

    fun foilParams(tilt: Tilt): FoilParams {
        val angle = 115f + tilt.x * 28f - tilt.y * 18f
        val shiftX = 0.5f + tilt.x * 0.45f
        val shiftY = 0.5f + tilt.y * 0.35f
        val streak = (tilt.x * 0.35f + tilt.y * 0.25f).coerceIn(-1f, 1f)
        return FoilParams(angle, shiftX, shiftY, streak)
    }

    private fun degreesToAxis(deg: Float): Float = (deg / MAX_TILT_DEG).coerceIn(-1f, 1f)

    fun clampAxis(v: Float): Float = v.coerceIn(-1f, 1f)
}

fun shortenSignature(signature: String): String {
    val clean = signature.trim()
    if (clean.length <= 9) return clean
    return "${clean.take(4)}…${clean.takeLast(4)}"
}