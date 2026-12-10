package com.no_cap.ui.share

import com.no_cap.core.verdict.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCaptionTest {
    private val base = ShareCardData(
        title = "Signal calls",
        tag = "public channel",
        sample = false,
        verdict = Verdict.CAP,
        calls = 138,
        investedUsd = 1380,
        backUsd = 1267,
        horizonLabel = "sold a day later",
        doubled = 50,
        stillUp = 46,
        period = "Sep 11 to Dec 10, 2026",
        receipt = null,
        seekerHolder = false,
    )

    @Test fun captionMatchesExpectedShape() {
        val text = shareCaption(base)
        assertTrue(text.startsWith("Signal calls: $10 on each of 138 calls"))
        assertTrue(text.contains("$1,380 in, $1,267 back"))
        assertTrue(text.contains("Verdict: CAP"))
    }

    @Test fun singularCallAndSamplePrefix() {
        val one = base.copy(calls = 1, investedUsd = 10, backUsd = 12, sample = true, title = "My picks")
        val text = shareCaption(one)
        assertTrue(text.startsWith("Sample: My picks:"))
        assertTrue(text.contains("1 call,"))
    }

    @Test fun receiptAddsExplorerLink() {
        val withReceipt = base.copy(
            verdict = Verdict.NO_CAP,
            receipt = ShareReceipt("sig", "devnet", "https://example.com/tx/abc"),
        )
        val text = shareCaption(withReceipt)
        assertTrue(text.endsWith("https://example.com/tx/abc"))
        assertTrue(text.contains("Verdict: NO CAP"))
    }

    @Test fun eachVerdictLabel() {
        Verdict.entries.forEach { verdict ->
            val text = shareCaption(base.copy(verdict = verdict))
            val label = when (verdict) {
                Verdict.NO_CAP -> "NO CAP"
                Verdict.MID -> "MID"
                Verdict.CAP -> "CAP"
                Verdict.TOO_FEW -> "TOO FEW"
            }
            assertTrue(text.contains("Verdict: $label"))
        }
    }

    @Test fun investLineUsesHorizonText() {
        assertEquals(
            "$10 on each of 138 calls, sold a day later",
            investLine(base),
        )
    }
}