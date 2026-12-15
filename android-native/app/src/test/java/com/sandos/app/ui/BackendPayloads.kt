package com.sandos.app.ui

import com.sandos.app.data.SandosJson
import com.sandos.app.fixtureText
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * Customer order payloads exactly as sandos-backend f98ceab sends them (app_orders.customer_order_to_dict):
 * the fixture order with the fields a journey changes, including v4.6.1 orderType / kitchenQueue / prepStartAt.
 */
object BackendPayloads {
    private val base: JsonObject = SandosJson.parseToJsonElement(fixtureText("order.json")).jsonObject["order"]!!.jsonObject

    fun order(
        id: Int = 5,
        token: String = "#S-005",
        status: String = "NEW",
        fulfillment: String = "SELF_PICKUP",
        orderType: String = "STANDARD",
        kitchenQueue: String = "ACTIVE",
        scheduledFor: String? = null,
        prepStartAt: String? = null,
        paymentMethod: String = "PAY_AT_PICKUP",
        paymentStatus: String = "UNPAID",
        extra: Map<String, JsonElement> = emptyMap(),
    ): JsonObject = JsonObject(
        base + mapOf(
            "id" to JsonPrimitive(id),
            "tokenNumber" to JsonPrimitive(token),
            "status" to JsonPrimitive(status),
            "fulfillmentType" to JsonPrimitive(fulfillment),
            "orderType" to JsonPrimitive(orderType),
            "kitchenQueue" to JsonPrimitive(kitchenQueue),
            "scheduledFor" to (scheduledFor?.let(::JsonPrimitive) ?: JsonNull),
            "prepStartAt" to (prepStartAt?.let(::JsonPrimitive) ?: JsonNull),
            "paymentMethod" to JsonPrimitive(paymentMethod),
            "paymentStatus" to JsonPrimitive(paymentStatus),
        ) + extra,
    )

    /** GET/POST /orders/{id} body: {"order": …}. */
    fun wrap(order: JsonObject): String = buildJsonObject { put("order", order) }.toString()

    /** GET /orders body. */
    fun list(vararg orders: JsonObject): String = buildJsonObject {
        put("orders", kotlinx.serialization.json.JsonArray(orders.toList()))
        put("total", orders.size)
    }.toString()

    /** A delivery order out with a rider: partner, PIN and the rider's last fix. */
    fun outForDelivery(id: Int = 7, lat: Double = 12.9370, lng: Double = 80.2330): JsonObject = order(
        id = id, token = "#S-007", status = "OUT_FOR_DELIVERY", fulfillment = "DELIVERY",
        paymentMethod = "ONLINE_UPI", paymentStatus = "PAID",
        extra = mapOf(
            "deliveryPartnerName" to JsonPrimitive("Karthik"),
            "deliveryPartnerPhone" to JsonPrimitive("9876543210"),
            "deliveryPin" to JsonPrimitive("4821"),
            "etaMins" to JsonPrimitive(9),
            "riderLocation" to buildJsonObject {
                put("lat", lat); put("lng", lng); put("updatedAtIst", "2026-12-14T19:05:00+05:30")
            },
            "deliveryAddress" to buildJsonObject {
                put("id", 3); put("label", "HOME"); put("recipientName", "Jeeva"); put("recipientPhone", "9000000001")
                put("addressLine1", "12, OMR Service Road"); put("city", "Chennai"); put("pincode", "600097")
                put("lat", 12.9700); put("lng", 80.2480)
            },
        ),
    )

    /** A pre-order booked for a later day: #P- token, UPCOMING, prep 45 min before the slot. */
    fun scheduledUpcoming(id: Int = 11, slot: String = "2026-12-16T12:30:00+05:30", prep: String = "2026-12-16T06:15:00+00:00"): JsonObject =
        order(id = id, token = "#P-0001", orderType = "SCHEDULED", kitchenQueue = "UPCOMING", scheduledFor = slot, prepStartAt = prep)

    /** The kitchen order of a confirmed catering request: BULK, pay at pickup, 120 min lead. */
    fun bulkUpcoming(id: Int = 12): JsonObject = order(
        id = id, token = "#P-0042", orderType = "BULK", kitchenQueue = "UPCOMING",
        scheduledFor = "2026-12-20T12:30:00+05:30", prepStartAt = "2026-12-20T05:00:00+00:00",
        extra = mapOf("deliveryInstructions" to JsonPrimitive("Bulk catering · 25 guests · Lunch")),
    )

