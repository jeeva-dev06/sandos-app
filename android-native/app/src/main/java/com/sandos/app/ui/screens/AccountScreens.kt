package com.sandos.app.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.sandos.app.ui.components.LifetimeSavingsCard
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CardMembership
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PinDrop
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sandos.app.data.Address
import com.sandos.app.data.AddressBody
import com.sandos.app.data.MeUpdate
import com.sandos.app.data.MenuItem
import com.sandos.app.domain.DELIVERY_PRESETS
import com.sandos.app.domain.ServerUrl
import com.sandos.app.domain.features.mapsEngineLabel
import com.sandos.app.data.features.liteOverride
import com.sandos.app.domain.Validate
import com.sandos.app.domain.quantityOf
import com.sandos.app.domain.rupees
import com.sandos.app.i18n.plural
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.LocationOutcome
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.EmptyState
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.Page
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.SettingsGroup
import com.sandos.app.ui.components.SettingsRow
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.TAP
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.components.ToggleRow
import com.sandos.app.ui.components.softShadow
import com.sandos.app.ui.dial
import com.sandos.app.ui.email
import com.sandos.app.ui.features.DietaryPassportSheet
import com.sandos.app.ui.features.activeDietaryPrefs
import com.sandos.app.ui.fetchCurrentLocation
import com.sandos.app.ui.hasLocationPermission
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t
import com.sandos.app.i18n.tr
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WbSunny
import com.sandos.app.ui.features.BiometricVerifyRow
import com.sandos.app.ui.features.EcoImpactCard
import com.sandos.app.ui.features.OfficeLunchSheet
import com.sandos.app.ui.features.OfficeLunchSummaryCard

@Composable
fun SignInPrompt(app: AppModel) {
    EmptyState(t("profile.guestBody"), t("profile.signIn"), Icons.Rounded.Lock, title = t("auth.prompt")) { app.go(Routes.AUTH) }
}

/** Ember squircle with the Sandos "S", matching the launcher icon. */
@Composable
fun BrandMark(size: androidx.compose.ui.unit.Dp = 64.dp) {
    val c = colors
    Box(
        Modifier.size(size).softShadow(6.dp, RoundedCornerShape(size * 0.3f)).clip(RoundedCornerShape(size * 0.3f)).background(c.accentGradient),
        contentAlignment = Alignment.Center,
    ) {
        Text("S", style = MaterialTheme.typography.displayLarge.copy(fontSize = MaterialTheme.typography.displayLarge.fontSize * (size.value / 72f)), color = Color.White)
    }
}

@Composable
fun AuthScreen(app: AppModel) {
    val account by app.account.state.collectAsState()
    val c = colors
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    Page(t("auth.title"), app.back) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BrandMark(72.dp)
            Text(t("profile.guest"), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(t("profile.guestBody"), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted, textAlign = TextAlign.Center)
        }
        SandosCard {
            if (account.otpPhone == null) {
                Field(phone, { phone = it.filter(Char::isDigit).take(10) }, t("auth.phone"), keyboard = KeyboardType.Phone, icon = Icons.Rounded.PhoneAndroid)
                PrimaryButton(t("auth.send"), { app.account.requestOtp(phone) }, enabled = Validate.phone(phone) && !account.busy, icon = Icons.Rounded.Sms)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.PhoneAndroid, size = 34.dp, iconSize = 18.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("+91 ${account.otpPhone}", style = numeric(16), modifier = Modifier.weight(1f))
                    TextAction(t("auth.change"), { code = ""; app.account.changeNumber() })
                }
                account.devOtp?.let {
                    Text(t("auth.devCode", "code" to it), style = MaterialTheme.typography.labelLarge, color = c.amber, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.amberTint).padding(horizontal = 10.dp, vertical = 6.dp))
                }
                Field(code, { code = it.filter(Char::isDigit).take(6) }, t("auth.code"), keyboard = KeyboardType.NumberPassword, icon = Icons.Rounded.Lock)
                PrimaryButton(t("auth.verify"), { app.account.verifyOtp(code) { app.back() } }, enabled = code.length == 6 && !account.busy, icon = Icons.Rounded.Verified)
            }
        }
    }
}

