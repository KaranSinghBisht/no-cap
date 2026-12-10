package com.no_cap.ui.common.motion

import com.no_cap.core.grade.Horizon
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class BarFigure(val label: String, val value: String, val count: Int, val total: Int)

fun initials(title: String): String {
    val clean = title.replace(Regex("\\s*\\(sample\\)\\s*", RegexOption.IGNORE_CASE), " ").trim()
    val words = clean.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }
    val letters = words.take(2).map { it.first().uppercaseChar() }
    return if (letters.isEmpty()) "?" else letters.joinToString("")
}

fun splitSample(title: String): Pair<String, Boolean> {
    val sample = title.contains("(sample)", ignoreCase = true)
    val name = title.replace(Regex("\\s*\\(sample\\)\\s*", RegexOption.IGNORE_CASE), " ").trim()
    return (if (name.isEmpty()) title.trim() else name) to sample
}

fun moneyWhole(amount: Double): String {
    if (!amount.isFinite()) return "$0"
    val rounded = amount.roundToLong()
    return if (rounded < 0) "−$${-rounded}" else "$$rounded"
}

fun percentChange(from: Double, to: Double): Int? {
    if (!from.isFinite() || !to.isFinite() || from == 0.0) return null
    return ((to - from) / from * 100.0).roundToInt()
}

fun percentText(percent: Int): String = when {
    percent > 0 -> "+$percent%"
    percent < 0 -> "−${-percent}%"
    else -> "0%"
}

fun soldLater(horizon: Horizon): String = when (horizon) {
    Horizon.H1 -> "sold an hour later"
    Horizon.D1 -> "sold a day later"
    Horizon.D7 -> "sold a week later"
}

fun callsLine(count: Int, horizon: Horizon, since: String? = null): String {
    val calls = if (count == 1) "call" else "calls"
    val window = if (since.isNullOrBlank()) "" else " · since $since"
    return "$count $calls · ${soldLater(horizon)}$window"
}

fun stillUpLabel(horizon: Horizon): String = when (horizon) {
    Horizon.H1 -> "Still up an hour later"
    Horizon.D1 -> "Still up a day later"
    Horizon.D7 -> "Still up a week later"
}

/** The two bragging bars. Counts are the real doubled and still-up totals. */
fun bragBars(doubled: Int, up: Int, total: Int, horizon: Horizon): List<BarFigure> {
    val n = total.coerceAtLeast(0)
    return listOf(
        BarFigure("Doubled at some point", fractionText(doubled, n), doubled.coerceAtLeast(0), n),
        BarFigure(stillUpLabel(horizon), fractionText(up, n), up.coerceAtLeast(0), n),
    )
}

/**
 * Wallet bars: what $10 on a typical pick became, against a typical random coin of the same age.
 * These are the two numbers the verdict compares. A full bar is the $10 that went in.
 */
fun typicalBars(typical: Double, typicalRandom: Double?): List<BarFigure> {
    val pick = BarFigure("A typical pick", moneyCents(typical), shareCount(typical, TYPICAL_STAKE), 100)
    if (typicalRandom == null) return listOf(pick)
    val random = BarFigure("A typical random coin", moneyCents(typicalRandom), shareCount(typicalRandom, TYPICAL_STAKE), 100)
    return listOf(pick, random)
}

private const val TYPICAL_STAKE = 10.0

private fun moneyCents(amount: Double): String =
    if (amount.isFinite()) String.format(java.util.Locale.US, "$%.2f", amount) else "$0.00"

fun capRest(verdictName: String): CapPose = when (verdictName) {
    "NO_CAP" -> CapPose(xDp = 25f, yDp = -14f, rotation = 40f)
    "MID" -> CapPose(xDp = 3f, yDp = 0f, rotation = 17f)
    else -> CapPose(xDp = 0f, yDp = 0f, rotation = -6f)
}

fun capMotion(verdictName: String): CapMotion = when (verdictName) {
    "NO_CAP" -> CapMotion.KNOCK
    "TOO_FEW" -> CapMotion.DOT
    else -> CapMotion.DROP
}

private fun fractionText(count: Int, total: Int): String = "${count.coerceAtLeast(0)}/$total"

private fun shareCount(amount: Double, stake: Double): Int {
    if (stake <= 0.0 || !amount.isFinite()) return 0
    return ((amount / stake) * 100.0).roundToInt().coerceAtLeast(0)
}
