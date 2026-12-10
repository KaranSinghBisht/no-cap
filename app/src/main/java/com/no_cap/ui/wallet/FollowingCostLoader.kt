package com.no_cap.ui.wallet

import com.no_cap.core.wallet.CostMatcher
import com.no_cap.core.wallet.CostReport
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.auth.AuthApi
import com.no_cap.data.store.NoCapStore
import com.no_cap.grading.GroupReport
import java.time.Instant

const val NO_FOLLOWING_MATCH_MESSAGE =
    "None of your buys came within an hour after a call from these groups."

private const val WINDOW_SECONDS = 90L * 24 * 60 * 60

sealed interface FollowingCostOutcome {
    data class Done(
        val report: CostReport,
        val groupTitles: Map<Long, String>,
        val mintSymbols: Map<String, String?>,
    ) : FollowingCostOutcome
}

/**
 * Matches the signed-in wallet's trades to calls from cached group reports and values what's left.
 */
class FollowingCostLoader(
    private val auth: AuthApi,
    private val api: NoCapApi,
    private val store: NoCapStore,
    private val groupIds: List<Long>,
    private val now: () -> Instant = Instant::now,
) {
    suspend fun run(token: String): FollowingCostOutcome {
        val to = now().epochSecond
        val page = auth.trades(token, to - WINDOW_SECONDS, to)
        val reports = groupIds.mapNotNull { store.report(it)?.report }
        val calls = callsFromReports(reports)
        val mints = page.trades.map { it.mint }.distinct()
        val prices = if (mints.isEmpty()) emptyMap() else fetchPrices(mints)
        val report = CostMatcher.match(page.trades, calls) { mint, tokens ->
            val quote = prices[mint]
            FollowingCostValue.holdingUsd(tokens, quote?.priceUsd, quote?.liquidityUsd)
        }
        return FollowingCostOutcome.Done(
            report = report,
            groupTitles = reports.associate { it.group.id to it.group.title },
            mintSymbols = symbolLookup(reports),
        )
    }

    private suspend fun fetchPrices(mints: List<String>) = try {
        api.prices(mints)
    } catch (e: ApiError) {
        if (e is ApiError.Unauthorized) throw e
        emptyMap()
    }

    private fun symbolLookup(reports: List<GroupReport>): Map<String, String?> {
        val out = LinkedHashMap<String, String?>()
        for (report in reports) {
            for (call in report.calls) {
                if (call.symbol != null) out.putIfAbsent(call.mint, call.symbol)
            }
        }
        return out
    }
}