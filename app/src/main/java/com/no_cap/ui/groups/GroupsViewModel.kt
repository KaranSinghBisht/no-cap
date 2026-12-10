package com.no_cap.ui.groups

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.no_cap.BuildConfig
import com.no_cap.alerts.AlertPrefs
import com.no_cap.alerts.AlertSchedule
import com.no_cap.core.verdict.Baseline
import com.no_cap.data.api.HttpNoCapApi
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.baseline.BaselineParser
import com.no_cap.data.sample.SampleSource
import com.no_cap.data.store.LocalStore
import com.no_cap.data.store.NoCapStore
import com.no_cap.data.store.seedFromSnapshot
import com.no_cap.grading.GradePhase
import com.no_cap.grading.GradingPipeline
import com.no_cap.grading.GroupReport
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.SourceState
import com.no_cap.ui.telegram.LoginScreen
import com.no_cap.ui.telegram.PickedIds
import com.no_cap.ui.telegram.TelegramClient
import com.no_cap.ui.telegram.TelegramPage
import com.no_cap.ui.telegram.TelegramUi
import com.no_cap.ui.common.motion.MotionMath
import com.no_cap.ui.telegram.addPublicPick
import com.no_cap.ui.telegram.failureText
import com.no_cap.ui.telegram.planOwnPicks
import com.no_cap.ui.telegram.telegramUseTestDc
import com.no_cap.ui.telegram.togglePick
import com.no_cap.ui.telegram.toLoginScreen
import com.no_cap.ui.telegram.withPublicResult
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
    data class Grading(val done: Int, val total: Int, val phase: GradePhase = GradePhase.GRADING) : RowStatus
    data class Done(val report: GroupReport, val updatedAt: Instant) : RowStatus
    data class Failed(val message: String) : RowStatus
}

data class GroupRow(
    val group: GroupInfo,
    val rule: String?,
    val status: RowStatus,
    val yours: Boolean = false,
    val joined: Boolean = true,
)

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
    val live: LiveFeed = LiveFeed.Off,
    val dropped: String = "",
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
    private var liveAtMs = 0L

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
            val ready = client.state.value is SourceState.Ready
            val page = if (ready) TelegramPage.Pick else TelegramPage.Login
            _ui.update { it.copy(telegram = it.telegram.copy(page = page)) }
            if (ready) loadOwnGroups()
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

    fun setPublicQuery(query: String) = _ui.update {
        it.copy(telegram = it.telegram.copy(publicQuery = query, publicHit = null, publicError = null))
    }

    fun checkPublic() {
        val raw = _ui.value.telegram.publicQuery
        viewModelScope.launch {
            _ui.update { it.copy(telegram = it.telegram.copy(publicBusy = true, publicError = null)) }
            val result = client.findPublic(raw)
            _ui.update { it.copy(telegram = it.telegram.withPublicResult(raw, result)) }
        }
    }

    fun addPublic() {
        val hit = _ui.value.telegram.publicHit ?: return
        val edit = addPublicPick(_ui.value, hit, picks.readPicks()) ?: return
        if (edit.atLimit) {
            _ui.update { it.copy(telegram = it.telegram.copy(atLimit = true)) }
            return
        }
        picks.writePicks(edit.picks)
        _ui.update { ui ->
            ui.copy(
                telegram = ui.telegram.copy(picked = edit.picks.map { it.id }, atLimit = false),
                rows = mergeOwnRows(ui.rows, edit.chosen, edit.joinedIds),
            )
        }
        enqueue(hit.id)
    }

    fun reloadTelegramGroups() = loadOwnGroups()

    fun toggleGroup(id: Long) {
        val now = _ui.value.telegram
        val own = _ui.value.rows.filter { it.yours }.map { it.group }
        if (now.catalog.none { it.id == id } && own.none { it.id == id }) return
        val change = togglePick(now.picked, id)
        if (change.picked != now.picked) picks.write(change.picked)
        val byId = (now.catalog + own).associateBy { it.id }
        val chosen = change.picked.mapNotNull { byId[it] }
        _ui.update { ui ->
            ui.copy(
                telegram = ui.telegram.copy(picked = change.picked, atLimit = change.atLimit),
                rows = mergeOwnRows(ui.rows, chosen, now.catalog.map { it.id }.toSet()),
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
                ui.copy(rows = ui.rows.filter { !it.yours }, telegram = telegram, selected = null, dropped = "")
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
        store.seedFromSnapshot(assets.open("sample-snapshot.json").use { it.reader().readText() })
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

    private suspend fun savedOwnRows(): List<GroupRow> = picks.readPicks().map { pick ->
        val cached = store.report(pick.id)
        val title = pick.username?.let { "@$it" } ?: "Group"
        val group = cached?.report?.group ?: GroupInfo(pick.id, title, pick.username != null, null, username = pick.username)
        val status = if (cached == null) RowStatus.Waiting else RowStatus.Done(cached.report, cached.savedAt)
        GroupRow(group, null, status, yours = true, joined = pick.username == null)
    }

    private fun resumeOwn() {
        if (picks.read().isEmpty()) return
        if (client.messages() == null) {
            viewModelScope.launch { client.start(viewModelScope) }
            return
        }
        if (client.state.value is SourceState.Ready) loadOwnGroups()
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
            val plan = planOwnPicks(listed, picks.readPicks()) { client.findPublic(it) }
            if (epoch != ownEpoch) return
            picks.writePicks(plan.picks)
            _ui.update { ui ->
                ui.copy(
                    dropped = plan.dropped.orEmpty(),
                    telegram = ui.telegram.copy(
                        groupsLoading = false,
                        catalog = listed,
                        firstName = name,
                        connected = true,
                        picked = plan.picks.map { it.id },
                    ),
                    rows = mergeOwnRows(ui.rows, plan.chosen, plan.joinedIds),
                )
            }
            plan.picks.forEach { enqueue(it.id) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (epoch != ownEpoch) return
            _ui.update { it.copy(telegram = it.telegram.copy(groupsLoading = false, groupsError = failureText(e))) }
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

    private suspend fun gradeOneOwn(id: Long) = gradeOwnChat(
        id, ownEpoch, { ownEpoch },
        _ui.value.rows.firstOrNull { it.group.id == id && it.yours },
        client.messages(), pipeline, ::setStatus, ::publish,
    )

    private suspend fun gradeGroup(id: Long) = gradeSampleChat(
        id, _ui.value.rows.firstOrNull { it.group.id == id }, sample, pipeline, ::setStatus, ::publish,
    )

    private suspend fun publish(id: Long, report: GroupReport) {
        val at = Instant.now()
        store.saveReport(report, at)
        setStatus(id, RowStatus.Done(report, at))
    }

    private fun setStatus(id: Long, status: RowStatus) = _ui.update { ui ->
        ui.copy(rows = ui.rows.map { if (it.group.id == id) it.copy(status = status) else it })
    }

    /** At most once every five minutes. A failure hides the ticker; it does not invent a call. */
    fun refreshLive() {
        val now = System.currentTimeMillis()
        if (now - liveAtMs < MotionMath.LIVE_REFRESH_MS) return
        liveAtMs = now
        viewModelScope.launch {
            val feed = fetchLiveFeed(api)
            _ui.update { it.copy(live = feed) }
        }
    }
}
