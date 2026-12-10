package com.no_cap.ui.share

import com.no_cap.core.verdict.Verdict

object SharePreviewData {
    val cap = ShareCardData(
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

    val noCapReceipt = ShareCardData(
        title = "Early Birds",
        tag = "your group",
        sample = false,
        verdict = Verdict.NO_CAP,
        calls = 42,
        investedUsd = 420,
        backUsd = 612,
        horizonLabel = "sold a day later",
        doubled = 30,
        stillUp = 28,
        period = "Oct 1 to Dec 10, 2026",
        receipt = ShareReceipt(
            signature = "5Ruq8kL2mNvZsxrPL9aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789",
            cluster = "devnet",
            explorerUrl = "https://explorer.solana.com/tx/5Ruq8kL2?cluster=devnet",
        ),
        seekerHolder = true,
    )

    val sample = ShareCardData(
        title = "My picks",
        tag = "your wallet",
        sample = true,
        verdict = Verdict.MID,
        calls = 1,
        investedUsd = 10,
        backUsd = 12,
        horizonLabel = "sold a week later",
        doubled = 1,
        stillUp = 1,
        period = "Nov 1 to Dec 10, 2026",
        receipt = null,
        seekerHolder = false,
    )
}