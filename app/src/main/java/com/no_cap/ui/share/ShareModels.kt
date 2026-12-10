package com.no_cap.ui.share

import com.no_cap.core.verdict.Verdict

data class ShareCardData(
    val title: String,
    val tag: String?,
    val sample: Boolean,
    val verdict: Verdict,
    val calls: Int,
    val investedUsd: Int,
    val backUsd: Int,
    val horizonLabel: String,
    val doubled: Int,
    val stillUp: Int,
    val period: String,
    val receipt: ShareReceipt?,
    val seekerHolder: Boolean,
)

data class ShareReceipt(
    val signature: String,
    val cluster: String,
    val explorerUrl: String,
)

/** Normalized device tilt. Each axis is in −1..1. */
data class Tilt(val x: Float, val y: Float) {
    companion object {
        val Pleasant = Tilt(0.22f, 0.12f)
        val Zero = Tilt(0f, 0f)
    }
}