package com.sandos.app.ui.screens

import androidx.compose.foundation.selection.selectable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.LunchDining
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import com.sandos.app.data.MenuItem
import com.sandos.app.domain.directSavingsOf
import com.sandos.app.domain.features.computeUpsellGapPlan
import com.sandos.app.domain.features.hasMixedDietCart
import com.sandos.app.domain.features.shouldShowSurgePromise
import com.sandos.app.domain.features.surgePromiseEtaMins
import com.sandos.app.domain.pairingCartLine
import com.sandos.app.ui.components.DirectSavingsStrip
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.SmartPairingsRail
import com.sandos.app.ui.features.CartNutritionBar
import com.sandos.app.ui.features.CurbsidePickupCard
import com.sandos.app.ui.features.DirectVsAggregatorCard
import com.sandos.app.ui.features.ExactGapUpsellCard
import com.sandos.app.ui.features.MealPlannerSheet
import com.sandos.app.ui.features.PickContactChip
import com.sandos.app.ui.features.RushHonestyBanner
import com.sandos.app.ui.features.rememberContactPickerLauncher
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sandos.app.data.Quote
import com.sandos.app.domain.DIP_KEYS
import com.sandos.app.domain.DIP_OPTIONS
import com.sandos.app.domain.SCHEDULE_OFFSETS
import com.sandos.app.domain.Schedule
import com.sandos.app.domain.Validate
import com.sandos.app.domain.afterSnoozeSlot
import com.sandos.app.domain.billRows
import com.sandos.app.domain.clockLabel
import com.sandos.app.domain.features.buildSharedCartLink
import com.sandos.app.domain.freeDeliveryProgress
import com.sandos.app.domain.payable
import com.sandos.app.domain.paymentMethods
import com.sandos.app.domain.features.PayStep
import com.sandos.app.domain.features.isOnlineMethod
import com.sandos.app.domain.features.onlinePaymentAvailable
import com.sandos.app.domain.features.showTestModeBadge
import com.sandos.app.i18n.Strings
import com.sandos.app.ui.features.PaymentInterruptedSheet
import com.sandos.app.ui.features.PaymentProgressLine
import com.sandos.app.ui.features.RazorpayCheckoutPreload
import com.sandos.app.ui.features.RazorpayGatewayEffect
import com.sandos.app.ui.features.TestModeBadge
import com.sandos.app.domain.previewTotal
import com.sandos.app.domain.rateLabel
import com.sandos.app.domain.rupees
import com.sandos.app.domain.scheduleAllowed
import com.sandos.app.domain.snoozeOf
import com.sandos.app.domain.taxByRate
import com.sandos.app.i18n.plural
import com.sandos.app.state.checkoutFreebie
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.shareText
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.Share
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.DashedDivider
import com.sandos.app.ui.components.EmptyState
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.HairlineDivider
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.KeyValue
import com.sandos.app.ui.components.Page
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.components.ToggleRow
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.itemCount
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t

/** Card header: tinted icon badge, title, optional trailing action. */
@Composable
private fun CardHeader(icon: ImageVector, title: String, subtitle: String? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, size = 34.dp, iconSize = 18.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
        }
        trailing?.invoke()
    }
}

private fun payIcon(method: String): ImageVector = when (method) {
    "ONLINE_UPI" -> Icons.Rounded.QrCode2
    "PAY_AT_PICKUP" -> Icons.Rounded.Storefront
    else -> Icons.Rounded.Payments
}

