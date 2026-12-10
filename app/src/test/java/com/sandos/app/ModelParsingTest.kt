package com.sandos.app

import com.sandos.app.data.AppConfig
import com.sandos.app.data.Catalog
import com.sandos.app.data.GroupCartResponse
import com.sandos.app.data.Me
import com.sandos.app.data.OrderBody
import com.sandos.app.data.OrderLineInput
import com.sandos.app.data.OrderResponse
import com.sandos.app.data.Quote
import com.sandos.app.data.SandosJson
import com.sandos.app.data.Store
import com.sandos.app.data.StoresResponse
import com.sandos.app.data.errorDetail
import com.sandos.app.data.parseFrame
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fixtures are responses captured from the ordering backend. */
class ModelParsingTest {
    @Test fun storesParse() {
        val store = fixture("stores.json", StoresResponse.serializer()).stores.single()
        assertEquals("THORAIPAKKAM", store.code)
        assertEquals(399.0, store.freeDeliveryAbove, 0.0)
        assertEquals(149.0, store.minDeliveryOrder, 0.0)
        assertEquals("LOW", store.liveKitchenLoad)
        assertNotNull(store.fssaiLicense)
        assertNull(store.onlineOrdersPausedUntil)
    }

    @Test fun distanceFieldsUseServerNames() {
        val store = SandosJson.decodeFromString(
            Store.serializer(),
            """{"id":1,"code":"A","distanceKm":2.4,"isWithinDeliveryRadius":false}""",
        )
        assertEquals(2.4, store.distanceKm!!, 0.0)
        assertEquals(false, store.isWithinDeliveryRadius)
    }

    @Test fun catalogParsesWithDaypartAndModifiers() {
        val catalog = fixture("catalog.json", Catalog.serializer())
        assertTrue(catalog.categories.isNotEmpty())
        assertEquals(6, catalog.items.size)
        assertNotNull(catalog.daypartContext)
        assertTrue(catalog.items.any { it.modifierGroups.isNotEmpty() })
        assertTrue(catalog.items.all { it.price > 0 && it.name.isNotBlank() })
    }

    @Test fun configParsesLegalCopy() {
        val config = fixture("config.json", AppConfig.serializer())
        assertFalse(config.forceUpdate)
        assertFalse(config.maintenanceMode)
        assertTrue(config.legal!!.privacyMarkdown.isNotBlank())
        assertTrue(config.legal!!.refundPolicyMarkdown.isNotBlank())
    }

    @Test fun quoteBillAddsUp() {
        val quote = fixture("quote.json", Quote.serializer())
        assertTrue(quote.subtotal > 0)
        assertEquals(quote.grandTotal, quote.amountPayable!!, 0.001)
        val tax = quote.taxBreakdown.sumOf { it.cgst + it.sgst }
        assertEquals(quote.cgst + quote.sgst, tax, 0.02)
    }

    @Test fun orderParses() {
        val order = fixture("order.json", OrderResponse.serializer()).order
        assertEquals("NEW", order.status)
        assertEquals("For Mom", order.items.single().itemTag)
        assertTrue(order.canAddItems)
        assertNotNull(order.shareTrackUrl)
        assertNotNull(order.createdAtIst)
    }

    @Test fun profileAndGroupParse() {
        assertEquals("BRONZE", fixture("me.json", Me.serializer()).loyaltyTier)
        val cart = fixture("group.json", GroupCartResponse.serializer()).groupCart
        assertTrue(cart.code.startsWith("SND-"))
        assertTrue(cart.isHost)
        assertEquals("OPEN", cart.status)
    }

    @Test fun orderBodyUsesServerFieldNamesAndOmitsUnsetOnes() {
        val body = OrderBody(
            storeCode = "S", fulfillmentType = "SELF_PICKUP", items = listOf(OrderLineInput(menuItemId = 1, quantity = 1)),
            clientOrderId = "c1", paymentMethod = "PAY_AT_PICKUP",
        )
        val json = SandosJson.parseToJsonElement(SandosJson.encodeToString(OrderBody.serializer(), body)).jsonObject
        assertTrue(listOf("storeCode", "fulfillmentType", "clientOrderId", "paymentMethod", "includeCutlery", "apiVersion").all { it in json })
        assertFalse("addressId" in json)
        assertFalse("scheduledFor" in json)
        assertEquals("false", json.getValue("includeCutlery").toString())
        assertEquals("4", json.getValue("apiVersion").toString())
    }

    @Test fun unknownFieldsAndNullsAreTolerated() {
        val store = SandosJson.decodeFromString(Store.serializer(), """{"id":1,"code":"A","newThing":{},"name":null}""")
        assertEquals("", store.name)
    }

    @Test fun liveFramesParse() {
        assertEquals("READY", parseFrame("""{"type":"READY","event":"READY"}""")!!.kind)
        assertEquals("ORDER_UPDATED", parseFrame("""{"event":"ORDER_UPDATED","orderId":3}""")!!.kind)
        assertNull(parseFrame("not json"))
    }

    @Test fun errorDetailReadsBothShapes() {
        assertEquals("Order not found", errorDetail("""{"detail":"Order not found"}"""))
        assertEquals("bad pincode; bad city", errorDetail("""{"detail":[{"msg":"bad pincode"},{"msg":"bad city"}]}"""))
        assertNull(errorDetail("<html>"))
        assertNull(errorDetail(null))
    }
}
