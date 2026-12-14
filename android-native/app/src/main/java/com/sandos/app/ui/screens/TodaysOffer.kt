package com.sandos.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sandos.app.data.AppliedFreebie
import com.sandos.app.data.RewardItem
import com.sandos.app.data.TodaysOffer
import com.sandos.app.domain.FreebieStage
import com.sandos.app.domain.FreebieView
import com.sandos.app.domain.badge
import com.sandos.app.domain.blurb
import com.sandos.app.domain.clockLabel
import com.sandos.app.domain.displayName
import com.sandos.app.domain.headline
import com.sandos.app.domain.parseTime
import com.sandos.app.domain.rupees
import com.sandos.app.i18n.tr
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.CardShape
import com.sandos.app.ui.components.DishImage
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.softShadow
import com.sandos.app.ui.theme.Jakarta
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t

// ---------------------------------------------------------------- shared atoms
private val MicroLabel = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 1.1.sp)
private val Strike = TextStyle(textDecoration = TextDecoration.LineThrough)

/** "★ TODAY'S OFFER", in the merchant's words when they set a badge. */
@Composable
private fun offerLabel(offer: TodaysOffer?): String {
    val language = LocalLanguage.current
    val badge = offer?.badge(language).orEmpty().ifBlank { t("todays.badge") }
    return "★ " + if (language == "ta") badge else badge.uppercase()
}

/** The headline the merchant typed, or "Free Mint Lemonade on ₹399+" built from the offer. */
@Composable
private fun offerHeadline(offer: TodaysOffer?, view: FreebieView?): String {
    val language = LocalLanguage.current
    val typed = offer?.headline(language).orEmpty()
    if (typed.isNotBlank() || view == null) return typed.ifBlank { offer?.title.orEmpty() }
    return t("todays.headline", "item" to view.reward.displayName(language), "amount" to rupees(view.minOrder))
}

/** Emerald "FREE" micro-pill. */
@Composable
fun FreePill(modifier: Modifier = Modifier, text: String = t("todays.free"), large: Boolean = false) {
    val c = colors
    Box(
        modifier.clip(PillShape).background(c.veg).padding(horizontal = if (large) 8.dp else 5.dp, vertical = if (large) 2.dp else 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = Color.White, maxLines = 1,
            style = MicroLabel.copy(fontSize = if (large) 11.sp else 8.sp, lineHeight = if (large) 14.sp else 10.sp, letterSpacing = 0.6.sp),
        )
    }
}

/** Rounded reward photo with the FREE pill riding its bottom edge. */
@Composable
private fun RewardThumb(app: AppModel, reward: RewardItem, size: Dp, showFree: Boolean = true) {
    val c = colors
    Box(Modifier.size(size), contentAlignment = Alignment.BottomCenter) {
        DishImage(app.mediaUrl(reward.imageUrl), reward.name, Modifier.fillMaxSize(), shape = RoundedCornerShape(12.dp))
        if (showFree) FreePill(Modifier.offset(y = 6.dp).border(1.5.dp, c.card, PillShape))
    }
}

@Composable
private fun ThresholdBar(ratio: Float, height: Dp, modifier: Modifier = Modifier, color: Color = colors.accent) {
    val c = colors
    val progress by animateFloatAsState(ratio, tween(600), label = "threshold")
    LinearProgressIndicator(
        progress = { progress },
        modifier = modifier.height(height).clip(PillShape),
        color = color, trackColor = c.cardSunken, strokeCap = StrokeCap.Round, drawStopIndicator = {}, gapSize = 0.dp,
    )
}

