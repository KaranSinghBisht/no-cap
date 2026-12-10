package com.no_cap.ui.wallet

import com.no_cap.core.calls.Call
import com.no_cap.grading.GroupReport

/** Calls from every cached group report, for [CostMatcher]. */
fun callsFromReports(reports: List<GroupReport>): List<Call> =
    reports.flatMap { report ->
        report.calls.map { row ->
            Call(
                groupId = report.group.id,
                messageId = row.postedAt.toEpochMilli(),
                mint = row.mint,
                postedAt = row.postedAt,
                edited = false,
            )
        }
    }