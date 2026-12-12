package com.sandos.app.data

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

private const val APP = "api/v1/app"

/** Every customer-facing endpoint of the ordering backend. */
interface SandosApi {
    @GET("$APP/config")
    suspend fun config(@Query("platform") platform: String, @Query("version") version: String, @Query("store_code") storeCode: String? = null): AppConfig

    @GET("$APP/stores")
    suspend fun stores(@Query("lat") lat: Double? = null, @Query("lng") lng: Double? = null): StoresResponse

    @GET("$APP/catalog")
    suspend fun catalog(@Query("store_code") storeCode: String?, @Query("apiVersion") apiVersion: Int = 4): Catalog

    /** Today's Offer alone, for a cheap refresh; the body shape is read leniently (see [todaysOfferFrom]). */
    @GET("$APP/todays-offer")
    suspend fun todaysOffer(@Query("store_code") storeCode: String?): kotlinx.serialization.json.JsonElement

    @POST("$APP/quote") suspend fun quote(@Body body: QuoteBody): Quote

    // v4.3
    /**
     * The catalog revalidated against a cached copy: 304 (no body) when [ifNoneMatch] still matches,
     * otherwise 200 with a fresh body and its `ETag` header.
     */
    @GET("$APP/catalog")
    suspend fun catalogConditional(
        @Query("store_code") storeCode: String?,
        @Header("If-None-Match") ifNoneMatch: String?,
        @Query("apiVersion") apiVersion: Int = 4,
    ): Response<Catalog>

    @POST("$APP/voice-parse") suspend fun voiceParse(@Body body: VoiceParseBody): VoiceParseResult
    @GET("$APP/personalization") suspend fun personalization(@Query("store_id") storeId: Int?): Personalization
    @POST("$APP/pairings") suspend fun pairings(@Body body: PairingsBody): PairingsResponse
    @GET("$APP/group-carts/{code}/split") suspend fun groupSplit(@Path("code") code: String, @Query("payee_vpa") payeeVpa: String? = null): GroupSplit
    @GET("$APP/orders/{id}/split") suspend fun orderSplit(@Path("id") id: Int): GroupSplit

    // auth
    @POST("$APP/auth/request-otp") suspend fun requestOtp(@Body body: OtpRequest): OtpRequestResponse
    @POST("$APP/auth/verify-otp") suspend fun verifyOtp(@Body body: OtpVerify): TokenPair
    @POST("$APP/auth/logout") suspend fun logout(@Body body: RefreshBody): Response<ResponseBody>

    // profile
    @GET("$APP/me") suspend fun me(): Me
    @PATCH("$APP/me") suspend fun updateMe(@Body body: MeUpdate): Me
    @HTTP(method = "DELETE", path = "$APP/me", hasBody = true) suspend fun deleteMe(@Body body: DeleteAccountBody): Response<ResponseBody>

    @GET("$APP/addresses") suspend fun addresses(): AddressesResponse
    @POST("$APP/addresses") suspend fun addAddress(@Body body: AddressBody): AddressResponse
    @PATCH("$APP/addresses/{id}") suspend fun updateAddress(@Path("id") id: Int, @Body body: AddressBody): AddressResponse
    @PATCH("$APP/addresses/{id}") suspend fun updateAddressFields(@Path("id") id: Int, @Body body: kotlinx.serialization.json.JsonObject): AddressResponse
    @DELETE("$APP/addresses/{id}") suspend fun deleteAddress(@Path("id") id: Int): Response<ResponseBody>

    @GET("$APP/favorites") suspend fun favorites(): FavoritesResponse
    @POST("$APP/favorites") suspend fun addFavorites(@Body body: FavoritesBody): FavoritesResponse
    @HTTP(method = "DELETE", path = "$APP/favorites", hasBody = true) suspend fun removeFavorites(@Body body: FavoritesBody): FavoritesResponse

    @GET("$APP/saved-creations") suspend fun creations(): CreationsResponse
    @POST("$APP/saved-creations") suspend fun saveCreation(@Body body: CreationBody): CreationResponse
    @DELETE("$APP/saved-creations/{id}") suspend fun deleteCreation(@Path("id") id: Int): Response<ResponseBody>

