package com.no_cap.ui.share

import androidx.compose.runtime.Composable
import com.no_cap.core.verdict.Verdict
import com.no_cap.ui.common.FillBars
import com.no_cap.ui.common.HeroMoney
import com.no_cap.ui.common.VerdictStamp
import com.no_cap.ui.common.motion.BarFigure
import com.no_cap.core.grade.Horizon
import com.no_cap.ui.common.motion.bragBars

@Composable
fun ShareVerdictStamp(verdict: Verdict) {
    VerdictStamp(verdict, "share:live", 0)
}

@Composable
fun ShareHeroMoney(from: Int, to: Int) {
    HeroMoney(from.toDouble(), to.toDouble(), "share:live", 0)
}

@Composable
fun ShareFillBars(data: ShareCardData) {
    FillBars(shareBarsFor(data), "share:live", 0)
}

fun shareBarsFor(data: ShareCardData): List<BarFigure> {
    val total = data.calls.coerceAtLeast(0)
    val horizon = horizonFromLabel(data.horizonLabel)
    return bragBars(data.doubled, data.stillUp, total, horizon)
}

private fun horizonFromLabel(label: String): Horizon = when {
    label.contains("hour", ignoreCase = true) -> Horizon.H1
    label.contains("week", ignoreCase = true) -> Horizon.D7
    else -> Horizon.D1
}
