package com.no_cap.ui.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.ui.common.GradeStamp
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.groups.AttributionFooter
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens

@Composable
fun YouGradedScreen(
    ui: YouGradedUi,
    onGrade: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val phase = ui.phase) {
        is YouPhase.Ready -> GradedList(phase, ui.followingCost, onGrade, modifier)
        else -> Column(modifier, verticalArrangement = Arrangement.spacedBy(WalletStyle.gap)) {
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
    Text("Signing in…", style = WalletStyle.bodyStyle())
    CircularProgressIndicator(color = NoCapColors.ink)
}

@Composable
private fun SignInPrompt(notice: String?, onSignIn: () -> Unit) {
    notice?.let { Text(it, color = NoCapColors.redInk, style = WalletStyle.bodyStyle()) }
    InkButton("Sign in", onClick = onSignIn)
}

@Composable
private fun IdlePrompt(notice: String?, onGrade: () -> Unit) {
    InkButton("Grade my picks", onClick = onGrade)
    notice?.let { Text(it, color = NoCapColors.redInk, style = WalletStyle.bodyStyle()) }
}

@Composable
private fun EmptyPrompt(message: String, onGrade: () -> Unit) {
    Text(message, style = WalletStyle.bodyStyle())
    InkButton("Grade my picks", onClick = onGrade)
}

@Composable
private fun GradingProgress(phase: YouPhase.Grading) {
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

@Composable
private fun GradedList(phase: YouPhase.Ready, followingCost: FollowingCostUi, onGrade: () -> Unit, modifier: Modifier) {
    val outcome = phase.outcome
    LazyColumn(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(WalletStyle.gap)) {
        item { InkButton("Grade my picks", onClick = onGrade) }
        item { Summary(outcome) }
        items(outcome.rows.sortedByDescending { it.at }, key = { it.mint + it.at.toEpochMilli() }) { PickCard(it) }
        if (outcome.summary != null) item { AttributionFooter() }
        item { FollowingCostSection(followingCost) }
    }
}

@Composable
private fun Summary(outcome: GradeOutcome.Done) {
    val summary = outcome.summary
    Row(horizontalArrangement = Arrangement.spacedBy(WalletStyle.gap), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(WalletStyle.gap)) {
            SummaryText(outcome)
        }
        if (summary != null) {
            val mark = GroupsStyle.gradeMark(summary.verdict)
            GradeStamp(mark.letter, mark.word, mark.description, WalletStyle.verdictColor(summary.verdict))
        }
    }
}

@Composable
private fun SummaryText(outcome: GradeOutcome.Done) {
    val summary = outcome.summary
    if (summary == null) {
        Text("Couldn't price these picks.", style = WalletStyle.bodyStyle())
    } else {
        Text(
            WalletStyle.verdictLabel(summary.verdict) + " (verdict by No Cap)",
            color = WalletStyle.verdictColor(summary.verdict),
            style = WalletStyle.nameStyle(),
        )
        Text(summary.headline(), style = WalletStyle.bodyStyle())
    }
    WalletStyle.failedLine(outcome.failed)?.let {
        Text(it, color = NoCapColors.redInk, style = WalletStyle.smallStyle())
    }
    if (outcome.truncated) Text("Some trades in the 90 days didn't load.", style = WalletStyle.smallStyle())
}

@Composable
private fun PickCard(row: PickRow) {
    Column(Modifier.fillMaxWidth().padding(vertical = WalletStyle.gap), verticalArrangement = Arrangement.spacedBy(WalletStyle.gap)) {
        Text(WalletStyle.symbolOrMint(row.symbol, row.mint), style = WalletStyle.nameStyle())
        Text("Bought ${WalletStyle.time(row.at)}", style = WalletStyle.smallStyle())
        if (row.grade == null) {
            Text("Prices unavailable", color = NoCapColors.redInk, style = WalletStyle.bodyStyle())
        } else {
            Text(valuesLine(row.grade), style = WalletStyle.bodyStyle())
        }
        HorizontalDivider(thickness = NoCapDimens.rowRule, color = NoCapColors.ink)
    }
}

private fun valuesLine(grade: GradeResult): String {
    fun at(h: Horizon) = GroupsStyle.horizonText(grade.horizons[h] ?: HorizonGrade(GradeState.UNKNOWN))
    return "\$10 → 1 h ${at(Horizon.H1)} · 1 day ${at(Horizon.D1)} · 7 days ${at(Horizon.D7)}"
}
