package com.sandos.app.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sandos.app.data.AppConfig
import com.sandos.app.data.Catalog
import com.sandos.app.data.CatalogSyncManager
import com.sandos.app.data.MenuSnapshot
import com.sandos.app.data.SyncResult
import com.sandos.app.data.awaitServerReady
import com.sandos.app.data.isOfflineFallback
import com.sandos.app.data.isServerWaking
import com.sandos.app.data.Store
import com.sandos.app.data.userMessage
import com.sandos.app.domain.MenuFilter
import com.sandos.app.domain.features.CravingMood
import com.sandos.app.domain.features.HomeFilters
import com.sandos.app.domain.features.clearedChips
import com.sandos.app.domain.features.resetAll
import com.sandos.app.domain.todaysOfferFrom
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MenuState(
    val config: AppConfig? = null,
    val stores: List<Store> = emptyList(),
    val catalog: Catalog? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val categoryId: Int? = null,
    val filters: Set<MenuFilter> = emptySet(),
    val expressOnly: Boolean = false,
    val selectedMood: CravingMood? = null,
    val dietaryPassportOnly: Boolean = false,
    /** True while the saved menu is shown because the server could not be reached. */
    val offline: Boolean = false,
    /**
     * True while the free-tier server is waking from sleep: the menu polls its readiness check and loads
     * again on its own, showing "Waking up kitchen server, retrying…" instead of an error meanwhile.
     */
    val waking: Boolean = false,
) {
    val blocked: Boolean get() = config?.maintenanceMode == true || config?.forceUpdate == true

    /** Search, category, chips and vibe as one value, with the customer's dietary passport. */
    fun homeFilters(dietaryPrefs: List<String> = emptyList()) = HomeFilters(
        query = query, categoryId = categoryId, filters = filters, expressOnly = expressOnly,
        mood = selectedMood, dietaryOnly = dietaryPassportOnly, dietaryPrefs = dietaryPrefs,
    )

    internal fun with(f: HomeFilters) = copy(
        query = f.query, categoryId = f.categoryId, filters = f.filters, expressOnly = f.expressOnly,
        selectedMood = f.mood, dietaryPassportOnly = f.dietaryOnly,
    )
}

class MenuViewModel(private val deps: Deps, private val appVersion: String) : ViewModel() {
    private val mutable = MutableStateFlow(MenuState())
    val state: StateFlow<MenuState> = mutable
    private var loading: Job? = null
    private var wakeWatch: Job? = null

    /** The boot gate never blocks browsing: an unreachable server simply leaves [MenuState.config] empty. */
    fun checkConfig() {
        viewModelScope.safely(deps, onError = { e ->
            // A sleeping server is reported once, by the menu's wake-up notice, which re-checks the config.
            if (!e.quietOnLoad() && !e.isServerWaking()) deps.notice.value = e.userMessage(deps.prefs.value.language)
        }) {
            val config = deps.api.config("android", appVersion, deps.prefs.value.storeCode)
            mutable.update { it.copy(config = config) }
        }
    }

    /** Loads the menu now (the Retry button, branch switches, live updates): any wake-up wait is cut short. */
    fun refresh() {
        wakeWatch?.cancel()
        wakeWatch = null
        load(mayWait = true)
    }

    private fun load(mayWait: Boolean) {
        loading?.cancel()
        val sync = deps.catalogSync
        if (sync != null) {
            refreshCached(sync, mayWait)
            return
        }
        mutable.update { it.copy(loading = true, error = null) }
        loading = viewModelScope.safely(deps, onError = { e -> failed(e, mayWait) }) {
            val stores = deps.api.stores().stores
            val saved = deps.prefs.value.storeCode
            val code = stores.firstOrNull { it.code == saved }?.code ?: stores.firstOrNull()?.code
            val catalog = deps.api.catalog(code)
            if (code != null && code != saved) deps.prefs.update { it.copy(storeCode = code) }
            deps.todaysOffer.value = catalog.todaysOffer
            mutable.update { current ->
                val distances = current.stores.associateBy { it.code }
                current.copy(
                    stores = stores.map { s -> s.copy(distanceKm = s.distanceKm ?: distances[s.code]?.distanceKm) },
                    catalog = catalog,
                    loading = false,
                    waking = false,
                )
            }
        }
    }

    /**
     * A failed load. A sleeping server (timeout, 502/503/504) gets one patient wait: the wake-up notice shows
     * while `/health/ready` is polled with backoff (about 45 s), then the menu loads again. A phone without
     * internet, or any other failure, is reported at once.
     */
    private fun failed(e: Throwable, mayWait: Boolean) {
        if (mayWait && e.isServerWaking() && mutable.value.catalog == null) {
            mutable.update { it.copy(loading = false, waking = true, error = null) }
            watchWakeUp(onTimeout = { mutable.update { it.copy(waking = false, error = e.userMessage(deps.prefs.value.language)) } })
        } else {
            mutable.update { it.copy(loading = false, waking = false, error = e.userMessage(deps.prefs.value.language)) }
        }
    }

