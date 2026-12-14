package com.sandos.app.ui.features

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Quote
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.features.UpsellGapPlan
import com.sandos.app.domain.features.compareDirectVsAggregator
import com.sandos.app.domain.features.formatComparisonShareText
import com.sandos.app.domain.rupees
import com.sandos.app.domain.unitPrice
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.components.DashedDivider
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.KeyValue
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.screens.displayName
import com.sandos.app.ui.shareText
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t

/** #7 Exact-Gap Micro-Upsell Drawer inside Cart / Checkout. */
@Composable
fun ExactGapUpsellCard(
    app: AppModel,
    plan: UpsellGapPlan,
    onOpenDish: ((MenuItem) -> Unit)? = null,
) {
    if (plan.suggestions.isEmpty()) return
    val c = colors
    val headline = if (plan.targetType == "FREEBIE") {
        t("upsell.freebieTitle", "amount" to rupees(plan.gapAmount))
    } else {
        t("upsell.deliveryTitle", "amount" to rupees(plan.gapAmount))
    }
    SandosCard(color = c.accentTint.copy(alpha = 0.6f), border = c.accent.copy(alpha = 0.28f), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconBadge(Icons.Rounded.AutoAwesome, tint = c.accent, background = c.card, size = 30.dp, iconSize = 16.dp)
            Text(headline, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.accent, modifier = Modifier.weight(1f))
        }
        LazyRow(contentPadding = PaddingValues(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(plan.suggestions, key = { "upsell-${it.id}" }) { item ->
                val price = effectivePrice(item)
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(c.card).border(1.dp, c.hairline, RoundedCornerShape(12.dp))
                        .clickable {
                            if (item.modifierGroups.isNotEmpty() && onOpenDish != null) {
                                onOpenDish(item)
                            } else {
                                app.addToCart(
                                    CartLine(
                                        menuItemId = item.id,
                                        name = item.name,
                                        isVeg = item.isVeg,
                                        unitPrice = unitPrice(item, emptyList()),
                                    ),
                                )
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VegMark(item.isVeg, 12.dp)
                    Text(displayName(item), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.clip(PillShape).background(c.accentTint).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text(t("upsell.addChip", "price" to rupees(price)), style = numeric(11, FontWeight.Bold), color = c.accent)
                    }
                }
            }
        }
    }
}

/** #8 Interactive "Direct vs. Aggregator" Receipt Comparator in Checkout. */
@Composable
fun DirectVsAggregatorCard(quote: Quote?, fallbackSubtotal: Double) {
    val c = colors
    val context = LocalContext.current
    val language = LocalLanguage.current
    var expanded by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "cmpTurn")
    val cmp = remember(quote, fallbackSubtotal) { compareDirectVsAggregator(quote, fallbackSubtotal) }

    SandosCard(color = c.vegTint.copy(alpha = 0.5f), border = c.veg.copy(alpha = 0.3f), padding = 14.dp) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBadge(Icons.Rounded.Savings, tint = c.veg, background = c.card, size = 34.dp, iconSize = 18.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(t("compare.title"), style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(rupees(cmp.directTotal), style = numeric(14, FontWeight.ExtraBold), color = c.veg)
                    Text(rupees(cmp.aggregatorTotal), style = numeric(12, FontWeight.Medium), color = c.inkMuted, textDecoration = TextDecoration.LineThrough)
                    MicroBadge(t("compare.saveBadge", "amount" to rupees(cmp.totalSaved)), c.veg, c.card)
                }
            }
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = c.inkMuted, modifier = Modifier.rotate(turn))
        }
        AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DashedDivider()
                KeyValue(t("compare.direct"), rupees(cmp.directTotal), c.veg)
                KeyValue(t("compare.aggregator"), rupees(cmp.aggregatorTotal), muted = true)
                KeyValue(t("compare.markup"), "+${rupees(cmp.menuMarkupSaved)}", muted = true)
                KeyValue(t("compare.platform"), "+${rupees(cmp.platformFeeSaved)}", muted = true)
                KeyValue(t("compare.delivery"), "+${rupees(cmp.deliveryMarkupSaved)}", muted = true)
                Spacer(Modifier.height(4.dp))
                SecondaryButton(
                    t("compare.share"),
                    { context.shareText(formatComparisonShareText(language, cmp)) },
                    Modifier.fillMaxWidth(),
                    icon = Icons.Rounded.Share,
                )
            }
        }
    }
}
