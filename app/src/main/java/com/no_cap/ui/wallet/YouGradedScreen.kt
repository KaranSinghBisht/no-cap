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
import com.no_cap.ui.common.shortMint
import com.no_cap.ui.common.ZigzagCard
import com.no_cap.ui.common.motion.typicalBars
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
    onSample: () -> Unit = {},
) {
    when (val phase = ui.phase) {
        is YouPhase.Ready -> GradedList(phase.outcome, ui.followingCost, "Grade my picks", onGrade, null, modifier)
        else -> Column(
            modifier.padding(horizontal = NoCapDimens.screenPad),
            verticalArrangement = Arrangement.spacedBy(WalletStyle.gap),
        ) {
            PhaseBody(ui, onGrade, onSignIn, onSample)
            FollowingCostSection(ui.followingCost)
        }
    }
}

@Composable
private fun PhaseBody(ui: YouGradedUi, onGrade: () -> Unit, onSignIn: () -> Unit, onSample: () -> Unit) {
    when (val phase = ui.phase) {
        YouPhase.SigningIn -> SigningIn()
        YouPhase.SignedOut, YouPhase.NeedsSignIn -> SignInPrompt(ui.notice, onSignIn)
        is YouPhase.Idle -> IdlePrompt(ui.notice, onGrade)
        is YouPhase.Grading -> GradingProgress(phase)
        is YouPhase.Empty -> EmptyPrompt(phase.message, onGrade, ui.sample, onSample)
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
private fun EmptyPrompt(message: String, onGrade: () -> Unit, sample: SampleUi, onSample: () -> Unit) {
    LoudCard {
        Text(message, style = WalletStyle.bodyStyle())
        InkButton("Grade my picks", onClick = onGrade, modifier = Modifier.fillMaxWidth())
        SampleStatus(sample, onSample)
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
fun SampleGraded(showing: SampleUi.Showing, onBack: () -> Unit, modifier: Modifier = Modifier) {
    when (val outcome = showing.outcome) {
        is GradeOutcome.Empty -> SampleEmpty(showing, outcome.message, onBack, modifier)
        is GradeOutcome.Done -> GradedList(outcome, null, "Back to my wallet", onBack, showing, modifier)
    }
}

@Composable
private fun GradedList(
    outcome: GradeOutcome.Done,
    following: FollowingCostUi?,
    primary: String,
    onPrimary: () -> Unit,
    banner: SampleUi.Showing?,
    modifier: Modifier,
) {
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = NoCapDimens.screenPad, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { InkButton(primary, onClick = onPrimary, modifier = Modifier.fillMaxWidth()) }
        item { Summary(outcome, banner) }
        if (banner == null) picksDraft(outcome.summary, outcome.rows)?.let { draft -> item { ReceiptAction(draft) } }
        items(outcome.rows.sortedByDescending { it.at }, key = { it.mint + it.at.toEpochMilli() }) { PickCard(it) }
        if (outcome.summary != null) item { AttributionFooter() }
        if (following != null) item { FollowingCostSection(following) }
    }
}

@Composable
private fun Summary(outcome: GradeOutcome.Done, banner: SampleUi.Showing? = null) {
    val summary = outcome.summary
    val key = "you:${summary?.verdict}:${summary?.n}"
    ZigzagCard {
        Row(horizontalArrangement = Arrangement.spacedBy(WalletStyle.gap), verticalAlignment = Alignment.CenterVertically) {
            if (summary != null) CapAvatar(if (banner == null) "You" else "SW", summary.verdict, key, 0)
            Text(if (banner == null) "YOU" else "SAMPLE WALLET", style = NoCapType.heading, modifier = Modifier.weight(1f))
            if (summary != null) VerdictStamp(summary.verdict, key, 0, large = true)
        }
        val whose = if (banner == null) "Your" else "Its"
        if (banner != null) SampleWho(banner)
        SummaryText(outcome, whose, sample = banner != null)
        if (summary != null) {
            HeroMoney(summary.invested, summary.back, key, 0)
            FillBars(typicalBars(summary.typical, summary.typicalRandom), key, 0)
        }
        if (banner != null) SampleRule(banner)
    }
}

@Composable
private fun SummaryText(outcome: GradeOutcome.Done, whose: String, sample: Boolean) {
    val summary = outcome.summary
    if (summary == null) {
        Text("Couldn't price these picks.", style = WalletStyle.bodyStyle())
    } else {
        Text(WalletStyle.verdictLabel(summary.verdict) + " (verdict by No Cap)", style = WalletStyle.nameStyle())
        Text(summary.headline(whose) + ".", style = WalletStyle.bodyStyle())
        Text(summary.typicalLine(), style = WalletStyle.smallStyle())
    }
    WalletStyle.failedLine(outcome.failed)?.let {
        Text(it, color = NoCapColors.redInk, style = WalletStyle.smallStyle())
    }
    // A sample wallet is cut to its latest buys on purpose, and its rule says so.
    if (outcome.truncated && !sample) Text("Some trades in the 90 days didn't load.", style = WalletStyle.smallStyle())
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

@Composable
fun SampleStatus(sample: SampleUi, onSample: () -> Unit, modifier: Modifier = Modifier) {
    when (sample) {
        SampleUi.Off -> InkButton("See a sample wallet", onClick = onSample, filled = false, modifier = modifier.fillMaxWidth())
        is SampleUi.Loading -> SampleLoading(sample)
        is SampleUi.Failed -> SampleFailed(sample.message, onSample, modifier)
        is SampleUi.Showing -> Unit
    }
}

@Composable
private fun SampleLoading(sample: SampleUi.Loading) {
    val label = if (sample.total == 0) "Loading a sample wallet" else "graded ${sample.done} of ${sample.total}"
    Text(label, style = WalletStyle.bodyStyle())
    if (sample.total == 0) {
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = NoCapColors.ink, trackColor = NoCapColors.rule)
    } else {
        LinearProgressIndicator(
            progress = { sample.done.toFloat() / sample.total },
            modifier = Modifier.fillMaxWidth(),
            color = NoCapColors.ink,
            trackColor = NoCapColors.rule,
        )
    }
}

@Composable
private fun SampleFailed(message: String, onSample: () -> Unit, modifier: Modifier) {
    Text(message, color = NoCapColors.redInk, style = WalletStyle.bodyStyle())
    InkButton("Try again", onClick = onSample, filled = false, modifier = modifier.fillMaxWidth())
}

@Composable
private fun SampleEmpty(showing: SampleUi.Showing, message: String, onBack: () -> Unit, modifier: Modifier) {
    Column(modifier.padding(horizontal = NoCapDimens.screenPad), verticalArrangement = Arrangement.spacedBy(WalletStyle.gap)) {
        LoudCard {
            SampleTitle()
            SampleWho(showing)
            Text(message, style = WalletStyle.bodyStyle())
            SampleRule(showing)
            InkButton("Back to my wallet", onClick = onBack, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SampleTitle() {
    Row(horizontalArrangement = Arrangement.spacedBy(WalletStyle.gap), verticalAlignment = Alignment.CenterVertically) {
        Text("SAMPLE WALLET", style = NoCapType.heading, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SampleWho(showing: SampleUi.Showing) {
    Text(shortMint(showing.address) + " · " + SAMPLE_WALLET_NOTE, style = WalletStyle.smallStyle())
}

/** The rule comes after the numbers, as small print: the result leads. */
@Composable
private fun SampleRule(showing: SampleUi.Showing) {
    Text("How this wallet was picked", style = NoCapType.eyebrow)
    Text(showing.rule, style = WalletStyle.smallStyle())
}
