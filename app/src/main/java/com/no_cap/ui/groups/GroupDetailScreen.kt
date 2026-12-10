package com.no_cap.ui.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.ui.common.BackBar
import com.no_cap.ui.common.CapAvatar
import com.no_cap.ui.common.FillBars
import com.no_cap.ui.common.HeroMoney
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.common.LoudScreen
import com.no_cap.ui.common.VerdictStamp
import com.no_cap.ui.common.ZigzagCard
import com.no_cap.ui.common.motion.bragBars
import com.no_cap.ui.common.motion.callsLine
import com.no_cap.ui.common.motion.initials
import com.no_cap.ui.common.motion.splitSample
import com.no_cap.ui.common.shortMint
import com.no_cap.ui.common.shownCoinName
import com.no_cap.ui.receipt.ReceiptAction
import com.no_cap.ui.receipt.groupDraft
import com.no_cap.ui.telegram.coveredSince
import com.no_cap.ui.telegram.noCallsFoundLine
import com.no_cap.ui.telegram.ownGroupNote
import com.no_cap.ui.telegram.postsReadLine
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

private const val STAKE = 10.0

@Composable
fun GroupDetailScreen(
    report: GroupReport,
    onBack: () -> Unit,
    onOpenCall: (CallReport) -> Unit,
    modifier: Modifier = Modifier,
    yours: Boolean = false,
) {
    val note = if (yours) ownGroupNote(report) else null
    val draft = if (note == null) groupDraft(report) else null
    val (name, _) = splitSample(report.group.title)
    LoudScreen(modifier) {
        BackBar(title = name, onBack = onBack)
        LazyColumn(
            Modifier.fillMaxSize().weight(1f),
            contentPadding = PaddingValues(horizontal = NoCapDimens.screenPad, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header(report, yours, note) }
            if (draft != null) item { ReceiptAction(draft) }
            if (note == null) item { GroupShareAction(report, detailTag(report.group.id, yours)) }
            if (note == null && report.calls.isEmpty()) {
                item { LoudCard { Text(noCallsFoundLine(report.read), style = GroupsStyle.bodyStyle()) } }
            }
            items(report.calls.sortedByDescending { it.postedAt }, key = { it.mint + it.postedAt }) { call ->
                CallRow(call) { onOpenCall(call) }
            }
            item { AttributionFooter() }
        }
    }
}

@Composable
private fun DetailTag(groupId: Long, yours: Boolean) {
    val tag = detailTag(groupId, yours) ?: return
    Text(tag, style = GroupsStyle.labelStyle())
}

/** "your group", "public channel · not joined", or nothing for a sample group. */
@Composable
private fun detailTag(groupId: Long, yours: Boolean): String? {
    val model: GroupsViewModel = viewModel()
    val ui by model.ui.collectAsStateWithLifecycle()
    val joined = ui.rows.firstOrNull { it.group.id == groupId }?.joined ?: true
    return membershipTag(yours, joined)
}

@Composable
private fun Header(report: GroupReport, yours: Boolean, note: String?) {
    val (name, sample) = splitSample(report.group.title)
    val key = "d:${report.group.id}:${report.verdict}"
    ZigzagCard {
        DetailTag(report.group.id, yours)
        RowIdentity(name, sample, report, note, key)
        if (note != null) {
            Text(note, style = GroupsStyle.bodyStyle())
        } else {
            GradedHeader(report, key)
            if (report.calls.isNotEmpty()) Text(postsReadLine(report), style = GroupsStyle.smallStyle())
        }
    }
}

@Composable
private fun GradedHeader(report: GroupReport, key: String) {
    val summary = report.summary
    HeroMoney(summary.invested, summary.back, key, 0)
    Text(callsLine(summary.n, summary.horizon, coveredSince(report.read)), style = GroupsStyle.smallStyle())
    FillBars(bragBars(summary.doubledCount, summary.upCount, summary.n, summary.horizon), key, 0)
    Text("Verdict by No Cap", style = GroupsStyle.smallStyle(), color = NoCapColors.text3)
    val rule = report.rule
    if (!rule.isNullOrBlank()) RuleRow(report.group.id, rule)
    if (report.capped) CappedNote(report)
}

