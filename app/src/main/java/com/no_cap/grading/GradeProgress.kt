package com.no_cap.grading

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The line the group row shows while a grade is running. Waiting hides the other phases. */
internal class GradeProgress(private val send: suspend (GradingEvent) -> Unit) {
    private val lock = Mutex()
    private var done = 0
    private var total = 0
    private var phase = GradePhase.GRADING
    private var waiting = false

    suspend fun set(phase: GradePhase, done: Int, total: Int) {
        lock.withLock {
            this.phase = phase
            this.done = done
            this.total = total
            send(current())
        }
    }

    suspend fun startGrading(total: Int) = set(GradePhase.GRADING, 0, total)

    suspend fun callFinished() {
        lock.withLock {
            phase = GradePhase.GRADING
            done += 1
            send(current())
        }
    }

    suspend fun setWaiting(value: Boolean) {
        lock.withLock {
            if (waiting == value) return
            waiting = value
            send(current())
        }
    }

    private fun current() = GradingEvent.Progress(done, total, if (waiting) GradePhase.WAITING else phase)
}
