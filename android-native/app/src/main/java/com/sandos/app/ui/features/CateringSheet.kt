package com.sandos.app.ui.features

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sandos.app.data.features.CateringLine
import com.sandos.app.data.features.CateringQuoteBody
import com.sandos.app.data.features.CateringRequestBody
import com.sandos.app.domain.rupees
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.screens.displayName
import com.sandos.app.i18n.tr
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CATERING_SLOTS = listOf("BREAKFAST", "LUNCH", "HIGH_TEA", "DINNER")
private val DAY_FMT = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

/** Compact entry point (Home and Group order) that opens the bulk catering sheet. */
@Composable
fun CateringEntryCard(app: AppModel, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val c = colors
    SandosCard(modifier, onClick = { open = true }, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.Groups, tint = c.accent, background = c.accentTint, size = 34.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(t("catering.open"), style = MaterialTheme.typography.titleSmall)
                Text(t("catering.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
    }
    if (open) CateringSheet(app) { open = false }
}

@Composable
fun CateringSheet(app: AppModel, onDismiss: () -> Unit) {
    val c = colors
    val language = LocalLanguage.current
    val v45 by app.v45.state.collectAsState()
    val menu by app.menu.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    LaunchedEffect(signedIn) { if (signedIn) app.v45.loadCatering() }
    val storeCode = menu.catalog?.store?.code ?: app.prefs.value.storeCode.orEmpty()
    val dishes = remember(menu.catalog) { menu.catalog?.items.orEmpty().filter { it.isAvailable }.take(40) }
    val qty = remember { mutableStateMapOf<Int, Int>() }
    val tomorrow = remember { LocalDate.now(com.sandos.app.domain.IST).plusDays(1) }
    var headcount by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(tomorrow.toString()) }
    var slot by remember { mutableStateOf("LUNCH") }
    var company by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var receipt by remember { mutableStateOf<String?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    val count = headcount.toIntOrNull() ?: 0
    val lines = qty.filterValues { it > 0 }.map { CateringLine(it.key, it.value) }
    val eventDate = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
    val dateOk = eventDate != null && !eventDate.isBefore(tomorrow) && !eventDate.isAfter(LocalDate.now(com.sandos.app.domain.IST).plusDays(90))
    val minMsg = t("catering.minHeadcount")
    val pickMsg = t("catering.pickDish")
    val dateMsg = t("catering.eventDate")
    val maxMsg = t("catering.maxHeadcount")
    val dishesMsg = t("catering.maxDishes")

    Sheet(onDismiss, footer = {
        PrimaryButton(
            t("catering.submit"),
            enabled = "cateringSend" !in v45.busy && storeCode.isNotBlank(),
            onClick = {
                localError = when {
                    count < 10 -> minMsg
                    count > 1000 -> maxMsg
                    lines.isEmpty() -> pickMsg
                    lines.size > 20 -> dishesMsg
                    !dateOk -> dateMsg
                    else -> null
                }
                if (localError == null && eventDate != null) {
                    app.v45.clearError("cateringSend")
                    app.v45.requestCatering(
                        CateringRequestBody(
                            storeCode = storeCode, headcount = count, items = lines,
                            eventDate = eventDate.toString(), eventSlot = slot,
                            companyName = company.trim(), gstin = gstin.trim().ifEmpty { null }, note = note.trim(),
                        ),
                    ) { resp, res ->
                        if (res.ok && resp != null) {
                            receipt = tr(language, "catering.submitted", "id" to resp.id, "status" to tr(language, "catering.status.${resp.status}"))
                            qty.clear()
                        }
                    }
                }
            },
        )
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.Groups, tint = c.accent, background = c.accentTint)
            Column(Modifier.weight(1f)) {
                Text(t("catering.title"), style = MaterialTheme.typography.titleLarge)
                Text(t("catering.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
        receipt?.let {
            Text(
                it, style = MaterialTheme.typography.titleSmall, color = c.veg,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.vegTint).padding(12.dp),
            )
        }
        Field(headcount, { headcount = it.filter(Char::isDigit).take(4); localError = null }, t("catering.headcount"),
            Modifier.testTag("catering-headcount"), keyboard = KeyboardType.Number)
        SectionTitle(t("catering.items"))
        dishes.forEach { item ->
            val q = qty[item.id] ?: 0
            val name = displayName(item)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VegMark(item.isVeg, 12.dp)
                Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
                // Icon-only steppers carry a spoken label and a test tag (they were silent to TalkBack).
                TextAction("", { if (q > 0) qty[item.id] = q - 1 },
                    Modifier.testTag("catering-minus-${item.id}").semantics { contentDescription = "− $name" }, icon = Icons.Rounded.Remove)
                Text("$q", style = numeric(14, FontWeight.Bold), color = if (q > 0) c.accent else c.inkMuted, modifier = Modifier.testTag("catering-qty-${item.id}"))
                TextAction("", { qty[item.id] = (q + 1).coerceAtMost(500); localError = null },
                    Modifier.testTag("catering-plus-${item.id}").semantics { contentDescription = "+ $name" }, icon = Icons.Rounded.Add)
            }
        }
        SecondaryButton(
            t("catering.getQuote"),
            {
                localError = when {
                    count < 10 -> minMsg
                    count > 1000 -> maxMsg
                    lines.isEmpty() -> pickMsg
                    lines.size > 20 -> dishesMsg
                    else -> null
                }
                if (localError == null) {
                    app.v45.clearError("cateringQuote")
                    app.v45.quoteCatering(CateringQuoteBody(storeCode, count, lines))
                }
            },
            Modifier.fillMaxWidth(),
            enabled = "cateringQuote" !in v45.busy && storeCode.isNotBlank(),
        )
        v45.cateringQuote?.let { q ->
            SandosCard(color = c.accentTint, padding = 12.dp) {
                q.items.forEach { l ->
                    Row(Modifier.fillMaxWidth()) {
                        Text("${l.quantity} × ${l.name}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text(rupees(l.lineTotal), style = numeric(12, FontWeight.SemiBold))
                    }
                }
                QuoteRow(t("catering.subtotal"), rupees(q.subtotal))
                Text(
                    t("catering.discount", "percent" to q.discountPercent, "amount" to rupees(q.discountAmount)),
                    style = MaterialTheme.typography.labelLarge, color = c.veg,
                )
                QuoteRow(t("catering.gst"), rupees(q.gstAmount))
                QuoteRow(t("catering.total"), rupees(q.estimatedTotal), strong = true)
            }
        }
        Text(t("catering.eventDate"), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1L, 3L, 7L, 14L, 30L).forEach { d ->
                val day = LocalDate.now(com.sandos.app.domain.IST).plusDays(d)
                Chip(day.format(DAY_FMT), dateText == day.toString(), { dateText = day.toString() })
            }
        }
        Field(dateText, { dateText = it.take(10) }, t("catering.eventDate"), keyboard = KeyboardType.Number)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CATERING_SLOTS.forEach { s -> Chip(t("catering.slot.$s"), slot == s, { slot = s }) }
        }
        Field(company, { company = it.take(120) }, t("catering.company"))
        Field(gstin, { gstin = it.uppercase().take(15) }, t("catering.gstin"))
        // sandos-backend CateringRequestIn: note ≤ 300, company_name ≤ 160, gstin ≤ 20 (a longer note was a 422).
        Field(note, { note = it.take(300) }, t("catering.note"), singleLine = false)
        (localError ?: v45.errors["cateringQuote"] ?: v45.errors["cateringSend"])?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg)
        }
        if (v45.catering.isNotEmpty()) {
            SectionTitle(t("catering.myRequests"))
            v45.catering.take(10).forEach { r ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.cardSunken).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(t("catering.submitted", "id" to r.id, "status" to t("catering.status.${r.status}")), style = MaterialTheme.typography.labelLarge)
                        Text("${r.eventDate.take(10)} · ${t("catering.slot.${r.eventSlot}")} · ${r.headcount}", style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                    Text(rupees(r.estimatedTotal), style = numeric(13, FontWeight.ExtraBold), color = c.accent)
                }
            }
        }
    }
}

@Composable
private fun QuoteRow(label: String, value: String, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = numeric(if (strong) 16 else 13, if (strong) FontWeight.ExtraBold else FontWeight.SemiBold))
    }
}
