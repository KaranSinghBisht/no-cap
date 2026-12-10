package com.no_cap.tools.snapshot

import org.junit.Assert.assertEquals
import org.junit.Test

/** Literal copied from the app's on-disk report shape (fields and nesting only). */
private const val SAMPLE_REPORT = """
{
  "groupId": -9001,
  "title": "Early Birds (sample)",
  "isChannel": false,
  "memberCount": null,
  "rule": "example rule",
  "verdict": "MID",
  "summary": {
    "n": 2,
    "invested": 20.0,
    "back": 15.0,
    "median": 7.5,
    "best": 10.0,
    "worst": 5.0,
    "upCount": 1,
    "doubledCount": 0,
    "horizon": "D1"
  },
  "headline": "head",
  "braggingCheck": "brag",
  "lists": 0,
  "warnings": 0,
  "tickerOnly": 0,
  "unknown": 0,
  "capped": false,
  "totalBeforeCap": 2,
  "calls": [
    {
      "mint": "Mint111",
      "symbol": "AA",
      "name": "A",
      "logoUrl": null,
      "postedAt": 1790016720000,
      "state": "GRADED",
      "entryPrice": 0.01,
      "h1": { "state": "GRADED", "paper": 10.0, "value": 9.0, "dead": false },
      "d1": { "state": "GRADED", "paper": 12.0, "value": 11.0, "dead": false },
      "d7": { "state": "GRADED", "paper": 8.0, "value": 7.0, "dead": true },
      "peakValue": 14.0,
      "failed": false
    }
  ],
  "postsRead": 5,
  "postsWithAddress": 5,
  "distinctAddresses": 3,
  "resolvedCoins": 2,
  "unknownOrQuote": 1,
  "hosts": [{ "host": "pump.fun", "count": 5 }],
  "savedAt": 1796840000000
}
"""

class StoreModelsTest {
    @Test
    fun decodesAppReportShape() {
        val report = SnapshotStoreJson.decodeFromString(ReportFile.serializer(), SAMPLE_REPORT.trimIndent())
        assertEquals(-9001L, report.groupId)
        assertEquals("D1", report.summary.horizon)
        assertEquals(1, report.calls.size)
        assertEquals("GRADED", report.calls[0].d1.state)
        assertEquals(5, report.hosts.single().count)
    }
}