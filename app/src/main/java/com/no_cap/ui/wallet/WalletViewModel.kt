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
    private var epoch = 0

    init {
        val session = sessions.current()
        if (session != null) {
            _ui.value = YouGradedUi(YouPhase.Idle(session.address))
            loadFollowingCost()
        }
    }

    fun signIn(host: ComponentActivity, client: WalletClient) {
        launch { gen ->
            _ui.value = YouGradedUi(YouPhase.SigningIn)
            val outcome = try {
                SignInFlow(auth, sessions, client.signing(host)).run()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Debug builds name the error so a failing wallet step can be diagnosed; release keeps it plain.
                val detail = if (BuildConfig.DEBUG) " (${e.javaClass.simpleName}: ${e.message})" else ""
                SignInOutcome.Failed("Couldn't sign in.$detail")
            }
            if (!still(gen)) {
                if (outcome is SignInOutcome.Ok) sessions.clear()
                return@launch
            }
            applySignIn(outcome)
        }
    }

    fun grade() {
        val session = sessions.current()
        if (session == null) {
            sessions.clear()
            _ui.value = YouGradedUi(YouPhase.NeedsSignIn, "Sign in again.")
            return
        }
        launch { gen ->
            _ui.value = YouGradedUi(YouPhase.Grading(session.address, 0, 0))
            try {
                val outcome = grader().run(session.token) { done, total ->
                    if (still(gen)) _ui.value = YouGradedUi(YouPhase.Grading(session.address, done, total))
                }
                if (still(gen)) {
                    _ui.value = YouGradedUi(outcome.toPhase(session.address), followingCost = _ui.value.followingCost)
                    loadFollowingCost()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                if (still(gen)) onGradeError(session.address, e)
            } catch (e: Exception) {
                if (still(gen)) _ui.value = YouGradedUi(YouPhase.Idle(session.address), "Couldn't grade your picks.")
            }
        }
    }

    /** Drops the session and the in-memory result. Disconnect also clears from [MainViewModel]. */
    fun onDisconnected() {
        epoch++
        job?.cancel()
        sessions.clear()
        _ui.value = YouGradedUi()
    }

    private fun launch(block: suspend (Int) -> Unit) {
        val gen = ++epoch
        job?.cancel()
        job = viewModelScope.launch { block(gen) }
    }

    private fun still(gen: Int) = gen == epoch

    private fun applySignIn(outcome: SignInOutcome) {
        _ui.value = when (outcome) {
            is SignInOutcome.Ok -> {
                loadFollowingCost()
                YouGradedUi(YouPhase.Idle(outcome.session.address))
            }
            is SignInOutcome.Failed -> YouGradedUi(YouPhase.SignedOut, outcome.message)
        }
    }

    private fun onGradeError(address: String, e: ApiError) {
        when (val problem = gradeProblem(e)) {
            GradeProblem.SignInAgain -> {
                sessions.clear()
                _ui.value = YouGradedUi(YouPhase.NeedsSignIn, "Sign in again.")
            }
            is GradeProblem.Message -> _ui.value = YouGradedUi(YouPhase.Idle(address), problem.text)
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
            GradeProblem.SignInAgain -> {
                sessions.clear()
                _ui.value = YouGradedUi(YouPhase.NeedsSignIn, "Sign in again.")
            }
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