@Composable
private fun ThemeSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = colors
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.onAccent, checkedTrackColor = c.accent,
            uncheckedThumbColor = c.inkMuted, uncheckedTrackColor = c.cardSunken, uncheckedBorderColor = c.hairline,
        ),
    )
}

/** Warm gradient loyalty & wallet summary. */
@Composable
private fun LoyaltyCard(name: String, phone: String, tier: String, wallet: Double, points: Int, passes: Int, next: String?, streak: String?, onRewards: () -> Unit) {
    val c = colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().softShadow(6.dp, shape).clip(shape)
            .background(Brush.linearGradient(listOf(c.accent, c.accentDeep, Color(0xFF9A2C08))))
            .clickable(onClick = onRewards).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Text(name.trim().take(1).uppercase().ifEmpty { "S" }, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1)
                Text(phone, style = numeric(13, FontWeight.Medium), color = Color.White.copy(alpha = 0.8f))
            }
            Row(
                Modifier.clip(PillShape).background(Color.White.copy(alpha = 0.2f)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = Color(0xFFFFD58A), modifier = Modifier.size(16.dp))
                Text(tier, style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.14f)).padding(vertical = 12.dp)) {
            listOf(rupees(wallet) to t("profile.wallet"), points.toString() to t("profile.points"), passes.toString() to t("profile.passes")).forEach { (value, label) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, style = numeric(18, FontWeight.ExtraBold), color = Color.White)
                    Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                }
            }
        }
        if (next != null || streak != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = Color(0xFFFFD58A), modifier = Modifier.size(16.dp))
                Text(listOfNotNull(next, streak).joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.92f))
            }
        }
    }
}

