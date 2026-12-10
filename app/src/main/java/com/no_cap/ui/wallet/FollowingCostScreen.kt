package com.no_cap.ui.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.no_cap.core.wallet.CostReport
import com.no_cap.core.wallet.GroupCost
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.groups.AttributionFooter
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapType

const val FOLLOWING_COST_TITLE = "What following them cost you"

sealed interface FollowingCostUi {
    data object Idle : FollowingCostUi
    data object Loading : FollowingCostUi
    data class Ready(val model: FollowingCostModel) : FollowingCostUi
}

data class FollowingCostModel(
    val report: CostReport,
    val groupTitles: Map<Long, String>,
    val mintSymbols: Map<String, String?>,
)

@Composable
fun FollowingCostSection(ui: FollowingCostUi, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(top = WalletStyle.gap), verticalArrangement = Arrangement.spacedBy(WalletStyle.gap)) {
        Text(FOLLOWING_COST_TITLE, style = NoCapType.heading.copy(color = NoCapColors.onGround))
        when (ui) {
            FollowingCostUi.Idle -> Unit
            FollowingCostUi.Loading -> LoudCard {
                Text("Loading your trades and group calls", style = WalletStyle.bodyStyle())
                CircularProgressIndicator(color = NoCapColors.ink)
            }
            is FollowingCostUi.Ready -> FollowingCostBody(ui.model)
        }
    }
}

@Composable
private fun FollowingCostBody(model: FollowingCostModel) {
    val report = model.report
    if (report.positions.isEmpty()) {
        LoudCard { Text(NO_FOLLOWING_MATCH_MESSAGE, style = WalletStyle.bodyStyle()) }
    } else {
        LoudCard { Text("You bought after they posted in these groups.", style = WalletStyle.bodyStyle()) }
        report.groups.forEach { group -> GroupCostCard(group, model) }
        TotalsCard(report)
    }
    val skips = skipsLine(report)
    val shared = sharedCreditLine(report)
    if (skips != null || shared != null) {
        LoudCard {
            skips?.let { Text(it, style = WalletStyle.smallStyle()) }
            shared?.let { Text(it, style = WalletStyle.smallStyle()) }
        }
    }
    if (report.positions.isNotEmpty()) AttributionFooter()
}

@Composable
private fun GroupCostCard(group: GroupCost, model: FollowingCostModel) {
    val title = model.groupTitles[group.groupId] ?: "Group ${group.groupId}"
    LoudCard {
        Text(title, style = WalletStyle.nameStyle())
        Text("${group.positions} positions", style = WalletStyle.smallStyle())
        Text("Bought ${GroupsStyle.dollars(group.bought)}", style = WalletStyle.bodyStyle())
        Text("Sold ${GroupsStyle.dollars(group.sold)}", style = WalletStyle.bodyStyle())
        Text("Left ${leftText(group, model.report)}", style = WalletStyle.bodyStyle())
        Text("Result ${GroupsStyle.dollars(group.result)}", color = resultColor(group.result), style = WalletStyle.nameStyle())
    }
}

@Composable
private fun TotalsCard(report: CostReport) {
    LoudCard {
        Text("All groups", style = WalletStyle.nameStyle())
        Text("${report.totals.positions} positions", style = WalletStyle.smallStyle())
        Text("Bought ${GroupsStyle.dollars(report.totals.bought)}", style = WalletStyle.bodyStyle())
        Text("Sold ${GroupsStyle.dollars(report.totals.sold)}", style = WalletStyle.bodyStyle())
        Text("Left ${totalsLeftText(report)}", style = WalletStyle.bodyStyle())
        Text("Result ${GroupsStyle.dollars(report.totals.result)}", color = resultColor(report.totals.result), style = WalletStyle.nameStyle())
    }
}

private fun leftText(group: GroupCost, report: CostReport): String {
  val positions = report.positions.filter { it.groupId == group.groupId }
  if (positions.any { it.leftUnknown }) return "value unknown"
  return GroupsStyle.dollars(group.left)
}

private fun totalsLeftText(report: CostReport): String {
    if (report.positions.any { it.leftUnknown }) return "value unknown"
    return GroupsStyle.dollars(report.totals.left)
}

private fun resultColor(result: Double): Color = when {
    result > 0.0 -> NoCapColors.greenInk
    result < 0.0 -> NoCapColors.redInk
    else -> NoCapColors.ink
}

private fun skipsLine(report: CostReport): String? {
    val parts = mutableListOf<String>()
    if (report.skips.alreadyHeld > 0) parts += "already held: ${report.skips.alreadyHeld}"
    if (report.skips.transferred > 0) parts += "came by transfer: ${report.skips.transferred}"
    if (parts.isEmpty()) return null
    return parts.joinToString(", ")
}

private fun sharedCreditLine(report: CostReport): String? {
    if (report.totals.sharedCredit == 0) return null
    return "Some buys matched more than one group at once; credit went to the latest call."
}