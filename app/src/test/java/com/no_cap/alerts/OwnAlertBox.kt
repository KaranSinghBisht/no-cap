package com.no_cap.alerts

import com.no_cap.core.calls.CallStats
import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.CandleSet
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.ResolvedToken
import com.no_cap.data.api.SampleLive
import com.no_cap.data.store.NoCapStore
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.grading.ReadFacts
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.MessageSource
import com.no_cap.telegram.RawPost
import com.no_cap.telegram.SourceState
import com.no_cap.telegram.tdlib.TdException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import java.time.Instant

/** In-memory posts, store, and resolve client for own-group alert tests. Every post is written here. */
internal class OwnAlertBox {
    var now: Instant = Instant.parse("2026-06-01T00:00:00Z")
    val store: NoCapStore = NoCapStore.memory()
    val posts = FakePosts()
    val batches = ArrayList<Int>()
    var failAddress: String? = null
    var kind: ResolvedKind = ResolvedKind.TOKEN

    private val api = object : NoCapApi {
        override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> {
            val blocked = failAddress
            if (blocked != null && blocked in addresses) throw ApiError.Offline()
            batches += addresses.size
            return addresses.associateWith { token(it, kind) }
        }

        override suspend fun candles(mint: String, postMinute: Long): CandleSet = error("unused")

        override suspend fun sampleLive(): SampleLive = error("unused")
    }

    fun source(vararg picks: AlertPick) = OwnGroupsAlertSource(posts, api, store, picks.toList()) { now }

    fun post(groupId: Long, mint: String, at: Instant, messageId: Long, fromBot: Boolean = false) = RawPost(
        groupId = groupId,
        messageId = messageId,
        postedAt = at,
        editedAt = null,
        text = mint,
        links = emptyList(),
        codeSpans = emptyList(),
        fromBot = fromBot,
    )

    fun listPost(groupId: Long, mints: List<String>, at: Instant, messageId: Long) = RawPost(
        groupId = groupId,
        messageId = messageId,
        postedAt = at,
        editedAt = null,
        text = mints.joinToString(" "),
        links = emptyList(),
        codeSpans = emptyList(),
        fromBot = false,
    )
}

internal class FakePosts : MessageSource {
    val items = ArrayList<RawPost>()
    val reads = ArrayList<Long>()
    var lastLimit: Int = -1
    var fail: Long? = null
    override val state: StateFlow<SourceState> = MutableStateFlow(SourceState.Ready)

    override suspend fun groups(): List<GroupInfo> = emptyList()

    override fun history(groupId: Long, since: Instant, resumeFrom: Long?): Flow<RawPost> = emptyFlow()

    override fun historySince(groupId: Long, since: Instant, maxMessages: Int): Flow<RawPost> = flow {
        reads += groupId
        lastLimit = maxMessages
        if (fail == groupId) throw TdException(429, "Too Many Requests: retry after 2")
        val kept = items.filter { it.groupId == groupId && !it.postedAt.isBefore(since) }
            .sortedWith(compareByDescending<RawPost> { it.postedAt }.thenByDescending { it.messageId })
            .take(maxMessages)
        kept.forEach { emit(it) }
    }

    override fun live(groupIds: Set<Long>): Flow<RawPost> = emptyFlow()

    override suspend fun disconnect() = Unit
}

internal fun storedCall(mint: String, at: Instant) = CallReport(
    mint = mint,
    symbol = "T",
    name = "Coin",
    logoUrl = null,
    postedAt = at,
    state = GradeState.TOO_NEW,
    entryPrice = null,
    h1 = HorizonGrade(GradeState.TOO_NEW),
    d1 = HorizonGrade(GradeState.TOO_NEW),
    d7 = HorizonGrade(GradeState.TOO_NEW),
    peakValue = null,
)

internal fun groupReport(
    id: Long,
    calls: List<CallReport> = emptyList(),
    botFeed: Boolean = false,
    horizon: Horizon = Horizon.D1,
    back: Double = 0.0,
    n: Int = 0,
) = GroupReport(
    group = GroupInfo(id, "Signal calls", false, null),
    rule = null,
    verdict = Verdict.CAP,
    summary = GroupSummary(n, 10.0 * n, back, 0.0, 0.0, 0.0, 0, 0, horizon),
    headline = "h",
    braggingCheck = "b",
    stats = CallStats(0, 0, 0, 0),
    capped = false,
    totalBeforeCap = n,
    calls = calls,
    read = ReadFacts(0, 0, 0, 0, 0, emptyList(), botFeed = botFeed),
)

private fun token(address: String, kind: ResolvedKind) = ResolvedToken(
    address = address,
    resolved = Resolved(kind, if (kind == ResolvedKind.QUOTE) null else address),
    symbol = "WEIRD",
    name = "Weird",
    logoUrl = null,
    liquidityUsd = null,
    createdAt = null,
)

internal val ALERT_MINTS = listOf(
    "G5UtW8NyJEBraDGACruWsVvC2Hiv61cn3PT8Xnb1kkX",
    "HxehLPhrk8e93kZx4sW3u5MZnSdv9N4vo2FUTYH7W3oR",
    "Bapx7eN9wZVmKxcjWompneMDS5rCELBJkEd8dCnaojJ7",
    "4eyyLEujRBjGJLQcmqJ4287W2cFzhdCTVC4po5MxDYR2",
    "FLimMAc9h535g7brHF1g5UVYFddYKoM5MewpbngcfkC7",
    "6Mrj7MhWw37TbGZW4988Nd62hrtNeYgCZdrGRoAoLGJw",
    "hzKEN8pNySZwRHTjVhaA4tEeJNuWwuEzA38qqrhohDz",
    "GHVT5aEeLzZ11eS6PWbtznkLmbqC4CH7ecXtoxk27pex",
    "F7eagjPLPFgKbTKF6kuvwwSMSoJCnnTPJd3qtKcRCHXg",
    "GuU6WZmGyn7DCHJh7so9WaWqB6ymGuJ45VHFW3wUrjqC",
    "4xFVnb6etHFjnes3NQFr1zZny2pLJXeEJ4BZL373WwKy",
    "JBHfxzp2CYGGwjug7CACXnK8LGX3JdfHS4fZ6HgwxSUw",
    "6ehtMhqDCnzFoC4G6G4VotG2yG6STng7aA9jXqE2su2R",
    "Bsn97M6FLESp8CjEb5q1S2vKTk14vKyKo6M91VwMfPPN",
    "AYCPkMsLx9L4YwPsWd5kGxMe8NZMMF4gMvs71nkrCbjd",
)
