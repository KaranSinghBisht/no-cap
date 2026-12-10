package com.no_cap.data.store

import java.time.Instant

/** A receipt kept on the phone, keyed by [kind] and [groupId]. Picks use group id 0. */
data class StoredReceipt(
    val kind: String,
    val groupId: Long,
    val signature: String,
    val cluster: String,
    val explorerUrl: String,
    val memo: String,
    val stampedAt: Instant,
    val calls: Int,
    val inUsd: Long,
    val outUsd: Long,
) {
    fun sameNumbers(calls: Int, inUsd: Long, outUsd: Long): Boolean =
        this.calls == calls && this.inUsd == inUsd && this.outUsd == outUsd
}