@Composable
fun CheckoutScreen(app: AppModel) {
    val cart by app.cart.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val features by app.deps.featurePrefs.state.collectAsState()
    val menu by app.menu.state.collectAsState()
    val account by app.account.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    var showCoupons by remember { mutableStateOf(false) }
    var showAddresses by remember { mutableStateOf(false) }
    var showMealPlanner by remember { mutableStateOf(false) }
    var upsellDish by remember { mutableStateOf<MenuItem?>(null) }
    val now = rememberNow()
    val c = colors
    val o = cart.options
    val store = menu.catalog?.store
    val snooze = snoozeOf(store, now)
    val mode = settings.mode
    val language = LocalLanguage.current

    RazorpayCheckoutPreload(app.cart)
    RazorpayGatewayEffect(app.cart, cart.pay)
    val afterPlaced: (com.sandos.app.data.Order) -> Unit = { order -> app.orders.load(); app.account.load(); app.go(Routes.tracker(order.id)) }
    val goSignIn: () -> Unit = { app.cart.requestUpiSignIn(); app.go(Routes.AUTH) }
    (cart.pay as? PayStep.Interrupted)?.let { PaymentInterruptedSheet(app.cart, it, mode, afterPlaced, onSignIn = goSignIn) }
    val methods = paymentMethods(mode)
    val chosenMethod = o.payment?.takeIf { it in methods } ?: methods.first()
    val payingOnline = isOnlineMethod(chosenMethod)
    val onlineOk = onlinePaymentAvailable(cart.paymentsConfig)

    LaunchedEffect(signedIn, mode) {
        if (menu.catalog == null) app.menu.refresh() else app.menu.refreshOffer()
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
    // Back from the OTP sign-in that UPI asked for: carry on paying as soon as the order can go (cart untouched).
    val readyToResume = signedIn && blocker == null && scheduleOk && !belowMinimum && quote != null
    LaunchedEffect(readyToResume, cart.resumeUpiAfterSignIn) {
        if (readyToResume && cart.resumeUpiAfterSignIn) app.cart.resumeAfterSignIn(afterPlaced)
    }
    val total = quote?.let { rupees(payable(it)) } ?: rupees(previewTotal(cart.lines))
    val freebie = cart.checkoutFreebie(menu.catalog?.todaysOffer)
    val personal by app.personal.state.collectAsState()
    val dishIds = remember(cart.lines) { cart.lines.flatMap { it.units().keys }.distinct().sorted() }
    LaunchedEffect(dishIds, store?.code, signedIn) {
        app.personal.refreshPairings(store?.code, store?.id, if (signedIn) dishIds else emptyList())
    }

    Page(
        t("checkout.title"),
        app.back,
        bottom = if (cart.lines.isEmpty()) null else {
            {
                if (!signedIn) {
                    // UPI needs the customer's own sign-in (the payment is tied to it); say so before, not after.
                    if (payingOnline) {
                        PrimaryButton(t("razorpay.signInToPay"), goSignIn, icon = Icons.Rounded.Payments)
                    } else {
                        PrimaryButton(t("checkout.signIn"), { app.go(Routes.AUTH) })
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val problem = when {
                            blocker != null -> t(blocker)
                            !scheduleOk -> t("checkout.pickSlot")
                            belowMinimum -> t("checkout.minOrder", "amount" to rupees(store?.minDeliveryOrder ?: 0.0))
                            payingOnline && !onlineOk -> t("razorpay.unavailable")
                            else -> cart.quoteError
                        }
                        if (problem != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.nonVeg, modifier = Modifier.size(16.dp))
                                Text(problem, color = c.nonVeg, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        PaymentProgressLine(cart.pay)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.padding(end = 14.dp)) {
                                Text(t("checkout.toPayLabel"), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                                Text(total, style = numeric(20, FontWeight.ExtraBold), color = c.ink)
                            }
                            PrimaryButton(
                                t(if (payingOnline) "checkout.payUpi" else "checkout.place", "total" to total),
                                onClick = { app.cart.place(afterPlaced) },
                                modifier = Modifier.weight(1f),
                                enabled = problem == null && quote != null && !cart.placing,
                            )
                        }
                    }
                }
            }
        },
    ) {
        if (cart.lines.isEmpty()) {
            EmptyState(t("cart.empty"), t("common.back"), Icons.Rounded.ShoppingBag) { app.back() }
            return@Page
        }

        if (mode == "DELIVERY" && signedIn) {
            SandosCard(onClick = { showAddresses = true }) {
                val address = account.addresses.firstOrNull { it.id == o.addressId }
                CardHeader(
                    Icons.Rounded.LocationOn,
                    if (address == null) t("checkout.address") else "${t("checkout.address")} · ${t("label.${address.label}")}",
                    trailing = { TextAction(t("checkout.change"), { showAddresses = true }) },
                )
                if (address == null) {
                    Text(t("checkout.needAddress"), style = MaterialTheme.typography.titleSmall, color = c.accent)
                } else {
                    Text(address.recipientName, style = MaterialTheme.typography.titleSmall)
                    Text("${address.addressLine1}, ${address.city} ${address.pincode}", style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                }
            }
            Field(o.instructions, { v -> app.cart.setOptions { it.copy(instructions = v.take(300)) } }, t("checkout.instructions"), singleLine = false)
        }
        if (mode == "DINE_IN") {
            SandosCard {
                CardHeader(Icons.Rounded.EventSeat, t("mode.DINE_IN"), t("checkout.dineInFree"))
                Field(settings.tableNumber, { v -> app.prefs.update { it.copy(tableNumber = v.take(10)) } }, t("checkout.table"))
            }
        }
        if (mode == "SELF_PICKUP") {
            CurbsidePickupCard(features.curbsideVehicleTag) { tag ->
                app.deps.featurePrefs.update { it.copy(curbsideVehicleTag = tag) }
            }
        }

        if (freebie != null) FreebieUnlockCard(app, freebie)

        if (shouldShowSurgePromise(store, menu.catalog, features.rainDemoMode)) {
            RushHonestyBanner(surgePromiseEtaMins(store, menu.catalog, mode, features.rainDemoMode))
        }

        val currentSubtotal = quote?.subtotal ?: previewTotal(cart.lines)
        val upsellPlan = remember(currentSubtotal, store?.freeDeliveryAbove, menu.catalog?.todaysOffer, menu.catalog?.items, dishIds) {
            computeUpsellGapPlan(
                subtotal = currentSubtotal,
                freeDeliveryAbove = if (mode == "DELIVERY") (store?.freeDeliveryAbove ?: 0.0) else 0.0,
                todaysOffer = menu.catalog?.todaysOffer,
                items = menu.catalog?.items.orEmpty(),
                cartItemIds = dishIds.toSet(),
            )
        }
        if (upsellPlan != null) {
            ExactGapUpsellCard(app, upsellPlan, onOpenDish = { upsellDish = it })
        }

        SmartPairingsRail(
            personal.pairings, app.mediaUrl,
            inCart = { id -> cart.lines.filter { it.menuItemId == id }.sumOf { it.quantity } },
            onAdd = { pairing -> pairingCartLine(pairing, app.items())?.let { app.addToCart(it) } },
        )

        SandosCard {
            CardHeader(Icons.Rounded.ShoppingBag, t("checkout.yourOrder"), itemCount(cart.lines.sumOf { it.quantity })) {
                if (features.truePriceMode) {
                    MicroBadge(t("truePrice.badge"), c.accent, c.accentTint)
                }
            }
            cart.lines.forEachIndexed { index, line ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VegMark(line.isVeg)
                    Column(Modifier.weight(1f)) {
                        Text(line.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                        val detail = (line.optionLabels + listOfNotNull(line.itemTag?.takeIf { it.isNotBlank() })).joinToString(" · ")
                        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = c.inkMuted, maxLines = 2)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        CartStepper(app, line)
                        Text(rupees(line.unitPrice * line.quantity), style = numeric(13, FontWeight.Bold))
                    }
                }
                if (index < cart.lines.lastIndex) HairlineDivider(start = 24.dp)
            }
            if (mode == "DELIVERY" && store != null && store.freeDeliveryAbove > 0 && quote != null) {
                val progress by animateFloatAsState(if (quote.freeDeliveryGap > 0) freeDeliveryProgress(quote.subtotal, store.freeDeliveryAbove) else 1f, label = "free")
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.vegTint).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.DeliveryDining, contentDescription = null, tint = c.veg, modifier = Modifier.size(18.dp))
                        Text(
                            if (quote.freeDeliveryGap > 0) t("checkout.freeGap", "amount" to rupees(quote.freeDeliveryGap)) else t("checkout.freeUnlocked"),
                            style = MaterialTheme.typography.labelLarge, color = c.veg,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                        color = c.veg, trackColor = c.card, strokeCap = StrokeCap.Round, drawStopIndicator = {},
                    )
                }
            }
        }

        val savings = directSavingsOf(quote)
        if (savings != null) {
            DirectSavingsStrip(savings)
        } else if (quote != null) {
            com.sandos.app.ui.components.DirectBenefitLine(Modifier.padding(horizontal = 4.dp))
        }
        if (features.gymNutritionMode && cart.lines.isNotEmpty()) {
            CartNutritionBar(cart.lines, app.items())
        }
        DirectVsAggregatorCard(quote, previewTotal(cart.lines))
        val handoffContext = LocalContext.current
        buildSharedCartLink(store?.code, cart.lines)?.let { sharedLink ->
            SandosCard(
                padding = 12.dp,
                onClick = { handoffContext.shareText(sharedLink) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge(Icons.Rounded.Share, tint = c.accent, background = c.accentTint, size = 34.dp, iconSize = 18.dp)
                    Column(Modifier.weight(1f)) {
                        Text(t("cart.handoff"), style = MaterialTheme.typography.titleSmall)
                        Text(t("cart.handoffSub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                }
            }
        }

        val applied = quote?.appliedOfferCode?.takeIf { it.isNotBlank() }
        SandosCard(onClick = { showCoupons = true }, border = if (applied != null) c.veg.copy(alpha = 0.4f) else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(if (applied != null) Icons.Rounded.CheckCircle else Icons.Rounded.LocalOffer, tint = if (applied != null) c.veg else c.accent, background = if (applied != null) c.vegTint else c.accentTint, size = 34.dp, iconSize = 18.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (applied != null) t("checkout.couponApplied", "code" to applied) else t("checkout.applyCoupon"), style = MaterialTheme.typography.titleSmall, color = if (applied != null) c.veg else c.ink)
                    Text(t("checkout.couponHint"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.inkMuted)
            }
        }

        SandosCard {
            CardHeader(Icons.Rounded.Schedule, t("checkout.when"), trailing = {
                TextAction(t("planner.openBtn"), { showMealPlanner = true })
            })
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
                (o.schedule as? Schedule.At)?.takeIf { snooze == null || it.time != afterSnoozeSlot(snooze) }?.let { at ->
                    Chip(clockLabel(at.time), true, {}, icon = Icons.Rounded.Schedule)
                }
            }
        }

        SandosCard {
            CardHeader(Icons.Rounded.LunchDining, t("checkout.extras"))
            if (hasMixedDietCart(cart.lines)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.vegTint).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Verified, contentDescription = null, tint = c.veg, modifier = Modifier.size(16.dp))
                    Text(t("checkout.mixedDetected"), style = MaterialTheme.typography.labelMedium, color = c.veg)
                }
            }
            ToggleRow(t("checkout.separateBag"), o.separateVegBag, { v -> app.cart.setOptions { it.copy(separateVegBag = v) } }, t("checkout.separateBagHint"), icon = Icons.Rounded.ShoppingBag)
            ToggleRow(t("checkout.cutlery"), o.cutlery, { v -> app.cart.setOptions { it.copy(cutlery = v) } }, t("checkout.cutleryHint"), icon = Icons.Rounded.Eco)
            ToggleRow(t("checkout.saucesSide"), o.sauceOnSide, { v -> app.cart.setOptions { it.copy(sauceOnSide = v) } }, icon = Icons.Rounded.Opacity)
            Text(t("checkout.dips"), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DIP_OPTIONS.forEach { dip ->
                    Chip(DIP_KEYS[dip]?.let { t(it) } ?: dip, dip in o.dips, { app.cart.setOptions { it.copy(dips = if (dip in it.dips) it.dips - dip else it.dips + dip) } })
                }
            }
        }

        if (signedIn) {
            val me = account.me
            val mealPack = me?.activeSubscriptions?.firstOrNull { it.plan.planType == "MEAL_PACK" && (it.remainingMeals ?: 0) > 0 }
            if ((me?.walletBalance ?: 0.0) > 0 || mealPack != null || quote?.deliveryFeeWaivedByPass == true) {
                SandosCard {
                    CardHeader(Icons.Rounded.AccountBalanceWallet, t("checkout.wallets"))
                    if ((me?.walletBalance ?: 0.0) > 0) {
                        ToggleRow(t("checkout.wallet"), o.useWallet, { v -> app.cart.setOptions { it.copy(useWallet = v) } }, t("checkout.walletBalance", "amount" to rupees(me?.walletBalance ?: 0.0)), icon = Icons.Rounded.AccountBalanceWallet)
                    }
                    if (mealPack != null) {
                        val left = mealPack.remainingMeals ?: 0
                        ToggleRow(t("checkout.mealPack"), o.useMealPack, { v -> app.cart.setOptions { it.copy(useMealPack = v) } }, plural(language, left, "checkout.mealPackLeftOne", "checkout.mealPackLeft"), icon = Icons.Rounded.LunchDining)
                    }
                    if (quote?.deliveryFeeWaivedByPass == true) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Verified, contentDescription = null, tint = c.veg, modifier = Modifier.size(18.dp))
                            Text(t("checkout.passFree"), color = c.veg, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        SandosCard {
            CardHeader(Icons.Rounded.CardGiftcard, t("checkout.giftGst"))
            ToggleRow(t("checkout.someoneElse"), o.forSomeoneElse, { v -> app.cart.setOptions { it.copy(forSomeoneElse = v) } }, t("checkout.someoneElseHint"), icon = Icons.Rounded.People)
            ToggleRow(t("checkout.gift"), o.gift, { v -> app.cart.setOptions { it.copy(gift = v) } }, icon = Icons.Rounded.CardGiftcard)
            if (o.gift || o.forSomeoneElse) {
                val pickContact = rememberContactPickerLauncher { contact ->
                    app.cart.setOptions {
                        it.copy(
                            recipientName = contact.name.ifBlank { it.recipientName }.take(120),
                            recipientPhone = contact.phone.ifBlank { it.recipientPhone }.take(10),
                        )
                    }
                }
                PickContactChip(pickContact)
                Field(o.recipientName, { v -> app.cart.setOptions { it.copy(recipientName = v.take(120)) } }, t("checkout.recipient"))
                Field(o.recipientPhone, { v -> app.cart.setOptions { it.copy(recipientPhone = v.filter(Char::isDigit).take(10)) } }, t("checkout.recipientPhone"), keyboard = KeyboardType.Phone)
            }
            if (o.gift) {
                Field(o.giftNote, { v -> app.cart.setOptions { it.copy(giftNote = v.take(240)) } }, t("checkout.giftNote"), singleLine = false)
                ToggleRow(t("checkout.giftHide"), o.hidePrices, { v -> app.cart.setOptions { it.copy(hidePrices = v) } })
            }
            ToggleRow(t("checkout.gst"), o.gstInvoice, { v -> app.cart.setOptions { it.copy(gstInvoice = v) } }, icon = Icons.Rounded.Business)
            if (o.gstInvoice) {
                Field(o.company, { v -> app.cart.setOptions { it.copy(company = v.take(160)) } }, t("checkout.company"))
                Field(o.gstin, { v -> app.cart.setOptions { it.copy(gstin = v.uppercase().take(15)) } }, t("checkout.gstin"))
                if (o.gstin.isNotEmpty() && !Validate.gstin(o.gstin)) Text(t("checkout.badGstin"), style = MaterialTheme.typography.bodySmall, color = c.nonVeg)
            }
        }

        SandosCard {
            CardHeader(
                Icons.Rounded.Payments,
                t("checkout.payment"),
                trailing = if (showTestModeBadge(cart.paymentsConfig)) ({ TestModeBadge() }) else null,
            )
            methods.forEach { m ->
                val on = chosenMethod == m
                val usable = !isOnlineMethod(m) || onlineOk
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (on) c.accentTint else c.cardSunken.copy(alpha = 0.5f))
                        .selectable(selected = on, enabled = usable && !cart.placing, role = Role.RadioButton) { app.cart.setOptions { it.copy(payment = m) } }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(payIcon(m), contentDescription = null, tint = if (on) c.accent else c.inkMuted, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        val label = "pay.option.$m".takeIf { it in Strings.table } ?: "pay.$m"
                        Text(t(label), style = MaterialTheme.typography.titleSmall, color = if (usable) c.ink else c.inkMuted)
                        val sub = if (usable) "pay.option.$m.sub" else "razorpay.unavailable"
                        if (sub in Strings.table) Text(t(sub), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                    Icon(if (on) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked, contentDescription = null, tint = if (on) c.accent else c.inkMuted)
                }
            }
        }

        if (quote != null) {
            BillCard(quote)
            // Points are held as pending until the order completes, so say so before payment.
            if (signedIn) PointsOnCompletionNote()
        } else if (cart.quoteError != null) {
            SecondaryButton(t("common.retry"), { app.cart.requote() }, Modifier.fillMaxWidth())
        }
    }

    if (showCoupons) {
        Sheet({ showCoupons = false }) {
            Text(t("checkout.coupons"), style = MaterialTheme.typography.titleLarge)
            val offers = menu.catalog?.offers.orEmpty()
            if (offers.isEmpty()) EmptyState(t("checkout.noCoupons"), icon = Icons.Rounded.LocalOffer)
            offers.forEach { offer ->
                val eligibility = quote?.offerEligibility?.firstOrNull { it.code == offer.code }
                val isApplied = o.offerCode == offer.code || quote?.appliedOfferCode == offer.code
                SandosCard(border = if (isApplied) c.veg.copy(alpha = 0.4f) else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.LocalOffer, size = 34.dp, iconSize = 18.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(offer.title.ifBlank { offer.code }, style = MaterialTheme.typography.titleSmall)
                            Text(offer.code, style = MaterialTheme.typography.labelLarge, color = c.accent)
                        }
                        TextAction(
                            t(if (isApplied) "checkout.remove" else "checkout.apply"),
                            {
                                if (isApplied || eligibility?.eligible != false) {
                                    app.cart.setOptions { it.copy(offerCode = if (isApplied) null else offer.code) }
                                    showCoupons = false
                                }
                            },
                        )
                    }
                    offer.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.inkMuted) }
                    if (eligibility != null && !eligibility.eligible) {
                        Text(eligibility.reason, style = MaterialTheme.typography.bodySmall, color = c.amber)
                    }
                }
            }
        }
    }
    if (showAddresses) {
        Sheet({ showAddresses = false }) {
            Text(t("checkout.address"), style = MaterialTheme.typography.titleLarge)
            AddressList(app, selectedId = o.addressId) { address ->
                app.cart.setOptions { it.copy(addressId = address.id) }
                showAddresses = false
            }
        }
    }
    upsellDish?.let { item -> DishSheet(app, item, onDismiss = { upsellDish = null }) }
    if (showMealPlanner) {
        MealPlannerSheet(
            snoozeUntil = snooze?.until,
            selectedInstant = (o.schedule as? Schedule.At)?.time,
            onSelect = { slot -> app.cart.setOptions { it.copy(schedule = slot) } },
            onDismiss = { showMealPlanner = false },
        )
    }
}

