package com.no_cap.ui.call

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.no_cap.BuildConfig
import com.no_cap.core.grade.CandleSet
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.HttpNoCapApi
import com.no_cap.data.api.NoCapApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface ChartPhase {
    data object Loading : ChartPhase
    data class Ready(val candles: CandleSet) : ChartPhase
    data class Failed(val message: String) : ChartPhase
    data object Offline : ChartPhase
}

/** Loads the candles for one call. The report's values stay on screen when this fails. */
class CallViewModel(
    private val mint: String,
    private val postMinute: Long,
    private val api: NoCapApi,
) : ViewModel() {
    private val _phase = MutableStateFlow<ChartPhase>(ChartPhase.Loading)
    val phase: StateFlow<ChartPhase> = _phase.asStateFlow()
    private var job: Job? = null

    init { load() }

    fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            _phase.value = ChartPhase.Loading
            val next = fetch()
            if (isActive) _phase.value = next
        }
    }

    private suspend fun fetch(): ChartPhase = try {
        ChartPhase.Ready(api.candles(mint, postMinute))
    } catch (e: CancellationException) {
        throw e
    } catch (_: ApiError.Offline) {
        ChartPhase.Offline
    } catch (e: ApiError) {
        ChartPhase.Failed(e.message?.takeIf { it.isNotBlank() } ?: "Couldn't load the chart")
    } catch (_: Exception) {
        ChartPhase.Failed("Couldn't load the chart")
    }

    companion object {
        fun factory(
            mint: String,
            postMinute: Long,
            api: NoCapApi = HttpNoCapApi(BuildConfig.API_BASE),
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (!CallViewModel::class.java.isAssignableFrom(modelClass)) {
                    throw IllegalArgumentException("Expected CallViewModel")
                }
                @Suppress("UNCHECKED_CAST")
                return CallViewModel(mint, postMinute, api) as T
            }
        }
    }
}
