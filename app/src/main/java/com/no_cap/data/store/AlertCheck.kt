package com.no_cap.data.store

import kotlinx.serialization.Serializable

/**
 * What the last alert check did with the user's own groups, for the line under the alerts switch.
 * Counts, a time and a short reason. Never a message or a group's name.
 *
 * [at] is epoch seconds. [groups] were picked, [read] were read without an error, [started] were seen for
 * the first time (their watermark was set, so nothing alerts yet), and [newCalls] were found.
 * [note] says why Telegram was skipped or why a group couldn't be read.
 */
@Serializable
data class AlertCheck(
    val at: Long,
    val groups: Int = 0,
    val read: Int = 0,
    val started: Int = 0,
    val newCalls: Int = 0,
    val note: String? = null,
)
