package com.no_cap.grading

import com.no_cap.core.calls.Call
import com.no_cap.core.calls.CallBuilder
import com.no_cap.core.calls.CallsResult
import com.no_cap.core.extract.Extractor
import com.no_cap.core.extract.Post
import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Grader
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.GradedCall
import com.no_cap.core.verdict.Verdicts
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.ResolvedToken
import com.no_cap.data.store.NoCacheFiles
import com.no_cap.data.store.NoCapStore
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.MessageSource
import com.no_cap.telegram.RawPost
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger

private const val HISTORY_DAYS = 90L
private const val PARALLEL_CALLS = 4

/** One call after grading; [grade] is null when its candles could not be fetched. */
private class Graded(val call: Call, val info: ResolvedToken?, val grade: GradeResult?)

/** posts -> calls -> grades -> verdict for one group. Network failures on one call mark that call only. */
class GradingPipeline(
    private val api: NoCapApi,
    private val baseline: Baseline,
    private val store: NoCapStore = NoCapStore(NoCacheFiles),
    private val now: () -> Instant = Instant::now,
) {
    fun run(source: MessageSource, group: GroupInfo, rule: String?): Flow<GradingEvent> = channelFlow {
        val since = now().minus(Duration.ofDays(HISTORY_DAYS))
        val posts = source.history(group.id, since, null).toList().map(::toPost)
        val tokens = resolveTokens(addressesIn(posts))
        val built = CallBuilder.build(posts, tokens.mapValues { it.value.resolved })
        val byMint = tokens.values.filter { it.resolved.mint != null }.associateBy { it.resolved.mint!! }
        send(GradingEvent.Progress(0, built.calls.size))
        val graded = gradeAll(built.calls, byMint)
        send(GradingEvent.Finished(report(group, rule, built, graded)))
    }

    private fun addressesIn(posts: List<Post>): List<String> =
        posts.flatMap { p -> Extractor.extract(p).candidates.map { it.address } }.distinct()

    private suspend fun resolveTokens(addresses: List<String>): Map<String, ResolvedToken> {
        val found = LinkedHashMap<String, ResolvedToken>()
        val missing = ArrayList<String>()
        val atCheck = now()
        for (address in addresses) {
            val cached = store.token(address, atCheck)
            if (cached != null) found[address] = cached else missing += address
        }
        if (missing.isEmpty()) return found
        val fetched = api.resolve(missing)
        val fetchedAt = now()
        for ((address, token) in fetched) {
            store.saveToken(address, token, fetchedAt)
            found[address] = token
        }
        return found
    }

    private suspend fun ProducerScope<GradingEvent>.gradeAll(calls: List<Call>, byMint: Map<String, ResolvedToken>): List<Graded> {
        val gate = Semaphore(PARALLEL_CALLS)
        val done = AtomicInteger()
        return coroutineScope {
            calls.map { call ->
                async {
                    val graded = gate.withPermit { gradeOne(call, byMint[call.mint]) }
                    send(GradingEvent.Progress(done.incrementAndGet(), calls.size))
                    graded
                }
            }.awaitAll()
        }
    }

    private suspend fun gradeOne(call: Call, info: ResolvedToken?): Graded {
        val minute = call.postedAt.epochSecond / 60
        val cached = store.grade(call.mint, minute, now())
        if (cached != null) return Graded(call, info, cached)
        return fetchGrade(call, info, minute)
    }

    private suspend fun fetchGrade(call: Call, info: ResolvedToken?, minute: Long): Graded =
        try {
            val grade = Grader.grade(api.candles(call.mint, minute), info?.liquidityUsd, minute)
            store.saveGrade(call.mint, minute, grade, now())
            Graded(call, info, grade)
        } catch (_: ApiError) {
            Graded(call, info, null)
        }

    private fun report(group: GroupInfo, rule: String?, built: CallsResult, graded: List<Graded>): GroupReport {
        val forVerdict = graded.mapNotNull { g ->
            g.grade?.let { GradedCall(it, g.info?.createdAt?.let { c -> Duration.between(c, g.call.postedAt).coerceAtLeast(Duration.ZERO) }) }
        }
        val verdict = Verdicts.judge(forVerdict, baseline, Horizon.D1)
        return GroupReport(
            group = group, rule = rule, verdict = verdict.verdict, summary = verdict.summary,
            headline = verdict.headline(), braggingCheck = verdict.braggingCheck(),
            stats = built.stats, capped = built.capped, totalBeforeCap = built.totalBeforeCap,
            calls = graded.map(::callReport),
        )
    }

    private fun callReport(g: Graded): CallReport {
        val grade = g.grade
        val none = HorizonGrade(GradeState.UNKNOWN)
        fun at(h: Horizon) = grade?.horizons?.get(h) ?: none
        return CallReport(
            mint = g.call.mint, symbol = g.info?.symbol, name = g.info?.name, logoUrl = g.info?.logoUrl,
            postedAt = g.call.postedAt, state = grade?.state ?: GradeState.UNKNOWN, entryPrice = grade?.entryPrice,
            h1 = at(Horizon.H1), d1 = at(Horizon.D1), d7 = at(Horizon.D7), peakValue = grade?.peakValue,
            failed = grade == null,
        )
    }

    private fun toPost(r: RawPost) = Post(r.groupId, r.messageId, r.postedAt, r.editedAt, r.text, r.links, r.codeSpans)
}