    /** The customer WebSocket RIDER_LOCATION frame (rider_core.share_position): no heading is sent. */
    fun riderFrame(orderId: Int, lat: Double, lng: Double, etaMins: Int?): String = buildJsonObject {
        put("event", "RIDER_LOCATION"); put("type", "RIDER_LOCATION"); put("orderId", orderId)
        put("token", "#S-007"); put("tokenNumber", "#S-007"); put("lat", lat); put("lng", lng)
        put("at", "2026-12-14T19:06:00+05:30")
        if (etaMins != null) put("etaMins", etaMins)
    }.toString()

    /** A customer /ws/app order frame (app_orders.customer_frames): the event name twice, then the whole order. */
    fun statusFrame(order: JsonObject, event: String = "STATUS_UPDATED"): String = buildJsonObject {
        put("type", event); put("event", event)
        put("orderId", order["id"]!!); put("status", order["status"]!!); put("paymentStatus", order["paymentStatus"]!!)
        put("order", order)
    }.toString()

    /** The customer copy of RIDER_LOCATION (rider_core.share_position): the fix, etaMins and the order inside. */
    fun riderFrameWithOrder(order: JsonObject, lat: Double, lng: Double, etaMins: Int): String = buildJsonObject {
        put("event", "RIDER_LOCATION"); put("type", "RIDER_LOCATION"); put("orderId", order["id"]!!)
        put("token", order["tokenNumber"]!!); put("tokenNumber", order["tokenNumber"]!!)
        put("lat", lat); put("lng", lng); put("at", "2026-12-14T19:06:00+05:30"); put("etaMins", etaMins)
        put("order", JsonObject(order + mapOf(
            "etaMins" to JsonPrimitive(etaMins),
            "riderLocation" to buildJsonObject { put("lat", lat); put("lng", lng); put("updatedAtIst", "2026-12-14T19:06:00+05:30") },
        )))
    }.toString()

    /** GET /payments/config with Razorpay on in test mode. */
    const val PAYMENTS_CONFIG = """{"razorpay_enabled":true,"key_id":"rzp_test_1","mode":"test"}"""

    /** POST /payments/razorpay/create-order (payments router): the gateway order for [orderId]. */
    fun razorpayOrder(orderId: Int, paise: Int = 55650): String =
        """{"razorpay_order_id":"order_Abc123","amount_paise":$paise,"currency":"INR","key_id":"rzp_test_1","order_id":$orderId,"mode":"test","prefill":{"name":"Jeeva","contact":"9000000001"}}"""

    /** POST /payments/razorpay/verify once the signature checks out. */
    fun razorpayPaid(orderId: Int): String =
        """{"order_id":$orderId,"payment_status":"PAID","is_paid":true,"payment_method":"ONLINE_UPI","amount_due_paise":0,"cod_amount_due":0,"razorpay_payment_id":"pay_Xyz","refund_due":false}"""

    const val SAVED_ADDRESS = """{"addresses":[{"id":3,"label":"HOME","recipientName":"Jeeva","recipientPhone":"9000000001","addressLine1":"12, OMR Service Road","city":"Chennai","pincode":"600097","lat":12.9700,"lng":80.2480,"isDefault":true}]}"""

    /** POST /bulk-catering 201 body (CateringRequestOut, snake_case). */
    fun cateringCreated(id: Int = 31, headcount: Int = 25): String = """
        {"id":$id,"status":"NEW","headcount":$headcount,"discount_percent":15,
         "items":[{"menu_item_id":1,"name":"Classic Fries","quantity":25,"unit_price":120.0,"line_total":3000.0}],
         "subtotal":3000.0,"discount_amount":450.0,"gst_amount":127.5,"estimated_total":2677.5,
         "event_date":"2026-12-20","event_slot":"LUNCH","company_name":"","gstin":null,"note":"","staff_note":"",
         "created_at":"2026-12-14T10:00:00+00:00"}
    """.trimIndent()

    fun cateringQuote(headcount: Int = 25): String = """
        {"headcount":$headcount,"discount_percent":15,
         "items":[{"menu_item_id":1,"name":"Classic Fries","quantity":25,"unit_price":120.0,"line_total":3000.0}],
         "subtotal":3000.0,"discount_amount":450.0,"gst_amount":127.5,"estimated_total":2677.5}
    """.trimIndent()
}
