package com.sandos.app

import com.sandos.app.data.Me
import com.sandos.app.data.MeUpdate
import com.sandos.app.data.SandosJson
import com.sandos.app.data.features.BoxQrClaimBody
import com.sandos.app.data.features.BoxQrClaimResponse
import com.sandos.app.data.features.CateringLine
import com.sandos.app.data.features.CateringQuoteBody
import com.sandos.app.data.features.CateringQuoteResponse
import com.sandos.app.data.features.CateringRequestBody
import com.sandos.app.data.features.CateringRequestResponse
import com.sandos.app.data.features.CouponDto
import com.sandos.app.data.features.DineInTab
import com.sandos.app.data.features.HygieneProofResponse
import com.sandos.app.data.features.LunchDayBody
import com.sandos.app.data.features.LunchPlanResponse
import com.sandos.app.data.features.LunchSubscriptionBody
import com.sandos.app.data.features.LunchSubscriptionResponse
import com.sandos.app.data.features.LunchSwapBody
import com.sandos.app.data.features.MicroIssueBody
import com.sandos.app.data.features.MicroIssueResponse
import com.sandos.app.data.features.RewardsHubResponse
import com.sandos.app.data.features.RiderTipBody
import com.sandos.app.data.features.RiderTipResponse
import com.sandos.app.data.features.ScratchResultResponse
import com.sandos.app.data.features.SettleTabResponse
import com.sandos.app.data.features.SettlementBody
import com.sandos.app.data.features.SettlementResponse
import com.sandos.app.data.features.StampCardResponse
import com.sandos.app.data.features.StampClaimResponse
import com.sandos.app.data.features.StoreLiveResponse
import com.sandos.app.data.features.TabOpenBody
import com.sandos.app.data.features.TabRoundBody
import com.sandos.app.data.features.TableQrResponse
import com.sandos.app.data.features.TasteLabPoll
import com.sandos.app.data.features.TasteLabVoteBody
import com.sandos.app.data.features.TasteLabVoteResponse
import com.sandos.app.data.features.VoucherDto
import com.sandos.app.data.features.VoucherPurchaseBody
import com.sandos.app.data.features.VoucherPurchaseResponse
import com.sandos.app.data.features.VoucherRedeemBody
import com.sandos.app.data.features.VoucherRedeemResponse
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every v4.5 DTO decodes the JSON schemas/v45.py emits, and every request body is encoded with the backend's snake_case names. */
class V45ParsingTest {
    private fun <T> decode(serializer: KSerializer<T>, json: String): T = SandosJson.decodeFromString(serializer, json)