    // orders
    @POST("$APP/orders") suspend fun placeOrder(@Body body: OrderBody): OrderResponse
    @GET("$APP/orders") suspend fun orders(@Query("limit") limit: Int = 30, @Query("offset") offset: Int = 0): OrdersResponse
    @GET("$APP/orders/{id}") suspend fun order(@Path("id") id: Int): OrderResponse
    @POST("$APP/orders/{id}/cancel") suspend fun cancelOrder(@Path("id") id: Int, @Body body: CancelBody): OrderResponse
    @POST("$APP/orders/{id}/addon") suspend fun addon(@Path("id") id: Int, @Body body: AddonBody): OrderResponse
    @POST("$APP/orders/{id}/arrival-signal") suspend fun arrival(@Path("id") id: Int, @Body body: ArrivalBody): OrderResponse
    @POST("$APP/orders/{id}/review") suspend fun review(@Path("id") id: Int, @Body body: ReviewBody): Response<ResponseBody>
    @GET("$APP/orders/{id}/messages") suspend fun messages(@Path("id") id: Int): MessagesResponse
    @POST("$APP/orders/{id}/messages") suspend fun sendMessage(@Path("id") id: Int, @Body body: MessageBody): Response<ResponseBody>
    @POST("$APP/orders/{id}/support") suspend fun support(@Path("id") id: Int, @Body body: SupportBody): Response<ResponseBody>
    @Streaming @GET("$APP/orders/{id}/invoice.pdf") suspend fun invoice(@Path("id") id: Int): Response<ResponseBody>

    // rewards
    @GET("$APP/rewards") suspend fun rewards(): Rewards
    @GET("$APP/wallet") suspend fun wallet(): WalletSummary
    @GET("$APP/plans") suspend fun plans(): PlansResponse
    @POST("$APP/subscriptions/activate") suspend fun activatePlan(@Body body: ActivatePlanBody): Response<ResponseBody>
    @POST("$APP/referrals/apply") suspend fun applyReferral(@Body body: ReferralBody): ReferralResponse

    // group cart
    @POST("$APP/group-carts") suspend fun createGroup(@Body body: GroupCreateBody): GroupCartResponse
    @GET("$APP/group-carts/{code}") suspend fun group(@Path("code") code: String): GroupCartResponse
    @POST("$APP/group-carts/{code}/items") suspend fun addGroupItem(@Path("code") code: String, @Body body: GroupItemBody): GroupAddResponse
    @DELETE("$APP/group-carts/{code}/items/{itemId}")
    suspend fun removeGroupItem(@Path("code") code: String, @Path("itemId") itemId: Int, @Header("X-Edit-Key") editKey: String?): GroupCartResponse
    @POST("$APP/group-carts/{code}/checkout") suspend fun checkoutGroup(@Path("code") code: String, @Body body: GroupCheckoutBody): GroupCheckoutResponse

    // public
    @GET("api/v1/public/track/{token}") suspend fun publicTrack(@Path("token") token: String): PublicTrack

    // optional v4.5 progressive endpoints (404/405 handled with clean local fallback)
    @POST("$APP/orders/{id}/scratch") suspend fun claimScratchCard(@Path("id") id: Int): com.sandos.app.data.features.ScratchResultResponse
    @POST("$APP/orders/{id}/tip") suspend fun tipRider(@Path("id") id: Int, @Body body: com.sandos.app.data.features.RiderTipBody): Response<ResponseBody>
    @GET("$APP/stamps") suspend fun stampCard(): com.sandos.app.data.features.StampCardResponse
    @POST("$APP/stamps/claim") suspend fun claimStampReward(): com.sandos.app.data.features.StampClaimResponse
    @POST("$APP/box-qr/claim") suspend fun claimBoxQr(@Body body: com.sandos.app.data.features.BoxQrClaimBody): com.sandos.app.data.features.BoxQrClaimResponse
    @POST("$APP/taste-lab/vote") suspend fun voteTasteLab(@Body body: com.sandos.app.data.features.TasteLabVoteBody): com.sandos.app.data.features.TasteLabVoteResponse
    @POST("$APP/lunch-subscriptions") suspend fun syncLunchSubscription(@Body body: com.sandos.app.data.features.LunchSubscriptionBody): com.sandos.app.data.features.LunchSubscriptionResponse
    @POST("$APP/orders/{id}/settle-tab") suspend fun settleDineInTab(@Path("id") id: Int): com.sandos.app.data.features.SettleTabResponse
    @GET("$APP/hygiene") suspend fun kitchenHygiene(@Query("store_code") storeCode: String?): com.sandos.app.data.features.HygieneProofResponse
    @POST("$APP/vouchers/purchase") suspend fun purchaseGiftVoucher(@Body body: com.sandos.app.data.features.VoucherPurchaseBody): com.sandos.app.data.features.VoucherPurchaseResponse
    @POST("$APP/vouchers/redeem") suspend fun redeemGiftVoucher(@Body body: com.sandos.app.data.features.VoucherRedeemBody): com.sandos.app.data.features.VoucherRedeemResponse
}