/** Loyalty points are credited once the order is completed, never at checkout. */
@Composable
private fun PointsOnCompletionNote() {
    val c = colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.amberTint).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.Stars, contentDescription = null, tint = c.amber, modifier = Modifier.size(18.dp))
        Text(t("checkout.pointsOnCompletion"), style = MaterialTheme.typography.bodySmall, color = c.ink)
    }
}

/** Receipt-style bill with a dashed rule and an expandable Tax & SAC accordion. */
@Composable
fun BillCard(quote: Quote) {
    var showTax by remember { mutableStateOf(false) }
    val c = colors
    val turn by animateFloatAsState(if (showTax) 180f else 0f, label = "chevron")
    SandosCard {
        CardHeader(Icons.AutoMirrored.Rounded.ReceiptLong, t("checkout.bill"))
        billRows(quote).forEachIndexed { index, row ->
            KeyValue(t(row.labelKey), rupees(row.amount), if (row.isSaving) c.veg else null, muted = !row.isSaving)
            // The ₹0 reward sits right under the item total it was earned with.
            if (index == 0) quote.freebie?.let { FreebieBillRow(it) }
        }
        if (quote.walletAmountUsed > 0) KeyValue(t("checkout.walletUsed"), rupees(-quote.walletAmountUsed), c.veg)
        DashedDivider(Modifier.padding(vertical = 4.dp))
        KeyValue(t("checkout.grandTotal"), rupees(payable(quote)), strong = true)
        if (quote.taxBreakdown.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.cardSunken).clickable { showTax = !showTax }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t("checkout.tax"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = c.inkMuted, modifier = Modifier.rotate(turn))
            }
            AnimatedVisibility(showTax, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    taxByRate(quote.taxBreakdown).forEach { slab ->
                        Text("GST ${rateLabel(slab.gstRatePercent)} · SAC ${slab.sacCode}", style = MaterialTheme.typography.labelLarge, color = c.accent)
                        KeyValue(t("bill.taxable"), rupees(slab.taxableAmount), muted = true)
                        KeyValue("CGST + SGST", "${rupees(slab.cgst)} + ${rupees(slab.sgst)}", muted = true)
                    }
                }
            }
        }
    }
}
