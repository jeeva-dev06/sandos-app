package com.sandos.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sandos.app.data.Address
import com.sandos.app.data.AddressBody
import com.sandos.app.data.MeUpdate
import com.sandos.app.data.MenuItem
import com.sandos.app.domain.DELIVERY_PRESETS
import com.sandos.app.domain.ServerUrl
import com.sandos.app.domain.Validate
import com.sandos.app.domain.quantityOf
import com.sandos.app.domain.rupees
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
import com.sandos.app.ui.components.TAP
import com.sandos.app.ui.components.ToggleRow
import com.sandos.app.ui.dial
import com.sandos.app.ui.email
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t

@Composable
fun SignInPrompt(app: AppModel) {
    EmptyState(t("auth.prompt"), t("profile.signIn")) { app.go(Routes.AUTH) }
}

@Composable
fun AuthScreen(app: AppModel) {
    val account by app.account.state.collectAsState()
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    Page(t("auth.title"), app.back) {
        if (account.otpPhone == null) {
            Field(phone, { phone = it.filter(Char::isDigit).take(10) }, t("auth.phone"), keyboard = KeyboardType.Phone)
            PrimaryButton(t("auth.send"), { app.account.requestOtp(phone) }, enabled = Validate.phone(phone) && !account.busy)
        } else {
            Text("+91 ${account.otpPhone}", style = MaterialTheme.typography.titleMedium)
            account.devOtp?.let { Text(t("auth.devCode", "code" to it), color = colors.amber) }
            Field(code, { code = it.filter(Char::isDigit).take(6) }, t("auth.code"), keyboard = KeyboardType.NumberPassword)
            PrimaryButton(t("auth.verify"), { app.account.verifyOtp(code) { app.back() } }, enabled = code.length == 6 && !account.busy)
            SecondaryButton(t("auth.change"), { code = ""; app.account.changeNumber() })
        }
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = TAP).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text("›", style = MaterialTheme.typography.titleLarge, color = colors.inkMuted)
    }
}

@Composable
fun ProfileScreen(app: AppModel) {
    val account by app.account.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    var taps by remember { mutableIntStateOf(0) }
    var showServer by remember { mutableStateOf(false) }
    LaunchedEffect(signedIn) { app.account.load() }
    val me = account.me
    val savedText = t("profile.saved")

    Page(t("profile.title"), null) {
        if (!signedIn) {
            SignInPrompt(app)
        } else if (me != null) {
            SandosCard(color = colors.accentTint) {
                Text(me.name ?: "+91 ${me.phone}", style = MaterialTheme.typography.titleLarge)
                Text(t("profile.tier", "tier" to me.loyaltyTier), color = colors.accent, style = MaterialTheme.typography.labelLarge)
                me.nextTier?.let { Text(t("profile.nextTier", "n" to me.ordersToNextTier, "tier" to it), style = MaterialTheme.typography.bodySmall) }
                if (me.streakGoal > 0) Text(t("profile.streak", "n" to me.streakCount, "goal" to me.streakGoal), style = MaterialTheme.typography.bodySmall)
                KeyValue(t("profile.wallet"), rupees(me.walletBalance))
                KeyValue(t("profile.points"), me.loyaltyPoints.toString())
                if (me.activeSubscriptions.isNotEmpty()) KeyValue(t("profile.passes"), me.activeSubscriptions.joinToString { it.plan.name })
            }
            var name by remember(me.name) { mutableStateOf(me.name.orEmpty()) }
            var mail by remember(me.email) { mutableStateOf(me.email.orEmpty()) }
            SandosCard {
                Field(name, { name = it.take(120) }, t("profile.name"))
                Field(mail, { mail = it.take(160) }, t("profile.email"), keyboard = KeyboardType.Email)
                SecondaryButton(t("profile.save"), { app.account.updateProfile(MeUpdate(name = name.trim(), email = mail.trim()), savedText) }, enabled = !account.busy)
            }
            SandosCard {
                LinkRow(t("profile.addresses")) { app.go(Routes.ADDRESSES) }
                LinkRow(t("profile.rewards")) { app.go(Routes.REWARDS) }
            }
        }
        SandosCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("profile.language"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                LanguagePill(app)
            }
            ToggleRow(t("profile.darkMode"), colors.isDark, { dark -> app.prefs.update { it.copy(theme = if (dark) "dark" else "light") } })
            LinkRow(t("home.groupOrder")) { app.go(Routes.GROUP) }
            LinkRow(t("legal.title")) { app.go(Routes.LEGAL) }
        }
        if (signedIn) {
            SecondaryButton(t("profile.signOut"), { app.account.signOut() }, Modifier.fillMaxWidth())
            SecondaryButton(t("delete.title"), { app.go(Routes.DELETE) }, Modifier.fillMaxWidth())
        }
        Text(
            t("profile.version", "v" to app.appVersion),
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.fillMaxWidth().heightIn(min = TAP).clickable {
                taps++
                if (taps >= 5) {
                    taps = 0
                    showServer = true
                }
            },
        )
    }

    if (showServer) {
        var url by remember { mutableStateOf(settings.serverUrl ?: com.sandos.app.BuildConfig.DEFAULT_API_URL) }
        Sheet({ showServer = false }) {
            Text(t("server.title"), style = MaterialTheme.typography.titleLarge)
            Field(url, { url = it }, t("server.title"), keyboard = KeyboardType.Uri)
            val clean = ServerUrl.normalise(url)
            if (clean == null) Text(t("server.invalid"), color = colors.nonVeg)
            PrimaryButton(t("profile.save"), { app.setServerUrl(clean); showServer = false }, enabled = clean != null)
            SecondaryButton(t("server.reset"), { app.setServerUrl(null); showServer = false })
        }
    }
}

