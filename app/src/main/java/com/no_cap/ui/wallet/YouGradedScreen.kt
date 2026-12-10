package com.no_cap.ui.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.ui.common.CapAvatar
import com.no_cap.ui.common.FillBars
import com.no_cap.ui.common.HeroMoney
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.common.VerdictStamp
import com.no_cap.ui.common.ZigzagCard
import com.no_cap.ui.common.motion.compareBars
import com.no_cap.ui.groups.AttributionFooter
import com.no_cap.ui.receipt.ReceiptAction
import com.no_cap.ui.receipt.picksDraft
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

@Composable
fun YouGradedScreen(
    ui: YouGradedUi,
    onGrade: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val phase = ui.phase) {
        is YouPhase.Ready -> GradedList(phase, ui.followingCost, onGrade, modifier)
        else -> Column(
            modifier.padding(horizontal = NoCapDimens.screenPad),
            verticalArrangement = Arrangement.spacedBy(WalletStyle.gap),
        ) {
            PhaseBody(ui, onGrade, onSignIn)
            FollowingCostSection(ui.followingCost)
        }
    }
}

@Composable
private fun PhaseBody(ui: YouGradedUi, onGrade: () -> Unit, onSignIn: () -> Unit) {
    when (val phase = ui.phase) {
        YouPhase.SigningIn -> SigningIn()
        YouPhase.SignedOut, YouPhase.NeedsSignIn -> SignInPrompt(ui.notice, onSignIn)
        is YouPhase.Idle -> IdlePrompt(ui.notice, onGrade)
        is YouPhase.Grading -> GradingProgress(phase)
        is YouPhase.Empty -> EmptyPrompt(phase.message, onGrade)
        is YouPhase.Ready -> Unit
    }
}

@Composable
private fun SigningIn() {
    LoudCard {
        Text("Signing in…", style = WalletStyle.bodyStyle())
        CircularProgressIndicator(color = NoCapColors.ink)
    }
}

@Composable
private fun SignInPrompt(notice: String?, onSignIn: () -> Unit) {
    LoudCard {
        notice?.let { Text(it, color = NoCapColors.redInk, style = WalletStyle.bodyStyle()) }
        InkButton("Sign in", onClick = onSignIn)
    }
}

@Composable
private fun IdlePrompt(notice: String?, onGrade: () -> Unit) {
    LoudCard {
        InkButton("Grade my picks", onClick = onGrade, modifier = Modifier.fillMaxWidth())
        notice?.let { Text(it, color = NoCapColors.redInk, style = WalletStyle.bodyStyle()) }
    }
}

@Composable
private fun EmptyPrompt(message: String, onGrade: () -> Unit) {
    LoudCard {
        Text(message, style = WalletStyle.bodyStyle())
        InkButton("Grade my picks", onClick = onGrade, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun GradingProgress(phase: YouPhase.Grading) {
    LoudCard {
        if (phase.total == 0) {
            Text("Loading your trades", style = WalletStyle.bodyStyle())
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = NoCapColors.ink, trackColor = NoCapColors.rule)
        } else {
            Text("graded ${phase.done} of ${phase.total}", style = WalletStyle.bodyStyle())
            LinearProgressIndicator(
                progress = { phase.done.toFloat() / phase.total },
                modifier = Modifier.fillMaxWidth(),
                color = NoCapColors.ink,
                trackColor = NoCapColors.rule,
            )
        }
    }
}

@Composable
private fun GradedList(phase: YouPhase.Ready, followingCost: FollowingCostUi, onGrade: () -> Unit, modifier: Modifier) {
    val outcome = phase.outcome
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = NoCapDimens.screenPad, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { InkButton("Grade my picks", onClick = onGrade, modifier = Modifier.fillMaxWidth()) }
        item { Summary(outcome) }
        picksDraft(outcome.summary, outcome.rows)?.let { draft -> item { ReceiptAction(draft) } }
        items(outcome.rows.sortedByDescending { it.at }, key = { it.mint + it.at.toEpochMilli() }) { PickCard(it) }
        if (outcome.summary != null) item { AttributionFooter() }
        item { FollowingCostSection(followingCost) }
    }
}

@Composable
private fun Summary(outcome: GradeOutcome.Done) {
    val summary = outcome.summary
    val key = "you:${summary?.verdict}:${summary?.n}"
    ZigzagCard {
        Row(horizontalArrangement = Arrangement.spacedBy(WalletStyle.gap), verticalAlignment = Alignment.CenterVertically) {
            if (summary != null) CapAvatar("You", summary.verdict, key, 0)
            Text("YOU", style = NoCapType.heading, modifier = Modifier.weight(1f))
            if (summary != null) VerdictStamp(summary.verdict, key, 0, large = true)
        }
        SummaryText(outcome)
        if (summary != null) {
            HeroMoney(summary.invested, summary.back, key, 0)
            FillBars(compareBars(summary.invested, summary.back, summary.randomBack), key, 0)
        }
    }
}

@Composable
private fun SummaryText(outcome: GradeOutcome.Done) {
    val summary = outcome.summary
    if (summary == null) {
        Text("Couldn't price these picks.", style = WalletStyle.bodyStyle())
    } else {
        Text(WalletStyle.verdictLabel(summary.verdict) + " (verdict by No Cap)", style = WalletStyle.nameStyle())
        Text(summary.headline(), style = WalletStyle.bodyStyle())
    }
    WalletStyle.failedLine(outcome.failed)?.let {
        Text(it, color = NoCapColors.redInk, style = WalletStyle.smallStyle())
    }
    if (outcome.truncated) Text("Some trades in the 90 days didn't load.", style = WalletStyle.smallStyle())
}

@Composable
private fun PickCard(row: PickRow) {
    LoudCard {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(WalletStyle.gap)) {
            Text(WalletStyle.symbolOrMint(row.symbol, row.mint), style = NoCapType.heading.copy(fontSize = NoCapType.name.fontSize))
            Text("Bought ${WalletStyle.time(row.at)}", style = WalletStyle.smallStyle())
            if (row.grade == null) {
                Text("Prices unavailable", color = NoCapColors.redInk, style = WalletStyle.bodyStyle())
            } else {
                Text(valuesLine(row.grade), style = WalletStyle.bodyStyle())
            }
        }
    }
}

private fun valuesLine(grade: GradeResult): String {
    fun at(horizon: Horizon) = GroupsStyle.horizonText(grade.horizons[horizon] ?: HorizonGrade(GradeState.UNKNOWN))
    return "\$10 → 1 h ${at(Horizon.H1)} · 1 day ${at(Horizon.D1)} · 7 days ${at(Horizon.D7)}"
}
