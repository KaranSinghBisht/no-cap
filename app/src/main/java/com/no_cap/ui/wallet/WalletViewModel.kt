package com.no_cap.ui.wallet

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.no_cap.BuildConfig
import com.no_cap.core.verdict.Baseline
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.HttpNoCapApi
import com.no_cap.data.auth.HttpAuthApi
import com.no_cap.data.auth.SessionStore
import com.no_cap.data.baseline.BaselineParser
import com.no_cap.data.sample.SampleFile
import kotlinx.serialization.json.Json
import com.no_cap.data.store.LocalStore
import com.no_cap.data.store.NoCapStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlin.jvm.Volatile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface YouPhase {
    data object SignedOut : YouPhase
    data object SigningIn : YouPhase
    data object NeedsSignIn : YouPhase
    data class Idle(val address: String) : YouPhase
    data class Grading(val address: String, val done: Int, val total: Int) : YouPhase
    data class Empty(val address: String, val message: String) : YouPhase
    data class Ready(
        val address: String,
        val outcome: GradeOutcome.Done,
    ) : YouPhase
}

data class YouGradedUi(
    val phase: YouPhase = YouPhase.SignedOut,
    val notice: String? = null,
    val followingCost: FollowingCostUi = FollowingCostUi.Idle,
    val seekerHolder: Boolean = false,
    val seekerSkr: Long = 0,
    val sample: SampleUi = SampleUi.Off,
)

class WalletViewModel(app: Application) : AndroidViewModel(app) {
    private val sampleJson = Json { ignoreUnknownKeys = true }
    private val sessions = SessionStore(app)
    private val auth = HttpAuthApi(BuildConfig.API_BASE)
    private val prices = HttpNoCapApi(BuildConfig.API_BASE)
    private val store = NoCapStore(LocalStore.open(app))
    private val _ui = MutableStateFlow(YouGradedUi())
    val ui: StateFlow<YouGradedUi> = _ui.asStateFlow()

    private var job: Job? = null
    private var seekerJob: Job? = null
    private var sampleJob: Job? = null
    private var seekerAddress: String? = null
    private var epoch = 0
    private var sampleEpoch = 0

    @Volatile
    private var keepReceipts = true

    init {
        val session = sessions.current()
        if (session != null) {
            _ui.value = YouGradedUi(YouPhase.Idle(session.address))
            loadFollowingCost()
        }
    }

    fun signIn(host: ComponentActivity, client: WalletClient) {
        cancelSample()
        launch { gen ->
            seekerJob?.cancel()
            seekerAddress = null
            _ui.value = YouGradedUi(YouPhase.SigningIn)
            val outcome = performSignIn(host, client)
            if (!still(gen)) {
                if (outcome is SignInOutcome.Ok) sessions.clear()
                return@launch
            }
            applySignIn(outcome)
        }
    }

    /** Signs in without the Wallet tab's "Signing in" card, then returns the outcome. */
    suspend fun signInNow(host: ComponentActivity, client: WalletClient): SignInOutcome {
        // Drop a sample already on screen, and one started while the wallet sheet was open.
        cancelSample()
        val outcome = performSignIn(host, client)
        cancelSample()
        applySignIn(outcome)
        return outcome
    }

    fun sessionToken(): String? = sessions.current()?.token

    /** True until disconnect. A stamp checks this inside the file lock so a late save cannot undo a clear. */
    fun receiptsKept(): Boolean = keepReceipts

    /** Drops the session after a stamp the server rejected as signed-out. Saved receipts stay. */
    fun dropSession() {
        epoch++
        job?.cancel()
        cancelSample()
        seekerJob?.cancel()
        seekerAddress = null
        sessions.clear()
        _ui.value = YouGradedUi(YouPhase.NeedsSignIn, "Sign in again.")
    }

    /** One seeker lookup per signed-in address. A failure shows nothing. */
    fun loadSeekerOnce() {
        val session = sessions.current() ?: return
        if (seekerAddress == session.address) return
        seekerAddress = session.address
        _ui.update { it.copy(seekerHolder = false, seekerSkr = 0) }
        val address = session.address
        val token = session.token
        seekerJob?.cancel()
        seekerJob = viewModelScope.launch { fetchSeeker(address, token) }
    }

