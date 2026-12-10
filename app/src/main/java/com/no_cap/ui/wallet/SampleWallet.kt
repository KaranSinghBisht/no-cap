package com.no_cap.ui.wallet

import com.no_cap.core.verdict.Baseline
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.auth.AuthApi
import com.no_cap.data.auth.SampleWallet
import com.no_cap.data.store.NoCapStore
import kotlinx.coroutines.CancellationException
import java.time.Instant

const val SAMPLE_LOAD_FAILED = "Couldn't load the sample wallet"
const val SAMPLE_WALLET_NOTE = "A real wallet, picked by this rule. Not yours."
const val SAMPLE_WALLET_STICKER = "SAMPLE WALLET"

/** What the You tab shows on top of the signed-in wallet. [Off] is the user's own state. */
sealed interface SampleUi {
    data object Off : SampleUi
    data class Loading(val done: Int, val total: Int) : SampleUi
    data class Failed(val message: String) : SampleUi
    data class Showing(
        val address: String,
        val rule: String,
        val pickedAt: Long,
        val outcome: GradeOutcome,
    ) : SampleUi
}

/**
 * Loads and grades the sample wallet.
 * Grades go to a throwaway store, never [userStore], so they cannot mix with the user's picks.
 */
class WalletSample(
    private val auth: AuthApi,
    private val prices: NoCapApi,
    private val userStore: NoCapStore,
    private val baseline: Baseline,
    private val now: () -> Instant = Instant::now,
) {
    suspend fun load(onState: (SampleUi) -> Unit) {
        onState(SampleUi.Loading(0, 0))
        val page = fetch(onState) ?: return
        val outcome = grade(page, onState) ?: return
        onState(SampleUi.Showing(page.address, page.rule, page.pickedAt, outcome))
    }

    private suspend fun fetch(onState: (SampleUi) -> Unit): SampleWallet? = try {
        auth.sampleWallet()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onState(SampleUi.Failed(SAMPLE_LOAD_FAILED))
        null
    }

    private suspend fun grade(page: SampleWallet, onState: (SampleUi) -> Unit): GradeOutcome? = try {
        grader().gradeTrades(page.trades.trades, page.trades.truncated) { done, total ->
            onState(SampleUi.Loading(done, total))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onState(SampleUi.Failed(SAMPLE_LOAD_FAILED))
        null
    }

    private fun grader(): PickGrader = PickGrader(auth, prices, sampleStore(userStore), baseline, now)
}

/** A new in-memory store. It is never [userStore]. */
internal fun sampleStore(userStore: NoCapStore): NoCapStore {
    val scratch = NoCapStore.memory()
    if (scratch === userStore) error("Sample grading must not use the signed-in wallet's store.")
    return scratch
}
