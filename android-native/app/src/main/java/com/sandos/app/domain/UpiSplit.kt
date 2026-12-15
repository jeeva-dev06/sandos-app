package com.sandos.app.domain

import com.sandos.app.BrandConfig
import com.sandos.app.data.GroupCart
import com.sandos.app.data.GroupSplit
import com.sandos.app.data.SplitLine
import com.sandos.app.data.SplitPart
import com.sandos.app.data.SplitShare
import com.sandos.app.i18n.tr
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URLEncoder

private val VPA = Regex("^[a-zA-Z0-9.\\-_]{2,256}@[a-zA-Z][a-zA-Z0-9]{1,64}$")
private const val UPI_PREFIX = "upi://pay?"
private const val NOTE_MAX = 50

/** URL-encodes a query value; spaces become %20 (never '+'). */
private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

/** The amount with exactly two decimals and a '.' separator, whatever the device locale. */
private fun plainAmount(amount: Double): String = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).toPlainString()

/** `upi://pay?...` for one payment, or null when the VPA is malformed or the amount is not positive. */
fun upiUri(vpa: String, payeeName: String, amount: Double, note: String): String? {
    val address = vpa.trim()
    if (!VPA.matches(address) || !amount.isFinite() || amount <= 0 || plainAmount(amount) == "0.00") return null
    val cut = note.trim().let { if (it.length <= NOTE_MAX) it else it.substring(0, NOTE_MAX).trimEnd().dropLastWhile { c -> Character.isHighSurrogate(c) } }
    return UPI_PREFIX + "pa=" + enc(address) + "&pn=" + enc(payeeName.trim()) + "&am=" + plainAmount(amount) + "&cu=INR&tn=" + enc(cut)
}

/** The host never pays themselves. Prefers the server's link when it is a real UPI pay link, else builds one from the payee VPA. */
fun payLinkFor(share: SplitPart, split: GroupSplit): String? {
    if (share.isHost) return null
    share.upiDeepLink?.trim()?.takeIf { it.startsWith(UPI_PREFIX) }?.let { return it }
    val vpa = split.payeeVpa ?: return null
    val ref = split.tokenNumber?.let { "${BrandConfig.BRAND_NAME} #$it" } ?: "${BrandConfig.BRAND_NAME} bill"
    return upiUri(vpa, split.payeeName.ifBlank { BrandConfig.BRAND_NAME }, share.total, ref)
}

/** Whether the shares add up to the grand total to the paisa. */
fun sharesReconcile(split: GroupSplit): Boolean =
    Math.round(split.shares.sumOf { it.total } * 100) == Math.round(split.grandTotal * 100)

/** The text shared on WhatsApp: the server's own per-person text when present, otherwise a formatted summary. */
fun shareMessage(split: GroupSplit, language: String): String {
    val header = tr(language, "split.msg.header", "token" to (split.tokenNumber ?: split.code.orEmpty()), "total" to rupees(split.grandTotal)).trim()
    val body = split.shares.joinToString("\n\n") { share ->
        share.whatsappText.trim().ifEmpty {
            val line = "${share.participantName} — ${rupees(share.total)}"
            val link = payLinkFor(share, split)
            if (link != null) line + "\n" + link else line
        }
    }
    return if (body.isEmpty()) header else header + "\n\n" + body
}

/** Whether the order for this bill split has actually been paid (`is_paid` or `payment_status == "PAID"`). */
fun isHostBillPaid(split: GroupSplit): Boolean =
    split.isPaid || split.paymentStatus.equals("PAID", ignoreCase = true)

/** String key for the host share's payment status label: paid vs pay-on-delivery vs general unpaid. */
fun hostStatusKey(split: GroupSplit, paymentMethod: String? = null): String = when {
    isHostBillPaid(split) -> "split.hostPaid"
    paymentMethod.equals("COD", ignoreCase = true) -> "split.hostPayOnDelivery"
    else -> "split.hostUnpaid"
}

/** Localised host share payment label (`Paid the bill` / `To pay on delivery` / `Bill unpaid`). */
fun hostStatusLabel(split: GroupSplit, language: String, paymentMethod: String? = null): String =
    tr(language, hostStatusKey(split, paymentMethod))

/** Builds a split from the v4.2 group cart and its split summary (no tax/fee breakdown, no payee). */
fun fromLegacy(cart: GroupCart, splitSummary: List<SplitShare>): GroupSplit {
    val itemsByName = cart.participants.associateBy { it.participantName }
    val shares = splitSummary.map { s ->
        SplitPart(
            participantName = s.participantName,
            items = itemsByName[s.participantName]?.items.orEmpty().map { SplitLine(it.name.orEmpty(), it.quantity, it.lineTotal) },
            itemsTotal = s.itemsTotal,
            feeShare = s.shareOfFeesAndTax,
            total = s.totalOwed,
        )
    }
    return GroupSplit(
        code = cart.code,
        orderId = cart.orderId,
        grandTotal = money(shares.sumOf { it.total }),
        shares = shares,
    )
}
