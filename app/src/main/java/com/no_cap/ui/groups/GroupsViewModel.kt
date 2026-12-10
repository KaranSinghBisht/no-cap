package com.no_cap.ui.groups

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.no_cap.BuildConfig
import com.no_cap.alerts.AlertPrefs
import com.no_cap.alerts.AlertSchedule
import com.no_cap.core.verdict.Baseline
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
import com.no_cap.telegram.SourceState
import com.no_cap.ui.telegram.LoginScreen
import com.no_cap.ui.telegram.PickedIds
import com.no_cap.ui.telegram.TelegramClient
import com.no_cap.ui.telegram.TelegramPage
import com.no_cap.ui.telegram.TelegramUi
import com.no_cap.ui.telegram.failureText
import com.no_cap.ui.telegram.gradePicked
import com.no_cap.ui.telegram.telegramUseTestDc
import com.no_cap.ui.telegram.togglePick
import com.no_cap.ui.telegram.toLoginScreen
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

data class GroupRow(val group: GroupInfo, val rule: String?, val status: RowStatus, val yours: Boolean = false)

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
    val telegram: TelegramUi = TelegramUi(),
)

class GroupsViewModel(app: Application) : AndroidViewModel(app) {
    private val store = NoCapStore(LocalStore.open(app))
    private val picks = PickedIds.open(app)
    private var api: NoCapApi = HttpNoCapApi(BuildConfig.API_BASE)
    private val client = TelegramClient(
        context = app,
        fetchConfig = { api.telegramConfig() },
        useTestDc = telegramUseTestDc(BuildConfig.DEBUG),
        appVersion = BuildConfig.VERSION_NAME,
    )
    private val _ui = MutableStateFlow(GroupsUi(alertsOn = AlertPrefs.open(app).enabled()))
    val ui: StateFlow<GroupsUi> = _ui.asStateFlow()

    private var sample: SampleSource? = null
    private var pipeline: GradingPipeline? = null
    private var job: Job? = null
    private val pending = ArrayDeque<Long>()
    private var drain: Job? = null
    private var sawReady = false
    private var ownEpoch = 0

