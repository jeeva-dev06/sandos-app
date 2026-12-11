package com.sandos.app.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sandos.app.data.AppConfig
import com.sandos.app.data.Catalog
import com.sandos.app.data.Store
import com.sandos.app.data.userMessage
import com.sandos.app.domain.MenuFilter
import com.sandos.app.domain.todaysOfferFrom
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

data class MenuState(
    val config: AppConfig? = null,
    val stores: List<Store> = emptyList(),
    val catalog: Catalog? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val categoryId: Int? = null,
    val filters: Set<MenuFilter> = emptySet(),
) {
    val blocked: Boolean get() = config?.maintenanceMode == true || config?.forceUpdate == true
}

class MenuViewModel(private val deps: Deps, private val appVersion: String) : ViewModel() {
    private val mutable = MutableStateFlow(MenuState())
    val state: StateFlow<MenuState> = mutable
    private var loading: Job? = null

    /** The boot gate never blocks browsing: an unreachable server simply leaves [MenuState.config] empty. */
    fun checkConfig() {
        viewModelScope.safely(deps, onError = {}) {
            val config = deps.api.config("android", appVersion, deps.prefs.value.storeCode)
            mutable.update { it.copy(config = config) }
        }
    }

    fun refresh() {
        loading?.cancel()
        mutable.update { it.copy(loading = true, error = null) }
        loading = viewModelScope.safely(deps, onError = { e ->
            mutable.update { it.copy(loading = false, error = e.userMessage()) }
        }) {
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
                )
            }
        }
    }

    /**
     * Re-reads only Today's Offer (cheap; no menu payload), so a merchant switching it off or swapping
     * the dish shows up without a full reload. Failures keep what is on screen.
     */
    fun refreshOffer() {
        val code = mutable.value.catalog?.store?.code ?: return
        viewModelScope.safely(deps, onError = {}) {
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
}
