package com.no_cap.tools.snapshot

import com.no_cap.core.calls.CallBuilder
import com.no_cap.core.extract.Post
import com.no_cap.core.grade.Grader
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.GradedCall
import com.no_cap.core.verdict.Verdicts
import com.no_cap.tools.sample.SampleGroup
import com.no_cap.tools.sample.SamplePost
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Duration
import java.time.Instant

private const val HISTORY_DAYS = 90L
private const val PARALLEL_CALLS = 4

object SnapshotBuilder {
    suspend fun gradeGroup(
        group: SampleGroup,
        api: SnapshotApi,
        baseline: Baseline,
        now: Instant,
    ): ReportFile {
        val rule = group.rule.ifBlank { null }
        val since = now.minus(Duration.ofDays(HISTORY_DAYS))
        val posts = group.posts
            .filter { it.postedAt >= since.epochSecond }
            .sortedWith(compareByDescending<SamplePost> { it.postedAt }.thenByDescending { it.messageId })
            .map { toPost(group.id, it) }
        val scan = scanPosts(posts)
        val tokens = resolveAll(scan.addresses, api)
        val built = CallBuilder.build(posts, tokens.mapValues { it.value.resolved })
        val byMint = tokens.values.filter { it.resolved.mint != null }.associateBy { it.resolved.mint!! }
        val graded = gradeCalls(built.calls, byMint, api)
        val read = scan.finish(tokens)
        val forVerdict = graded.mapNotNull { row ->
            row.grade?.let {
                GradedCall(
                    it,
                    row.info?.createdAt?.let { c -> Duration.between(c, row.call.postedAt).coerceAtLeast(Duration.ZERO) },
                )
            }
        }
        val verdict = Verdicts.judge(forVerdict, baseline, Verdicts.headlineHorizon(forVerdict))
        return buildReportFile(group, rule, built, graded, read, verdict, now)
    }

    private suspend fun resolveAll(addresses: List<String>, api: SnapshotApi): Map<String, ResolvedToken> {
        if (addresses.isEmpty()) return emptyMap()
        return api.resolve(addresses)
    }

    private suspend fun gradeCalls(
        calls: List<com.no_cap.core.calls.Call>,
        byMint: Map<String, ResolvedToken>,
        api: SnapshotApi,
    ): List<GradedCallRow> = coroutineScope {
        val gate = Semaphore(PARALLEL_CALLS)
        calls.map { call ->
            async {
                gate.withPermit { gradeOne(call, byMint[call.mint], api) }
            }
        }.awaitAll()
    }

    private suspend fun gradeOne(
        call: com.no_cap.core.calls.Call,
        info: ResolvedToken?,
        api: SnapshotApi,
    ): GradedCallRow {
        val minute = call.postedAt.epochSecond / 60
        val grade = try {
            Grader.grade(api.candles(call.mint, minute), info?.liquidityUsd, minute)
        } catch (_: SnapshotApiException) {
            null
        }
        return GradedCallRow(call, info, grade)
    }

    private fun toPost(groupId: Long, post: SamplePost) = Post(
        groupId,
        post.messageId.toLong(),
        Instant.ofEpochSecond(post.postedAt),
        null,
        post.text,
        post.links,
        post.codeSpans,
    )
}