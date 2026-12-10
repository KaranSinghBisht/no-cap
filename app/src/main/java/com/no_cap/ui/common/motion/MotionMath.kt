package com.no_cap.ui.common.motion

/** Timings from the E2 motion spec. Pure, so the curves can be tested without Compose. */
object MotionMath {
    const val STAGGER_MS = 110
    const val ENTER_MS = 460
    const val COUNT_MS = 600
    const val COUNT_AFTER_MS = 190
    const val BAR_MS = 500
    const val BAR_AFTER_MS = 400
    const val BAR_GAP_MS = 130
    const val STAMP_MS = 400
    const val STAMP_AFTER_MS = 540
    const val RING_MS = 500
    const val RING_AFTER_STAMP_MS = 160
    const val CAP_AFTER_MS = 140
    const val CAP_DROP_MS = 580
    const val CAP_KNOCK_MS = 700
    const val CAP_DOT_MS = 500
    const val WHOOSH_MS = 300
    const val TICKER_MS = 30_000
    const val LIVE_REFRESH_MS = 5 * 60 * 1000
    const val SWITCH_MS = 300
    const val EXPAND_MS = 350
    const val POP_MS = 420

    fun staggerMs(index: Int): Int = index.coerceAtLeast(0) * STAGGER_MS

    fun countStartMs(index: Int): Int = staggerMs(index) + COUNT_AFTER_MS

    fun barStartMs(index: Int, bar: Int): Int = staggerMs(index) + BAR_AFTER_MS + bar.coerceAtLeast(0) * BAR_GAP_MS

    fun stampStartMs(index: Int): Int = staggerMs(index) + STAMP_AFTER_MS

    fun ringStartMs(index: Int): Int = stampStartMs(index) + RING_AFTER_STAMP_MS

    fun capStartMs(index: Int): Int = staggerMs(index) + CAP_AFTER_MS

    fun whooshStartMs(index: Int): Int = capStartMs(index) + CAP_KNOCK_MS
}

/** Ease-out cubic: 1 - (1 - t)^3. */
fun easeOutCubic(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    val u = 1f - x
    return 1f - u * u * u
}

/** Linear 0..1 in, eased value out. At 0 the result is 0. At 1 it is [target]. */
fun counted(target: Double, linearT: Float): Double {
    if (!target.isFinite()) return 0.0
    return target * easeOutCubic(linearT).toDouble()
}

fun filledFraction(count: Int, total: Int, easedT: Float): Float {
    if (total <= 0 || count <= 0) return 0f
    val portion = (count.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    return portion * easedT.coerceIn(0f, 1f)
}

data class StampPose(val scale: Float, val rotation: Float, val alpha: Float)

data class RingPose(val scaleX: Float, val scaleY: Float, val alpha: Float)

data class CapPose(
    val xDp: Float = 0f,
    val yDp: Float = 0f,
    val rotation: Float = -6f,
    val alpha: Float = 1f,
    val scale: Float = 1f,
)

enum class CapMotion { DROP, KNOCK, DOT }

fun stampPose(t: Float): StampPose = StampPose(
    scale = sample(t, STAMP_SCALE),
    rotation = sample(t, STAMP_ROT),
    alpha = sample(t, STAMP_ALPHA),
)

fun ringPose(t: Float): RingPose {
    val x = t.coerceIn(0f, 1f)
    return RingPose(scaleX = 1f + 0.7f * x, scaleY = 1f + 1.2f * x, alpha = 0.75f * (1f - x))
}

/** [rest] is the pose at t = 1. Earlier keys are the drop, the knock, or the dotted fade. */
fun capPose(kind: CapMotion, t: Float, rest: CapPose): CapPose = when (kind) {
    CapMotion.DOT -> CapPose(rest.xDp, rest.yDp, rest.rotation, sample(t, DOT_ALPHA), sample(t, DOT_SCALE))
    CapMotion.DROP -> poseFrom(t, DROP_X, DROP_Y, DROP_ROT, DROP_ALPHA, rest)
    CapMotion.KNOCK -> poseFrom(t, KNOCK_X, KNOCK_Y, KNOCK_ROT, KNOCK_ALPHA, rest)
}

fun sample(t: Float, keys: List<Pair<Float, Float>>): Float {
    val x = t.coerceIn(0f, 1f)
    if (keys.isEmpty()) return 0f
    if (x <= keys.first().first) return keys.first().second
    if (x >= keys.last().first) return keys.last().second
    val index = keys.indexOfLast { it.first <= x }
    val start = keys[index]
    val end = keys[index + 1]
    val span = end.first - start.first
    if (span == 0f) return end.second
    val u = (x - start.first) / span
    return start.second + (end.second - start.second) * u
}

private fun poseFrom(
    t: Float,
    xs: List<Pair<Float, Float>>,
    ys: List<Pair<Float, Float>>,
    rots: List<Pair<Float, Float>>,
    alphas: List<Pair<Float, Float>>,
    rest: CapPose,
): CapPose {
    val xKeys = xs.dropLast(1) + (1f to rest.xDp)
    val yKeys = ys.dropLast(1) + (1f to rest.yDp)
    val rotKeys = rots.dropLast(1) + (1f to rest.rotation)
    return CapPose(sample(t, xKeys), sample(t, yKeys), sample(t, rotKeys), sample(t, alphas), 1f)
}

private val STAMP_SCALE = listOf(0f to 2.3f, 0.5f to 0.9f, 0.72f to 1.07f, 1f to 1f)
private val STAMP_ROT = listOf(0f to -18f, 0.5f to -4f, 0.72f to -7.5f, 1f to -6f)
private val STAMP_ALPHA = listOf(0f to 0f, 0.5f to 1f, 1f to 1f)
private val DOT_ALPHA = listOf(0f to 0f, 1f to 1f)
private val DOT_SCALE = listOf(0f to 0.7f, 1f to 1f)
private val DROP_X = listOf(0f to 0f, 0.38f to 0f, 0.54f to 0f, 0.72f to 0f, 1f to 0f)
private val DROP_Y = listOf(0f to -58f, 0.38f to 3f, 0.54f to -9f, 0.72f to 1f, 1f to 0f)
private val DROP_ROT = listOf(0f to -55f, 0.38f to -2f, 0.54f to -10f, 0.72f to -5f, 1f to -6f)
private val DROP_ALPHA = listOf(0f to 0f, 0.38f to 1f, 1f to 1f)
private val KNOCK_X = listOf(0f to 0f, 0.30f to 0f, 0.48f to 0f, 1f to 25f)
private val KNOCK_Y = listOf(0f to -58f, 0.30f to 3f, 0.48f to 0f, 1f to -14f)
private val KNOCK_ROT = listOf(0f to -55f, 0.30f to -6f, 0.48f to -6f, 1f to 40f)
private val KNOCK_ALPHA = listOf(0f to 0f, 0.30f to 1f, 1f to 1f)
