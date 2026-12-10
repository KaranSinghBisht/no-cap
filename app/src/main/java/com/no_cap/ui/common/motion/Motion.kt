package com.no_cap.ui.common.motion

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** True when the system animator duration scale is 0. Motion then shows its end state. */
@Composable
fun animationsRemoved(): Boolean {
    val scale = Settings.Global.getFloat(
        LocalContext.current.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
    return scale == 0f
}

/** Plays 0 → 1 once for [key]. A later visit, or a removed animator scale, is already 1. */
@Composable
fun motionProgress(
    key: String,
    delayMs: Int,
    durationMs: Int,
    easing: Easing = LinearEasing,
): Float = runMotion(key, delayMs) { animateTo(1f, tween(durationMs, easing = easing)) }

/** Same once-only gate, with the pop spring (damping 0.6, stiffness 380). */
@Composable
fun motionSpring(key: String, delayMs: Int): Float = runMotion(key, delayMs) {
    animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 380f))
}

@Composable
private fun runMotion(
    key: String,
    delayMs: Int,
    block: suspend Animatable<Float, AnimationVector1D>.() -> Unit,
): Float {
    val removed = animationsRemoved()
    var started by rememberSaveable(key) { mutableStateOf(removed) }
    val anim = remember(key) { Animatable(if (started || removed) 1f else 0f) }
    LaunchedEffect(key) {
        if (started || removed) {
            anim.snapTo(1f)
            return@LaunchedEffect
        }
        started = true
        if (delayMs > 0) delay(delayMs.toLong())
        anim.block()
    }
    return anim.value
}

/** Card entrance: rise 26dp, scale 0.97 → 1. [progress] is the spring value. */
fun Modifier.popIn(progress: Float): Modifier = graphicsLayer {
    translationY = (1f - progress) * 26.dp.toPx()
    val scale = 0.97f + 0.03f * progress
    scaleX = scale
    scaleY = scale
    alpha = progress.coerceIn(0f, 1f)
}
