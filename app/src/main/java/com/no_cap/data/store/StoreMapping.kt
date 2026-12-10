package com.no_cap.data.store

import com.no_cap.core.calls.CallStats
import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.data.api.ResolvedToken
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.grading.HostCount
import com.no_cap.grading.ReadFacts
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.ReadStop
import java.time.Instant

internal fun GradeResult.toFile(fetchedAt: Instant) = GradeFile(
    state = state.name,
    entryPrice = entryPrice,
    entryAt = entryAt,
    horizons = Horizon.entries.associate { horizon ->
        horizon.name to (horizons[horizon] ?: HorizonGrade(GradeState.UNKNOWN)).toFile()
    },
    peakValue = peakValue,
    peakAt = peakAt,
    fetchedAt = fetchedAt.toEpochMilli(),
)

internal fun GradeFile.toGrade() = GradeResult(
    state = enumNamed(state),
    entryPrice = entryPrice,
    entryAt = entryAt,
    horizons = Horizon.entries.associateWith { horizon ->
        horizons[horizon.name]?.toGrade() ?: HorizonGrade(GradeState.UNKNOWN)
    },
    peakValue = peakValue,
    peakAt = peakAt,
)

internal fun ResolvedToken.toFile(address: String, fetchedAt: Instant) = TokenFile(
    address = address,
    kind = resolved.kind.name,
    mint = resolved.mint,
    symbol = symbol,
    name = name,
    logoUrl = logoUrl,
    liquidityUsd = liquidityUsd,
    createdAt = createdAt?.toEpochMilli(),
    fetchedAt = fetchedAt.toEpochMilli(),
)

internal fun TokenFile.toToken() = ResolvedToken(
    address = address,
    resolved = Resolved(enumNamed(kind), mint),
    symbol = symbol,
    name = name,
    logoUrl = logoUrl,
    liquidityUsd = liquidityUsd,
    createdAt = createdAt?.let(Instant::ofEpochMilli),
)

internal fun GroupReport.toFile(savedAt: Instant) = ReportFile(
    groupId = group.id,
    title = group.title,
    isChannel = group.isChannel,
    memberCount = group.memberCount,
    rule = rule,
    verdict = verdict.name,
    summary = summary.toFile(),
    headline = headline,
    braggingCheck = braggingCheck,
    lists = stats.lists,
    warnings = stats.warnings,
    tickerOnly = stats.tickerOnly,
    unknown = stats.unknown,
    capped = capped,
    totalBeforeCap = totalBeforeCap,
    calls = calls.map { it.toFile() },
    postsRead = read.posts,
    postsWithAddress = read.postsWithAddress,
    distinctAddresses = read.distinctAddresses,
    resolvedCoins = read.resolvedCoins,
    unknownOrQuote = read.unknownOrQuote,
    hosts = read.hosts.map { HostCountFile(it.host, it.count) },
    newestMessageAt = read.newestAt?.toEpochMilli(),
    messagesSeen = read.messagesSeen,
    readStop = read.stop?.name,
    oldestMessageAt = read.oldestAt?.toEpochMilli(),
    botFeed = read.botFeed,
    ignoredBotPosts = read.ignoredBotPosts,
    username = group.username,
    lastPostAt = group.lastPostAt?.toEpochMilli(),
    savedAt = savedAt.toEpochMilli(),
)

internal fun ReportFile.toReport() = GroupReport(
    group = GroupInfo(
        groupId,
        title,
        isChannel,
        memberCount,
        lastPostAt = lastPostAt?.let(Instant::ofEpochMilli),
        username = username,
    ),
    rule = rule,
    verdict = enumNamed(verdict),
    summary = summary.toSummary(),
    headline = headline,
    braggingCheck = braggingCheck,
    stats = CallStats(lists, warnings, tickerOnly, unknown),
    capped = capped,
    totalBeforeCap = totalBeforeCap,
    calls = calls.map { it.toCall() },
    read = ReadFacts(
        posts = postsRead,
        postsWithAddress = postsWithAddress,
        distinctAddresses = distinctAddresses,
        resolvedCoins = resolvedCoins,
        unknownOrQuote = unknownOrQuote,
        hosts = hosts.map { HostCount(it.host, it.count) },
        newestAt = newestMessageAt?.let(Instant::ofEpochMilli),
        messagesSeen = messagesSeen,
        stop = readStop?.let { enumNamed<ReadStop>(it) },
        oldestAt = oldestMessageAt?.let(Instant::ofEpochMilli),
        botFeed = botFeed,
        ignoredBotPosts = ignoredBotPosts,
    ),
)

private fun GroupSummary.toFile() = SummaryFile(
    n, invested, back, median, best, worst, upCount, doubledCount, horizon.name,
)

private fun SummaryFile.toSummary() = GroupSummary(
    n, invested, back, median, best, worst, upCount, doubledCount, enumNamed(horizon),
)

private fun CallReport.toFile() = CallFile(
    mint = mint,
    symbol = symbol,
    name = name,
    logoUrl = logoUrl,
    postedAt = postedAt.toEpochMilli(),
    state = state.name,
    entryPrice = entryPrice,
    h1 = h1.toFile(),
    d1 = d1.toFile(),
    d7 = d7.toFile(),
    peakValue = peakValue,
    failed = failed,
)

private fun CallFile.toCall() = CallReport(
    mint = mint,
    symbol = symbol,
    name = name,
    logoUrl = logoUrl,
    postedAt = Instant.ofEpochMilli(postedAt),
    state = enumNamed(state),
    entryPrice = entryPrice,
    h1 = h1.toGrade(),
    d1 = d1.toGrade(),
    d7 = d7.toGrade(),
    peakValue = peakValue,
    failed = failed,
)

private fun HorizonGrade.toFile() = HorizonFile(state.name, paper, value, dead)

private fun HorizonFile.toGrade() = HorizonGrade(enumNamed(state), paper, value, dead)

internal fun StoredReceipt.toFile() = ReceiptFile(
    kind = kind,
    groupId = groupId,
    signature = signature,
    cluster = cluster,
    explorerUrl = explorerUrl,
    memo = memo,
    stampedAt = stampedAt.toEpochMilli(),
    calls = calls,
    inUsd = inUsd,
    outUsd = outUsd,
)

internal fun ReceiptFile.toStored() = StoredReceipt(
    kind = kind,
    groupId = groupId,
    signature = signature,
    cluster = cluster,
    explorerUrl = explorerUrl,
    memo = memo,
    stampedAt = Instant.ofEpochMilli(stampedAt),
    calls = calls,
    inUsd = inUsd,
    outUsd = outUsd,
)

private inline fun <reified T : Enum<T>> enumNamed(name: String): T =
    try {
        enumValueOf<T>(name)
    } catch (e: IllegalArgumentException) {
        throw StoreFormatException(e)
    }