@Composable
fun ProfileScreen(app: AppModel) {
    val account by app.account.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val features by app.deps.featurePrefs.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    val c = colors
    val language = LocalLanguage.current
    var taps by remember { mutableIntStateOf(0) }
    var showServer by remember { mutableStateOf(false) }
    var showDietPassport by remember { mutableStateOf(false) }
    var showBirthdaySheet by remember { mutableStateOf(false) }
    var showLunchSheet by remember { mutableStateOf(false) }
    var showCurbsideSheet by remember { mutableStateOf(false) }
    val (dietPrefs, _) = activeDietaryPrefs(app)
    val v45 by app.v45.state.collectAsState()
    LaunchedEffect(signedIn) { app.account.load(); if (signedIn) app.v45.loadRewards() }
    val me = account.me
    val savedText = t("profile.saved")

    Page(t("profile.title"), null) {
        if (!signedIn) {
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier.fillMaxWidth().softShadow(2.dp, shape).clip(shape).background(c.card).background(c.warmGradient).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BrandMark(60.dp)
                Text(t("profile.guest"), style = MaterialTheme.typography.titleLarge)
                Text(t("profile.guestBody"), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted, textAlign = TextAlign.Center)
                PrimaryButton(t("profile.signIn"), { app.go(Routes.AUTH) }, icon = Icons.Rounded.PhoneAndroid)
            }
        } else if (me != null) {
            val personal by app.personal.state.collectAsState()
            LifetimeSavingsCard(maxOf(me.lifetimeDirectSavings, personal.lifetimeDirectSavings))
            LoyaltyCard(
                name = me.name?.takeIf { it.isNotBlank() } ?: "+91 ${me.phone}",
                phone = "+91 ${me.phone}",
                tier = t("profile.tier", "tier" to me.loyaltyTier),
                wallet = me.walletBalance,
                points = me.loyaltyPoints,
                passes = me.activeSubscriptions.size,
                next = me.nextTier?.let { plural(language, me.ordersToNextTier, "profile.nextTierOne", "profile.nextTier").replace("{tier}", it) },
                streak = if (me.streakGoal > 0) t("profile.streak", "n" to me.streakCount, "goal" to me.streakGoal) else null,
                onRewards = { app.go(Routes.REWARDS) },
            )
            var name by remember(me.name) { mutableStateOf(me.name.orEmpty()) }
            var mail by remember(me.email) { mutableStateOf(me.email.orEmpty()) }
            SandosCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Person, size = 34.dp, iconSize = 18.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(t("profile.edit"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextAction(t("profile.save"), { app.account.updateProfile(MeUpdate(name = name.trim(), email = mail.trim()), savedText) })
                }
                Field(name, { name = it.take(120) }, t("profile.name"), icon = Icons.Rounded.Person)
                Field(mail, { mail = it.take(160) }, t("profile.email"), keyboard = KeyboardType.Email, icon = Icons.Rounded.Email)
            }
        }
        if (signedIn) {
            SettingsGroup(t("profile.account")) {
                SettingsRow(Icons.Rounded.LocationOn, t("profile.addresses"), onClick = { app.go(Routes.ADDRESSES) })
                SettingsRow(Icons.Rounded.Redeem, t("profile.rewards"), tint = c.star, onClick = { app.go(Routes.REWARDS) })
                SettingsRow(Icons.Rounded.Groups, t("home.groupOrder"), tint = c.veg, onClick = { app.go(Routes.GROUP) })
            }
        }
        EcoImpactCard(me?.ecoOrdersCount ?: features.ecoOrdersSaved, v45.hub?.ecoOrdersToNext)
        OfficeLunchSummaryCard(app) { showLunchSheet = true }
        SettingsGroup(t("profile.preferences")) {
            val dietSummary = buildList {
                if (dietPrefs.isNotEmpty()) add(dietPrefs.joinToString(" · ") { tr(language, "diet.tag.$it") })
                if (features.allergenHardLockEnabled && features.lockedAllergens.isNotEmpty()) {
                    add("${t("allergen.lockedBadge")}: ${features.lockedAllergens.joinToString()}")
                }
            }.joinToString(" · ")
            SettingsRow(
                Icons.Rounded.VerifiedUser,
                t("diet.title"),
                subtitle = dietSummary.ifEmpty { t("diet.sub") },
                tint = c.veg,
                badge = c.vegTint,
                onClick = { showDietPassport = true },
            )
            val bdaySub = if (me?.birthMonth != null && me.birthDay != null) {
                "%02d/%02d".format(me.birthDay, me.birthMonth)
            } else {
                t("bday.profileEmpty")
            }
            SettingsRow(
                Icons.Rounded.Cake,
                t("bday.profileTitle"),
                subtitle = bdaySub,
                tint = c.accent,
                onClick = { showBirthdaySheet = true },
            )
            SettingsRow(
                Icons.Rounded.LocalOffer,
                t("truePrice.title"),
                subtitle = t("truePrice.sub"),
                tint = c.accent,
                onClick = { app.deps.featurePrefs.update { it.copy(truePriceMode = !it.truePriceMode) } },
                trailing = { ThemeSwitch(features.truePriceMode) { on -> app.deps.featurePrefs.update { it.copy(truePriceMode = on) } } },
            )
            SettingsRow(
                Icons.Rounded.Umbrella,
                t("surge.demoToggle"),
                subtitle = t("surge.demoSub"),
                tint = c.amber,
                badge = c.amberTint,
                onClick = { app.deps.featurePrefs.update { it.copy(rainDemoMode = !it.rainDemoMode) } },
                trailing = { ThemeSwitch(features.rainDemoMode) { on -> app.deps.featurePrefs.update { it.copy(rainDemoMode = on) } } },
            )
            SettingsRow(
                Icons.Rounded.AccessibilityNew,
                t("senior.title"),
                subtitle = t("senior.sub"),
                tint = c.accent,
                onClick = { app.deps.featurePrefs.update { it.copy(seniorSimpleMode = !it.seniorSimpleMode) } },
                trailing = { ThemeSwitch(features.seniorSimpleMode) { on -> app.deps.featurePrefs.update { it.copy(seniorSimpleMode = on) } } },
            )
            SettingsRow(
                Icons.Rounded.FitnessCenter,
                t("gym.title"),
                subtitle = t("gym.sub"),
                tint = c.veg,
                badge = c.vegTint,
                onClick = { app.deps.featurePrefs.update { it.copy(gymNutritionMode = !it.gymNutritionMode) } },
                trailing = { ThemeSwitch(features.gymNutritionMode) { on -> app.deps.featurePrefs.update { it.copy(gymNutritionMode = on) } } },
            )
            BiometricVerifyRow(features.biometricLockEnabled) { on ->
                app.deps.featurePrefs.update { it.copy(biometricLockEnabled = on) }
            }
            SettingsRow(
                Icons.Rounded.DirectionsCar,
                t("curbside.title"),
                subtitle = features.curbsideVehicleTag.ifBlank { t("curbside.hint") },
                tint = c.accent,
                onClick = { showCurbsideSheet = true },
            )
            SettingsRow(
                Icons.Rounded.WbSunny,
                t("weather.profileTitle"),
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(null to t("weather.modeAuto"), "HOT" to t("weather.modeHot"), "RAINY" to t("weather.modeRainy")).forEach { (ov, lbl) ->
                            Chip(lbl, features.weatherOverride == ov, { app.deps.featurePrefs.update { it.copy(weatherOverride = ov) } }, height = 28.dp)
                        }
                    }
                },
            )
            SettingsRow(
                Icons.Rounded.SignalCellularAlt,
                t("lite.profileTitle"),
                subtitle = t("lite.profileSub"),
                tint = c.amber,
                badge = c.amberTint,
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(null to t("weather.modeAuto"), true to t("lite.on"), false to t("lite.off")).forEach { (ov, lbl) ->
                            Chip(lbl, features.liteOverride == ov, { app.deps.featurePrefs.update { it.copy(basementLiteOverride = ov, basementLiteAuto = ov == null) } }, height = 28.dp)
                        }
                    }
                },
            )
            SettingsRow(Icons.Rounded.Translate, t("profile.language"), trailing = { LanguagePill(app) })
            SettingsRow(Icons.Rounded.DarkMode, t("profile.darkMode"), tint = c.ink, badge = c.cardSunken, onClick = {
                app.prefs.update { it.copy(theme = if (c.isDark) "light" else "dark") }
            }, trailing = {
                ThemeSwitch(c.isDark) { dark -> app.prefs.update { it.copy(theme = if (dark) "dark" else "light") } }
            })
            if (!signedIn) SettingsRow(Icons.Rounded.Groups, t("home.groupOrder"), tint = c.veg, onClick = { app.go(Routes.GROUP) })
        }
        SettingsGroup(t("profile.more")) {
            SettingsRow(Icons.Rounded.Gavel, t("legal.title"), tint = c.inkMuted, badge = c.cardSunken, onClick = { app.go(Routes.LEGAL) })
            if (signedIn) {
                SettingsRow(Icons.AutoMirrored.Rounded.Logout, t("profile.signOut"), tint = c.inkMuted, badge = c.cardSunken, onClick = { app.account.signOut() })
                SettingsRow(Icons.Rounded.DeleteForever, t("delete.title"), tint = c.nonVeg, badge = c.nonVegTint, onClick = { app.go(Routes.DELETE) })
            }
        }
        Text(
            t("profile.version", "v" to app.appVersion),
            style = MaterialTheme.typography.bodySmall,
            color = c.inkMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().heightIn(min = TAP).clickable {
                taps++
                if (taps >= 5) {
                    taps = 0
                    showServer = true
                }
            }.padding(top = 16.dp),
        )
    }

    if (showServer) {
        var url by remember { mutableStateOf(settings.serverUrl ?: com.sandos.app.BuildConfig.DEFAULT_API_URL) }
        Sheet({ showServer = false }) {
            Text(t("server.title"), style = MaterialTheme.typography.titleLarge)
            Field(url, { url = it }, t("server.title"), keyboard = KeyboardType.Uri)
            val clean = ServerUrl.normalise(url)
            if (clean == null) Text(t("server.invalid"), color = c.nonVeg)
            PrimaryButton(t("profile.save"), { app.setServerUrl(clean); showServer = false }, enabled = clean != null)
            SecondaryButton(t("server.reset"), { app.setServerUrl(null); showServer = false }, Modifier.fillMaxWidth())
            Text(
                mapsEngineLabel(com.sandos.app.BuildConfig.GOOGLE_MAPS_API_KEY),
                style = MaterialTheme.typography.labelSmall,
                color = c.inkMuted,
                maxLines = 1,
            )
            // v3.4.0: test the live tracker without the Rider app. Off (default) = only real rider GPS moves it.
            Row(
                Modifier.fillMaxWidth().clickable {
                    app.deps.featurePrefs.update { it.copy(simulatedRiderPreview = !it.simulatedRiderPreview) }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(t("server.simulateRider"), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    Text(t("server.simulateRiderHint"), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                }
                ThemeSwitch(features.simulatedRiderPreview) { on -> app.deps.featurePrefs.update { it.copy(simulatedRiderPreview = on) } }
            }
        }
    }
    if (showDietPassport) {
        DietaryPassportSheet(app, onDismiss = { showDietPassport = false })
    }
    if (showBirthdaySheet) {
        var bMonth by remember { mutableStateOf(me?.birthMonth?.toString().orEmpty()) }
        var bDay by remember { mutableStateOf(me?.birthDay?.toString().orEmpty()) }
        val mInt = bMonth.toIntOrNull()
        val dInt = bDay.toIntOrNull()
        val bdaySaved = t("bday.saved")
        val validDate = mInt != null && dInt != null && runCatching { java.time.LocalDate.of(2024, mInt, dInt) }.isSuccess
        Sheet({ showBirthdaySheet = false }) {
            Text(t("bday.profileTitle"), style = MaterialTheme.typography.titleLarge)
            Text(t("bday.profileEmpty"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(bMonth, { bMonth = it.filter(Char::isDigit).take(2) }, t("bday.month"), Modifier.weight(1f), keyboard = KeyboardType.Number)
                Field(bDay, { bDay = it.filter(Char::isDigit).take(2) }, t("bday.day"), Modifier.weight(1f), keyboard = KeyboardType.Number)
            }
            if (!validDate && (bMonth.isNotEmpty() || bDay.isNotEmpty())) Text(t("bday.invalid"), style = MaterialTheme.typography.bodySmall, color = c.nonVeg)
            PrimaryButton(t("bday.save"), {
                if (mInt != null && dInt != null) app.account.saveBirthday(mInt, dInt, bdaySaved)
                showBirthdaySheet = false
            }, enabled = validDate)
        }
    }
    if (showLunchSheet) {
        OfficeLunchSheet(app) { showLunchSheet = false }
    }
    if (showCurbsideSheet) {
        var vehicle by remember(features.curbsideVehicleTag) { mutableStateOf(features.curbsideVehicleTag) }
        Sheet({ showCurbsideSheet = false }) {
            Text(t("curbside.title"), style = MaterialTheme.typography.titleLarge)
            Field(vehicle, { vehicle = it.take(48) }, t("curbside.hint"))
            PrimaryButton(t("profile.save"), {
                app.deps.featurePrefs.update { it.copy(curbsideVehicleTag = vehicle.trim()) }
                app.deps.notice.value = savedText
                showCurbsideSheet = false
            })
        }
    }
}

private fun labelIcon(label: String): ImageVector = when (label) {
    "Home" -> Icons.Rounded.Home
    "Work" -> Icons.Rounded.Work
    else -> Icons.Rounded.Place
}

/** The saved addresses with add, edit and delete; [onPick] makes it a picker. */
@Composable
fun AddressList(app: AppModel, selectedId: Int? = null, onPick: ((Address) -> Unit)? = null) {
    val account by app.account.state.collectAsState()
    val c = colors
    var editing by remember { mutableStateOf<Address?>(null) }
    var adding by remember { mutableStateOf(false) }
    if (account.addresses.isEmpty()) EmptyState(t("checkout.needAddress"), icon = Icons.Rounded.LocationOn)
    account.addresses.forEach { address ->
        val selected = address.id == selectedId
        SandosCard(
            color = if (selected) c.accentTint else null,
            border = if (selected) c.accent.copy(alpha = 0.45f) else null,
            onClick = onPick?.let { { it(address) } },
            padding = 14.dp,
        ) {
            Row(verticalAlignment = Alignment.Top) {
                IconBadge(labelIcon(address.label), background = if (selected) c.card else c.accentTint)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${t("label.${address.label}")} · ${address.recipientName}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        listOfNotNull(address.addressLine1, address.addressLine2, address.landmark, "${address.city} ${address.pincode}").joinToString(", "),
                        style = MaterialTheme.typography.bodySmall, color = c.inkMuted,
                    )
                    if (address.deliveryPresets.isNotEmpty()) {
                        Text(address.deliveryPresets.map { t("preset.$it") }.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = c.veg)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(start = 40.dp)) {
                TextAction(t("address.edit"), { editing = address }, icon = Icons.Rounded.Edit)
                TextAction(t("address.delete"), { app.account.deleteAddress(address.id) }, icon = Icons.Rounded.Delete)
            }
        }
    }
    SecondaryButton(t("address.new"), { adding = true }, Modifier.fillMaxWidth(), icon = Icons.Rounded.LocationOn)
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
    val context = LocalContext.current
    val c = colors
    var label by remember { mutableStateOf(address?.label ?: "Home") }
    var name by remember { mutableStateOf(address?.recipientName ?: account.me?.name.orEmpty()) }
    var phone by remember { mutableStateOf(address?.recipientPhone ?: account.me?.phone.orEmpty()) }
    var line1 by remember { mutableStateOf(address?.addressLine1.orEmpty()) }
    var line2 by remember { mutableStateOf(address?.addressLine2.orEmpty()) }
    var landmark by remember { mutableStateOf(address?.landmark.orEmpty()) }
    var city by remember { mutableStateOf(address?.city.orEmpty()) }
    var pincode by remember { mutableStateOf(address?.pincode.orEmpty()) }
    var lat by remember { mutableStateOf(address?.lat) }
    var lng by remember { mutableStateOf(address?.lng) }
    var locating by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var locationNotice by remember { mutableStateOf<String?>(null) }
    var cancelLocate by remember { mutableStateOf<(() -> Unit)?>(null) }
    var isDefault by remember { mutableStateOf(address?.isDefault ?: false) }
    var presets by remember { mutableStateOf(address?.deliveryPresets?.toSet() ?: emptySet()) }
    val valid = name.isNotBlank() && Validate.phone(phone) && line1.trim().length >= 3 && city.trim().length >= 2 && Validate.pincode(pincode)

    val deniedText = t("address.locationDenied")
    val gpsOffText = t("address.gpsOff")
    val unavailableText = t("address.locationUnavailable")

    DisposableEffect(Unit) {
        onDispose { cancelLocate?.invoke() }
    }

    val captureLocation = {
        locationNotice = null
        locating = true
        cancelLocate?.invoke()
        cancelLocate = fetchCurrentLocation(context) { outcome ->
            locating = false
            cancelLocate = null
            when (outcome) {
                is LocationOutcome.Found -> {
                    lat = outcome.lat
                    lng = outcome.lng
                }
                LocationOutcome.LocationOff -> locationNotice = gpsOffText
                LocationOutcome.Unavailable -> locationNotice = unavailableText
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) {
            captureLocation()
        } else {
            locating = false
            locationNotice = deniedText
        }
    }

    Sheet({ onDone(null) }, footer = {
        PrimaryButton(t("profile.save"), {
            val body = AddressBody(
                label = label,
                recipientName = name.trim(),
                recipientPhone = phone,
                addressLine1 = line1.trim(),
                addressLine2 = line2.trim().ifEmpty { null },
                landmark = landmark.trim().ifEmpty { null },
                city = city.trim(),
                pincode = pincode,
                isDefault = isDefault,
                deliveryPresets = DELIVERY_PRESETS.filter { it in presets },
                lat = lat,
                lng = lng,
            )
            val clearPin = address != null && (address.lat != null || address.lng != null) && lat == null && lng == null
            app.account.saveAddress(address?.id, body, clearPin = clearPin) { onDone(it) }
        }, enabled = valid && !account.busy)
    }) {
        Text(t(if (address == null) "address.new" else "address.edit"), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Home", "Work", "Other").forEach { Chip(t("label.$it"), label == it, { label = it }, icon = labelIcon(it)) }
        }
        Field(name, { name = it.take(120) }, t("profile.name"), icon = Icons.Rounded.Person)
        Field(phone, { phone = it.filter(Char::isDigit).take(10) }, t("auth.phone"), keyboard = KeyboardType.Phone, icon = Icons.Rounded.PhoneAndroid)
        Field(line1, { line1 = it.take(200) }, t("address.line1"), icon = Icons.Rounded.Home)
        Field(line2, { line2 = it.take(200) }, t("address.line2"), icon = Icons.Rounded.Place)
        Field(landmark, { landmark = it.take(120) }, t("address.landmark"), icon = Icons.Rounded.Flag)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(city, { city = it.take(80) }, t("address.city"), Modifier.weight(1f), icon = Icons.Rounded.LocationCity)
            Field(pincode, { pincode = it.filter(Char::isDigit).take(6) }, t("address.pincode"), Modifier.weight(1f), keyboard = KeyboardType.Number, icon = Icons.Rounded.PinDrop)
        }
        if (picking) {
            com.sandos.app.ui.features.MapAddressPicker(
                api = app.deps.api,
                start = if (lat != null && lng != null) com.sandos.app.domain.features.MapPoint(lat!!, lng!!) else null,
                onPicked = { p ->
                    line1 = p.line1
                    if (line2.isBlank()) p.line2?.let { line2 = it }
                    if (p.city.isNotBlank()) city = p.city
                    if (p.pincode.length == 6) pincode = p.pincode
                    lat = p.lat
                    lng = p.lng
                    locationNotice = null
                    picking = false
                },
                onDismiss = { picking = false },
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(
                text = t("picker.open"),
                selected = false,
                onClick = { picking = true },
                icon = Icons.Rounded.PinDrop,
            )
            Chip(
                text = t(if (locating) "address.locating" else "address.useCurrentLocation"),
                selected = lat != null && lng != null,
                onClick = {
                    if (hasLocationPermission(context)) {
                        captureLocation()
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    }
                },
                enabled = !locating,
                icon = Icons.Rounded.MyLocation,
            )
            if (lat != null && lng != null) {
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.vegTint)
                        .border(1.dp, c.veg.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.veg, modifier = Modifier.size(16.dp))
                    Text(t("address.pinAttached"), style = MaterialTheme.typography.labelMedium, color = c.veg, modifier = Modifier.weight(1f))
                    Row(
                        Modifier.clip(RoundedCornerShape(6.dp))
                            .clickable {
                                lat = null
                                lng = null
                                locationNotice = null
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = t("address.removePin"), tint = c.veg, modifier = Modifier.size(14.dp))
                        Text(t("address.removePin"), style = MaterialTheme.typography.labelSmall, color = c.veg)
                    }
                }
            }
            locationNotice?.let { msg ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.amberTint)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.amber, modifier = Modifier.size(16.dp))
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = c.amber, modifier = Modifier.weight(1f))
                }
            }
        }
        SectionTitle(t("address.presets"))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DELIVERY_PRESETS.forEach { p -> Chip(t("preset.$p"), p in presets, { presets = if (p in presets) presets - p else presets + p }) }
        }
        ToggleRow(t("address.default"), isDefault, { isDefault = it }, icon = Icons.Rounded.Star)
        if (!valid) Text(t("address.invalid"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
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
    val c = colors
    var open by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { app.menu.checkConfig() }
    val legal = menu.config?.legal
    val store = menu.catalog?.store
    val fssai = legal?.fssaiLicense ?: store?.fssaiLicense
    val phone = legal?.supportPhone ?: store?.supportPhone
    val mail = legal?.supportEmail ?: store?.supportEmail

    Page(t("legal.title"), app.back) {
        if (fssai != null) {
            SandosCard(color = c.vegTint, border = c.veg.copy(alpha = 0.3f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Verified, tint = c.veg, background = c.card, size = 44.dp, iconSize = 24.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("FSSAI", style = MaterialTheme.typography.labelSmall, color = c.veg)
                        Text(t("home.fssai", "n" to fssai), style = numeric(15), color = c.ink)
                    }
                }
            }
        }
        if (phone != null || mail != null) {
            SettingsGroup(t("legal.support")) {
                if (phone != null) SettingsRow(Icons.Rounded.Call, t("legal.call"), phone, tint = c.veg, onClick = { context.dial(phone) })
                if (mail != null) SettingsRow(Icons.Rounded.Email, t("legal.email"), mail, onClick = { context.email(mail) })
            }
        }
        SectionTitle(t("legal.policies"))
        if (legal == null) {
            EmptyState(t("legal.offline"), icon = Icons.Rounded.Policy)
        } else {
            listOf(
                Triple("legal.tos", legal.termsMarkdown, Icons.Rounded.Description),
                Triple("legal.privacy", legal.privacyMarkdown, Icons.Rounded.Shield),
                Triple("legal.refund", legal.refundPolicyMarkdown, Icons.Rounded.Policy),
            ).forEach { (key, markdown, icon) ->
                val expanded = open == key
                val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "policy")
                SandosCard(onClick = { open = if (expanded) null else key }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(icon, size = 34.dp, iconSize = 18.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(t(key), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = c.inkMuted, modifier = Modifier.rotate(turn))
                    }
                    AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        Text(plainMarkdown(markdown), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(t("profile.version", "v" to app.appVersion), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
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
    val c = colors
    var confirm by rememberSaveable { mutableStateOf("") }
    val success = t("delete.success")
    Page(t("delete.title"), app.back) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.WarningAmber, tint = c.nonVeg, background = c.nonVegTint, size = 80.dp, iconSize = 38.dp)
            Text(t("delete.warning"), style = MaterialTheme.typography.headlineSmall, color = c.nonVeg, textAlign = TextAlign.Center)
            Text(t("delete.willLose"), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted, textAlign = TextAlign.Center)
        }
        SettingsGroup {
            listOf(Icons.Rounded.Person, Icons.Rounded.Redeem, Icons.Rounded.FavoriteBorder, Icons.Rounded.CardMembership).forEachIndexed { i, icon ->
                SettingsRow(icon, t("delete.lose${i + 1}"), tint = c.nonVeg, badge = c.nonVegTint)
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.cardSunken).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(18.dp))
            Text(t("delete.retained"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
        }
        account.deleteBlocked?.let {
            SandosCard(color = c.amberTint, border = c.amber.copy(alpha = 0.3f)) {
                Text(it, color = c.amber, style = MaterialTheme.typography.titleSmall)
                SecondaryButton(t("delete.viewOrders"), { app.go(Routes.ORDERS) })
            }
        }
        Field(confirm, { confirm = it.take(10) }, t("delete.type"), icon = Icons.Rounded.Lock)
        PrimaryButton(t("delete.action"), {
            app.account.deleteAccount(confirm) {
                app.deps.notice.value = success
                app.go(Routes.HOME)
            }
        }, enabled = confirm.trim() == "DELETE" && !account.busy, icon = Icons.Rounded.DeleteForever, color = c.nonVeg)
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
    Box(Modifier.fillMaxSize()) {
        Page(t("nav.favorites"), null) {
            val favorites = menu.catalog?.items.orEmpty().filter { it.id in account.favorites }
            when {
                !signedIn -> SignInPrompt(app)
                favorites.isEmpty() -> EmptyState(t("fav.empty"), icon = Icons.Rounded.Favorite)
                else -> Column {
                    favorites.forEach { item ->
                        DishCard(app, item, quantityOf(cart.lines, item.id), true, { dish = item }, outerPadding = PaddingValues(vertical = 6.dp))
                    }
                }
            }
            if (cart.lines.isNotEmpty()) Spacer(Modifier.height(72.dp))
        }
        FloatingCartBar(app, Modifier.align(Alignment.BottomCenter))
    }
    dish?.let { item -> DishSheet(app, item, onDismiss = { dish = null }) }
}