    private fun <T> assertWire(serializer: KSerializer<T>, value: T, expected: String) =
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(SandosJson.encodeToString(serializer, value)))

    // ---------------------------------------------------------------- responses
    @Test fun rewardsShapes() {
        val scratch = decode(ScratchResultResponse.serializer(), """{"title":"Free dip","title_ta":"இலவச டிப்","code":"SCR-1","expires_days":7}""")
        assertEquals("இலவச டிப்", scratch.titleTa)
        assertEquals(7, scratch.expiresDays)

        val stamps = decode(StampCardResponse.serializer(), """{"stamps":4,"target":6,"redeemed_count":2}""")
        assertEquals(Triple(4, 6, 2), Triple(stamps.stamps, stamps.target, stamps.redeemedCount))

        val claim = decode(StampClaimResponse.serializer(), """{"claimed":true,"voucher_code":"STAMP-9"}""")
        assertTrue(claim.claimed)
        assertEquals("STAMP-9", claim.voucherCode)

        val box = decode(BoxQrClaimResponse.serializer(), """{"credited":true,"bonus_amount":75,"code":"SANDOS-DIRECT-75","message":"ok"}""")
        assertEquals(75.0, box.bonusAmount, 0.0)
        assertEquals("SANDOS-DIRECT-75", box.code)

        val table = decode(TableQrResponse.serializer(), """{"store_code":"ANNA","store_name":"Sandos Anna Nagar","table_number":"T7"}""")
        assertEquals("Sandos Anna Nagar", table.storeName)
        assertEquals("T7", table.tableNumber)
    }

    @Test fun couponAndHubShapes() {
        val hub = decode(
            RewardsHubResponse.serializer(),
            """{"stamps":{"stamps":2,"target":6,"redeemed_count":0},"coupons":[{"code":"BDAY-1","source":"BIRTHDAY","title":"Treat","title_ta":"ட்ரீட்",
            "amount":100.0,"min_order_amount":199.5,"expires_at":"2026-12-30T18:29:59+05:30","status":"USED"}],
            "eco_orders_count":4,"eco_orders_to_next":1,"eco_bonus_points":50,"birthday_claimable":true}""",
        )
        assertEquals(6, hub.stamps.target)
        val coupon: CouponDto = hub.coupons.single()
        assertEquals("USED", coupon.status)
        assertEquals(199.5, coupon.minOrderAmount, 0.0)
        assertEquals("2026-12-30T18:29:59+05:30", coupon.expiresAt)
        assertEquals(Triple(4, 1, 50), Triple(hub.ecoOrdersCount, hub.ecoOrdersToNext, hub.ecoBonusPoints))
        assertTrue(hub.birthdayClaimable)
    }

    @Test fun voucherShapes() {
        val bought = decode(VoucherPurchaseResponse.serializer(), """{"code":"GIFT-1","amount":250,"share_text":"Hi","share_text_ta":"வணக்கம்","expires_at":"2027-03-01T00:00:00Z"}""")
        assertEquals(250.0, bought.amount, 0.0)
        assertEquals("வணக்கம்", bought.shareTextTa)
        val redeemed = decode(VoucherRedeemResponse.serializer(), """{"redeemed":true,"amount":250.0,"wallet_balance":1250.5}""")
        assertEquals(1250.5, redeemed.walletBalance, 0.0)
        val list = decode(
            ListSerializer(VoucherDto.serializer()),
            """[{"code":"G1","amount":500.0,"recipient_name":"Priya","message":"","status":"REDEEMED","expires_at":"2027-03-01T00:00:00Z",
            "redeemed_at":"2026-12-13T09:00:00Z","created_at":"2026-12-12T09:00:00Z"},
            {"code":"G2","amount":250.0,"recipient_name":"","message":"","status":"ACTIVE","expires_at":"2027-03-01T00:00:00Z","redeemed_at":null,
            "created_at":"2026-12-12T09:00:00Z"}]""",
        )
        assertEquals("2026-12-13T09:00:00Z", list[0].redeemedAt)
        assertNull(list[1].redeemedAt)
    }

    @Test fun orderShapes() {
        val tip = decode(RiderTipResponse.serializer(), """{"tipped":true,"order_id":5,"amount":20,"rider_name":"Murugan","wallet_balance":480.0}""")
        assertEquals(Triple(5, 20.0, 480.0), Triple(tip.orderId, tip.amount, tip.walletBalance))
        assertEquals("Murugan", tip.riderName)

        val micro = decode(MicroIssueResponse.serializer(), """{"credited":false,"amount":0,"ticket_id":13,"wallet_balance":500,"message":"review"}""")
        assertFalse(micro.credited)
        assertEquals(13, micro.ticketId)

        val settlement = decode(
            SettlementResponse.serializer(),
            """{"order_id":5,"grand_total":300,"collected":150,"pending":150,"participants":[
            {"participant_name":"Host","is_host":true,"total":150,"paid":true,"marked_paid_at":"2026-12-12T10:00:00Z"},
            {"participant_name":"Ravi","is_host":false,"total":150,"paid":false,"marked_paid_at":null}]}""",
        )
        assertEquals(150.0, settlement.pending, 0.0)
        assertTrue(settlement.participants[0].isHost && settlement.participants[0].paid)
        assertNull(settlement.participants[1].markedPaidAt)

        val settled = decode(SettleTabResponse.serializer(), """{"settled":true,"order_id":81,"message":"Bill requested"}""")
        assertTrue(settled.settled)
        assertEquals(81, settled.orderId)
    }

    @Test fun dineInTabShape() {
        val tab = decode(
            DineInTab.serializer(),
            """{"id":4,"store_code":"ANNA","table_number":"T7","status":"SETTLED","rounds":[{"round_no":1,"order_id":81,"token_number":"A1",
            "grand_total":105.25,"payment_status":"PAID"}],"taxable_amount":200,"cgst":5,"sgst":5,"grand_total":210,"amount_due":0,
            "settled_at":"2026-12-13T12:00:00+05:30"}""",
        )
        assertEquals("SETTLED", tab.status)
        assertEquals("A1", tab.rounds.single().tokenNumber)
        assertEquals(105.25, tab.rounds.single().grandTotal, 0.0)
        assertEquals(0.0, tab.amountDue, 0.0)
        assertEquals("2026-12-13T12:00:00+05:30", tab.settledAt)
    }

    @Test fun lunchShapes() {
        val sync = decode(LunchSubscriptionResponse.serializer(), """{"synced":true,"status":"PAUSED"}""")
        assertTrue(sync.synced)
        assertEquals("PAUSED", sync.status)
        val plan = decode(
            LunchPlanResponse.serializer(),
            """{"status":"ACTIVE","slot_label":"1:00 PM","dish_id":null,"dish_name":"","address_label":"Home","cutoff_hour_ist":10,
            "next_lunch_on":"2026-12-14","skip_date":null,"swap_date":"2026-12-15","swap_menu_item_id":3,"swap_dish_name":"Veg Sando"}""",
        )
        assertNull(plan.dishId)
        assertNull(plan.skipDate)
        assertEquals("2026-12-15", plan.swapDate)
        assertEquals(3, plan.swapMenuItemId)
        assertEquals("Veg Sando", plan.swapDishName)
        assertEquals(10, plan.cutoffHourIst)
    }

    @Test fun cateringShapes() {
        val line = """{"menu_item_id":3,"name":"Veg Sando","quantity":12,"unit_price":120,"line_total":1440}"""
        val quote = decode(
            CateringQuoteResponse.serializer(),
            """{"headcount":12,"discount_percent":10,"items":[$line],"subtotal":1440,"discount_amount":144,"gst_amount":64.8,"estimated_total":1360.8}""",
        )
        assertEquals(10, quote.discountPercent)
        assertEquals(120.0, quote.items.single().unitPrice, 0.0)
        assertEquals(1360.8, quote.estimatedTotal, 0.0)

        val request = decode(
            CateringRequestResponse.serializer(),
            """{"headcount":30,"discount_percent":15,"items":[$line],"subtotal":1440,"discount_amount":216,"gst_amount":61.2,"estimated_total":1285.2,
            "id":31,"status":"CONFIRMED","event_date":"2026-12-20","event_slot":"HIGH_TEA","company_name":null,"gstin":null,"note":"","staff_note":"call me",
            "created_at":"2026-12-13T09:00:00.123456Z"}""",
        )
        assertEquals(31, request.id)
        assertEquals("CONFIRMED", request.status)
        assertEquals(15, request.discountPercent)
        assertEquals("HIGH_TEA", request.eventSlot)
        assertNull(request.companyName)
        assertNull(request.gstin)
        assertEquals("call me", request.staffNote)
    }

    @Test fun tasteLabShapes() {
        val poll = decode(
            TasteLabPoll.serializer(),
            """{"id":2,"question":"Next?","question_ta":"அடுத்து?","total_votes":4,"my_vote":"a","options":[
            {"id":"a","name":"Peri peri","name_ta":"பெரி பெரி","votes":3,"percent":75},{"id":"b","name":"Cheese","name_ta":"சீஸ்","votes":1,"percent":25}]}""",
        )
        assertEquals("a", poll.myVote)
        assertEquals(listOf(75, 25), poll.options.map { it.percent })
        assertNull(decode(TasteLabPoll.serializer(), """{"id":3,"question":"Q","question_ta":"","total_votes":0,"my_vote":null,"options":[]}""").myVote)
        val vote = decode(TasteLabVoteResponse.serializer(), """{"recorded":true,"tallies":{"a":4,"b":1}}""")
        assertTrue(vote.recorded)
        assertEquals(mapOf("a" to 4, "b" to 1), vote.tallies)
    }

    @Test fun hygieneAndStoreLiveShapes() {
        val hygiene = decode(
            HygieneProofResponse.serializer(),
            """{"fssai_license":"12345678901234","sanitized_at_ist":"10:30 AM","oil_changed_at_ist":"09:00 AM","shift_chef":"Kumar","hygiene_score":96}""",
        )
        assertEquals(96, hygiene.hygieneScore)
        assertEquals("09:00 AM", hygiene.oilChangedAtIst)

        val live = decode(
            StoreLiveResponse.serializer(),
            """{"store_code":"ANNA","rain":{"active":false,"surge_amount":0,"banner_message":""},
            "happy_hour":{"enabled":false,"live_now":false,"start_hour":null,"end_hour":null,"discount_percent":0,"max_discount":null,"offer_code":""},
            "night_owl_boxes":[]}""",
        )
        assertFalse(live.rain.active)
        assertNull(live.happyHour.startHour)
        assertNull(live.happyHour.maxDiscount)
        assertTrue(live.nightOwlBoxes.isEmpty())
    }

    @Test fun missingFieldsNeverInventBusinessValues() {
        val empty = decode(StoreLiveResponse.serializer(), "{}")
        assertFalse(empty.happyHour.enabled)
        assertEquals(0, empty.happyHour.discountPercent)
        assertTrue(empty.nightOwlBoxes.isEmpty())
        val box = decode(BoxQrClaimResponse.serializer(), "{}")
        assertEquals(0.0, box.bonusAmount, 0.0)
        assertEquals("", box.code)
        assertEquals(0, decode(HygieneProofResponse.serializer(), "{}").hygieneScore)
    }

    @Test fun meCarriesTheV45Fields() {
        val me = decode(
            Me.serializer(),
            """{"phone":"9876543210","birthMonth":5,"birthDay":14,"allergenLocks":["PEANUT","GLUTEN"],"ecoOrdersCount":3,"completedOrders":12}""",
        )
        assertEquals(5, me.birthMonth)
        assertEquals(14, me.birthDay)
        assertEquals(listOf("PEANUT", "GLUTEN"), me.allergenLocks)
        assertEquals(3, me.ecoOrdersCount)
        assertEquals(12, me.completedOrders)
        val plain = decode(Me.serializer(), """{"phone":"9876543210"}""")
        assertNull(plain.birthMonth)
        assertTrue(plain.allergenLocks.isEmpty())
    }

    // ---------------------------------------------------------------- request bodies
    @Test fun rewardRequestBodies() {
        assertWire(BoxQrClaimBody.serializer(), BoxQrClaimBody("SANDOS-DIRECT-75"), """{"code":"SANDOS-DIRECT-75"}""")
        assertWire(VoucherRedeemBody.serializer(), VoucherRedeemBody("GIFT-1"), """{"code":"GIFT-1"}""")
        assertWire(
            VoucherPurchaseBody.serializer(), VoucherPurchaseBody(250.0, "Priya", "Enjoy"),
            """{"amount":250.0,"recipient_name":"Priya","message":"Enjoy"}""",
        )
    }

    @Test fun tipBodyAlwaysCarriesTheWalletPaymentMode() {
        assertEquals("""{"amount":20.0,"payment_mode":"WALLET"}""", SandosJson.encodeToString(RiderTipBody.serializer(), RiderTipBody(20.0)))
    }

    @Test fun orderRequestBodies() {
        assertWire(
            MicroIssueBody.serializer(), MicroIssueBody("SPILLED", "Fries", "leaked"),
            """{"issue_type":"SPILLED","affected_item_name":"Fries","description":"leaked"}""",
        )
        assertWire(SettlementBody.serializer(), SettlementBody("Ravi", true), """{"participant_name":"Ravi","paid":true}""")
        assertWire(TabOpenBody.serializer(), TabOpenBody("ANNA", "T7"), """{"store_code":"ANNA","table_number":"T7"}""")
        assertWire(TabRoundBody.serializer(), TabRoundBody(82), """{"order_id":82}""")
    }

    @Test fun lunchRequestBodies() {
        assertWire(
            LunchSubscriptionBody.serializer(), LunchSubscriptionBody(true, "1:30 PM", 41, "Mint Lemonade", "Home", "2026-12-14", "ANNA"),
            """{"enabled":true,"slot_label":"1:30 PM","dish_id":41,"dish_name":"Mint Lemonade","address_label":"Home","skipped_iso_date":"2026-12-14","store_code":"ANNA"}""",
        )
        // Optional fields are omitted entirely, never sent as null.
        assertWire(
            LunchSubscriptionBody.serializer(), LunchSubscriptionBody(false, "12:00 PM"),
            """{"enabled":false,"slot_label":"12:00 PM","dish_name":"","address_label":"Work"}""",
        )
        assertWire(LunchDayBody.serializer(), LunchDayBody("2026-12-14"), """{"day":"2026-12-14"}""")
        assertWire(LunchSwapBody.serializer(), LunchSwapBody("2026-12-15", 3), """{"day":"2026-12-15","menu_item_id":3}""")
    }

    @Test fun cateringAndTasteLabRequestBodies() {
        val items = listOf(CateringLine(3, 12), CateringLine(5, 2))
        assertWire(
            CateringQuoteBody.serializer(), CateringQuoteBody("ANNA", 12, items),
            """{"store_code":"ANNA","headcount":12,"items":[{"menu_item_id":3,"quantity":12},{"menu_item_id":5,"quantity":2}]}""",
        )
        assertWire(
            CateringRequestBody.serializer(), CateringRequestBody("ANNA", 12, items, "2026-12-20", "DINNER", "Acme", "33ABCDE1234F1Z5", "Less spicy"),
            """{"store_code":"ANNA","headcount":12,"items":[{"menu_item_id":3,"quantity":12},{"menu_item_id":5,"quantity":2}],"event_date":"2026-12-20",
            "event_slot":"DINNER","company_name":"Acme","gstin":"33ABCDE1234F1Z5","note":"Less spicy"}""",
        )
        assertWire(
            CateringRequestBody.serializer(), CateringRequestBody("ANNA", 12, items.take(1), "2026-12-20", "LUNCH"),
            """{"store_code":"ANNA","headcount":12,"items":[{"menu_item_id":3,"quantity":12}],"event_date":"2026-12-20","event_slot":"LUNCH","company_name":"","note":""}""",
        )
        assertWire(TasteLabVoteBody.serializer(), TasteLabVoteBody("a"), """{"dish_id":"a"}""")
    }

    @Test fun profileUpdateSendsBirthdayTogetherAndOmitsNulls() {
        assertWire(
            MeUpdate.serializer(), MeUpdate(birthMonth = 5, birthDay = 14),
            """{"birthMonth":5,"birthDay":14}""",
        )
        assertWire(MeUpdate.serializer(), MeUpdate(allergenLocks = listOf("PEANUT")), """{"allergenLocks":["PEANUT"]}""")
    }
}
