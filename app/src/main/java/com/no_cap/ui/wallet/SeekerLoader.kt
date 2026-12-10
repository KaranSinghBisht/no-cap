package com.no_cap.ui.wallet

import com.no_cap.data.auth.SeekerApi
import com.no_cap.data.auth.SeekerStatus
import kotlinx.coroutines.CancellationException

/** One seeker lookup. A failure is nothing to show: no error, no retry from here. */
internal class SeekerLoader(private val api: SeekerApi) {
    suspend fun load(token: String): SeekerStatus? = try {
        api.seeker(token)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