/** Compact pill on the right of the spotlight: Details → Claim (ember glow) → Added ✓ (emerald). */
@Composable
private fun SpotlightPill(stage: FreebieStage, onClick: () -> Unit) {
    val c = colors
    val claim = stage == FreebieStage.UNLOCKED
    val added = stage == FreebieStage.CLAIMED
    val label = t(if (claim) "todays.claim" else if (added) "todays.addedPill" else "todays.details")
    val base = Modifier.height(30.dp)
        .then(if (claim) Modifier.shadow(8.dp, PillShape, ambientColor = c.accent, spotColor = c.accent) else Modifier)
        .clip(PillShape)
        .then(
            when {
                claim -> Modifier.background(c.accentGradient)
                added -> Modifier.background(c.vegTint)
                else -> Modifier.background(c.cardSunken)
            },
        )
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp)
    Box(base, contentAlignment = Alignment.Center) {
        Text(
            label, maxLines = 1,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = when {
                claim -> c.onAccent
                added -> c.veg
                else -> c.ink
            },
        )
    }
}

// ---------------------------------------------------------------- Home: spotlight card
/**
 * The compact Today's Offer card above the menu. Callers render it only when the catalog carries an
 * offer, so a switched-off offer leaves no gap. [view] is null for an ANNOUNCEMENT.
 */
