package com.sandos.app.ui.screens

import com.sandos.app.ui.components.SplitBillButton
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CardMembership
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sandos.app.data.MenuItem
import com.sandos.app.domain.Validate
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.features.activeScratchPerks
import com.sandos.app.domain.features.computeStampProgress
import com.sandos.app.domain.features.isBirthdayWeek
import com.sandos.app.domain.normaliseGroupCode
import com.sandos.app.domain.paymentMethods
import com.sandos.app.domain.rupees
import com.sandos.app.i18n.plural
import com.sandos.app.i18n.tr
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.DashedDivider
import com.sandos.app.ui.components.DishImage
import com.sandos.app.ui.components.EmptyState
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.HairlineDivider
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.KeyValue
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.Page
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.components.softShadow
import com.sandos.app.ui.features.BirthdayTreatBanner
import com.sandos.app.ui.features.ContinueOnDeviceCard
import com.sandos.app.ui.features.DigitalStampCard
import com.sandos.app.ui.features.EcoImpactCard
import com.sandos.app.ui.features.GiftVouchersSection
import com.sandos.app.ui.features.OfficeLunchSheet
import com.sandos.app.ui.features.OfficeLunchSummaryCard
import com.sandos.app.ui.features.PickContactChip
import com.sandos.app.ui.features.QrConverterSheet
import com.sandos.app.ui.features.TasteLabCard
import com.sandos.app.ui.features.CateringEntryCard
import com.sandos.app.ui.features.rememberContactPickerLauncher
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.QrCodeScanner
import java.time.LocalDate
import com.sandos.app.ui.shareText
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t