    private fun watchWakeUp(onTimeout: () -> Unit) {
        wakeWatch?.cancel()
        wakeWatch = viewModelScope.launch {
            val ready = awaitServerReady(deps.api, deps.wakePolicy)
            wakeWatch = null
            if (!ready) {
                onTimeout()
                return@launch
            }
            if (mutable.value.config == null) checkConfig()
            load(mayWait = false)
        }
    }

    /** Stale-while-revalidate: show the saved menu at once, then check the server with If-None-Match. */
    private fun refreshCached(sync: CatalogSyncManager, mayWait: Boolean) {
        val preferred = deps.prefs.value.storeCode
        mutable.update { it.copy(loading = it.catalog == null, error = null) }
        loading = viewModelScope.safely(deps, onError = { e -> failed(e, mayWait) }) {
            var shown: MenuSnapshot? = null
            if (mutable.value.catalog == null) {
                shown = sync.hydrate(preferred)
                shown?.catalog?.let { show(it, shown.stores, offline = false) }
            }
            val result = sync.revalidate(preferred, shown)
            val snapshot = result.snapshot
            val catalog = snapshot?.catalog
            if (catalog == null) {
                if (result is SyncResult.Offline) throw result.error
                mutable.update { it.copy(loading = false) }
                return@safely
            }
            val code = snapshot.storeCode
            if (code != null && code != deps.prefs.value.storeCode) deps.prefs.update { it.copy(storeCode = code) }
            show(catalog, snapshot.stores, offline = isOfflineFallback(result))
            // The saved menu is on screen because the server is asleep: wait for it quietly, then refresh.
            if (mayWait && result is SyncResult.Offline && isOfflineFallback(result) && result.error.isServerWaking()) {
                watchWakeUp(onTimeout = {})
            }
        }
    }

    private fun show(catalog: Catalog, stores: List<Store>, offline: Boolean) {
        deps.todaysOffer.value = catalog.todaysOffer
        mutable.update { current ->
            val distances = current.stores.associateBy { it.code }
            current.copy(
                stores = stores.map { s -> s.copy(distanceKm = s.distanceKm ?: distances[s.code]?.distanceKm) },
                catalog = catalog,
                loading = false,
                offline = offline,
                waking = false,
            )
        }
    }

    /**
     * Re-reads only Today's Offer (cheap; no menu payload), so a merchant switching it off or swapping
     * the dish shows up without a full reload. Failures keep what is on screen.
     */
    fun refreshOffer() {
        val code = mutable.value.catalog?.store?.code ?: return
        viewModelScope.safely(deps, onError = { e -> if (!e.quietOnLoad()) deps.notice.value = e.userMessage(deps.prefs.value.language) }) {
            val offer = todaysOfferFrom(deps.api.todaysOffer(code))
            if (mutable.value.catalog?.store?.code != code) return@safely
            deps.todaysOffer.value = offer
            mutable.update { s -> s.copy(catalog = s.catalog?.copy(todaysOffer = offer)) }
        }
    }

    fun selectStore(code: String) {
        deps.prefs.update { it.copy(storeCode = code.ifEmpty { null }) }
        deps.todaysOffer.value = null
        mutable.update { it.copy(catalog = null, categoryId = null) }
        refresh()
        checkConfig()
    }

    /** Re-sorts branches nearest first and fills in their distance. */
    fun locate(lat: Double, lng: Double) {
        viewModelScope.safely(deps) {
            val stores = deps.api.stores(lat, lng).stores
            mutable.update { it.copy(stores = stores) }
        }
    }

    fun setQuery(value: String) = mutable.update { it.copy(query = value) }
    fun setCategory(id: Int?) = mutable.update { it.copy(categoryId = id) }
    fun toggleFilter(filter: MenuFilter) = mutable.update {
        it.copy(filters = if (filter in it.filters) it.filters - filter else it.filters + filter)
    }
    fun toggleExpress() = mutable.update { it.copy(expressOnly = !it.expressOnly) }
    fun toggleMood(mood: CravingMood) = mutable.update {
        it.copy(selectedMood = if (it.selectedMood == mood) null else mood)
    }
    /** Sets the vibe from the Vibes sheet; null turns it off. */
    fun setMood(mood: CravingMood?) = mutable.update { it.copy(selectedMood = mood) }
    fun toggleDietaryPassport() = mutable.update { it.copy(dietaryPassportOnly = !it.dietaryPassportOnly) }

    /** The rail's "Clear" chip: every chip and vibe off; search and category stay. */
    fun clearFilters() = mutable.update { it.with(it.homeFilters().clearedChips()) }

    /** The empty state's "Reset filters": the full menu again. */
    fun resetFilters() = mutable.update { it.with(it.homeFilters().resetAll()) }
}
