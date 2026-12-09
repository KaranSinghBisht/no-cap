package com.no_cap.ui.wallet

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.no_cap.core.verdict.Verdict
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Colours and sizes for the wallet tab. */
object WalletStyle {
    val padding = 16.dp
    val gap = 8.dp

    @Composable
    fun verdictColor(verdict: Verdict): Color = when (verdict) {
        Verdict.NO_CAP -> Color(0xFF2E7D32)
        Verdict.MID -> Color(0xFFB26A00)
        Verdict.CAP -> Color(0xFFC62828)
        Verdict.TOO_FEW -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    fun verdictLabel(verdict: Verdict): String = when (verdict) {
        Verdict.NO_CAP -> "No cap"
        Verdict.MID -> "Mid"
        Verdict.CAP -> "Cap"
        Verdict.TOO_FEW -> "Too few to judge"
    }

    private val timeFormat = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.getDefault())
        .withZone(ZoneId.systemDefault())

    fun time(at: Instant): String = timeFormat.format(at)

    fun symbolOrMint(symbol: String?, mint: String): String {
        val named = symbol?.trim()?.takeIf { it.isNotEmpty() }
        if (named != null) return named
        if (mint.length <= 8) return mint
        return mint.take(4) + "…" + mint.takeLast(4)
    }

    fun failedLine(failed: Int): String? = when (failed) {
        0 -> null
        1 -> "1 pick couldn't be priced"
        else -> "$failed picks couldn't be priced"
    }
}