@Composable
fun GroupScreen(app: AppModel) {
    val state by app.group.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val menu by app.menu.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    val c = colors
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
        val pickContact = rememberContactPickerLauncher { picked ->
            val currentCart = state.cart
            if (currentCart != null) {
                val invite = "${picked.name.ifBlank { "Friend" }} — join my Sandos Group Order! Code: ${currentCart.code} (sandos://group/${currentCart.code})"
                context.shareText(invite)
            } else if (picked.name.isNotBlank()) {
                app.group.setName(picked.name)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(settings.participantName, app.group::setName, t("group.name"), Modifier.weight(1f), icon = Icons.Rounded.Person)
        }
        PickContactChip(pickContact)
        CateringEntryCard(app)
        val cart = state.cart
        state.code?.takeIf { cart != null }?.let { room ->
            SplitBillButton(app, paymentMethod = state.result?.order?.paymentMethod) { app.deps.api.groupSplit(room) }
        }
        if (state.code == null || cart == null) {
            SandosCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Groups, tint = c.veg, background = c.vegTint)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("group.start"), style = MaterialTheme.typography.titleMedium)
                        Text(t("home.groupSub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                }
                Field(cap, { cap = it.filter(Char::isDigit).take(5) }, t("group.budget"), keyboard = KeyboardType.Number, icon = Icons.Rounded.AccountBalanceWallet)
                if (!signedIn) {
                    SecondaryButton(t("profile.signIn"), { app.go(Routes.AUTH) }, Modifier.fillMaxWidth())
                } else {
                    PrimaryButton(t("group.start"), {
                        val store = settings.storeCode ?: return@PrimaryButton
                        app.group.create(store, settings.mode, settings.participantName.trim(), cap.toDoubleOrNull()?.takeIf { it > 0 })
                    }, enabled = settings.storeCode != null && !state.busy, icon = Icons.Rounded.Groups)
                }
            }
            SandosCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.AutoMirrored.Rounded.Login, size = 34.dp, iconSize = 18.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(t("group.join"), style = MaterialTheme.typography.titleMedium)
                }
                Field(code, { code = it.uppercase().take(12) }, t("group.code"))
                SecondaryButton(t("group.join"), {
                    val clean = normaliseGroupCode(code)
                    if (clean == null) app.deps.notice.value = badCode else app.group.open(clean)
                }, Modifier.fillMaxWidth(), enabled = code.isNotBlank())
            }
            return@Page
        }

        val heroShape = RoundedCornerShape(20.dp)
        Column(
            Modifier.fillMaxWidth().softShadow(4.dp, heroShape).clip(heroShape)
                .background(Brush.linearGradient(listOf(c.veg, c.veg.copy(alpha = 0.78f)))).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(t("group.title").uppercase(), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
            Text(cart.code, style = numeric(30, FontWeight.ExtraBold, 34), color = Color.White)
            cart.perPersonBudgetCap?.let { Text(t("group.budget") + ": " + rupees(it), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.9f)) }
            if (cart.status != "OPEN") Text(t("group.status.${cart.status}"), style = MaterialTheme.typography.labelLarge, color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroAction(Icons.Rounded.Share, t("group.share")) { context.shareText("sandos://group/${cart.code}") }
                HeroAction(Icons.AutoMirrored.Rounded.ExitToApp, t("group.leave")) { app.group.leave() }
            }
        }
        ContinueOnDeviceCard("group", null, cart.code)
        if (cart.status == "OPEN") {
            PrimaryButton(t("group.add"), {
                if (settings.participantName.isBlank()) app.deps.notice.value = needName else picking = true
            }, icon = Icons.Rounded.Add)
        }
        if (cart.participants.isEmpty()) EmptyState(t("group.empty"), icon = Icons.Rounded.PersonAdd)
        cart.participants.forEach { person ->
            SandosCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadgeLetter(person.participantName)
                    Spacer(Modifier.width(12.dp))
                    Text(person.participantName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(rupees(person.itemsTotal), style = numeric(15, FontWeight.ExtraBold))
                }
                person.items.forEach { line ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${line.quantity} × ${line.name.orEmpty()}" + (line.note?.let { " ($it)" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium, color = c.inkMuted, modifier = Modifier.weight(1f),
                        )
                        Text(rupees(line.lineTotal), style = numeric(13, FontWeight.SemiBold))
                        if (app.group.canRemove(line.id)) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Rounded.Close, contentDescription = t("a11y.remove"), tint = c.inkMuted,
                                modifier = Modifier.size(32.dp).clip(CircleShape).clickable { app.group.remove(line.id) }.padding(6.dp),
                            )
                        }
                    }
                }
            }
        }

        val result = state.result
        val split = result?.splitSummary ?: cart.splitSummary
        if (split.isNotEmpty()) {
            SandosCard {
                SectionTitle(t("group.split"))
                split.forEach { KeyValue(it.participantName, rupees(it.totalOwed), muted = true) }
                val total = result?.order?.grandTotal ?: cart.totals?.grandTotal
                if (total != null) {
                    DashedDivider()
                    KeyValue(t("group.total"), rupees(total), strong = true)
                }
            }
        }
        cart.totals?.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) }

        if (result != null) {
            PrimaryButton(t("tracker.title"), { app.go(Routes.tracker(result.order.id)) })
        } else if (cart.status == "OPEN" && cart.isHost) {
            GroupCheckout(app, cart.fulfillmentType, cart.totals?.grandTotal, cart.participants.isNotEmpty() && cart.totals?.error == null)
        } else if (cart.status == "OPEN") {
            Text(t("group.waiting"), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
        }
    }

    if (picking) {
        Sheet({ picking = false }) {
            Text(t("group.add"), style = MaterialTheme.typography.titleLarge)
            val items = menu.catalog?.items.orEmpty().filter { it.isAvailable }
            SandosCard(padding = 4.dp) {
                Column {
                    items.forEachIndexed { index, item ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { dish = item; picking = false }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DishImage(app.mediaUrl(item.imageUrl), item.name, Modifier.size(48.dp), shape = RoundedCornerShape(12.dp))
                            Spacer(Modifier.width(12.dp))
                            VegMark(item.isVeg, 12.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(displayName(item), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(rupees(effectivePrice(item)), style = numeric(14, FontWeight.Bold))
                        }
                        if (index < items.lastIndex) HairlineDivider(start = 70.dp)
                    }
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
private fun HeroAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.2f)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

@Composable
private fun IconBadgeLetter(name: String) {
    val c = colors
    androidx.compose.foundation.layout.Box(
        Modifier.size(36.dp).clip(CircleShape).background(c.accentTint).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { Text(name.trim().take(1).uppercase().ifEmpty { "?" }, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = c.accent) }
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
        SectionTitle(t("checkout.address"))
        AddressList(app, selectedId = addressId) { addressId = it.id }
    }
    if (dineIn) Field(settings.tableNumber, { v -> app.prefs.update { it.copy(tableNumber = v.take(10)) } }, t("checkout.table"))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        paymentMethods(fulfillment).forEach { m -> Chip(t("pay.$m"), payment == m, { payment = m }, icon = Icons.Rounded.Payments) }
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
    val account by app.account.state.collectAsState()
    val ordersState by app.orders.state.collectAsState()
    val features by app.deps.featurePrefs.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    val context = LocalContext.current
    val c = colors
    val language = LocalLanguage.current
    var code by rememberSaveable { mutableStateOf(referralCode.orEmpty()) }
    var showQr by remember { mutableStateOf(false) }
    var showLunchSheet by remember { mutableStateOf(false) }
    val v45 by app.v45.state.collectAsState()
    LaunchedEffect(signedIn) {
        app.rewards.load()
        if (signedIn && ordersState.orders.isEmpty()) app.orders.load()
        if (signedIn) {
            app.v45.loadRewards()
            app.v45.loadTasteLab(app.prefs.value.storeCode)
        }
    }
    Page(t("rewards.title"), app.back) {
        if (!signedIn) {
            SignInPrompt(app)
            return@Page
        }
        val rewards = state.rewards
        val heroShape = RoundedCornerShape(20.dp)
        Row(
            Modifier.fillMaxWidth().softShadow(6.dp, heroShape).clip(heroShape)
                .background(Brush.linearGradient(listOf(c.accent, c.accentDeep, Color(0xFF9A2C08)))).padding(vertical = 20.dp),
        ) {
            listOf(
                Triple(Icons.Rounded.Star, (rewards?.loyaltyPoints ?: 0).toString(), t("profile.points")),
                Triple(Icons.Rounded.AccountBalanceWallet, rupees(state.wallet?.walletBalance ?: 0.0), t("profile.wallet")),
            ).forEach { (icon, value, label) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(icon, contentDescription = null, tint = Color(0xFFFFD58A), modifier = Modifier.size(22.dp))
                    Text(value, style = numeric(24, FontWeight.ExtraBold, 28), color = Color.White)
                    Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
        BirthdayTreatBanner(app)
        DigitalStampCard(app) { msg -> app.deps.notice.value = msg }
        v45.errors["hub"]?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg, modifier = Modifier.weight(1f))
                TextAction(t("v45.retry"), { app.v45.loadRewards() })
            }
        }
        SandosCard(onClick = { showQr = true }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(Icons.Rounded.QrCodeScanner, tint = c.accent, background = c.accentTint)
                Column(Modifier.weight(1f)) {
                    Text(t("qr.title"), style = MaterialTheme.typography.titleSmall)
                    Text(t("qr.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                }
                TextAction(t("qr.claimBtn"), { showQr = true })
            }
        }
        val hubCoupons = v45.hub?.coupons.orEmpty().filter { it.status == "ACTIVE" }
        val activePerks = remember(features.scratchPerks, hubCoupons) {
            activeScratchPerks(features.scratchPerks, System.currentTimeMillis()).filter { p -> hubCoupons.none { it.code == p.code } }
        }
        if (hubCoupons.isNotEmpty()) {
            SectionTitle(t("scratch.savedTitle"))
            hubCoupons.forEach { cp ->
                SandosCard(color = c.amberTint, border = c.star.copy(alpha = 0.35f), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IconBadge(Icons.Rounded.AutoAwesome, tint = Color.White, background = c.star, size = 34.dp, iconSize = 18.dp)
                        Column(Modifier.weight(1f)) {
                            Text(if (language == "ta") cp.titleTa.ifBlank { cp.title } else cp.title, style = MaterialTheme.typography.titleSmall)
                            MicroBadge(cp.code, c.accent, c.card)
                        }
                        TextAction(t("checkout.apply"), {
                            app.cart.setOptions { it.copy(offerCode = cp.code) }
                            app.deps.notice.value = tr(language, "offer.copied", "code" to cp.code)
                        })
                    }
                }
            }
        }
        if (activePerks.isNotEmpty()) {
            SectionTitle(t("scratch.savedTitle"))
            activePerks.forEach { perk ->
                SandosCard(color = c.amberTint, border = c.star.copy(alpha = 0.35f), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IconBadge(Icons.Rounded.AutoAwesome, tint = Color.White, background = c.star, size = 34.dp, iconSize = 18.dp)
                        Column(Modifier.weight(1f)) {
                            Text(if (language == "ta") perk.titleTa else perk.titleEn, style = MaterialTheme.typography.titleSmall)
                            MicroBadge(perk.code, c.accent, c.card)
                        }
                        TextAction(t("checkout.apply"), {
                            app.cart.setOptions { it.copy(offerCode = perk.code) }
                            app.deps.notice.value = tr(language, "offer.copied", "code" to perk.code)
                        })
                    }
                }
            }
        }
        TasteLabCard(app, account.me?.loyaltyTier)
        EcoImpactCard(account.me?.ecoOrdersCount ?: features.ecoOrdersSaved, v45.hub?.ecoOrdersToNext)
        OfficeLunchSummaryCard(app) { showLunchSheet = true }
        GiftVouchersSection(app)
        if (rewards != null) {
            SandosCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Redeem, tint = c.star, background = c.amberTint)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("rewards.referral"), style = MaterialTheme.typography.titleMedium)
                        Text(t("rewards.referralHint", "a" to rewards.referralBonusPoints, "b" to rewards.refereeBonusPoints), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                }
                rewards.referralCode?.let { own ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.accentTint)
                            .border(1.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(own, style = numeric(20, FontWeight.ExtraBold), color = c.accent, modifier = Modifier.weight(1f))
                        TextAction(t("rewards.share"), { context.shareText("sandos://refer/$own") }, icon = Icons.Rounded.Share)
                    }
                }
                if (!rewards.referredBy) {
                    Field(code, { code = it.uppercase().take(20) }, t("rewards.enterCode"))
                    SecondaryButton(t("checkout.apply"), { app.rewards.applyReferral(code) }, Modifier.fillMaxWidth(), enabled = code.length >= 6 && !state.busy)
                }
            }
        }
        if (state.plans.isNotEmpty()) {
            SectionTitle(t("rewards.plans"))
            state.plans.forEach { plan ->
                SandosCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.CardMembership)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(plan.name, style = MaterialTheme.typography.titleSmall)
                            Text(plural(language, plan.durationDays, "rewards.day", "rewards.days"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                        }
                        Text(rupees(plan.price), style = numeric(16, FontWeight.ExtraBold))
                    }
                    SecondaryButton(
                        t("rewards.buy", "price" to rupees(plan.price)),
                        { app.rewards.buy(plan.code) },
                        Modifier.fillMaxWidth(),
                        !state.busy && (state.wallet?.walletBalance ?: 0.0) >= plan.price,
                        Icons.Rounded.AccountBalanceWallet,
                    )
                }
            }
        }
        val activity = state.wallet?.transactions.orEmpty() + rewards?.transactions.orEmpty()
        if (activity.isNotEmpty()) {
            SectionTitle(t("rewards.activity"))
            SandosCard(padding = 4.dp) {
                Column {
                    val rows = activity.sortedByDescending { it.createdAtIst }.take(30)
                    rows.forEachIndexed { index, entry ->
                        val credit = entry.amountDelta > 0 || (entry.amountDelta == 0.0 && entry.pointsDelta > 0)
                        val amount = if (entry.amountDelta != 0.0) rupees(entry.amountDelta) else "${entry.pointsDelta} ★"
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(
                                if (credit) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                                tint = if (credit) c.veg else c.inkMuted, background = if (credit) c.vegTint else c.cardSunken, size = 32.dp, iconSize = 16.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(entry.note.ifBlank { entry.type }, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2)
                            Text(amount, style = numeric(14, FontWeight.Bold), color = if (credit) c.veg else c.ink)
                        }
                        if (index < rows.lastIndex) HairlineDivider(start = 56.dp)
                    }
                }
            }
        }
    }
    if (showQr) {
        QrConverterSheet(app) { showQr = false }
    }
    if (showLunchSheet) {
        OfficeLunchSheet(app) { showLunchSheet = false }
    }
}