    init {
        if (_ui.value.alertsOn) AlertSchedule.enable(app)
        viewModelScope.launch { client.state.collect { onTelegramState(it) } }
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
            _ui.value.rows.filter { !it.yours }.forEach { gradeGroup(it.group.id) }
            resumeOwn()
        }
    }

    fun retry(groupId: Long) {
        val row = _ui.value.rows.firstOrNull { it.group.id == groupId } ?: return
        if (row.yours) enqueue(groupId) else viewModelScope.launch { gradeGroup(groupId) }
    }

    fun open(groupId: Long?) = _ui.update { it.copy(selected = groupId) }

    fun connectTelegram() {
        viewModelScope.launch {
            client.start(viewModelScope).onFailure { error ->
                showLogin(LoginScreen.Failed(failureText(error)))
                return@launch
            }
            val page = if (client.state.value is SourceState.Ready) TelegramPage.Pick else TelegramPage.Login
            _ui.update { it.copy(telegram = it.telegram.copy(page = page)) }
        }
    }

    fun submitPhone(phone: String) = submit { client.submitPhone(phone) }

    fun submitCode(code: String) = submit { client.submitCode(code) }

    fun submitPassword(password: String) = submit { client.submitPassword(password) }

    fun closeTelegram() = _ui.update { it.copy(telegram = it.telegram.copy(page = TelegramPage.Closed, atLimit = false)) }

    fun openGroupPicker() {
        _ui.update { it.copy(telegram = it.telegram.copy(page = TelegramPage.Pick, atLimit = false)) }
        if (client.state.value is SourceState.Ready) loadOwnGroups()
    }

    fun setGroupQuery(query: String) = _ui.update { it.copy(telegram = it.telegram.copy(query = query)) }

    fun reloadTelegramGroups() = loadOwnGroups()

    fun toggleGroup(id: Long) {
        val now = _ui.value.telegram
        if (now.catalog.none { it.id == id }) return
        val change = togglePick(now.picked, id)
        if (change.picked != now.picked) picks.write(change.picked)
        val byId = now.catalog.associateBy { it.id }
        val chosen = change.picked.mapNotNull { byId[it] }
        _ui.update { ui ->
            ui.copy(
                telegram = ui.telegram.copy(picked = change.picked, atLimit = change.atLimit),
                rows = mergeOwnRows(ui.rows, chosen),
            )
        }
        if (id in change.picked && change.picked != now.picked) enqueue(id)
        if (id !in change.picked) pending.remove(id)
    }

    fun disconnectTelegram() {
        ownEpoch++
        pending.clear()
        drain?.cancel()
        drain = null
        sawReady = false
        viewModelScope.launch {
            val result = client.disconnect()
            picks.clear()
            _ui.update { ui ->
                val telegram = if (result.isSuccess) TelegramUi() else TelegramUi(loginError = failureText(result.exceptionOrNull() ?: return@update ui))
                ui.copy(rows = ui.rows.filter { !it.yours }, telegram = telegram, selected = null)
            }
        }
    }

    private fun submit(block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            block().onFailure { error ->
                _ui.update { it.copy(telegram = it.telegram.copy(loginError = failureText(error))) }
            }.onSuccess {
                _ui.update { it.copy(telegram = it.telegram.copy(loginError = null)) }
            }
        }
    }

    private fun showLogin(screen: LoginScreen) {
        _ui.update { it.copy(telegram = it.telegram.copy(page = TelegramPage.Login, login = screen)) }
    }

    private suspend fun load() {
        val assets = getApplication<Application>().assets
        val parsed = assets.open("sample-groups.json").use { SampleSource.parse(it.reader().readText()) }
        val baseline: Baseline = assets.open("baseline.json").use { BaselineParser.parse(it.reader().readText()) }
        sample = parsed
        pipeline = GradingPipeline(api, baseline, store)
        val own = savedOwnRows()
        _ui.update {
            it.copy(
                phase = GroupsPhase.Ready,
                note = parsed.note,
                rows = own + rowsOf(parsed),
                telegram = it.telegram.copy(picked = picks.read()),
            )
        }
    }

    private suspend fun rowsOf(sample: SampleSource): List<GroupRow> =
        sample.groups().map { group ->
            val cached = store.report(group.id)
            val status = if (cached == null) RowStatus.Waiting else RowStatus.Done(cached.report, cached.savedAt)
            GroupRow(group, sample.ruleOf(group.id), status)
        }

    private suspend fun savedOwnRows(): List<GroupRow> = picks.read().map { id ->
        val cached = store.report(id)
        if (cached == null) GroupRow(GroupInfo(id, "Group", false, null), null, RowStatus.Waiting, yours = true)
        else GroupRow(cached.report.group, null, RowStatus.Done(cached.report, cached.savedAt), yours = true)
    }

    private fun resumeOwn() {
        if (picks.read().isEmpty()) return
        if (client.messages() == null) {
            viewModelScope.launch { client.start(viewModelScope) }
            return
        }
        if (client.state.value is SourceState.Ready) picks.read().forEach { enqueue(it) }
    }

    private fun onTelegramState(state: SourceState) {
        val screen = toLoginScreen(state)
        _ui.update { ui ->
            val same = screen::class == ui.telegram.login::class
            val page = if (state is SourceState.Ready && ui.telegram.page == TelegramPage.Login) TelegramPage.Pick else ui.telegram.page
            ui.copy(
                telegram = ui.telegram.copy(
                    login = screen,
                    page = page,
                    connected = state is SourceState.Ready,
                    loginError = if (same && state !is SourceState.Failed) ui.telegram.loginError else null,
                ),
            )
        }
        if (state is SourceState.SignedOut || state is SourceState.NeedsPhone) sawReady = false
        if (state is SourceState.Ready && !sawReady) {
            sawReady = true
            loadOwnGroups()
        }
    }

    private fun loadOwnGroups() {
        viewModelScope.launch { readOwnGroups(ownEpoch) }
    }

    private suspend fun readOwnGroups(epoch: Int) {
        if (client.messages() == null) return
        _ui.update { it.copy(telegram = it.telegram.copy(groupsLoading = true, groupsError = null)) }
        try {
            val listed = client.groups()
            if (epoch != ownEpoch) return
            val name = client.firstName().getOrDefault("")
            if (epoch != ownEpoch) return
            applyCatalog(listed, name)
            _ui.value.telegram.picked.forEach { enqueue(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (epoch != ownEpoch) return
            _ui.update { it.copy(telegram = it.telegram.copy(groupsLoading = false, groupsError = failureText(e))) }
        }
    }

    private fun applyCatalog(listed: List<GroupInfo>, name: String) {
        val byId = listed.associateBy { it.id }
        val present = _ui.value.telegram.picked.filter { it in byId }
        if (present != _ui.value.telegram.picked) picks.write(present)
        val chosen = present.mapNotNull { byId[it] }
        _ui.update { ui ->
            ui.copy(
                telegram = ui.telegram.copy(groupsLoading = false, catalog = listed, firstName = name, connected = true, picked = present),
                rows = mergeOwnRows(ui.rows, chosen),
            )
        }
    }

    private fun enqueue(id: Long) {
        if (id !in pending) pending.add(id)
        if (drain?.isActive == true) return
        drain = viewModelScope.launch { drainGrades() }
    }

    private suspend fun drainGrades() {
        while (true) {
            val next = if (pending.isEmpty()) return else pending.removeFirst()
            gradeOneOwn(next)
        }
    }

    private suspend fun gradeOneOwn(id: Long) {
        val epoch = ownEpoch
        val row = _ui.value.rows.firstOrNull { it.group.id == id && it.yours } ?: return
        val src = client.messages() ?: return
        val pipe = pipeline ?: return
        val keep = row.status is RowStatus.Done
        try {
            gradePicked(src, listOf(row.group), pipe) { _, event ->
                if (epoch != ownEpoch) return@gradePicked
                when (event) {
                    is GradingEvent.Progress -> if (!keep) setStatus(id, RowStatus.Grading(event.done, event.total))
                    is GradingEvent.Finished -> publish(id, event.report)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (epoch == ownEpoch && !keep) setStatus(id, RowStatus.Failed(e.message ?: "Failed"))
        } catch (e: Exception) {
            if (epoch == ownEpoch && !keep) setStatus(id, RowStatus.Failed("Couldn't grade this group"))
        }
    }

    private suspend fun gradeGroup(id: Long) {
        val row = _ui.value.rows.firstOrNull { it.group.id == id } ?: return
        if (row.yours) return
        val src = sample ?: return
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

private val SAMPLE_ORDER = listOf("Early Birds", "Pump Chasers", "Volume Watch")

/** Sample mode keeps a fixed order. Early Birds, the pump.fun group, stays first. */
fun List<GroupRow>.sampleOrder(): List<GroupRow> = sortedBy { row ->
    val index = SAMPLE_ORDER.indexOfFirst { row.group.title.startsWith(it) }
    if (index < 0) SAMPLE_ORDER.size else index
}

/** Picked groups stay in pick order, above the sample groups. */
fun List<GroupRow>.ranked(): List<GroupRow> {
    val (own, samples) = partition { it.yours }
    return own + samples.sampleOrder()
}

/** Keeps a group's grade while its title is refreshed from Telegram. Samples stay put. */
fun mergeOwnRows(rows: List<GroupRow>, chosen: List<GroupInfo>): List<GroupRow> {
    val previous = rows.filter { it.yours }.associateBy { it.group.id }
    val own = chosen.map { group ->
        val old = previous[group.id]
        if (old == null) GroupRow(group, null, RowStatus.Waiting, yours = true) else old.copy(group = group)
    }
    return own + rows.filter { !it.yours }
}