@Composable
private fun CappedNote(report: GroupReport) {
    Text(
        "Showing ${report.calls.size} of ${report.totalBeforeCap} calls, spread over time.",
        style = GroupsStyle.smallStyle(),
    )
}

@Composable
private fun RuleRow(groupId: Long, rule: String) {
    var open by rememberSaveable(groupId) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch).clickable { open = !open },
        verticalArrangement = Arrangement.Center,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("How this group picks calls", style = GroupsStyle.nameStyle(), modifier = Modifier.weight(1f))
            Text(if (open) "▴" else "▾", style = GroupsStyle.nameStyle())
        }
        if (open) Text(rule, style = GroupsStyle.smallStyle())
    }
}

@Composable
private fun RowIdentity(name: String, sample: Boolean, report: GroupReport, note: String?, key: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CapAvatar(initials(report.group.title), if (note == null) report.verdict else null, key, 0)
        Column(Modifier.weight(1f)) {
            Text(name.uppercase(), style = NoCapType.heading, maxLines = 2)
            if (sample) Text("(sample)", style = GroupsStyle.smallStyle())
        }
        if (note == null) VerdictStamp(report.verdict, key, 0, large = true)
    }
}

@Composable
private fun CallRow(call: CallReport, onClick: () -> Unit) {
    LoudCard(modifier = Modifier.clickable(onClick = onClick)) {
        Column(Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch), verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight)) {
            Text(rowSymbol(call), style = NoCapType.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
            rowName(call)?.let { Text(it, style = GroupsStyle.smallStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Text("Posted ${GroupsStyle.time(call.postedAt)}", style = GroupsStyle.smallStyle())
            CallValues(call)
        }
    }
}

private fun rowSymbol(call: CallReport): String = shownCoinName(call.symbol) ?: shortMint(call.mint)

private fun rowName(call: CallReport): String? {
    val name = shownCoinName(call.name) ?: return null
    val symbol = shownCoinName(call.symbol) ?: return name
    return name.takeIf { !it.equals(symbol, ignoreCase = true) }
}

@Composable
private fun CallValues(call: CallReport) {
    when {
        call.failed -> Text("Prices unavailable", color = NoCapColors.redInk, style = GroupsStyle.bodyStyle())
        call.state == GradeState.NO_TRADES -> Text("no trade in the first hour", style = GroupsStyle.bodyStyle())
        call.state == GradeState.UNKNOWN -> Text("No price history", style = GroupsStyle.bodyStyle())
        else -> HorizonChips(call)
    }
}

@Composable
private fun HorizonChips(call: CallReport) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizonChip("1h", call.h1)
        HorizonChip("1d", call.d1)
        HorizonChip("7d", call.d7)
    }
    call.peakValue?.let { Text("Peaked at ${GroupsStyle.dollars(it)}", style = GroupsStyle.smallStyle()) }
}

@Composable
private fun HorizonChip(label: String, grade: HorizonGrade) {
    val shown = grade.value?.takeIf { grade.state == GradeState.GRADED && it.isFinite() }
    val ink = when {
        shown == null -> NoCapColors.text3
        shown > STAKE -> NoCapColors.gain
        shown < STAKE -> NoCapColors.loss
        else -> NoCapColors.text2
    }
    val bg = when {
        shown == null || shown == STAKE -> NoCapColors.surface2
        shown > STAKE -> NoCapColors.gainBg
        else -> NoCapColors.lossBg
    }
    Text(
        chipLabel(label, grade, shown),
        style = NoCapType.chip.copy(fontSize = 11.sp, color = ink),
        maxLines = 1,
        modifier = Modifier
            .background(bg, RoundedCornerShape(NoCapDimens.chipRadius))
            .border(NoCapDimens.borderIn, NoCapColors.ink, RoundedCornerShape(NoCapDimens.chipRadius))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

private fun chipLabel(label: String, grade: HorizonGrade, shown: Double?): String {
    if (shown != null) return "$label ${GroupsStyle.dollars(shown)}"
    val pending = when (grade.state) {
        GradeState.TOO_NEW -> "not yet"
        GradeState.NO_TRADES -> "no trades"
        else -> "no price"
    }
    return "$label $pending"
}
