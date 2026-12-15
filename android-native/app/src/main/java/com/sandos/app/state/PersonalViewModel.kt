package com.sandos.app.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sandos.app.data.Pairing
import com.sandos.app.data.PairingsBody
import com.sandos.app.data.YourUsual
import com.sandos.app.data.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PersonalState(
    val usual: YourUsual? = null,
    val lifetimeDirectSavings: Double = 0.0,
    val pairings: List<Pairing> = emptyList(),
    /** The cart (store + dish ids) the current [pairings] were fetched for. */
    val pairingsFor: String = "",
)

/**
 * "Your usual", lifetime direct savings and cart pairings (backend v4.3). Every call is best
 * effort: an older backend (404/405) or a network failure simply leaves the feature hidden; any other
 * server error is shown.
 */
class PersonalViewModel(private val deps: Deps) : ViewModel() {
    private val mutable = MutableStateFlow(PersonalState())
    val state: StateFlow<PersonalState> = mutable
    private var pairingJob: Job? = null

    fun clear() {
        pairingJob?.cancel()
        mutable.value = PersonalState()
    }

    /** Signed-in customers only: loads the usual basket for [storeId] (or [storeCode]). */
    fun load(storeId: Int?) {
        if (!deps.signedIn.value) {
            mutable.update { it.copy(usual = null, lifetimeDirectSavings = 0.0) }
            return
        }
        viewModelScope.launch {
            val reply = quietly { deps.api.personalization(storeId) } ?: return@launch
            val excluded = deps.featurePrefs.value.excludedUsualOrderIds
            val usual = reply.yourUsual?.takeIf { u -> u.items.isNotEmpty() && u.orderId !in excluded }
            mutable.update { it.copy(usual = usual, lifetimeDirectSavings = reply.lifetimeDirectSavings) }
        }
    }

    /** Re-reads pairings for the cart, debounced; an empty cart clears them. */
    fun refreshPairings(storeCode: String?, storeId: Int?, cartItemIds: List<Int>) {
        val ids = cartItemIds.distinct().sorted()
        val key = "$storeCode|$storeId|${ids.joinToString(",")}"
        if (key == mutable.value.pairingsFor) return
        pairingJob?.cancel()
        if (ids.isEmpty() || (storeCode == null && storeId == null)) {
            mutable.update { it.copy(pairings = emptyList(), pairingsFor = key) }
            return
        }
        pairingJob = viewModelScope.launch {
            delay(PAIRINGS_DEBOUNCE_MS)
            val reply = quietly { deps.api.pairings(PairingsBody(storeCode = storeCode, storeId = storeId, cartItemIds = ids)) }
            mutable.update { it.copy(pairings = reply?.pairings.orEmpty().take(3), pairingsFor = key) }
        }
    }

    private suspend fun <T> quietly(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (!e.quietOnLoad()) deps.notice.value = e.userMessage(deps.prefs.value.language)
        null
    }

    private companion object {
        const val PAIRINGS_DEBOUNCE_MS = 350L
    }
}