/** The saved addresses with add, edit and delete; [onPick] makes it a picker. */
@Composable
fun AddressList(app: AppModel, selectedId: Int? = null, onPick: ((Address) -> Unit)? = null) {
    val account by app.account.state.collectAsState()
    var editing by remember { mutableStateOf<Address?>(null) }
    var adding by remember { mutableStateOf(false) }
    account.addresses.forEach { address ->
        SandosCard(color = if (address.id == selectedId) colors.accentTint else null, onClick = onPick?.let { { it(address) } }) {
            Text("${t("label.${address.label}")} · ${address.recipientName}", style = MaterialTheme.typography.titleSmall)
            Text(listOfNotNull(address.addressLine1, address.addressLine2, address.landmark, "${address.city} ${address.pincode}").joinToString(", "), color = colors.inkMuted)
            if (address.deliveryPresets.isNotEmpty()) {
                Text(address.deliveryPresets.map { t("preset.$it") }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(t("address.edit"), { editing = address })
                SecondaryButton(t("address.delete"), { app.account.deleteAddress(address.id) })
            }
        }
    }
    PrimaryButton(t("address.new"), { adding = true })
    if (adding || editing != null) {
        AddressEditor(app, editing, onDone = { saved ->
            adding = false
            editing = null
            if (saved != null) onPick?.invoke(saved)
        })
    }
}

@Composable
private fun AddressEditor(app: AppModel, address: Address?, onDone: (Address?) -> Unit) {
    val account by app.account.state.collectAsState()
    var label by remember { mutableStateOf(address?.label ?: "Home") }
    var name by remember { mutableStateOf(address?.recipientName ?: account.me?.name.orEmpty()) }
    var phone by remember { mutableStateOf(address?.recipientPhone ?: account.me?.phone.orEmpty()) }
    var line1 by remember { mutableStateOf(address?.addressLine1.orEmpty()) }
    var line2 by remember { mutableStateOf(address?.addressLine2.orEmpty()) }
    var landmark by remember { mutableStateOf(address?.landmark.orEmpty()) }
    var city by remember { mutableStateOf(address?.city.orEmpty()) }
    var pincode by remember { mutableStateOf(address?.pincode.orEmpty()) }
    var isDefault by remember { mutableStateOf(address?.isDefault ?: false) }
    var presets by remember { mutableStateOf(address?.deliveryPresets?.toSet() ?: emptySet()) }
    val valid = name.isNotBlank() && Validate.phone(phone) && line1.trim().length >= 3 && city.trim().length >= 2 && Validate.pincode(pincode)

    Sheet({ onDone(null) }) {
        Text(t(if (address == null) "address.new" else "address.edit"), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Home", "Work", "Other").forEach { Chip(t("label.$it"), label == it, { label = it }) }
        }
        Field(name, { name = it.take(120) }, t("profile.name"))
        Field(phone, { phone = it.filter(Char::isDigit).take(10) }, t("auth.phone"), keyboard = KeyboardType.Phone)
        Field(line1, { line1 = it.take(200) }, t("address.line1"))
        Field(line2, { line2 = it.take(200) }, t("address.line2"))
        Field(landmark, { landmark = it.take(120) }, t("address.landmark"))
        Field(city, { city = it.take(80) }, t("address.city"))
        Field(pincode, { pincode = it.filter(Char::isDigit).take(6) }, t("address.pincode"), keyboard = KeyboardType.Number)
        SectionTitle(t("address.presets"))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DELIVERY_PRESETS.forEach { p -> Chip(t("preset.$p"), p in presets, { presets = if (p in presets) presets - p else presets + p }) }
        }
        ToggleRow(t("address.default"), isDefault, { isDefault = it })
        if (!valid) Text(t("address.invalid"), style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
        PrimaryButton(t("profile.save"), {
            val body = AddressBody(
                label, name.trim(), phone, line1.trim(), line2.trim().ifEmpty { null }, landmark.trim().ifEmpty { null },
                city.trim(), pincode, isDefault, DELIVERY_PRESETS.filter { it in presets },
            )
            app.account.saveAddress(address?.id, body) { onDone(it) }
        }, enabled = valid && !account.busy)
    }
}

@Composable
fun AddressesScreen(app: AppModel) {
    LaunchedEffect(Unit) { app.account.load() }
    Page(t("profile.addresses"), app.back) { AddressList(app) }
}

@Composable
fun LegalScreen(app: AppModel) {
    val menu by app.menu.state.collectAsState()
    val context = LocalContext.current
    var open by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { app.menu.checkConfig() }
    val legal = menu.config?.legal
    val store = menu.catalog?.store
    val fssai = legal?.fssaiLicense ?: store?.fssaiLicense
    val phone = legal?.supportPhone ?: store?.supportPhone
    val mail = legal?.supportEmail ?: store?.supportEmail

    Page(t("legal.title"), app.back) {
        if (fssai != null) SandosCard { Text(t("home.fssai", "n" to fssai), style = MaterialTheme.typography.titleSmall) }
        if (phone != null || mail != null) {
            SandosCard {
                SectionTitle(t("legal.support"))
                if (phone != null) SecondaryButton(t("legal.call"), { context.dial(phone) }, Modifier.fillMaxWidth())
                if (mail != null) SecondaryButton(t("legal.email"), { context.email(mail) }, Modifier.fillMaxWidth())
            }
        }
        SectionTitle(t("legal.policies"))
        if (legal == null) {
            Text(t("legal.offline"), color = colors.inkMuted)
        } else {
            listOf("legal.tos" to legal.termsMarkdown, "legal.privacy" to legal.privacyMarkdown, "legal.refund" to legal.refundPolicyMarkdown)
                .forEach { (key, markdown) ->
                    SandosCard(onClick = { open = if (open == key) null else key }) {
                        Text(t(key), style = MaterialTheme.typography.titleSmall)
                        if (open == key) Text(plainMarkdown(markdown))
                    }
                }
        }
    }
}

/** Policies arrive as light Markdown; show them as readable plain text. */
fun plainMarkdown(markdown: String): String = markdown.lines().joinToString("\n") { line ->
    line.replace(Regex("^#+\\s*"), "").replace(Regex("^\\s*\\*\\s+"), "• ").replace("**", "")
}.trim()

@Composable
fun DeleteAccountScreen(app: AppModel) {
    val account by app.account.state.collectAsState()
    var confirm by rememberSaveable { mutableStateOf("") }
    val success = t("delete.success")
    Page(t("delete.title"), app.back) {
        SandosCard(color = colors.nonVegTint) {
            Text(t("delete.warning"), style = MaterialTheme.typography.titleMedium, color = colors.nonVeg)
            Text(t("delete.willLose"))
            (1..4).forEach { Text("• " + t("delete.lose$it")) }
        }
        Text(t("delete.retained"), style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
        account.deleteBlocked?.let {
            SandosCard(color = colors.amberTint) {
                Text(it)
                SecondaryButton(t("delete.viewOrders"), { app.go(Routes.ORDERS) })
            }
        }
        Field(confirm, { confirm = it.take(10) }, t("delete.type"))
        PrimaryButton(t("delete.action"), {
            app.account.deleteAccount(confirm) {
                app.deps.notice.value = success
                app.go(Routes.HOME)
            }
        }, enabled = confirm.trim() == "DELETE" && !account.busy)
    }
}

@Composable
fun FavoritesScreen(app: AppModel) {
    val account by app.account.state.collectAsState()
    val menu by app.menu.state.collectAsState()
    val cart by app.cart.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    var dish by remember { mutableStateOf<MenuItem?>(null) }
    LaunchedEffect(signedIn) {
        app.account.load()
        if (menu.catalog == null) app.menu.refresh()
    }
    Page(t("nav.favorites"), null) {
        val favorites = menu.catalog?.items.orEmpty().filter { it.id in account.favorites }
        when {
            !signedIn -> SignInPrompt(app)
            favorites.isEmpty() -> EmptyState(t("fav.empty"))
            else -> favorites.forEach { item -> DishCard(app, item, quantityOf(cart.lines, item.id), true) { dish = item } }
        }
        if (cart.lines.isNotEmpty()) PrimaryButton(t("cart.view"), { app.go(Routes.CHECKOUT) })
    }
    dish?.let { item -> DishSheet(app, item, onDismiss = { dish = null }) }
}
