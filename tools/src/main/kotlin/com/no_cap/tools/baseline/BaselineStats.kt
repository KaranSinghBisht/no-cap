package com.no_cap.tools.baseline

import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.AgeBucket
import com.no_cap.tools.median

/** One graded random call and the age bucket it was drawn for. */
class PairResult(val bucket: AgeBucket, val grade: GradeResult)

object BaselineStats {
    /** Values of the $10 at [horizon] for graded calls of [bucket] (all buckets for ALL). */
    fun values(results: List<PairResult>, bucket: AgeBucket, horizon: Horizon): List<Double> =
        results.filter { bucket == AgeBucket.ALL || it.bucket == bucket }.mapNotNull { r ->
            r.grade.horizons[horizon]?.takeIf { it.state == GradeState.GRADED }?.value
        }

    /** Rows for every bucket (and ALL) and horizon that has at least one GRADED value of the $10. */
    fun rows(results: List<PairResult>): List<BaselineRow> =
        AgeBucket.entries.flatMap { bucket ->
            Horizon.entries.mapNotNull { horizon ->
                val values = values(results, bucket, horizon)
                if (values.isEmpty()) null
                else BaselineRow(bucket.name, horizon.name, values.size, round4(median(values)), round4(values.average()))
            }
        }

    private fun round4(x: Double) = Math.round(x * 10_000) / 10_000.0
}
