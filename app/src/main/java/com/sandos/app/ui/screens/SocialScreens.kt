package com.sandos.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sandos.app.data.MenuItem
import com.sandos.app.domain.Validate
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.normaliseGroupCode
import com.sandos.app.domain.paymentMethods
import com.sandos.app.domain.rupees
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.KeyValue
import com.sandos.app.ui.components.Page
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.shareText
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t

@Composable
fun GroupScreen(app: AppModel) {
    val state by app.group.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val menu by app.menu.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    var code by rememberSaveable { mutableStateOf("") }
    var cap by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var dish by remember { mutableStateOf<MenuItem?>(null) }
    val context = LocalContext.current
    val badCode = t("group.badCode")
    val needName = t("group.needName")

    LaunchedEffect(Unit) {
        if (menu.catalog == null) app.menu.refresh()
        app.account.load()
    }
    // Dishes must come from the room's branch.
    LaunchedEffect(state.cart?.storeId, menu.stores) {
        val store = menu.stores.firstOrNull { it.id == state.cart?.storeId }
        if (store != null && store.code != settings.storeCode) app.menu.selectStore(store.code)
    }

    Page(t("group.title"), app.back) {
        Field(settings.participantName, app.group::setName, t("group.name"))
        val cart = state.cart
        if (state.code == null || cart == null) {
            SandosCard {
                SectionTitle(t("group.start"))
                Field(cap, { cap = it.filter(Char::isDigit).take(5) }, t("group.budget"), keyboard = KeyboardType.Number)
                if (!signedIn) {
                    SecondaryButton(t("profile.signIn"), { app.go(Routes.AUTH) })
                } else {
                    PrimaryButton(t("group.start"), {
                        val store = settings.storeCode ?: return@PrimaryButton
                        app.group.create(store, settings.mode, settings.participantName.trim(), cap.toDoubleOrNull()?.takeIf { it > 0 })
                    }, enabled = settings.storeCode != null && !state.busy)
                }
            }
            SandosCard {
                Field(code, { code = it.uppercase().take(12) }, t("group.code"))
                SecondaryButton(t("group.join"), {
                    val clean = normaliseGroupCode(code)
                    if (clean == null) app.deps.notice.value = badCode else app.group.open(clean)
                }, enabled = code.isNotBlank())
            }
            return@Page
        }

        SandosCard(color = colors.accentTint) {
            Text(cart.code, style = MaterialTheme.typography.displaySmall, color = colors.accent)
            cart.perPersonBudgetCap?.let { Text(t("group.budget") + ": " + rupees(it)) }
            if (cart.status != "OPEN") Text(t("group.status.${cart.status}"), color = colors.amber)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(t("group.share"), { context.shareText("sandos://group/${cart.code}") })
                SecondaryButton(t("group.leave"), { app.group.leave() })
            }
        }
        if (cart.status == "OPEN") {
            PrimaryButton(t("group.add"), {
                if (settings.participantName.isBlank()) app.deps.notice.value = needName else picking = true
            })
        }
        if (cart.participants.isEmpty()) Text(t("group.empty"), color = colors.inkMuted)
        cart.participants.forEach { person ->
            SandosCard {
                KeyValue(person.participantName, rupees(person.itemsTotal), strong = true)
                person.items.forEach { line ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${line.quantity} × ${line.name.orEmpty()}" + (line.note?.let { " ($it)" } ?: ""), modifier = Modifier.weight(1f))
                        Text(rupees(line.lineTotal))
                        if (app.group.canRemove(line.id)) SecondaryButton("✕", { app.group.remove(line.id) })
                    }
                }
            }
        }

        val result = state.result
        val split = result?.splitSummary ?: cart.splitSummary
        if (split.isNotEmpty()) {
            SandosCard {
                SectionTitle(t("group.split"))
                split.forEach { KeyValue(it.participantName, rupees(it.totalOwed)) }
                val total = result?.order?.grandTotal ?: cart.totals?.grandTotal
                if (total != null) KeyValue(t("group.total"), rupees(total), strong = true)
            }
        }
        cart.totals?.error?.let { Text(it, color = colors.nonVeg) }

        if (result != null) {
            PrimaryButton(t("tracker.title"), { app.go(Routes.tracker(result.order.id)) })
        } else if (cart.status == "OPEN" && cart.isHost) {
            GroupCheckout(app, cart.fulfillmentType, cart.totals?.grandTotal, cart.participants.isNotEmpty() && cart.totals?.error == null)
        } else if (cart.status == "OPEN") {
            Text(t("group.waiting"), color = colors.inkMuted)
        }
    }

    if (picking) {
        Sheet({ picking = false }) {
            Text(t("group.add"), style = MaterialTheme.typography.titleLarge)
            menu.catalog?.items.orEmpty().filter { it.isAvailable }.forEach { item ->
                SandosCard(onClick = { dish = item; picking = false }) {
                    KeyValue(displayName(item), rupees(effectivePrice(item)))
                }
            }
        }
    }
    dish?.let { item ->
        DishSheet(app, item, onDismiss = { dish = null }, onAdd = { options, tag, quantity ->
            app.group.add(item.id, options, tag, quantity)
        })
    }
}

