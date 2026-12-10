package com.no_cap.ui.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.no_cap.grading.GradePhase
import com.no_cap.grading.GroupReport
import com.no_cap.ui.common.CapAvatar
import com.no_cap.ui.common.FillBars
import com.no_cap.ui.common.HeroMoney
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.ZigzagCard
import com.no_cap.ui.common.VerdictStamp
import com.no_cap.ui.common.motion.bragBars
import com.no_cap.ui.common.motion.callsLine
import com.no_cap.ui.common.motion.initials
import com.no_cap.ui.common.motion.splitSample
import com.no_cap.ui.telegram.botNote
import com.no_cap.ui.telegram.coveredSince
import com.no_cap.ui.telegram.ownGroupNote
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

@Composable
fun GroupCard(row: GroupRow, index: Int, onOpen: (Long) -> Unit, onRetry: (Long) -> Unit) {
    val done = row.status as? RowStatus.Done
    val note = if (row.yours && done != null) ownGroupNote(done.report) else null
    val open = if (done != null && note == null) Modifier.clickable { onOpen(row.group.id) } else Modifier
    val key = "g:${row.group.id}"
    ZigzagCard(modifier = open, enterKey = "in:${row.group.id}", delayMs = MotionDelay(index)) {
        Identity(row, done, note, key, index)
        when {
            note != null -> Text(note, style = GroupsStyle.bodyStyle())
            done != null -> Graded(done, "$key:${done.report.verdict}:${done.updatedAt.toEpochMilli()}", index)
            else -> Status(row, onRetry)
        }
    }
}

private fun MotionDelay(index: Int) = com.no_cap.ui.common.motion.MotionMath.staggerMs(index)

@Composable
private fun Identity(row: GroupRow, done: RowStatus.Done?, note: String?, key: String, index: Int) {
    val (name, sample) = splitSample(row.group.title)
    Row(horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap), verticalAlignment = Alignment.CenterVertically) {
        CapAvatar(
            initials = initials(row.group.title),
            verdict = if (done != null && note == null) done.report.verdict else null,
            motionKey = key,
            index = index,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight)) {
            val tag = membershipTag(row.yours, row.joined)
            if (tag != null) Text(tag, style = GroupsStyle.labelStyle())
            Text(name.uppercase(), style = NoCapType.heading, maxLines = 2)
            if (sample) Text("(sample)", style = GroupsStyle.smallStyle())
        }
        if (done != null && note == null) {
            VerdictStamp(done.report.verdict, "$key:${done.report.verdict}:${done.updatedAt.toEpochMilli()}", index)
        }
    }
}

@Composable
private fun Graded(done: RowStatus.Done, motionKey: String, index: Int) {
    val report = done.report
    val summary = report.summary
    HeroMoney(summary.invested, summary.back, motionKey, index)
    Text(callsLine(summary.n, summary.horizon, coveredSince(report.read)), style = GroupsStyle.smallStyle())
    botNote(report.read)?.let { Text(it, style = GroupsStyle.smallStyle()) }
    Text("BRAGGING CHECK", style = NoCapType.eyebrow)
    FillBars(bragBars(summary.doubledCount, summary.upCount, summary.n, summary.horizon), motionKey, index)
    if (report.failedCount > 0) {
        Text("${report.failedCount} calls couldn't be priced", style = GroupsStyle.smallStyle(), color = NoCapColors.redInk)
    }
    Text(GroupsStyle.updatedAgo(done.updatedAt), style = GroupsStyle.smallStyle())
    val rule = report.rule
    if (!rule.isNullOrBlank()) RuleRow(rule, report)
}

@Composable
private fun RuleRow(rule: String, report: GroupReport) {
    var open by rememberSaveable(report.group.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch).clickable { open = !open },
        verticalArrangement = Arrangement.Center,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("How this group picks calls", style = GroupsStyle.nameStyle(), modifier = Modifier.weight(1f))
            Text(if (open) "▴" else "▾", style = GroupsStyle.nameStyle())
        }
        if (open) {
            Column(Modifier.fillMaxWidth().background(NoCapColors.surface2, RoundedCornerShape(NoCapDimens.innerRadius)).padding(12.dp)) {
                Text(rule, style = GroupsStyle.smallStyle())
                Text(report.headline, style = GroupsStyle.smallStyle())
                Text(report.braggingCheck, style = GroupsStyle.smallStyle())
            }
        }
    }
}

@Composable
private fun Status(row: GroupRow, onRetry: (Long) -> Unit) {
    when (val s = row.status) {
        RowStatus.Waiting -> Text("Waiting to grade", style = GroupsStyle.bodyStyle())
        is RowStatus.Grading -> Progress(s)
        is RowStatus.Done -> Unit
        is RowStatus.Failed -> {
            Text(s.message, color = NoCapColors.redInk, style = GroupsStyle.bodyStyle())
            InkButton("Retry", onClick = { onRetry(row.group.id) }, filled = false)
        }
    }
}

@Composable
private fun Progress(s: RowStatus.Grading) {
    Text(gradingStatusLine(s.done, s.total, s.phase), style = GroupsStyle.bodyStyle())
    if (s.total > 0 && s.phase != GradePhase.WAITING) {
        LinearProgressIndicator(
            progress = { s.done.toFloat() / s.total },
            modifier = Modifier.fillMaxWidth(),
            color = NoCapColors.ink,
            trackColor = NoCapColors.rule,
        )
    } else {
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = NoCapColors.ink, trackColor = NoCapColors.rule)
    }
}
