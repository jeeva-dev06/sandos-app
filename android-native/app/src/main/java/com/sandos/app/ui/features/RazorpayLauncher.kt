package com.sandos.app.ui.features

import android.app.Activity
import android.content.Context
import com.razorpay.Checkout
import com.razorpay.PaymentData
import com.sandos.app.data.Order
import com.sandos.app.data.features.RazorpayOrder
import com.sandos.app.domain.features.GatewayResult
import com.sandos.app.domain.features.gatewayErrorResult
import com.sandos.app.domain.features.razorpayCheckoutOptions
import com.sandos.app.domain.features.razorpayDescription
import org.json.JSONObject

/** The only place that touches the Razorpay SDK; the checkout flow itself lives in CartViewModel. */
object RazorpayLauncher {
    /** Warms the Checkout web view on entering Cart/Checkout, so the sheet opens without a wait. */
    fun preload(context: Context) {
        runCatching { Checkout.preload(context.applicationContext) }
    }

    /** Opens the sheet; results arrive in `MainActivity` (its `PaymentResultWithDataListener`). False if it could not open. */
    fun open(activity: Activity, rzp: RazorpayOrder, order: Order): Boolean = runCatching {
        val checkout = Checkout()
        checkout.setKeyID(rzp.keyId)
        checkout.open(activity, JSONObject(razorpayCheckoutOptions(rzp, order, razorpayDescription(order)).toString()))
    }.isSuccess

    fun success(paymentId: String?, data: PaymentData?): GatewayResult =
        if (paymentId.isNullOrBlank() && data?.paymentId.isNullOrBlank()) {
            GatewayResult.Failed(-1, null)
        } else {
            GatewayResult.Success(paymentId ?: data?.paymentId.orEmpty(), data?.orderId, data?.signature)
        }

    fun error(code: Int, response: String?): GatewayResult = gatewayErrorResult(code, response)
}