@Composable
private fun GroupCheckout(app: AppModel, fulfillment: String, total: Double?, ready: Boolean) {
    val account by app.account.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val state by app.group.state.collectAsState()
    var payment by remember { mutableStateOf(paymentMethods(fulfillment).first()) }
    var addressId by remember(account.addresses) { mutableStateOf((account.addresses.firstOrNull { it.isDefault } ?: account.addresses.firstOrNull())?.id) }
    val delivery = fulfillment == "DELIVERY"
    val dineIn = fulfillment == "DINE_IN"
    if (delivery) {
        SandosCard {
            SectionTitle(t("checkout.address"))
            AddressList(app, selectedId = addressId) { addressId = it.id }
        }
    }
    if (dineIn) Field(settings.tableNumber, { v -> app.prefs.update { it.copy(tableNumber = v.take(10)) } }, t("checkout.table"))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        paymentMethods(fulfillment).forEach { m -> Chip(t("pay.$m"), payment == m, { payment = m }) }
    }
    val complete = (!delivery || addressId != null) && (!dineIn || Validate.table(settings.tableNumber))
    PrimaryButton(
        t("group.checkout", "total" to rupees(total ?: 0.0)),
        { app.group.checkout(payment, addressId.takeIf { delivery }, settings.tableNumber.takeIf { dineIn }) },
        enabled = ready && complete && !state.busy,
    )
}

@Composable
fun RewardsScreen(app: AppModel, referralCode: String?) {
    val state by app.rewards.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    val context = LocalContext.current
    var code by rememberSaveable { mutableStateOf(referralCode.orEmpty()) }
    LaunchedEffect(signedIn) { app.rewards.load() }
    Page(t("rewards.title"), app.back) {
        if (!signedIn) {
            SignInPrompt(app)
            return@Page
        }
        val rewards = state.rewards
        SandosCard(color = colors.accentTint) {
            KeyValue(t("profile.points"), (rewards?.loyaltyPoints ?: 0).toString(), strong = true)
            KeyValue(t("profile.wallet"), rupees(state.wallet?.walletBalance ?: 0.0), strong = true)
        }
        if (rewards != null) {
            SandosCard {
                SectionTitle(t("rewards.referral"))
                Text(t("rewards.referralHint", "a" to rewards.referralBonusPoints, "b" to rewards.refereeBonusPoints), color = colors.inkMuted)
                rewards.referralCode?.let { own ->
                    Text(own, style = MaterialTheme.typography.headlineSmall, color = colors.accent)
                    SecondaryButton(t("rewards.share"), { context.shareText("sandos://refer/$own") })
                }
                if (!rewards.referredBy) {
                    Field(code, { code = it.uppercase().take(20) }, t("rewards.enterCode"))
                    SecondaryButton(t("checkout.apply"), { app.rewards.applyReferral(code) }, enabled = code.length >= 6 && !state.busy)
                }
            }
        }
        if (state.plans.isNotEmpty()) {
            SectionTitle(t("rewards.plans"))
            state.plans.forEach { plan ->
                SandosCard {
                    Text(plan.name, style = MaterialTheme.typography.titleSmall)
                    Text(t("rewards.days", "n" to plan.durationDays), color = colors.inkMuted)
                    SecondaryButton(
                        t("rewards.buy", "price" to rupees(plan.price)),
                        { app.rewards.buy(plan.code) },
                        Modifier.fillMaxWidth(),
                        !state.busy && (state.wallet?.walletBalance ?: 0.0) >= plan.price,
                    )
                }
            }
        }
        val activity = state.wallet?.transactions.orEmpty() + rewards?.transactions.orEmpty()
        if (activity.isNotEmpty()) {
            SectionTitle(t("rewards.activity"))
            SandosCard {
                activity.sortedByDescending { it.createdAtIst }.take(30).forEach { entry ->
                    val amount = if (entry.amountDelta != 0.0) rupees(entry.amountDelta) else "${entry.pointsDelta} ★"
                    KeyValue(entry.note.ifBlank { entry.type }, amount)
                }
            }
        }
    }
}
