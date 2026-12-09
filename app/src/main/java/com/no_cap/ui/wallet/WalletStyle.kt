package com.no_cap.ui.wallet

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.no_cap.core.verdict.Verdict
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Colours and sizes for the wallet tab. */
object WalletStyle {
    val padding = 14.dp
    val gap = 8.dp

    @Composable
    fun verdictColor(verdict: Verdict): Color = NoCapColors.verdictInk(verdict)

    fun verdictLabel(verdict: Verdict): String = GroupsStyle.verdictLabel(verdict)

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

    @Composable fun titleStyle(): TextStyle = NoCapType.heading
    @Composable fun nameStyle(): TextStyle = NoCapType.name
    @Composable fun bodyStyle(): TextStyle = NoCapType.body
    @Composable fun largeStyle(): TextStyle = NoCapType.bodyLarge
    @Composable fun smallStyle(): TextStyle = NoCapType.small
}
