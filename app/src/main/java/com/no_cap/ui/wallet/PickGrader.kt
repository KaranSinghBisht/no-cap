package com.no_cap.ui.wallet

import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.Grader
import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.wallet.GradedPick
import com.no_cap.core.wallet.Pick
import com.no_cap.core.wallet.Picks
import com.no_cap.core.wallet.WalletTrade
import com.no_cap.core.wallet.YouGraded
import com.no_cap.core.wallet.YouGradedSummary
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.ResolvedToken
import com.no_cap.data.auth.AuthApi
import com.no_cap.data.store.NoCapStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger

const val NO_BUYS_MESSAGE = "No buys in the last 90 days. The sample groups show how this works."

private const val PARALLEL = 4
private const val WINDOW_SECONDS = 90L * 24 * 60 * 60

/** One pick after grading. [grade] is null when its candles could not be fetched. */
data class PickRow(val mint: String, val symbol: String?, val at: Instant, val grade: GradeResult?)

sealed interface GradeOutcome {
    data class Empty(val message: String) : GradeOutcome
    data class Done(
        val summary: YouGradedSummary?,
        val rows: List<PickRow>,
        val failed: Int,
        val truncated: Boolean,
    ) : GradeOutcome
}

/** What a grade that threw [ApiError] should show. A 401 means the session is dead. */
sealed interface GradeProblem {
    data object SignInAgain : GradeProblem
    data class Message(val text: String) : GradeProblem
}

fun gradeProblem(e: ApiError): GradeProblem = when (e) {
    is ApiError.Unauthorized -> GradeProblem.SignInAgain
    is ApiError.Offline -> GradeProblem.Message("Server unreachable.")
    is ApiError.NotConfigured -> GradeProblem.Message("Server not configured.")
    is ApiError.RateLimited -> GradeProblem.Message("The server is busy, try again in a minute.")
    else -> GradeProblem.Message("Couldn't grade your picks.")
}

/**
 * Fetches 90 days of trades, turns them into picks, and grades each one like a call.
 * At most [PARALLEL] candle calls run at once. Grades go through [store].
 */
class PickGrader(
    private val auth: AuthApi,
    private val api: NoCapApi,
    private val store: NoCapStore,
    private val baseline: Baseline,
    private val now: () -> Instant = Instant::now,
) {
    suspend fun run(token: String, onProgress: (Int, Int) -> Unit): GradeOutcome {
        val to = now().epochSecond
        val page = auth.trades(token, to - WINDOW_SECONDS, to)
        return gradeTrades(page.trades, page.truncated, onProgress)
    }

    /** Grades trades the caller already loaded. The sample wallet uses this, on its own store. */
    suspend fun gradeTrades(
        trades: List<WalletTrade>,
        truncated: Boolean,
        onProgress: (Int, Int) -> Unit,
    ): GradeOutcome {
        val picks = Picks.fromTrades(trades)
        if (picks.isEmpty()) return GradeOutcome.Empty(NO_BUYS_MESSAGE)
        onProgress(0, picks.size)
        val tokens = resolve(picks.map { it.mint })
        val rows = gradeAll(picks, tokens, onProgress)
        return done(truncated, rows, tokens)
    }

    private suspend fun resolve(mints: List<String>): Map<String, ResolvedToken> {
        val at = now()
        val found = LinkedHashMap<String, ResolvedToken>()
        val missing = ArrayList<String>()
        for (mint in mints.distinct()) {
            val cached = store.token(mint, at)
            if (cached != null) found[mint] = cached else missing += mint
        }
        if (missing.isEmpty()) return found
        fetchTokens(missing).forEach { (address, token) -> found[address] = token }
        return found
    }

    private suspend fun fetchTokens(missing: List<String>): Map<String, ResolvedToken> {
        val fetched = api.resolve(missing)
        val at = now()
        for ((address, token) in fetched) store.saveToken(address, token, at)
        return fetched
    }

    private suspend fun gradeAll(
        picks: List<Pick>,
        tokens: Map<String, ResolvedToken>,
        onProgress: (Int, Int) -> Unit,
    ): List<PickRow> {
        val gate = Semaphore(PARALLEL)
        val done = AtomicInteger()
        return coroutineScope {
            picks.map { pick ->
                async {
                    val row = gate.withPermit { gradePick(pick, tokens[pick.mint]) }
                    onProgress(done.incrementAndGet(), picks.size)
                    row
                }
            }.awaitAll()
        }
    }

    private suspend fun gradePick(pick: Pick, info: ResolvedToken?): PickRow {
        val minute = pick.at.epochSecond / 60
        val cached = store.grade(pick.mint, minute, now())
        val grade = cached ?: fetchGrade(pick.mint, minute, info)
        return PickRow(pick.mint, info?.symbol, pick.at, grade)
    }

    private suspend fun fetchGrade(mint: String, minute: Long, info: ResolvedToken?): GradeResult? = try {
        val grade = Grader.grade(api.candles(mint, minute), info?.liquidityUsd, minute)
        store.saveGrade(mint, minute, grade, now())
        grade
    } catch (e: ApiError) {
        if (e is ApiError.Unauthorized) throw e
        null
    }

    private fun done(truncated: Boolean, rows: List<PickRow>, tokens: Map<String, ResolvedToken>): GradeOutcome {
        val graded = rows.mapNotNull { row ->
            val grade = row.grade ?: return@mapNotNull null
            GradedPick(Pick(row.mint, row.at), grade, tokens[row.mint]?.createdAt)
        }
        val summary = if (graded.isEmpty()) null else YouGraded.summarize(graded, baseline, Horizon.D1)
        return GradeOutcome.Done(summary, rows, rows.count { it.grade == null }, truncated)
    }
}
