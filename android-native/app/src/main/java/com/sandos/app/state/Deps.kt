package com.sandos.app.state

import com.sandos.app.data.Preferences
import com.sandos.app.data.SandosApi
import com.sandos.app.data.TokenStore
import com.sandos.app.data.features.FeaturePrefs
import com.sandos.app.data.features.MemoryFeaturePrefs
import com.sandos.app.data.statusCode
import com.sandos.app.data.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** What every view model needs. Tests build one around a fake server. */
class Deps(
    val api: SandosApi,
    val tokens: TokenStore,
    val prefs: Preferences,
    /** Saved-menu cache with ETag revalidation; null in tests and wherever caching is not wanted. */
    val catalogSync: com.sandos.app.data.CatalogSyncManager? = null,
    val featurePrefs: FeaturePrefs = MemoryFeaturePrefs(),
    /** How long the menu waits for a sleeping server to wake before showing the error. */
    val wakePolicy: com.sandos.app.data.WakePolicy = com.sandos.app.data.WakePolicy(),
) {
    /** One-line notices shown as a snackbar. */
    val notice = MutableStateFlow<String?>(null)

    /** The branch's live Today's Offer (null = switched off). Written by the menu, read by the cart. */
    val todaysOffer = MutableStateFlow<com.sandos.app.data.TodaysOffer?>(null)

    /** Flips to false when the user signs out or the refresh token is rejected. */
    val signedIn = MutableStateFlow(tokens.read() != null)

    fun sessionEnded() {
        tokens.clear()
        signedIn.value = false
    }
}

/** Launches [block], reporting failures as a notice instead of crashing. */
fun CoroutineScope.safely(deps: Deps, onError: (Throwable) -> Unit = { deps.notice.value = it.userMessage(deps.prefs.value.language) }, block: suspend () -> Unit) =
    launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onError(e)
        }
    }

/**
 * True when a background load may fail silently: the server does not have the feature (404/405) or
 * cannot be reached. Every other failure (4xx/5xx, unreadable reply) must be shown.
 */
fun Throwable.quietOnLoad(): Boolean = when (val status = statusCode()) {
    null -> this is java.io.IOException
    else -> status == 404 || status == 405
}
