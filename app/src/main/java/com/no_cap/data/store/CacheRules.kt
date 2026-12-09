package com.no_cap.data.store

import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import java.time.Duration
import java.time.Instant

internal object CacheRules {
    private val GRADE_TTL = Duration.ofMinutes(5)
    private val DAY = Duration.ofHours(24)
    private val UNKNOWN_TOKEN_TTL = Duration.ofHours(1)

    /**
     * Settled grades stay. NO_TRADES stays for a day.
     * Anything else stays while it is not more than 5 minutes old, so exactly 5 minutes is still fresh.
     */
    fun freshGrade(grade: GradeResult, fetchedAt: Instant, now: Instant): Boolean = when {
        grade.state == GradeState.NO_TRADES -> age(fetchedAt, now) <= DAY
        settled(grade, fetchedAt) -> true
        else -> age(fetchedAt, now) <= GRADE_TTL
    }

    /**
     * Every horizon is GRADED and the 7-day horizon was graded at least 24 hours after its target.
     * The target is the entry time plus 7 days, the instant the grader prices that horizon.
     * Exactly 24 hours after the target counts. An early grade is not settled just because [now] is late.
     */
    fun settled(grade: GradeResult, fetchedAt: Instant): Boolean {
        val entryAt = grade.entryAt ?: return false
        if (Horizon.entries.any { grade.horizons[it]?.state != GradeState.GRADED }) return false
        val ready = Instant.ofEpochSecond(entryAt).plusSeconds(Horizon.D7.seconds).plus(DAY)
        return !fetchedAt.isBefore(ready)
    }

    /** Known coins stay for a day. An unknown address stays for an hour. Both borders are inclusive. */
    fun freshToken(kind: ResolvedKind, fetchedAt: Instant, now: Instant): Boolean {
        val ttl = if (kind == ResolvedKind.UNKNOWN) UNKNOWN_TOKEN_TTL else DAY
        return age(fetchedAt, now) <= ttl
    }

    private fun age(fetchedAt: Instant, now: Instant): Duration = Duration.between(fetchedAt, now)
}