@Composable
fun TodaysOfferSpotlight(app: AppModel, offer: TodaysOffer, view: FreebieView?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val c = colors
    val language = LocalLanguage.current
    val shape = RoundedCornerShape(16.dp)
    val edge = Brush.linearGradient(listOf(c.accent.copy(alpha = 0.75f), c.star.copy(alpha = 0.55f), c.hairline, c.star.copy(alpha = 0.35f)))
    Row(
        modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().height(74.dp)
            .softShadow(3.dp, shape).clip(shape).background(c.card).border(1.dp, edge, shape)
            .clickable(onClick = onOpen).padding(start = 11.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (view != null) {
            RewardThumb(app, view.reward, 52.dp)
        } else {
            IconBadge(Icons.Rounded.Campaign, size = 52.dp, iconSize = 24.dp, shape = RoundedCornerShape(12.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(offerLabel(offer), style = MicroLabel, color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                offerHeadline(offer, view), maxLines = 1, overflow = TextOverflow.Ellipsis, color = c.ink,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold),
            )
            val small = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 15.sp)
            when (view?.stage) {
                null, FreebieStage.IDLE -> Text(
                    offer.blurb(language).ifBlank { view?.let { t("todays.idle", "price" to rupees(it.reward.originalPrice)) }.orEmpty() },
                    style = small, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                FreebieStage.LOCKED -> Row(verticalAlignment = Alignment.CenterVertically) {
                    ThresholdBar(view.ratio, 4.dp, Modifier.width(44.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        t("todays.addMore", "amount" to rupees(view.remaining)),
                        style = small.copy(fontWeight = FontWeight.SemiBold), color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                FreebieStage.UNLOCKED -> Text(t("todays.unlocked"), style = small.copy(fontWeight = FontWeight.Bold), color = c.veg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FreebieStage.CLAIMED -> Text(t("todays.added"), style = small.copy(fontWeight = FontWeight.Bold), color = c.veg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (view != null) {
            Spacer(Modifier.width(8.dp))
            SpotlightPill(view.stage) {
                if (view.stage == FreebieStage.UNLOCKED) app.cart.setFreebieClaimed(view.offerId, true) else onOpen()
            }
        }
    }
}

// ---------------------------------------------------------------- Home: details sheet
@Composable
fun TodaysOfferSheet(app: AppModel, offer: TodaysOffer, view: FreebieView?, onDismiss: () -> Unit) {
    val c = colors
    val language = LocalLanguage.current
    val name = view?.reward?.displayName(language).orEmpty()
    val ends = parseTime(offer.endsAt)?.let { clockLabel(it) }
    Sheet(
        onDismiss,
        footer = {
            when (view?.stage) {
                FreebieStage.UNLOCKED -> PrimaryButton(t("todays.claimCta"), { app.cart.setFreebieClaimed(view.offerId, true); onDismiss() }, icon = Icons.Rounded.Redeem)
                FreebieStage.CLAIMED -> PrimaryButton(t("todays.viewCart"), { onDismiss(); app.go(Routes.CHECKOUT) }, icon = Icons.AutoMirrored.Rounded.ArrowForward)
                null -> PrimaryButton(t("common.close"), onDismiss)
                else -> PrimaryButton(t("todays.addItems"), onDismiss, icon = Icons.AutoMirrored.Rounded.ArrowForward)
            }
        },
    ) {
        if (view != null) {
            Box {
                DishImage(app.mediaUrl(view.reward.imageUrl), view.reward.name, Modifier.fillMaxWidth().height(176.dp), shape = RoundedCornerShape(18.dp), scrim = true)
                Row(Modifier.align(Alignment.BottomStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FreePill(large = true)
                    if (ends != null) MicroBadge(t("todays.ends", "time" to ends), Color.White, Color.Black.copy(alpha = 0.45f), Icons.Rounded.Schedule)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(offerLabel(offer), style = MicroLabel, color = c.accent)
            Text(offerHeadline(offer, view), style = MaterialTheme.typography.titleLarge)
            offer.blurb(language).takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.inkMuted) }
        }
        if (view == null) return@Sheet

        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card).border(1.dp, c.hairline, RoundedCornerShape(14.dp)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t("todays.worth"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            Text(rupees(view.reward.originalPrice), style = numeric(14, FontWeight.SemiBold).merge(Strike), color = c.inkMuted)
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = c.inkMuted, modifier = Modifier.padding(horizontal = 6.dp).size(14.dp))
            FreePill(large = true)
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (view.isUnlocked) c.vegTint else c.accentTint).padding(14.dp).animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val message = when (view.stage) {
                FreebieStage.IDLE -> t("todays.sheetIdle", "amount" to rupees(view.minOrder), "item" to name)
                FreebieStage.LOCKED -> t("todays.sheetLocked", "amount" to rupees(view.remaining), "item" to name)
                FreebieStage.UNLOCKED -> t("todays.sheetUnlocked", "item" to name)
                FreebieStage.CLAIMED -> t("todays.sheetClaimed", "item" to name)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (view.isUnlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Redeem, contentDescription = null, tint = if (view.isUnlocked) c.veg else c.accent, modifier = Modifier.size(18.dp))
                Text(message, style = MaterialTheme.typography.labelLarge, color = if (view.isUnlocked) c.veg else c.ink)
            }
            ThresholdBar(view.ratio, 6.dp, Modifier.fillMaxWidth(), color = if (view.isUnlocked) c.veg else c.accent)
            Row {
                Text(rupees(view.subtotal), style = numeric(12, FontWeight.Bold), color = c.ink)
                Spacer(Modifier.weight(1f))
                Text(rupees(view.minOrder), style = numeric(12, FontWeight.Bold), color = c.inkMuted)
            }
        }
    }
}

// ---------------------------------------------------------------- cart bar caption
/** The floating cart bar's freebie nudge; null when there is nothing to say. */
@Composable
fun freebieCaption(view: FreebieView?): String? {
    val v = view ?: return null
    val name = v.reward.displayName(LocalLanguage.current)
    return when (v.stage) {
        FreebieStage.IDLE -> null
        FreebieStage.LOCKED -> t("todays.barLocked", "amount" to rupees(v.remaining), "item" to name)
        FreebieStage.UNLOCKED -> t("todays.barUnlocked", "item" to name)
        FreebieStage.CLAIMED -> t("todays.barClaimed", "item" to name)
    }
}

// ---------------------------------------------------------------- Cart: unlock card
/** The threshold card at the top of the cart: a progress bar until it is earned, then the free dish itself. */
@Composable
fun FreebieUnlockCard(app: AppModel, view: FreebieView) {
    val c = colors
    val language = LocalLanguage.current
    val name = view.reward.displayName(language)
    val unlocked = view.isUnlocked
    val fill = if (unlocked) Brush.horizontalGradient(listOf(c.vegTint, c.card)) else Brush.horizontalGradient(listOf(c.accentTint, c.card))
    val edge = if (unlocked) c.veg.copy(alpha = 0.5f) else c.accent.copy(alpha = 0.28f)
    Column(
        Modifier.fillMaxWidth().softShadow(4.dp, CardShape).clip(CardShape).background(c.card).background(fill)
            .border(1.dp, edge, CardShape).padding(14.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RewardThumb(app, view.reward, 48.dp, showFree = unlocked)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (!unlocked) {
                    Text(
                        t("todays.cartLocked", "amount" to rupees(view.remaining), "item" to name, "price" to rupees(view.reward.originalPrice)),
                        style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(rupees(view.reward.originalPrice), style = numeric(12, FontWeight.SemiBold).merge(Strike), color = c.inkMuted)
                        FreePill(large = true)
                    }
                    Text(
                        t(if (view.stage == FreebieStage.CLAIMED) "todays.cartClaimed" else "todays.cartUnlocked"),
                        style = MaterialTheme.typography.bodySmall, color = c.veg, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (unlocked) {
                Spacer(Modifier.width(8.dp))
                ClaimToggle(view.stage == FreebieStage.CLAIMED) { claim ->
                    app.cart.setFreebieClaimed(view.offerId, claim)
                    if (!claim) app.deps.notice.value = tr(language, "todays.removed")
                }
            }
        }
        if (!unlocked) {
            ThresholdBar(view.ratio, 6.dp, Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${rupees(view.subtotal)} / ${rupees(view.minOrder)}", style = numeric(12, FontWeight.Bold), color = c.inkMuted)
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.clip(PillShape).clickable(role = Role.Button) { app.go(Routes.HOME) }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(t("todays.cartAddMore"), style = MaterialTheme.typography.labelLarge, color = c.accent)
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

/** "Claim Free" (ember) ⇄ "Added ✓" (emerald); tapping Added gives the freebie back. */
@Composable
private fun ClaimToggle(claimed: Boolean, onChange: (Boolean) -> Unit) {
    val c = colors
    val label = t(if (claimed) "todays.addedPill" else "todays.cartClaim")
    val remove = t("todays.cartRemove")
    Box(
        Modifier.height(34.dp)
            .then(if (!claimed) Modifier.shadow(8.dp, PillShape, ambientColor = c.accent, spotColor = c.accent) else Modifier)
            .clip(PillShape)
            .then(if (claimed) Modifier.background(c.vegTint).border(1.dp, c.veg.copy(alpha = 0.45f), PillShape) else Modifier.background(c.accentGradient))
            .clickable(role = Role.Switch) { onChange(!claimed) }
            .semantics { contentDescription = if (claimed) "$label · $remove" else label }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = if (claimed) c.veg else c.onAccent, maxLines = 1)
    }
}

// ---------------------------------------------------------------- bill & tracker rows
/** "Mint Lemonade  [FREE OFFER]   ~₹99~ ₹0". */
@Composable
fun FreebieLineRow(name: String, quantity: Int, originalPrice: Double?) {
    val c = colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (quantity > 1) "$quantity × $name" else name, style = MaterialTheme.typography.bodyMedium, color = c.inkMuted,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            MicroBadge(t("todays.freeOffer"), c.veg, c.vegTint)
        }
        Spacer(Modifier.width(8.dp))
        if (originalPrice != null && originalPrice > 0) {
            Text(rupees(originalPrice * quantity), style = numeric(12, FontWeight.Medium).merge(Strike), color = c.inkMuted)
            Spacer(Modifier.width(6.dp))
        }
        Text(rupees(0.0), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = c.veg)
    }
}

@Composable
fun FreebieBillRow(freebie: AppliedFreebie) {
    val language = LocalLanguage.current
    val name = if (language == "ta" && !freebie.nameTa.isNullOrBlank()) freebie.nameTa else freebie.name
    FreebieLineRow(name, freebie.quantity, freebie.originalPrice)
}
