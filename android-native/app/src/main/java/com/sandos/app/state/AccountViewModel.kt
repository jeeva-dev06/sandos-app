package com.sandos.app.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sandos.app.data.Address
import com.sandos.app.data.AddressBody
import com.sandos.app.data.CreationBody
import com.sandos.app.data.DeleteAccountBody
import com.sandos.app.data.FavoritesBody
import com.sandos.app.data.Me
import com.sandos.app.data.MeUpdate
import com.sandos.app.data.OtpRequest
import com.sandos.app.data.OtpVerify
import com.sandos.app.data.RefreshBody
import com.sandos.app.data.SandosJson
import com.sandos.app.data.SavedCreation
import com.sandos.app.data.orThrow
import com.sandos.app.data.statusCode
import com.sandos.app.data.userMessage
import com.sandos.app.domain.Validate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

data class AccountState(
    val me: Me? = null,
    val addresses: List<Address> = emptyList(),
    val favorites: Set<Int> = emptySet(),
    val creations: List<SavedCreation> = emptyList(),
    val otpPhone: String? = null,
    val devOtp: String? = null,
    val busy: Boolean = false,
    /** Set when deletion is refused because an order is still in progress. */
    val deleteBlocked: String? = null,
)

class AccountViewModel(private val deps: Deps) : ViewModel() {
    private val mutable = MutableStateFlow(AccountState())
    val state: StateFlow<AccountState> = mutable

    private fun run(block: suspend () -> Unit) {
        mutable.update { it.copy(busy = true) }
        viewModelScope.safely(deps, onError = { e ->
            mutable.update { it.copy(busy = false) }
            deps.notice.value = e.userMessage(deps.prefs.value.language)
        }) {
            block()
            mutable.update { it.copy(busy = false) }
        }
    }

    fun load() {
        if (!deps.signedIn.value) {
            mutable.value = AccountState()
            return
        }
        viewModelScope.safely(deps, onError = { e -> if (!e.quietOnLoad()) deps.notice.value = e.userMessage(deps.prefs.value.language) }) {
            val me = deps.api.me()
            mutable.update { it.copy(me = me) }
            val addresses = deps.api.addresses().addresses
            mutable.update { it.copy(addresses = addresses) }
            val favorites = deps.api.favorites().menuItemIds.toSet()
            mutable.update { it.copy(favorites = favorites) }
            val creations = deps.api.creations().creations
            mutable.update { it.copy(creations = creations) }
        }
    }

    fun requestOtp(phone: String) {
        if (!Validate.phone(phone)) return
        run {
            val reply = deps.api.requestOtp(OtpRequest(phone))
            mutable.update { it.copy(otpPhone = phone, devOtp = reply.devOtp) }
        }
    }

    fun changeNumber() = mutable.update { it.copy(otpPhone = null, devOtp = null) }

    fun verifyOtp(code: String, onSignedIn: () -> Unit) {
        val phone = mutable.value.otpPhone ?: return
        run {
            deps.tokens.write(deps.api.verifyOtp(OtpVerify(phone, code)))
            deps.signedIn.value = true
            mutable.update { it.copy(otpPhone = null, devOtp = null) }
            load()
            onSignedIn()
        }
    }

    /** Signs out locally even when the server cannot be told. */
    fun signOut() {
        val refresh = deps.tokens.read()?.refreshToken
        viewModelScope.safely(deps, onError = { deps.sessionEnded() }) {
            if (refresh != null) deps.api.logout(RefreshBody(refresh))
            deps.sessionEnded()
        }
        mutable.value = AccountState()
    }

    fun updateProfile(update: MeUpdate, done: String) = run {
        val me = deps.api.updateMe(update)
        mutable.update { it.copy(me = me) }
        deps.notice.value = done
    }

    /** v4.5: the server stores the birthday (month and day together) and decides the birthday treat. */
    fun saveBirthday(month: Int, day: Int, done: String) {
        updateProfile(MeUpdate(birthMonth = month, birthDay = day), done)
    }

    /** v4.5: allergen hard locks live on the server so every device and the checkout agree. */
    fun saveAllergenLocks(locks: List<String>, done: String) {
        updateProfile(MeUpdate(allergenLocks = locks), done)
    }

    fun deleteAccount(confirmText: String, onDeleted: () -> Unit) {
        if (confirmText.trim() != "DELETE") return
        mutable.update { it.copy(busy = true, deleteBlocked = null) }
        viewModelScope.safely(deps, onError = { e ->
            val message = e.userMessage(deps.prefs.value.language)
            mutable.update { it.copy(busy = false, deleteBlocked = message.takeIf { e.statusCode() == 409 }) }
            if (e.statusCode() != 409) deps.notice.value = message
        }) {
            deps.api.deleteMe(DeleteAccountBody("DELETE")).orThrow()
            deps.sessionEnded()
            mutable.value = AccountState()
            onDeleted()
        }
    }

    fun saveAddress(id: Int?, body: AddressBody, clearPin: Boolean = false, onSaved: (Address) -> Unit) = run {
        val saved = when {
            id == null -> deps.api.addAddress(body).address
            clearPin && body.lat == null && body.lng == null -> {
                val fields = SandosJson.encodeToJsonElement(AddressBody.serializer(), body).jsonObject.toMutableMap()
                fields["lat"] = JsonNull
                fields["lng"] = JsonNull
                deps.api.updateAddressFields(id, JsonObject(fields)).address
            }
            else -> deps.api.updateAddress(id, body).address
        }
        val all = deps.api.addresses().addresses
        mutable.update { it.copy(addresses = all) }
        onSaved(saved)
    }

    fun deleteAddress(id: Int) = run {
        deps.api.deleteAddress(id).orThrow()
        val all = deps.api.addresses().addresses
        mutable.update { it.copy(addresses = all) }
    }

    fun toggleFavorite(itemId: Int) {
        val had = itemId in mutable.value.favorites
        mutable.update { it.copy(favorites = if (had) it.favorites - itemId else it.favorites + itemId) }
        viewModelScope.safely(deps, onError = { e ->
            mutable.update { it.copy(favorites = if (had) it.favorites + itemId else it.favorites - itemId) }
            deps.notice.value = e.userMessage(deps.prefs.value.language)
        }) {
            val body = FavoritesBody(listOf(itemId))
            if (had) deps.api.removeFavorites(body) else deps.api.addFavorites(body)
        }
    }

    fun saveCreation(body: CreationBody, done: String) = run {
        val creation = deps.api.saveCreation(body).creation
        mutable.update { it.copy(creations = listOf(creation) + it.creations) }
        deps.notice.value = done
    }

    fun deleteCreation(id: Int) = run {
        deps.api.deleteCreation(id).orThrow()
        mutable.update { s -> s.copy(creations = s.creations.filterNot { it.id == id }) }
    }
}
