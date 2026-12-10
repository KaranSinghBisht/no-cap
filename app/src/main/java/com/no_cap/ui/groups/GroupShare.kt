package com.no_cap.ui.groups

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.no_cap.core.verdict.Verdict
import com.no_cap.data.store.LocalStore
import com.no_cap.data.store.NoCapStore
import com.no_cap.data.store.StoredReceipt
import com.no_cap.grading.GroupReport
import com.no_cap.ui.common.motion.soldLater
import com.no_cap.ui.common.motion.splitSample
import com.no_cap.ui.share.ShareAction
import com.no_cap.ui.share.ShareCardData
import com.no_cap.ui.share.ShareReceipt
import com.no_cap.ui.wallet.WalletViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

private const val GROUP_KIND = "group"

/** The share button for a graded group. Shows nothing when there is no grade to share. */
@Composable
internal fun GroupShareAction(report: GroupReport, tag: String?, modifier: Modifier = Modifier) {
    if (!canShare(report) || LocalInspectionMode.current) return
    val context = LocalContext.current
    val store = remember(context) { NoCapStore(LocalStore.open(context.applicationContext)) }
    val wallet: WalletViewModel = viewModel()
    val you by wallet.ui.collectAsStateWithLifecycle()
    val latest by rememberUpdatedState(Triple(report, tag, you.seekerHolder))
    ShareAction(
        load = {
            val (now, label, holder) = latest
            shareData(now, label, store.receipt(GROUP_KIND, now.group.id), holder)
        },
        modifier = modifier,
    )
}

internal fun canShare(report: GroupReport): Boolean = report.summary.n > 0 && report.verdict != Verdict.TOO_FEW

/** The card's data, from the same numbers the group's page shows. A stamp is carried only if it matches them. */
internal fun shareData(
    report: GroupReport,
    tag: String?,
    receipt: StoredReceipt?,
    seekerHolder: Boolean,
    zone: ZoneId = ZoneId.systemDefault(),
): ShareCardData {
    val summary = report.summary
    val (name, sample) = splitSample(report.group.title)
    val invested = summary.invested.roundToLong()
    val back = summary.back.roundToLong()
    val stamp = receipt?.takeIf { it.sameNumbers(summary.n, invested, back) }
    return ShareCardData(
        title = name,
        tag = tag,
        sample = sample,
        verdict = report.verdict,
        calls = summary.n,
        investedUsd = invested.toInt(),
        backUsd = back.toInt(),
        horizonLabel = soldLater(summary.horizon),
        doubled = summary.doubledCount,
        stillUp = summary.upCount,
        period = sharePeriod(report.calls.map { it.postedAt }, zone),
        receipt = stamp?.let { ShareReceipt(it.signature, it.cluster, it.explorerUrl) },
        seekerHolder = seekerHolder,
    )
}

/** "Sep 11 to Dec 10, 2026", "Dec 28, 2026 to Jan 3, 2027", or one day when every call is from the same day. */
internal fun sharePeriod(times: List<Instant>, zone: ZoneId = ZoneId.systemDefault()): String {
    val first = times.minOrNull()?.atZone(zone)?.toLocalDate() ?: return ""
    val last = times.max().atZone(zone).toLocalDate()
    val full = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    val short = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    return when {
        first == last -> full.format(last)
        first.year == last.year -> "${short.format(first)} to ${full.format(last)}"
        else -> "${full.format(first)} to ${full.format(last)}"
    }
}
