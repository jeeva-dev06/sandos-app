package com.sandos.app

import com.sandos.app.data.GroupCart
import com.sandos.app.data.GroupLine
import com.sandos.app.data.GroupParticipant
import com.sandos.app.data.GroupSplit
import com.sandos.app.data.SandosJson
import com.sandos.app.data.SplitLine
import com.sandos.app.data.SplitPart
import com.sandos.app.data.SplitShare
import com.sandos.app.domain.FreebieStage
import com.sandos.app.domain.fromLegacy
import com.sandos.app.domain.hostStatusLabel
import com.sandos.app.domain.isHostBillPaid
import com.sandos.app.domain.payLinkFor
import com.sandos.app.domain.shareMessage
import com.sandos.app.domain.sharesReconcile
import com.sandos.app.domain.upiUri
import com.sandos.app.ui.components.shouldCelebrate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupUpiSplitTest {
    private fun part(name: String, total: Double, host: Boolean = false, link: String? = null, text: String = "") =
        SplitPart(participantName = name, isHost = host, items = listOf(SplitLine("Parotta", 1, total)), itemsTotal = total, total = total, upiDeepLink = link, whatsappText = text)

    private fun split(vararg shares: SplitPart, vpa: String? = "sandos@okaxis", grand: Double = shares.sumOf { it.total }) =
        GroupSplit(code = "G1", tokenNumber = "A12", grandTotal = grand, payeeVpa = vpa, payeeName = "Sandos Foods", shares = shares.toList())

    @Test fun uriHasAllParts() {
        val uri = upiUri("sandos@okaxis", "Sandos", 250.5, "Bill")
        assertEquals("upi://pay?pa=sandos%40okaxis&pn=Sandos&am=250.50&cu=INR&tn=Bill", uri)
    }

    @Test fun uriEncodesSpacesAmpersandAndTamil() {
        val uri = upiUri("a.b@upi", "Sandos & Sons", 10.0, "காம்போ பில்")!!
        assertTrue(uri.contains("pn=Sandos%20%26%20Sons"))
        assertFalse(uri.contains("+"))
        assertTrue(uri.contains("tn=%E0%AE"))
        assertTrue(uri.contains("%20"))
    }

    @Test fun amountIsTwoDecimalsUnderGermanLocale() {
        val saved = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            assertTrue(upiUri("a.b@upi", "S", 1234.5, "n")!!.contains("&am=1234.50&"))
            assertTrue(upiUri("a.b@upi", "S", 7.0, "n")!!.contains("&am=7.00&cu=INR"))
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test fun invalidVpaAndAmountsAreRejected() {
        assertNull(upiUri("not a vpa", "S", 10.0, "n"))
        assertNull(upiUri("nohandle", "S", 10.0, "n"))
        assertNull(upiUri("a@1bad", "S", 10.0, "n"))
        assertNull(upiUri("", "S", 10.0, "n"))
        assertNull(upiUri("a.b@upi", "S", 0.0, "n"))
        assertNull(upiUri("a.b@upi", "S", -5.0, "n"))
        assertNull(upiUri("a.b@upi", "S", 0.004, "n"))
        assertNull(upiUri("a.b@upi", "S", Double.NaN, "n"))
    }

    @Test fun noteIsCappedAtFiftyCharacters() {
        val uri = upiUri("a.b@upi", "S", 10.0, "x".repeat(80))!!
        assertEquals(50, uri.substringAfter("tn=").length)
    }

    @Test fun serverLinkPreferredOnlyWhenUpiPay() {
        val good = "upi://pay?pa=x@okaxis&am=10.00&cu=INR"
        val s1 = split(part("Host", 50.0, host = true), part("Ravi", 100.0, link = good))
        assertEquals(good, payLinkFor(s1.shares[1], s1))
        val s2 = split(part("Ravi", 100.0, link = "https://evil.example/pay"))
        val built = payLinkFor(s2.shares[0], s2)!!
        assertTrue(built.startsWith("upi://pay?pa=sandos%40okaxis"))
        assertTrue(built.contains("am=100.00"))
    }

    @Test fun hostHasNoLinkAndMissingVpaFallsBackToNull() {
        val s = split(part("Host", 50.0, host = true, link = "upi://pay?pa=x@y"), part("Ravi", 100.0), vpa = null)
        assertNull(payLinkFor(s.shares[0], s))
        assertNull(payLinkFor(s.shares[1], s))
    }

    @Test fun shareMessageUsesServerTextWhenGiven() {
        val s = split(part("Ravi", 100.0, text = "Ravi owes Rs 100"), part("Mala", 60.0))
        val msg = shareMessage(s, "en")
        assertTrue(msg.contains("Ravi owes Rs 100"))
        assertTrue(msg.contains("A12"))
        assertTrue(msg.contains("Mala — ₹60"))
        assertTrue(msg.contains("upi://pay?pa=sandos%40okaxis"))
    }

    @Test fun shareMessageFallbackListsEveryoneAndTotal() {
        val s = split(part("Host", 40.0, host = true), part("Ravi", 100.0), part("Mala", 60.0))
        val msg = shareMessage(s, "en")
        assertTrue(msg.contains("₹200"))
        listOf("Host — ₹40", "Ravi — ₹100", "Mala — ₹60").forEach { assertTrue(it, msg.contains(it)) }
    }

    @Test fun legacyMapping() {
        val cart = GroupCart(
            code = "ABC", orderId = 9,
            participants = listOf(GroupParticipant("Ravi", 80.0, items = listOf(GroupLine(1, 5, "Parotta", 2, lineTotal = 80.0)))),
        )
        val split = fromLegacy(cart, listOf(SplitShare("Ravi", 80.0, 10.0, 90.0), SplitShare("Mala", 50.0, 6.0, 56.0)))
        assertEquals("ABC", split.code)
        assertEquals(9, split.orderId)
        assertEquals(146.0, split.grandTotal, 0.0)
        assertEquals(2, split.shares.size)
        assertEquals(10.0, split.shares[0].feeShare, 0.0)
        assertEquals("Parotta", split.shares[0].items.single().name)
        assertNull(payLinkFor(split.shares[0], split))
        assertTrue(sharesReconcile(split))
    }

    @Test fun reconciliationToThePaisa() {
        assertTrue(sharesReconcile(split(part("A", 33.33), part("B", 33.33), part("C", 33.34), grand = 100.0)))
        assertFalse(sharesReconcile(split(part("A", 33.33), part("B", 33.33), grand = 100.0)))
        assertNotNull(split())
    }

    @Test fun celebrateOnlyWhenFreebieJustEarned() {
        assertTrue(shouldCelebrate(FreebieStage.LOCKED, FreebieStage.UNLOCKED))
        assertTrue(shouldCelebrate(FreebieStage.LOCKED, FreebieStage.CLAIMED))
        assertFalse(shouldCelebrate(null, FreebieStage.UNLOCKED))
        assertFalse(shouldCelebrate(null, FreebieStage.CLAIMED))
        assertFalse(shouldCelebrate(FreebieStage.CLAIMED, FreebieStage.UNLOCKED))
        assertFalse(shouldCelebrate(FreebieStage.UNLOCKED, FreebieStage.CLAIMED))
        assertFalse(shouldCelebrate(FreebieStage.IDLE, FreebieStage.UNLOCKED))
        assertFalse(shouldCelebrate(FreebieStage.LOCKED, FreebieStage.LOCKED))
    }

    @Test fun groupSplitParsesBackendPaymentStateFields() {
        val unpaid = SandosJson.decodeFromString(
            GroupSplit.serializer(),
            """{"code":"SND-ABC123","order_id":9,"grand_total":240.0,"payee_name":"Sandos","is_paid":false,"payment_status":"UNPAID","shares":[]}""",
        )
        assertFalse(unpaid.isPaid)
        assertEquals("UNPAID", unpaid.paymentStatus)
        assertFalse(isHostBillPaid(unpaid))

        val paid = SandosJson.decodeFromString(
            GroupSplit.serializer(),
            """{"code":"SND-ABC123","order_id":9,"grand_total":240.0,"payee_name":"Sandos","is_paid":true,"payment_status":"PAID","shares":[]}""",
        )
        assertTrue(paid.isPaid)
        assertEquals("PAID", paid.paymentStatus)
        assertTrue(isHostBillPaid(paid))

        val legacyOmitted = SandosJson.decodeFromString(
            GroupSplit.serializer(),
            """{"code":"SND-ABC123","grand_total":240.0,"payee_name":"Sandos","shares":[]}""",
        )
        assertFalse(legacyOmitted.isPaid)
        assertEquals("UNPAID", legacyOmitted.paymentStatus)
        assertFalse(isHostBillPaid(legacyOmitted))
    }

    @Test fun hostStatusLabelReflectsPaidVsUnpaidInEnglishAndTamil() {
        val paidSplit = GroupSplit(isPaid = true, paymentStatus = "PAID")
        assertEquals("Paid the bill", hostStatusLabel(paidSplit, "en", "ONLINE_UPI"))
        assertEquals("பில் செலுத்தியவர்", hostStatusLabel(paidSplit, "ta", "ONLINE_UPI"))
        assertEquals("Paid the bill", hostStatusLabel(paidSplit, "en", "COD"))
        assertEquals("பில் செலுத்தியவர்", hostStatusLabel(paidSplit, "ta", "COD"))

        val unpaidSplit = GroupSplit(isPaid = false, paymentStatus = "UNPAID")
        assertEquals("To pay on delivery", hostStatusLabel(unpaidSplit, "en", "COD"))
        assertEquals("டெலிவரியில் செலுத்த வேண்டும்", hostStatusLabel(unpaidSplit, "ta", "COD"))
        assertEquals("Bill unpaid", hostStatusLabel(unpaidSplit, "en", "PAY_AT_PICKUP"))
        assertEquals("பில் செலுத்தப்படவில்லை", hostStatusLabel(unpaidSplit, "ta", "PAY_AT_PICKUP"))
        assertEquals("Bill unpaid", hostStatusLabel(unpaidSplit, "en", null))
        assertEquals("பில் செலுத்தப்படவில்லை", hostStatusLabel(unpaidSplit, "ta", null))
    }
}
