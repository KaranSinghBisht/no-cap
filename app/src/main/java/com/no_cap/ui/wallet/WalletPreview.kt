package com.no_cap.ui.wallet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.Verdict
import com.no_cap.core.wallet.CostReport
import com.no_cap.core.wallet.GroupCost
import com.no_cap.core.wallet.Position
import com.no_cap.core.wallet.Skips
import com.no_cap.core.wallet.Totals
import com.no_cap.core.wallet.YouGradedSummary
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapTheme
import com.no_cap.ui.theme.NoCapType
import java.time.Instant

/** Layout check for a graded wallet. The numbers are the design example, not a real wallet. */
@Preview(name = "You, graded", widthDp = 360, heightDp = 1400)
@Composable
private fun YouGradedFilledPreview() {
    NoCapTheme {
        Column(Modifier.fillMaxSize().background(NoCapColors.ground)) {
            Text(
                "YOU, GRADED",
                style = NoCapType.heading.copy(color = NoCapColors.onGround),
                modifier = Modifier.padding(horizontal = NoCapDimens.screenPad, vertical = 8.dp),
            )
            YouGradedScreen(sampleYou(), {}, {}, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/** Layout check for a wallet that bought after a group's call. */
@Preview(name = "What following them cost you", widthDp = 360, heightDp = 720)
@Composable
private fun FollowingCostFilledPreview() {
    NoCapTheme {
        Column(
            Modifier
                .fillMaxSize()
                .background(NoCapColors.ground)
                .verticalScroll(rememberScrollState())
                .padding(NoCapDimens.screenPad),
        ) {
            FollowingCostSection(sampleFollowing())
        }
    }
}

private fun sampleYou(): YouGradedUi = YouGradedUi(
    phase = YouPhase.Ready(
        address = "SampleWallet",
        outcome = GradeOutcome.Done(
            summary = YouGradedSummary(
                n = 23,
                invested = 230.0,
                back = 171.0,
                typical = 7.0,
                typicalRandom = 6.6,
                verdict = Verdict.MID,
                horizon = Horizon.D1,
            ),
            rows = samplePicks(),
            failed = 0,
            truncated = false,
        ),
    ),
    followingCost = sampleFollowing(),
)

private fun sampleFollowing(): FollowingCostUi.Ready {
    val position = Position(
        mint = "glorpmint",
        groupId = 1L,
        bought = 120.0,
        sold = 64.0,
        left = 9.0,
        leftUnknown = false,
        sharedCredit = false,
    )
    val group = GroupCost(1L, positions = 1, bought = 120.0, sold = 64.0, left = 9.0, result = -47.0, sharedCredit = 0)
    val totals = Totals(positions = 1, bought = 120.0, sold = 64.0, left = 9.0, result = -47.0, sharedCredit = 0)
    val report = CostReport(listOf(position), listOf(group), totals, Skips(alreadyHeld = 0, transferred = 0))
    return FollowingCostUi.Ready(FollowingCostModel(report, mapOf(1L to "Early Birds"), mapOf("glorpmint" to "GLORP")))
}

private fun samplePicks(): List<PickRow> = listOf(
    pick("ZEC", "2026-11-23T16:00:00Z", 8.42),
    pick("GLORP", "2026-11-24T16:00:00Z", 14.60),
    pick("SNEK2", "2026-11-26T16:00:00Z", 3.10),
    pick("BONKA", "2026-11-29T16:00:00Z", 9.85),
)

private fun pick(symbol: String, at: String, day: Double): PickRow = PickRow(
    mint = symbol.lowercase(),
    symbol = symbol,
    at = Instant.parse(at),
    grade = GradeResult(
        state = GradeState.GRADED,
        entryPrice = 1.0,
        horizons = mapOf(
            Horizon.H1 to shown(day),
            Horizon.D1 to shown(day),
            Horizon.D7 to shown(day),
        ),
    ),
)

private fun shown(value: Double) = HorizonGrade(GradeState.GRADED, paper = value, value = value)