    fun grade() {
        val session = sessions.current()
        if (session == null) {
            dropSession()
            return
        }
        cancelSample()
        launch { gen ->
            show(YouPhase.Grading(session.address, 0, 0), following = FollowingCostUi.Idle)
            try {
                val outcome = grader().run(session.token) { done, total ->
                    if (still(gen)) show(YouPhase.Grading(session.address, done, total), following = FollowingCostUi.Idle)
                }
                if (still(gen)) {
                    show(outcome.toPhase(session.address))
                    loadFollowingCost()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                if (still(gen)) onGradeError(session.address, e)
            } catch (e: Exception) {
                if (still(gen)) show(YouPhase.Idle(session.address), "Couldn't grade your picks.")
            }
        }
    }

    /** Grades the sample wallet on top of the current phase. The user's phase is left as it was. */
    fun showSample() {
        val gen = ++sampleEpoch
        sampleJob?.cancel()
        val run = WalletSample(auth, prices, store, loadBaseline())
        sampleJob = viewModelScope.launch {
            run.load { next ->
                if (gen == sampleEpoch) _ui.update { it.copy(sample = next) }
            }
        }
    }

    /** Leaves the sample and shows the phase from before it, unchanged. */
    fun backToMyWallet() {
        cancelSample()
    }

    /** Drops the session and the in-memory result. Disconnect also clears from [MainViewModel]. */
    fun onDisconnected() {
        epoch++
        job?.cancel()
        cancelSample()
        seekerJob?.cancel()
        seekerAddress = null
        keepReceipts = false
        sessions.clear()
        _ui.value = YouGradedUi()
        viewModelScope.launch { store.clearReceipts() }
    }

    private fun launch(block: suspend (Int) -> Unit) {
        val gen = ++epoch
        job?.cancel()
        job = viewModelScope.launch { block(gen) }
    }

    private fun still(gen: Int) = gen == epoch

    private suspend fun performSignIn(host: ComponentActivity, client: WalletClient): SignInOutcome = try {
        SignInFlow(auth, sessions, client.signing(host)).run()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Debug builds name the error so a failing wallet step can be diagnosed; release keeps it plain.
        val detail = if (BuildConfig.DEBUG) " (${e.javaClass.simpleName}: ${e.message})" else ""
        SignInOutcome.Failed("Couldn't sign in.$detail")
    }

    private fun applySignIn(outcome: SignInOutcome) {
        when (outcome) {
            is SignInOutcome.Ok -> {
                keepReceipts = true
                seekerAddress = null
                _ui.value = YouGradedUi(YouPhase.Idle(outcome.session.address))
                loadFollowingCost()
                loadSeekerOnce()
            }
            is SignInOutcome.Failed -> _ui.value = YouGradedUi(YouPhase.SignedOut, outcome.message)
        }
    }

    private fun show(phase: YouPhase, notice: String? = null, following: FollowingCostUi = _ui.value.followingCost) {
        val cur = _ui.value
        _ui.value = YouGradedUi(phase, notice, following, cur.seekerHolder, cur.seekerSkr, cur.sample)
    }

    private fun cancelSample() {
        sampleEpoch++
        sampleJob?.cancel()
        if (_ui.value.sample != SampleUi.Off) _ui.update { it.copy(sample = SampleUi.Off) }
    }

    private suspend fun fetchSeeker(address: String, token: String) {
        val status = try {
            SeekerLoader(auth).load(token)
        } catch (e: CancellationException) {
            if (seekerAddress == address) seekerAddress = null
            throw e
        }
        if (seekerAddress != address) return
        _ui.update { it.copy(seekerHolder = status?.seekerGenesis == true, seekerSkr = status?.skr ?: 0L) }
    }

    private fun onGradeError(address: String, e: ApiError) {
        when (val problem = gradeProblem(e)) {
            GradeProblem.SignInAgain -> dropSession()
            is GradeProblem.Message -> show(YouPhase.Idle(address), problem.text)
        }
    }

    private fun grader(): PickGrader = PickGrader(auth, prices, store, loadBaseline())

    private fun loadFollowingCost() {
        val session = sessions.current() ?: return
        launch { gen ->
            _ui.update { it.copy(followingCost = FollowingCostUi.Loading) }
            try {
                when (val outcome = followingCostLoader().run(session.token)) {
                    is FollowingCostOutcome.Done -> {
                        if (!still(gen)) return@launch
                        val model = FollowingCostModel(outcome.report, outcome.groupTitles, outcome.mintSymbols)
                        _ui.update { it.copy(followingCost = FollowingCostUi.Ready(model)) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                if (still(gen)) onFollowingCostError(e)
            } catch (e: Exception) {
                if (still(gen)) _ui.update { it.copy(followingCost = FollowingCostUi.Idle) }
            }
        }
    }

    private fun onFollowingCostError(e: ApiError) {
        when (gradeProblem(e)) {
            GradeProblem.SignInAgain -> dropSession()
            is GradeProblem.Message -> _ui.update { it.copy(followingCost = FollowingCostUi.Idle) }
        }
    }

    private fun followingCostLoader(): FollowingCostLoader =
        FollowingCostLoader(auth, prices, store, sampleGroupIds())

    private fun sampleGroupIds(): List<Long> {
        val assets = getApplication<Application>().assets
        val text = assets.open("sample-groups.json").use { it.reader().readText() }
        return sampleJson.decodeFromString<SampleFile>(text).groups.map { it.id }
    }

    private fun loadBaseline(): Baseline {
        val assets = getApplication<Application>().assets
        return assets.open("baseline.json").use { BaselineParser.parse(it.reader().readText()) }
    }
}

private fun GradeOutcome.toPhase(address: String): YouPhase = when (this) {
    is GradeOutcome.Empty -> YouPhase.Empty(address, message)
    is GradeOutcome.Done -> YouPhase.Ready(address, this)
}

fun sessionAddress(phase: YouPhase): String? = when (phase) {
    is YouPhase.Idle -> phase.address
    is YouPhase.Grading -> phase.address
    is YouPhase.Empty -> phase.address
    is YouPhase.Ready -> phase.address
    else -> null
}
