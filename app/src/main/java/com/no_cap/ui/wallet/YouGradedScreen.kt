package com.no_cap.ui.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.ui.groups.AttributionFooter
import com.no_cap.ui.groups.GroupsStyle

@Composable
fun YouGradedScreen(
    ui: YouGradedUi,
    onGrade: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val phase = ui.phase) {
        is YouPhase.Ready -> GradedList(phase, onGrade, modifier)
        else -> Column(
            modifier.padding(WalletStyle.padding),
            verticalArrangement = Arrangement.spacedBy(WalletStyle.gap),
        ) {
            PhaseBody(ui, onGrade, onSignIn)
        }
    }
}

@Composable
private fun PhaseBody(ui: YouGradedUi, onGrade: () -> Unit, onSignIn: () -> Unit) {
    when (val phase = ui.phase) {
        YouPhase.SigningIn -> {
            Text("Signing in…")
            CircularProgressIndicator()
        }
        YouPhase.SignedOut, YouPhase.NeedsSignIn -> {
            ui.notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = onSignIn) { Text("Sign in") }
        }
        is YouPhase.Idle -> {
            Button(onClick = onGrade) { Text("Grade my picks") }
            ui.notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        is YouPhase.Grading -> GradingProgress(phase)
        is YouPhase.Empty -> {
            Text(phase.message)
            Button(onClick = onGrade) { Text("Grade my picks") }
        }
        is YouPhase.Ready -> Unit
    }
}

@Composable
private fun GradingProgress(phase: YouPhase.Grading) {
    if (phase.total == 0) {
        Text("Loading your trades")
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        Text("graded ${phase.done} of ${phase.total}")
        LinearProgressIndicator(
            progress = { phase.done.toFloat() / phase.total },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun GradedList(phase: YouPhase.Ready, onGrade: () -> Unit, modifier: Modifier) {
    val outcome = phase.outcome
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(WalletStyle.padding),
        verticalArrangement = Arrangement.spacedBy(WalletStyle.gap),
    ) {
        item { Button(onClick = onGrade) { Text("Grade my picks") } }
        item { Summary(outcome) }
        items(outcome.rows.sortedByDescending { it.at }, key = { it.mint + it.at.toEpochMilli() }) { PickCard(it) }
        if (outcome.summary != null) item { AttributionFooter() }
    }
}

@Composable
private fun Summary(outcome: GradeOutcome.Done) {
    val summary = outcome.summary
    Column(verticalArrangement = Arrangement.spacedBy(WalletStyle.gap)) {
        if (summary == null) {
            Text("Couldn't price these picks.")
        } else {
            Text(
                WalletStyle.verdictLabel(summary.verdict) + " (verdict by No Cap)",
                color = WalletStyle.verdictColor(summary.verdict),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(summary.headline())
        }
        WalletStyle.failedLine(outcome.failed)?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (outcome.truncated) {
            Text("Some trades in the 90 days didn't load.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PickCard(row: PickRow) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(WalletStyle.padding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(WalletStyle.symbolOrMint(row.symbol, row.mint), style = MaterialTheme.typography.titleMedium)
            Text("Bought ${WalletStyle.time(row.at)}", style = MaterialTheme.typography.bodySmall)
            if (row.grade == null) {
                Text("Prices unavailable", color = MaterialTheme.colorScheme.error)
            } else {
                Text(valuesLine(row.grade))
            }
        }
    }
}

private fun valuesLine(grade: GradeResult): String {
    fun at(h: Horizon) = GroupsStyle.horizonText(grade.horizons[h] ?: HorizonGrade(GradeState.UNKNOWN))
    return "\$10 → 1 h ${at(Horizon.H1)} · 1 day ${at(Horizon.D1)} · 7 days ${at(Horizon.D7)}"
}
