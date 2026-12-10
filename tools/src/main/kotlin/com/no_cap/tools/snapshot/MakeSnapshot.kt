package com.no_cap.tools.snapshot

import com.no_cap.tools.Args
import com.no_cap.tools.sample.SampleFile
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import kotlinx.coroutines.runBlocking

private const val DEFAULT_BASE = "https://no-cap-server.vercel.app"

fun main(rawArgs: Array<String>) {
    val args = Args(rawArgs)
    val groupsPath = Path.of(args.string("groups", "../app/src/main/assets/sample-groups.json"))
    val baselinePath = Path.of(args.string("baseline", "../app/src/main/assets/baseline.json"))
    val outPath = Path.of(args.string("out", "../app/src/main/assets/sample-snapshot.json"))
    val baseUrl = args.string("base-url", DEFAULT_BASE)
    val now = Instant.ofEpochSecond(args.long("now", System.currentTimeMillis() / 1000))
    val sampleJson = Json { ignoreUnknownKeys = true }
    val sample = sampleJson.decodeFromString<SampleFile>(Files.readString(groupsPath))
    val baseline = BaselineParser.parse(Files.readString(baselinePath))
    val api = HttpSnapshotApi(baseUrl)
    val reports = runBlocking {
        buildList {
            for (group in sample.groups) {
                System.err.println("Grading ${group.title} (${group.posts.size} posts)…")
                add(SnapshotBuilder.gradeGroup(group, api, baseline, now))
            }
        }
    }
    val file = SnapshotFile(generatedAt = now.epochSecond, reports = reports)
    val text = SnapshotStoreJson.encodeToString(SnapshotFile.serializer(), file)
    Files.createDirectories(outPath.parent)
    Files.writeString(outPath, text)
    reports.forEach(::printSummary)
    println("Wrote ${reports.size} reports to $outPath (${api.limiter.totalRequests} HTTP calls)")
}

private fun printSummary(report: ReportFile) {
    val s = report.summary
    println(
        "${report.title}: calls=${report.calls.size} invested=${s.invested.toLong()} back=${s.back.toLong()} " +
            "verdict=${report.verdict} doubled=${s.doubledCount} still_up=${s.upCount}",
    )
}
