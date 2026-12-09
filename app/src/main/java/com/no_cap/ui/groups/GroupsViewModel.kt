package com.no_cap.ui.groups

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.no_cap.BuildConfig
import com.no_cap.alerts.AlertPrefs
import com.no_cap.alerts.AlertSchedule
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.Verdict
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.HttpNoCapApi
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.baseline.BaselineParser
import com.no_cap.data.sample.SampleSource
import com.no_cap.data.store.LocalStore
import com.no_cap.data.store.NoCapStore
import com.no_cap.grading.GradingEvent
import com.no_cap.grading.GradingPipeline
import com.no_cap.grading.GroupReport
import com.no_cap.telegram.GroupInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

sealed interface RowStatus {
    data object Waiting : RowStatus
    data class Grading(val done: Int, val total: Int) : RowStatus
    data class Done(val report: GroupReport, val updatedAt: Instant) : RowStatus
    data class Failed(val message: String) : RowStatus
}

data class GroupRow(val group: GroupInfo, val rule: String?, val status: RowStatus)

sealed interface GroupsPhase {
    data object Loading : GroupsPhase
    data object NotConfigured : GroupsPhase
    data class Failed(val message: String) : GroupsPhase
    data object Ready : GroupsPhase
}

data class GroupsUi(
    val phase: GroupsPhase = GroupsPhase.Loading,
    val note: String = "",
    val rows: List<GroupRow> = emptyList(),
    val selected: Long? = null,
    val alertsOn: Boolean = false,
    val alertsRefused: Boolean = false,
)

class GroupsViewModel(app: Application) : AndroidViewModel(app) {
    private val store = NoCapStore(LocalStore.open(app))
    private val _ui = MutableStateFlow(GroupsUi(alertsOn = AlertPrefs.open(app).enabled()))
    val ui: StateFlow<GroupsUi> = _ui.asStateFlow()

    private var source: SampleSource? = null
    private var pipeline: GradingPipeline? = null
    private var job: Job? = null

    init {
        if (_ui.value.alertsOn) AlertSchedule.enable(app)
        start()
    }

    fun setAlerts(on: Boolean) {
        val context = getApplication<Application>()
        AlertPrefs.open(context).setEnabled(on)
        if (on) AlertSchedule.enable(context) else AlertSchedule.cancel(context)
        _ui.update { it.copy(alertsOn = on, alertsRefused = false) }
    }

    fun alertsRefused() = _ui.update { it.copy(alertsOn = false, alertsRefused = true) }

    fun checkAlertsNow() = AlertSchedule.checkNow(getApplication())

    fun start() {
        job?.cancel()
        job = viewModelScope.launch {
            _ui.update { it.copy(phase = GroupsPhase.Loading, rows = emptyList()) }
            try {
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(phase = GroupsPhase.Failed("Couldn't load the sample groups")) }
                return@launch
            }
            if (BuildConfig.API_BASE.isBlank()) {
                _ui.update { it.copy(phase = GroupsPhase.NotConfigured) }
                return@launch
            }
            _ui.value.rows.forEach { gradeGroup(it.group.id) }
        }
    }

    fun retry(groupId: Long) {
        viewModelScope.launch { gradeGroup(groupId) }
    }

    fun open(groupId: Long?) = _ui.update { it.copy(selected = groupId) }

    private suspend fun load() {
        val assets = getApplication<Application>().assets
        val sample = assets.open("sample-groups.json").use { SampleSource.parse(it.reader().readText()) }
        val baseline: Baseline = assets.open("baseline.json").use { BaselineParser.parse(it.reader().readText()) }
        val api: NoCapApi = HttpNoCapApi(BuildConfig.API_BASE)
        source = sample
        pipeline = GradingPipeline(api, baseline, store)
        _ui.update { it.copy(phase = GroupsPhase.Ready, note = sample.note, rows = rowsOf(sample)) }
    }

    private suspend fun rowsOf(sample: SampleSource): List<GroupRow> =
        sample.groups().map { group ->
            val cached = store.report(group.id)
            val status = if (cached == null) RowStatus.Waiting else RowStatus.Done(cached.report, cached.savedAt)
            GroupRow(group, sample.ruleOf(group.id), status)
        }

    private suspend fun gradeGroup(id: Long) {
        val row = _ui.value.rows.firstOrNull { it.group.id == id } ?: return
        val src = source ?: return
        val pipe = pipeline ?: return
        val keepReport = row.status is RowStatus.Done
        if (!keepReport) setStatus(id, RowStatus.Grading(0, 0))
        try {
            pipe.run(src, row.group, row.rule).collect { event ->
                when (event) {
                    is GradingEvent.Progress -> if (!keepReport) setStatus(id, RowStatus.Grading(event.done, event.total))
                    is GradingEvent.Finished -> publish(id, event.report)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (!keepReport) setStatus(id, RowStatus.Failed(e.message ?: "Failed"))
        } catch (e: Exception) {
            if (!keepReport) setStatus(id, RowStatus.Failed("Couldn't grade this group"))
        }
    }

    private suspend fun publish(id: Long, report: GroupReport) {
        val at = Instant.now()
        store.saveReport(report, at)
        setStatus(id, RowStatus.Done(report, at))
    }

    private fun setStatus(id: Long, status: RowStatus) = _ui.update { ui ->
        ui.copy(rows = ui.rows.map { if (it.group.id == id) it.copy(status = status) else it })
    }
}

/** Best return first, unjudged and unfinished groups last. */
fun List<GroupRow>.ranked(): List<GroupRow> = sortedWith(
    compareBy<GroupRow> { rank(it.status) }.thenByDescending { score(it.status) }.thenBy { it.group.title },
)

private fun rank(s: RowStatus): Int = when {
    s is RowStatus.Done && s.report.verdict != Verdict.TOO_FEW -> 0
    s is RowStatus.Done -> 1
    else -> 2
}

private fun score(s: RowStatus): Double =
    (s as? RowStatus.Done)?.report?.summary?.let { if (it.invested > 0) it.back / it.invested else 0.0 } ?: 0.0
