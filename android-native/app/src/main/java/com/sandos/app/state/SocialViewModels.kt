package com.sandos.app.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sandos.app.data.ActivatePlanBody
import com.sandos.app.data.GroupCart
import com.sandos.app.data.GroupCheckoutBody
import com.sandos.app.data.GroupCheckoutResponse
import com.sandos.app.data.GroupCreateBody
import com.sandos.app.data.GroupItemBody
import com.sandos.app.data.Plan
import com.sandos.app.data.ReferralBody
import com.sandos.app.data.Rewards
import com.sandos.app.data.SandosJson
import com.sandos.app.data.WalletSummary
import com.sandos.app.data.orThrow
import com.sandos.app.data.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.util.UUID

private val KEYS = MapSerializer(String.serializer(), String.serializer())

data class GroupState(
    val code: String? = null,
    val cart: GroupCart? = null,
    val result: GroupCheckoutResponse? = null,
    val busy: Boolean = false,
)

class GroupViewModel(private val deps: Deps) : ViewModel() {
    private val mutable = MutableStateFlow(GroupState())
    val state: StateFlow<GroupState> = mutable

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

    private fun editKeys(): Map<String, String> = deps.prefs.value.groupKeysJson.takeIf { it.isNotBlank() }?.let {
        try {
            SandosJson.decodeFromString(KEYS, it)
        } catch (_: IllegalArgumentException) {
            null
        }
    }.orEmpty()

    private fun rememberKey(code: String, itemId: Int, key: String) {
        val keys = (editKeys() + ("$code:$itemId" to key)).entries.toList().takeLast(100).associate { it.key to it.value }
        deps.prefs.update { it.copy(groupKeysJson = SandosJson.encodeToString(KEYS, keys)) }
    }

    /** Whether this device may remove a line: the host may remove any, guests only their own. */
    fun canRemove(itemId: Int): Boolean {
        val cart = mutable.value.cart ?: return false
        return cart.status == "OPEN" && (cart.isHost || "${cart.code}:$itemId" in editKeys())
    }

    fun create(storeCode: String, fulfillment: String, hostName: String, cap: Double?) = run {
        val cart = deps.api.createGroup(GroupCreateBody(storeCode, fulfillment, hostName.ifBlank { "Host" }, cap)).groupCart
        deps.prefs.update { it.copy(participantName = hostName) }
        mutable.value = GroupState(code = cart.code, cart = cart)
    }

    fun open(code: String) {
        if (mutable.value.code != code) mutable.value = GroupState(code = code)
        reload()
    }

    fun reload() {
        val code = mutable.value.code ?: return
        run {
            val cart = deps.api.group(code).groupCart
            mutable.update { it.copy(cart = cart) }
        }
    }

    fun leave() {
        mutable.value = GroupState()
    }

    fun add(menuItemId: Int, optionIds: List<Int>, note: String?, quantity: Int = 1) {
        val code = mutable.value.code ?: return
        val name = deps.prefs.value.participantName.trim()
        if (name.isEmpty()) return
        run {
            val reply = deps.api.addGroupItem(code, GroupItemBody(name, menuItemId, quantity, optionIds, note))
            rememberKey(code, reply.itemId, reply.editKey)
            mutable.update { it.copy(cart = reply.groupCart) }
        }
    }

    fun remove(itemId: Int) {
        val code = mutable.value.code ?: return
        run {
            val cart = deps.api.removeGroupItem(code, itemId, editKeys()["$code:$itemId"]).groupCart
            mutable.update { it.copy(cart = cart) }
        }
    }

    fun setName(name: String) = deps.prefs.update { it.copy(participantName = name.take(60)) }

    fun checkout(payment: String, addressId: Int?, table: String?) {
        val code = mutable.value.code ?: return
        if (mutable.value.busy) return
        run {
            // Derived from the room, so a retried checkout cannot create a second order.
            val orderId = UUID.nameUUIDFromBytes(code.toByteArray()).toString().take(24)
            val result = deps.api.checkoutGroup(code, GroupCheckoutBody(orderId, payment, addressId, table))
            mutable.update { it.copy(result = result, cart = it.cart?.copy(status = "CHECKED_OUT")) }
        }
    }
}

data class RewardsState(
    val rewards: Rewards? = null,
    val wallet: WalletSummary? = null,
    val plans: List<Plan> = emptyList(),
    val busy: Boolean = false,
)

class RewardsViewModel(private val deps: Deps) : ViewModel() {
    private val mutable = MutableStateFlow(RewardsState())
    val state: StateFlow<RewardsState> = mutable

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

    private suspend fun fetch() {
        val rewards = deps.api.rewards()
        val wallet = deps.api.wallet()
        val plans = deps.api.plans().plans
        mutable.update { it.copy(rewards = rewards, wallet = wallet, plans = plans) }
    }

    fun load() {
        if (!deps.signedIn.value) {
            mutable.value = RewardsState()
            return
        }
        run { fetch() }
    }

    fun buy(planCode: String) = run {
        deps.api.activatePlan(ActivatePlanBody(planCode)).orThrow()
        fetch()
    }

    fun applyReferral(code: String) = run {
        deps.notice.value = deps.api.applyReferral(ReferralBody(code.trim().uppercase())).message
        fetch()
    }
}
