package com.sandos.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sandos.app.data.Quote
import com.sandos.app.domain.DIP_OPTIONS
import com.sandos.app.domain.SCHEDULE_OFFSETS
import com.sandos.app.domain.Schedule
import com.sandos.app.domain.Validate
import com.sandos.app.domain.afterSnoozeSlot
import com.sandos.app.domain.billRows
import com.sandos.app.domain.clockLabel
import com.sandos.app.domain.freeDeliveryProgress
import com.sandos.app.domain.payable
import com.sandos.app.domain.paymentMethods
import com.sandos.app.domain.previewTotal
import com.sandos.app.domain.rateLabel
import com.sandos.app.domain.rupees
import com.sandos.app.domain.scheduleAllowed
import com.sandos.app.domain.snoozeOf
import com.sandos.app.domain.taxByRate
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.EmptyState
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.KeyValue
import com.sandos.app.ui.components.Page
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.ToggleRow
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t

@Composable
fun CheckoutScreen(app: AppModel) {
    val cart by app.cart.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val menu by app.menu.state.collectAsState()
    val account by app.account.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    var showCoupons by remember { mutableStateOf(false) }
    var showAddresses by remember { mutableStateOf(false) }
    val now = rememberNow()
    val o = cart.options
    val store = menu.catalog?.store
    val snooze = snoozeOf(store, now)
    val mode = settings.mode

    LaunchedEffect(signedIn, mode) {
        if (menu.catalog == null) app.menu.refresh()
        app.cart.requote()
    }
    LaunchedEffect(account.addresses) {
        if (account.addresses.none { it.id == cart.options.addressId }) {
            val preferred = account.addresses.firstOrNull { it.isDefault } ?: account.addresses.firstOrNull()
            app.cart.setOptions { it.copy(addressId = preferred?.id) }
        }
    }
    LaunchedEffect(account.me) {
        val me = account.me ?: return@LaunchedEffect
        app.cart.setOptions { it.copy(company = it.company.ifBlank { me.companyName.orEmpty() }, gstin = it.gstin.ifBlank { me.gstin.orEmpty() }) }
    }

    val quote = cart.quote
    val blocker = if (signedIn) app.cart.blocker(now) else null
    val scheduleOk = scheduleAllowed(o.schedule, snooze, now)
    val belowMinimum = mode == "DELIVERY" && store != null && quote != null && quote.subtotal < store.minDeliveryOrder
    val total = quote?.let { rupees(payable(it)) } ?: rupees(previewTotal(cart.lines))

    Page(
        t("checkout.title"),
        app.back,
        bottom = if (cart.lines.isEmpty()) null else {
            {
                if (!signedIn) {
                    PrimaryButton(t("checkout.signIn"), { app.go(Routes.AUTH) })
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val problem = when {
                            blocker != null -> t(blocker)
                            !scheduleOk -> t("checkout.pickSlot")
                            belowMinimum -> t("checkout.minOrder", "amount" to rupees(store?.minDeliveryOrder ?: 0.0))
                            else -> cart.quoteError
                        }
                        if (problem != null) Text(problem, color = colors.nonVeg, style = MaterialTheme.typography.bodySmall)
                        PrimaryButton(
                            t("checkout.place", "total" to total),
                            onClick = { app.cart.place { order -> app.orders.load(); app.account.load(); app.go(Routes.tracker(order.id)) } },
                            enabled = problem == null && quote != null && !cart.placing,
                        )
                    }
                }
            }
        },
    ) {
        if (cart.lines.isEmpty()) {
            EmptyState(t("cart.empty"), t("common.back"), app.back)
            return@Page
        }
        SandosCard {
            cart.lines.forEach { line ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VegMark(line.isVeg)
                    Column(Modifier.weight(1f)) {
                        Text(line.name, style = MaterialTheme.typography.titleSmall)
                        val detail = (line.optionLabels + listOfNotNull(line.itemTag)).joinToString(" · ")
                        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                        Text(rupees(line.unitPrice * line.quantity), style = MaterialTheme.typography.bodySmall)
                    }
                    CartStepper(app, line)
                }
            }
        }

        if (mode == "DELIVERY" && store != null && store.freeDeliveryAbove > 0 && quote != null) {
            SandosCard {
                Text(
                    if (quote.freeDeliveryGap > 0) t("checkout.freeGap", "amount" to rupees(quote.freeDeliveryGap)) else t("checkout.freeUnlocked"),
                    style = MaterialTheme.typography.titleSmall,
                )
                LinearProgressIndicator(
                    progress = { if (quote.freeDeliveryGap > 0) freeDeliveryProgress(quote.subtotal, store.freeDeliveryAbove) else 1f },
                    modifier = Modifier.fillMaxWidth(), color = colors.veg, trackColor = colors.cardSunken,
                )
            }
        }
        if (quote != null && quote.directSavingsVsAggregator > 0) {
            SandosCard(color = colors.vegTint) {
                Text(t("checkout.savings", "amount" to rupees(quote.directSavingsVsAggregator)), color = colors.veg, style = MaterialTheme.typography.titleSmall)
            }
        }

        SandosCard(onClick = { showCoupons = true }) {
            SectionTitle(t("checkout.coupons"))
            val applied = quote?.appliedOfferCode?.takeIf { it.isNotBlank() }
            if (applied != null) Text(t("checkout.couponApplied", "code" to applied), color = colors.veg)
        }

        if (mode == "DINE_IN") {
            SandosCard {
                Text(t("checkout.dineInFree"), color = colors.veg)
                Field(settings.tableNumber, { v -> app.prefs.update { it.copy(tableNumber = v.take(10)) } }, t("checkout.table"))
            }
        }
        if (mode == "DELIVERY" && signedIn) {
            SandosCard(onClick = { showAddresses = true }) {
                SectionTitle(t("checkout.address"))
                val address = account.addresses.firstOrNull { it.id == o.addressId }
                if (address == null) {
                    Text(t("checkout.needAddress"), color = colors.accent)
                } else {
                    Text("${t("label.${address.label}")} · ${address.recipientName}", style = MaterialTheme.typography.titleSmall)
                    Text("${address.addressLine1}, ${address.city} ${address.pincode}", color = colors.inkMuted)
                }
            }
            Field(o.instructions, { v -> app.cart.setOptions { it.copy(instructions = v.take(300)) } }, t("checkout.instructions"), singleLine = false)
        }

        SandosCard {
            SectionTitle(t("checkout.when"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(t("checkout.asap"), o.schedule == Schedule.Asap, { app.cart.setOptions { it.copy(schedule = Schedule.Asap) } }, snooze == null)
                SCHEDULE_OFFSETS.forEach { mins ->
                    val slot = Schedule.Later(mins)
                    Chip(t("checkout.plusMins", "n" to mins), o.schedule == slot, { app.cart.setOptions { it.copy(schedule = slot) } }, scheduleAllowed(slot, snooze, now))
                }
                if (snooze != null) {
                    val after = afterSnoozeSlot(snooze)
                    Chip(t("checkout.after", "time" to clockLabel(after)), o.schedule == Schedule.At(after), { app.cart.setOptions { it.copy(schedule = Schedule.At(after)) } })
                }
            }
        }

        SandosCard {
            ToggleRow(t("checkout.cutlery"), o.cutlery, { v -> app.cart.setOptions { it.copy(cutlery = v) } }, t("checkout.cutleryHint"))
            ToggleRow(t("checkout.saucesSide"), o.sauceOnSide, { v -> app.cart.setOptions { it.copy(sauceOnSide = v) } })
            Text(t("checkout.dips"), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DIP_OPTIONS.forEach { dip ->
                    Chip(dip, dip in o.dips, { app.cart.setOptions { it.copy(dips = if (dip in it.dips) it.dips - dip else it.dips + dip) } })
                }
            }
        }

        if (signedIn) {
            val me = account.me
            val mealPack = me?.activeSubscriptions?.firstOrNull { it.plan.planType == "MEAL_PACK" && (it.remainingMeals ?: 0) > 0 }
            if ((me?.walletBalance ?: 0.0) > 0 || mealPack != null || quote?.deliveryFeeWaivedByPass == true) {
                SandosCard {
                    if ((me?.walletBalance ?: 0.0) > 0) {
                        ToggleRow(t("checkout.wallet"), o.useWallet, { v -> app.cart.setOptions { it.copy(useWallet = v) } }, t("checkout.walletBalance", "amount" to rupees(me?.walletBalance ?: 0.0)))
                    }
                    if (mealPack != null) {
                        ToggleRow(t("checkout.mealPack"), o.useMealPack, { v -> app.cart.setOptions { it.copy(useMealPack = v) } }, t("checkout.mealPackLeft", "n" to (mealPack.remainingMeals ?: 0)))
                    }
                    if (quote?.deliveryFeeWaivedByPass == true) Text(t("checkout.passFree"), color = colors.veg)
                }
            }
        }

        SandosCard {
            ToggleRow(t("checkout.gift"), o.gift, { v -> app.cart.setOptions { it.copy(gift = v) } })
            if (o.gift) {
                Field(o.recipientName, { v -> app.cart.setOptions { it.copy(recipientName = v.take(120)) } }, t("checkout.recipient"))
                Field(o.recipientPhone, { v -> app.cart.setOptions { it.copy(recipientPhone = v.filter(Char::isDigit).take(10)) } }, t("checkout.recipientPhone"), keyboard = KeyboardType.Phone)
                Field(o.giftNote, { v -> app.cart.setOptions { it.copy(giftNote = v.take(240)) } }, t("checkout.giftNote"), singleLine = false)
                ToggleRow(t("checkout.giftHide"), o.hidePrices, { v -> app.cart.setOptions { it.copy(hidePrices = v) } })
            }
            ToggleRow(t("checkout.gst"), o.gstInvoice, { v -> app.cart.setOptions { it.copy(gstInvoice = v) } })
            if (o.gstInvoice) {
                Field(o.company, { v -> app.cart.setOptions { it.copy(company = v.take(160)) } }, t("checkout.company"))
                Field(o.gstin, { v -> app.cart.setOptions { it.copy(gstin = v.uppercase().take(15)) } }, t("checkout.gstin"))
                if (o.gstin.isNotEmpty() && !Validate.gstin(o.gstin)) Text(t("checkout.badGstin"), color = colors.nonVeg)
            }
        }

        SandosCard {
            SectionTitle(t("checkout.payment"))
            val methods = paymentMethods(mode)
            val chosen = o.payment?.takeIf { it in methods } ?: methods.first()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                methods.forEach { m -> Chip(t("pay.$m"), chosen == m, { app.cart.setOptions { it.copy(payment = m) } }) }
            }
        }

        if (quote != null) BillCard(quote) else if (cart.quoteError != null) {
            SecondaryButton(t("common.retry"), { app.cart.requote() })
        }
    }

    if (showCoupons) {
        Sheet({ showCoupons = false }) {
            Text(t("checkout.coupons"), style = MaterialTheme.typography.titleLarge)
            val offers = menu.catalog?.offers.orEmpty()
            if (offers.isEmpty()) Text(t("checkout.noCoupons"), color = colors.inkMuted)
            offers.forEach { offer ->
                val eligibility = quote?.offerEligibility?.firstOrNull { it.code == offer.code }
                val applied = o.offerCode == offer.code || quote?.appliedOfferCode == offer.code
                SandosCard {
                    Text(offer.code, style = MaterialTheme.typography.titleSmall, color = colors.accent)
                    Text(offer.title)
                    if (eligibility != null && !eligibility.eligible) Text(eligibility.reason, style = MaterialTheme.typography.bodySmall, color = colors.amber)
                    SecondaryButton(
                        t(if (applied) "checkout.remove" else "checkout.apply"),
                        {
                            app.cart.setOptions { it.copy(offerCode = if (applied) null else offer.code) }
                            showCoupons = false
                        },
                        enabled = applied || eligibility?.eligible != false,
                    )
                }
            }
        }
    }
    if (showAddresses) {
        Sheet({ showAddresses = false }) {
            AddressList(app, selectedId = o.addressId) { address ->
                app.cart.setOptions { it.copy(addressId = address.id) }
                showAddresses = false
            }
        }
    }
}

@Composable
fun BillCard(quote: Quote) {
    var showTax by remember { mutableStateOf(false) }
    SandosCard {
        SectionTitle(t("checkout.bill"))
        billRows(quote).forEach { row -> KeyValue(t(row.labelKey), rupees(row.amount), if (row.isSaving) colors.veg else null) }
        if (quote.walletAmountUsed > 0) KeyValue(t("checkout.walletUsed"), rupees(-quote.walletAmountUsed), colors.veg)
        KeyValue(t("checkout.grandTotal"), rupees(payable(quote)), strong = true)
        if (quote.taxBreakdown.isNotEmpty()) {
            SecondaryButton((if (showTax) "▲ " else "▼ ") + t("checkout.tax"), { showTax = !showTax })
            if (showTax) {
                taxByRate(quote.taxBreakdown).forEach { slab ->
                    Text("GST ${rateLabel(slab.gstRatePercent)} · SAC ${slab.sacCode}", style = MaterialTheme.typography.labelLarge)
                    KeyValue(t("bill.taxable"), rupees(slab.taxableAmount))
                    KeyValue("CGST + SGST", "${rupees(slab.cgst)} + ${rupees(slab.sgst)}")
                }
            }
        }
    }
}
