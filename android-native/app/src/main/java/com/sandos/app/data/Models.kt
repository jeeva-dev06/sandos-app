@file:OptIn(ExperimentalSerializationApi::class)

package com.sandos.app.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNames

/** Shared JSON codec: unknown server fields are ignored and unset optional request fields are omitted. */
val SandosJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
    encodeDefaults = true
}

// ---------------------------------------------------------------- browse
@Serializable
data class Store(
    val id: Int,
    val code: String,
    val name: String = "",
    val address: String? = null,
    val deliveryEnabled: Boolean = true,
    val pickupEnabled: Boolean = true,
    val deliveryFee: Double = 0.0,
    val freeDeliveryAbove: Double = 0.0,
    val packagingFee: Double = 0.0,
    val minDeliveryOrder: Double = 0.0,
    val estimatedDeliveryMins: Int? = null,
    val isAcceptingOnlineOrders: Boolean = true,
    val onlineOrdersPausedUntil: String? = null,
    val onlinePauseReason: String? = null,
    val pauseSecondsLeft: Int = 0,
    val fssaiLicense: String? = null,
    val supportPhone: String? = null,
    val supportEmail: String? = null,
    val liveKitchenLoad: String = "LOW",
    val activeKitchenOrders: Int = 0,
    val livePickupEtaMins: Int? = null,
    val liveDeliveryEtaMins: Int? = null,
    val distanceKm: Double? = null,
    val isWithinDeliveryRadius: Boolean? = null,
    @JsonNames("store_lat", "lat", "latitude") val storeLat: Double? = null,
    @JsonNames("store_lng", "lng", "longitude") val storeLng: Double? = null,
    /** v4.3: how busy the grill is right now. */
    @SerialName("kitchen_pulse") @JsonNames("kitchenPulse") val kitchenPulse: KitchenPulse? = null,
)

@Serializable data class StoresResponse(val stores: List<Store> = emptyList())

@Serializable data class Category(val id: Int, val name: String, val displayOrder: Int = 0)

@Serializable data class ModifierOption(val id: Int, val name: String, val priceDelta: Double = 0.0, val isAvailable: Boolean = true)

@Serializable
data class ModifierGroup(
    val id: Int,
    val name: String,
    val isRequired: Boolean = false,
    val minSelect: Int = 0,
    val maxSelect: Int = 0,
    val options: List<ModifierOption> = emptyList(),
)

@Serializable
data class MenuItem(
    val id: Int,
    val categoryId: Int = 0,
    val name: String,
    val description: String? = null,
    val price: Double,
    val discountPercent: Double = 0.0,
    val isVeg: Boolean = true,
    val isAvailable: Boolean = true,
    val isBestseller: Boolean = false,
    val spiceLevel: String? = null,
    val prepTimeMins: Int? = null,
    val stockCount: Int? = null,
    val imageUrl: String? = null,
    val ratingAvg: Double = 0.0,
    val ratingCount: Int = 0,
    val modifierGroups: List<ModifierGroup> = emptyList(),
    val nameTa: String? = null,
    val descriptionTa: String? = null,
    val dietaryTags: List<String> = emptyList(),
    val allergens: List<String> = emptyList(),
    val portionInfo: String? = null,
    val caloriesKcal: Int? = null,
    val proteinG: Double? = null,
    val minLoyaltyTier: String = "BRONZE",
    val verifiedPhotos: List<String> = emptyList(),
    val videoUrl: String? = null,
    val availableFromHour: Int? = null,
    val availableToHour: Int? = null,
)

@Serializable
data class Offer(
    val id: Int,
    val code: String,
    val title: String = "",
    val description: String? = null,
    val minOrderAmount: Double = 0.0,
    val isActive: Boolean = true,
    val discountType: String? = null,
    val discountValue: Double = 0.0,
    val maxDiscount: Double? = null,
    val happyHourStart: Int? = null,
    val happyHourEnd: Int? = null,
)

@Serializable
data class FlashDrop(
    val id: Int,
    val menuItemId: Int,
    val title: String = "",
    val discountPercent: Int = 0,
    val remainingQty: Int = 0,
    val expiresAtIst: String? = null,
)

// ---------------------------------------------------------------- today's offer (v4.2)
/** The free dish a FREE_ITEM_THRESHOLD offer hands out. Wire names are the backend's snake_case. */
@Serializable
data class RewardItem(
    val id: Int,
    val name: String = "",
    @SerialName("name_ta") @JsonNames("nameTa") val nameTa: String? = null,
    @SerialName("image_url") @JsonNames("imageUrl") val imageUrl: String? = null,
    @SerialName("original_price") @JsonNames("originalPrice") val originalPrice: Double = 0.0,
    @SerialName("is_veg") @JsonNames("isVeg") val isVeg: Boolean = true,
)

/** `todays_offer` in the catalog and `/app/todays-offer`; null when the merchant has it switched off. */
@Serializable
data class TodaysOffer(
    val id: Int,
    @SerialName("badge_text") @JsonNames("badgeText") val badgeText: String = "",
    @SerialName("badge_text_ta") @JsonNames("badgeTextTa") val badgeTextTa: String = "",
    val title: String = "",
    @SerialName("title_ta") @JsonNames("titleTa") val titleTa: String = "",
    val subtitle: String = "",
    @SerialName("subtitle_ta") @JsonNames("subtitleTa") val subtitleTa: String = "",
    @SerialName("offer_type") @JsonNames("offerType") val offerType: String = "FREE_ITEM_THRESHOLD",
    @SerialName("min_order_amount") @JsonNames("minOrderAmount") val minOrderAmount: Double = 0.0,
    @SerialName("reward_qty") @JsonNames("rewardQty") val rewardQty: Int = 1,
    @SerialName("ends_at") @JsonNames("endsAt") val endsAt: String? = null,
    @SerialName("reward_item") @JsonNames("rewardItem") val rewardItem: RewardItem? = null,
)

/** `daily_offer_progress` on a quote: the server's own view of the threshold for this cart. */
@Serializable
data class DailyOfferProgress(
    @SerialName("offer_id") @JsonNames("offerId") val offerId: Int,
    val title: String = "",
    @SerialName("title_ta") @JsonNames("titleTa") val titleTa: String = "",
    @SerialName("min_order_amount") @JsonNames("minOrderAmount") val minOrderAmount: Double = 0.0,
    @SerialName("current_subtotal") @JsonNames("currentSubtotal") val currentSubtotal: Double = 0.0,
    @SerialName("remaining_amount") @JsonNames("remainingAmount") val remainingAmount: Double = 0.0,
    @SerialName("progress_ratio") @JsonNames("progressRatio") val progressRatio: Double = 0.0,
    @SerialName("is_unlocked") @JsonNames("isUnlocked") val isUnlocked: Boolean = false,
    @SerialName("is_claimed") @JsonNames("isClaimed") val isClaimed: Boolean = false,
    @SerialName("reward_item") @JsonNames("rewardItem") val rewardItem: RewardItem? = null,
)

/** `applied_freebie`: the ₹0 line the server added to the quote. */
@Serializable
data class AppliedFreebie(
    @SerialName("offer_id") @JsonNames("offerId") val offerId: Int? = null,
    @SerialName("menu_item_id") @JsonNames("menuItemId") val menuItemId: Int = 0,
    val name: String = "",
    @SerialName("name_ta") @JsonNames("nameTa") val nameTa: String? = null,
    @SerialName("image_url") @JsonNames("imageUrl") val imageUrl: String? = null,
    val quantity: Int = 1,
    @SerialName("unit_price") @JsonNames("unitPrice") val unitPrice: Double = 0.0,
    @SerialName("line_total") @JsonNames("lineTotal") val lineTotal: Double = 0.0,
    @SerialName("original_price") @JsonNames("originalPrice") val originalPrice: Double = 0.0,
    val savings: Double = 0.0,
    val tag: String = "",
    @SerialName("is_veg") @JsonNames("isVeg") val isVeg: Boolean = true,
)

@Serializable
data class DaypartContext(
    val currentDaypart: String = "LUNCH",
    val isStoreOpen: Boolean = true,
    val nextOpenTimeIst: String? = null,
    val openingHourIst: Int = 10,
    val closingHourIst: Int = 23,
)

@Serializable
data class Catalog(
    val store: Store,
    val categories: List<Category> = emptyList(),
    val items: List<MenuItem> = emptyList(),
    val offers: List<Offer> = emptyList(),
    val catalogVersion: Int = 0,
    val daypartContext: DaypartContext? = null,
    val activeFlashDrops: List<FlashDrop> = emptyList(),
    val customerTier: String? = null,
    @SerialName("todays_offer") @JsonNames("todaysOffer") val todaysOffer: TodaysOffer? = null,
    /** v4.3: the catalog store's kitchen pulse. */
    @SerialName("kitchen_pulse") @JsonNames("kitchenPulse") val kitchenPulse: KitchenPulse? = null,
)

@Serializable
data class LegalInfo(
    val fssaiLicense: String? = null,
    val storeName: String? = null,
    val storeCode: String? = null,
    val supportPhone: String? = null,
    val supportEmail: String? = null,
    val termsMarkdown: String = "",
    val privacyMarkdown: String = "",
    val refundPolicyMarkdown: String = "",
)

@Serializable
data class AppConfig(
    val minSupportedVersion: String? = null,
    val latestVersion: String? = null,
    val forceUpdate: Boolean = false,
    val updateAvailable: Boolean = false,
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String? = null,
    val legal: LegalInfo? = null,
)

// ---------------------------------------------------------------- quote & orders
@Serializable data class ComboItemIn(val menuItemId: Int, val quantity: Int)

@Serializable
data class OrderLineInput(
    val menuItemId: Int? = null,
    val quantity: Int,
    val optionIds: List<Int> = emptyList(),
    val tag: String = "",
    val isCombo: Boolean = false,
    val comboItems: List<ComboItemIn>? = null,
    /** Omitted unless set (voice orders carry spice and a KOT note). */
    val modifiers: LineModifiersInput? = null,
)

@Serializable
data class QuoteBody(
    val storeCode: String,
    val fulfillmentType: String,
    val items: List<OrderLineInput>,
    val offerCode: String? = null,
    val apiVersion: Int = 4,
    val tableNumber: String? = null,
    val useWalletBalance: Boolean = false,
    val flashDropId: Int? = null,
    val useMealPackCredit: Boolean = false,
    /** Today's Offer being claimed; omitted (a v4.1 body) when the customer has not claimed it. */
    @SerialName("claim_daily_offer_id") val claimDailyOfferId: Int? = null,
)

@Serializable
data class OrderBody(
    val storeCode: String,
    val fulfillmentType: String,
    val items: List<OrderLineInput>,
    val clientOrderId: String,
    val paymentMethod: String,
    val offerCode: String? = null,
    val apiVersion: Int = 4,
    val tableNumber: String? = null,
    val useWalletBalance: Boolean = false,
    val flashDropId: Int? = null,
    val useMealPackCredit: Boolean = false,
    val addressId: Int? = null,
    val scheduledFor: String? = null,
    val deliveryInstructions: String? = null,
    val includeCutlery: Boolean = false,
    val sauceOnSide: Boolean = false,
    val dipSelections: List<String> = emptyList(),
    val isGift: Boolean = false,
    val giftNote: String? = null,
    val hidePricesOnReceipt: Boolean = false,
    val billingCompanyName: String? = null,
    val billingGstin: String? = null,
    val recipientName: String? = null,
    val recipientPhone: String? = null,
    @SerialName("claim_daily_offer_id") val claimDailyOfferId: Int? = null,
)

@Serializable data class OfferEligibility(val code: String, val eligible: Boolean = false, val reason: String = "", val estimatedDiscount: Double = 0.0)

@Serializable
data class TaxSlab(
    val sacCode: String = "",
    val gstRatePercent: Double = 0.0,
    val taxableAmount: Double = 0.0,
    val cgst: Double = 0.0,
    val sgst: Double = 0.0,
)

@Serializable
data class Quote(
    val subtotal: Double = 0.0,
    val comboDiscount: Double = 0.0,
    val offerDiscount: Double = 0.0,
    val loyaltyDiscount: Double = 0.0,
    val deliveryFee: Double = 0.0,
    val packagingFee: Double = 0.0,
    val taxableAmount: Double = 0.0,
    val cgst: Double = 0.0,
    val sgst: Double = 0.0,
    val grandTotal: Double = 0.0,
    val freeDeliveryGap: Double = 0.0,
    val directSavingsVsAggregator: Double = 0.0,
    val appliedOfferCode: String? = null,
    val offerEligibility: List<OfferEligibility> = emptyList(),
    val flashDropDiscount: Double = 0.0,
    val mealPackDiscount: Double = 0.0,
    val deliveryFeeWaivedByPass: Boolean = false,
    val walletBalance: Double = 0.0,
    val walletAmountUsed: Double = 0.0,
    val amountPayable: Double? = null,
    val taxBreakdown: List<TaxSlab> = emptyList(),
    @SerialName("daily_offer_progress") @JsonNames("dailyOfferProgress") val dailyOfferProgress: DailyOfferProgress? = null,
    @SerialName("applied_freebie") @JsonNames("appliedFreebie") val appliedFreebie: AppliedFreebie? = null,
    @SerialName("freebie_items") @JsonNames("freebieItems") val freebieItems: List<AppliedFreebie> = emptyList(),
    /** v4.3: the saving broken down; its total equals [directSavingsVsAggregator]. */
    @SerialName("direct_savings") @JsonNames("directSavings") val directSavings: DirectSavings? = null,
) {
    /** The free line the server priced in, wherever this backend build reports it. */
    val freebie: AppliedFreebie? get() = appliedFreebie ?: freebieItems.firstOrNull()
}

@Serializable data class OrderModifiers(val selectedFlavor: String? = null, val addOns: List<String> = emptyList())
@Serializable data class OrderComboItem(val id: Int, val name: String = "", val quantity: Int = 1)

@Serializable
data class OrderItem(
    val id: String = "",
    val menuItemId: Int? = null,
    val name: String = "",
    val nameTa: String? = null,
    val quantity: Int = 1,
    val unitPrice: Double = 0.0,
    val totalPrice: Double = 0.0,
    val isCombo: Boolean = false,
    val itemTag: String = "",
    val comboItems: List<OrderComboItem> = emptyList(),
    val modifiers: OrderModifiers = OrderModifiers(),
    /** A Today's Offer reward: priced ₹0 by the server. */
    @JsonNames("is_freebie") val isFreebie: Boolean = false,
)

@Serializable data class RiderLocation(val lat: Double, val lng: Double, val updatedAtIst: String? = null)

@Serializable
data class Review(
    val foodRating: Int = 0,
    val comment: String? = null,
    val merchantReply: String? = null,
    val photos: List<String> = emptyList(),
)

@Serializable
data class DeliveryAddressSnapshot(
    val label: String = "Home",
    val recipientName: String = "",
    val recipientPhone: String = "",
    val addressLine1: String = "",
    val city: String = "",
    val pincode: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
)

@Serializable
data class Order(
    val id: Int,
    val clientOrderId: String? = null,
    val tokenNumber: String = "",
    val invoiceNumber: String? = null,
    val fulfillmentType: String = "DELIVERY",
    val status: String = "NEW",
    val paymentMethod: String? = null,
    val paymentStatus: String? = null,
    val subtotal: Double = 0.0,
    val comboDiscount: Double = 0.0,
    val offerDiscount: Double = 0.0,
    val loyaltyDiscount: Double = 0.0,
    val deliveryFee: Double = 0.0,
    val packagingFee: Double = 0.0,
    val cgst: Double = 0.0,
    val sgst: Double = 0.0,
    val grandTotal: Double = 0.0,
    val taxBreakdown: List<TaxSlab> = emptyList(),
    val items: List<OrderItem> = emptyList(),
    val scheduledFor: String? = null,
    /** v4.6.1: STANDARD (cooked now), SCHEDULED (a booked slot) or BULK (a confirmed catering order). */
    val orderType: String = "STANDARD",
    /** v4.6.1: UPCOMING while the kitchen holds it for later, then ACTIVE; null from older servers. */
    val kitchenQueue: String? = null,
    /** v4.6.1: when the kitchen starts a SCHEDULED / BULK order (ISO with offset); null when cooked now. */
    val prepStartAt: String? = null,
    val hasReview: Boolean = false,
    val review: Review? = null,
    val createdAtIst: String? = null,
    val updatedAtIst: String? = null,
    val packingVerifiedAtIst: String? = null,
    val pickupArrivalAtIst: String? = null,
    val deliveryAddress: DeliveryAddressSnapshot? = null,
    val deliveryInstructions: String? = null,
    val includeCutlery: Boolean = false,
    val billingCompanyName: String? = null,
    val billingGstin: String? = null,
    val recipientName: String? = null,
    val recipientPhone: String? = null,
    val deliveryPartnerName: String? = null,
    val deliveryPartnerPhone: String? = null,
    val deliveryPin: String? = null,
    val tableNumber: String? = null,
    val walletAmountUsed: Double = 0.0,
    val amountPayable: Double? = null,
    val flashDiscount: Double = 0.0,
    val mealPackDiscount: Double = 0.0,
    val shareTrackUrl: String? = null,
    val pickupArrivalSignal: String? = null,
    val sealVerified: Boolean = false,
    val progressPercent: Int = 0,
    val stageLabel: String? = null,
    val etaMins: Int? = null,
    val canAddItems: Boolean = false,
    val addonWindowEndsAtIst: String? = null,
    val riderLocation: RiderLocation? = null,
    @SerialName("direct_savings") @JsonNames("directSavings") val directSavings: DirectSavings? = null,
    /** v4.3: wallet credit given because the order ran late (0 = none). */
    @SerialName("delay_apology_amount") @JsonNames("delayApologyAmount") val delayApologyAmount: Double = 0.0,
    @SerialName("delay_apology_credited_at") @JsonNames("delayApologyCreditedAt") val delayApologyCreditedAt: String? = null,
    @SerialName("direct_savings_amount") @JsonNames("directSavingsAmount") val directSavingsAmount: Double = 0.0,
    @SerialName("promised_prep_mins") @JsonNames("promisedPrepMins") val promisedPrepMins: Int? = null,
    @SerialName("estimated_ready_at") @JsonNames("estimatedReadyAt") val estimatedReadyAt: String? = null,
    /** NEW=1, PREPARING=2, READY=3, OUT_FOR_DELIVERY=4, COMPLETED=5, cancelled=0; null before v4.3. */
    @SerialName("status_step") @JsonNames("statusStep") val statusStep: Int? = null,
)

@Serializable data class OrderResponse(val order: Order)

@Serializable
data class UsualItem(val menuItemId: Int, val name: String = "", val price: Double = 0.0, val isAvailable: Boolean = true)

@Serializable data class OrdersResponse(val orders: List<Order> = emptyList(), val yourUsual: List<UsualItem> = emptyList())

@Serializable data class AddonBody(val items: List<OrderLineInput>)
@Serializable data class CancelBody(val reason: String? = null)
@Serializable data class ArrivalBody(val signal: String)
@Serializable data class DishFeedbackIn(val menuItemId: Int, val isPositive: Boolean, val tags: List<String> = emptyList())

@Serializable
data class ReviewBody(
    val foodRating: Int,
    val deliveryRating: Int? = null,
    val tags: List<String>? = null,
    val comment: String? = null,
    val dishFeedback: List<DishFeedbackIn>? = null,
)

@Serializable
data class OrderMessage(val id: Int, val senderRole: String = "", val senderLabel: String = "", val body: String = "", val createdAtIst: String? = null)

@Serializable data class MessagesResponse(val messages: List<OrderMessage> = emptyList(), val presets: List<String> = emptyList())
@Serializable data class MessageBody(val body: String)
@Serializable data class SupportBody(val affectedItemName: String, val issueType: String, val description: String? = null)

// ---------------------------------------------------------------- auth & account
@Serializable data class OtpRequest(val phone: String)
@Serializable data class OtpRequestResponse(val message: String = "", val expiresInSeconds: Int = 0, val devOtp: String? = null)
@Serializable data class OtpVerify(val phone: String, val otp: String)
@Serializable data class RefreshBody(val refreshToken: String)
@Serializable data class TokenPair(val accessToken: String, val refreshToken: String)

@Serializable data class Plan(
    val id: Int = 0,
    val code: String,
    val name: String = "",
    val planType: String = "",
    val price: Double = 0.0,
    val durationDays: Int = 0,
    val mealCredits: Int? = null,
    val maxMealValue: Double? = null,
)

@Serializable data class Subscription(val id: Int, val plan: Plan, val status: String = "", val remainingMeals: Int? = null, val expiresAtIst: String? = null)

@Serializable
data class Me(
    val phone: String,
    val name: String? = null,
    val email: String? = null,
    val loyaltyPoints: Int = 0,
    val totalOrders: Int = 0,
    val companyName: String? = null,
    val gstin: String? = null,
    val walletBalance: Double = 0.0,
    val loyaltyTier: String = "BRONZE",
    val nextTier: String? = null,
    val ordersToNextTier: Int = 0,
    val streakCount: Int = 0,
    val streakGoal: Int = 0,
    val streakBonusPoints: Int = 0,
    val referralCode: String? = null,
    val activeSubscriptions: List<Subscription> = emptyList(),
    val dietaryPrefs: List<String> = emptyList(),
    val defaultSpiceLevel: String? = null,
    /** v4.3: everything saved by ordering direct instead of through an aggregator. */
    @SerialName("lifetime_direct_savings") @JsonNames("lifetimeDirectSavings") val lifetimeDirectSavings: Double = 0.0,
    // v4.5
    val birthMonth: Int? = null,
    val birthDay: Int? = null,
    val allergenLocks: List<String> = emptyList(),
    val ecoOrdersCount: Int = 0,
    val completedOrders: Int = 0,
)

@Serializable
data class MeUpdate(
    val name: String? = null,
    val email: String? = null,
    val companyName: String? = null,
    val gstin: String? = null,
    val dietaryPrefs: List<String>? = null,
    val defaultSpiceLevel: String? = null,
    /** v4.5: the server needs month and day together. Nulls are omitted on the wire. */
    val birthMonth: Int? = null,
    val birthDay: Int? = null,
    val allergenLocks: List<String>? = null,
)
@Serializable data class DeleteAccountBody(val confirmText: String)

@Serializable
data class Address(
    val id: Int,
    val label: String = "Home",
    val recipientName: String = "",
    val recipientPhone: String = "",
    val addressLine1: String = "",
    val addressLine2: String? = null,
    val landmark: String? = null,
    val city: String = "",
    val pincode: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val isDefault: Boolean = false,
    val deliveryPresets: List<String> = emptyList(),
)

@Serializable data class AddressesResponse(val addresses: List<Address> = emptyList())
@Serializable data class AddressResponse(val address: Address)

@Serializable
data class AddressBody(
    val label: String,
    val recipientName: String,
    val recipientPhone: String,
    val addressLine1: String,
    val addressLine2: String? = null,
    val landmark: String? = null,
    val city: String,
    val pincode: String,
    val isDefault: Boolean = false,
    val deliveryPresets: List<String> = emptyList(),
    val lat: Double? = null,
    val lng: Double? = null,
)

@Serializable data class FavoritesBody(val menuItemIds: List<Int>)
@Serializable data class FavoritesResponse(val menuItemIds: List<Int> = emptyList())

@Serializable
data class SavedCreation(
    val id: Int,
    val label: String = "",
    val menuItemId: Int,
    val optionIds: List<Int> = emptyList(),
    val itemTag: String? = null,
    val itemName: String? = null,
    val price: Double? = null,
    val isAvailable: Boolean = true,
)

@Serializable data class CreationsResponse(val creations: List<SavedCreation> = emptyList())
@Serializable data class CreationResponse(val creation: SavedCreation)
@Serializable data class CreationBody(val storeCode: String, val label: String, val menuItemId: Int, val optionIds: List<Int> = emptyList(), val itemTag: String? = null)

// ---------------------------------------------------------------- rewards
@Serializable data class LedgerEntry(val id: Int, val type: String = "", val pointsDelta: Int = 0, val amountDelta: Double = 0.0, val note: String = "", val createdAtIst: String? = null)

@Serializable
data class Rewards(
    val loyaltyPoints: Int = 0,
    val referralCode: String? = null,
    val referralBonusPoints: Int = 0,
    val refereeBonusPoints: Int = 0,
    val totalReferrals: Int = 0,
    val referredBy: Boolean = false,
    val transactions: List<LedgerEntry> = emptyList(),
)

@Serializable data class WalletSummary(val walletBalance: Double = 0.0, val transactions: List<LedgerEntry> = emptyList())
@Serializable data class PlansResponse(val plans: List<Plan> = emptyList())
@Serializable data class ActivatePlanBody(val planCode: String, val paymentMode: String = "WALLET")
@Serializable data class ReferralBody(val code: String)
@Serializable data class ReferralResponse(val ok: Boolean = false, val message: String = "")

// ---------------------------------------------------------------- group cart
@Serializable data class GroupCreateBody(val storeCode: String, val fulfillmentType: String, val hostName: String, val perPersonBudgetCap: Double? = null)
@Serializable data class GroupItemBody(val participantName: String, val menuItemId: Int, val quantity: Int = 1, val optionIds: List<Int> = emptyList(), val note: String? = null)

@Serializable
data class GroupLine(
    val id: Int,
    val menuItemId: Int,
    val name: String? = null,
    val quantity: Int = 1,
    val note: String? = null,
    val unitPrice: Double = 0.0,
    val lineTotal: Double = 0.0,
)

@Serializable data class GroupParticipant(val participantName: String, val itemsTotal: Double = 0.0, val remainingBudget: Double? = null, val items: List<GroupLine> = emptyList())
@Serializable data class GroupTotals(val subtotal: Double = 0.0, val deliveryFee: Double = 0.0, val grandTotal: Double = 0.0, val error: String? = null)
@Serializable data class SplitShare(val participantName: String, val itemsTotal: Double = 0.0, val shareOfFeesAndTax: Double = 0.0, val totalOwed: Double = 0.0)

@Serializable
data class GroupCart(
    val code: String,
    val status: String = "OPEN",
    val fulfillmentType: String = "DELIVERY",
    val storeId: Int = 0,
    val perPersonBudgetCap: Double? = null,
    val isHost: Boolean = false,
    val expiresAtIst: String? = null,
    val version: Int = 0,
    val orderId: Int? = null,
    val participants: List<GroupParticipant> = emptyList(),
    val totals: GroupTotals? = null,
    val splitSummary: List<SplitShare> = emptyList(),
)

@Serializable data class GroupCartResponse(val groupCart: GroupCart)
@Serializable data class GroupAddResponse(val itemId: Int, val editKey: String, val groupCart: GroupCart)
@Serializable data class GroupCheckoutBody(val clientOrderId: String, val paymentMethod: String, val addressId: Int? = null, val tableNumber: String? = null)
@Serializable data class GroupCheckoutResponse(val order: Order, val splitSummary: List<SplitShare> = emptyList(), val code: String = "")

// ---------------------------------------------------------------- public tracking & live frames
@Serializable data class TrackStep(val status: String, val label: String = "", val done: Boolean = false, val current: Boolean = false, val atIst: String? = null)
@Serializable data class TrackItem(val name: String, val quantity: Int)
@Serializable data class TrackStore(val name: String = "", val code: String = "")
@Serializable data class TrackRider(val name: String = "", val lat: Double? = null, val lng: Double? = null, val updatedAtIst: String? = null)

@Serializable
data class PublicTrack(
    val tokenNumber: String = "",
    val status: String = "NEW",
    val fulfillmentType: String = "DELIVERY",
    val progressPercent: Int = 0,
    val stageLabel: String? = null,
    val etaMins: Int? = null,
    val timeline: List<TrackStep> = emptyList(),
    val items: List<TrackItem> = emptyList(),
    val store: TrackStore? = null,
    val rider: TrackRider? = null,
)

/** One frame of `/ws/app` or `/ws/group/{code}`. */
@Serializable
data class LiveFrame(
    val type: String? = null,
    @SerialName("event") val eventName: String? = null,
    val orderId: Int? = null,
    val order: Order? = null,
    /** An [OrderMessage] object on ORDER_MESSAGE; plain text on ORDER_DELAY_APOLOGY. */
    val message: kotlinx.serialization.json.JsonElement? = null,
    val code: String? = null,
    val version: Int? = null,
    val status: String? = null,
    val tokenNumber: String? = null,
    /** ORDER_DELAY_APOLOGY: wallet credit in rupees (0 when the branch gives none). */
    val amount: Double? = null,
    val walletBalance: Double? = null,
    /** v4.3 order frames: the live step, ready time and (only while out for delivery) the PIN. */
    @SerialName("status_step") @JsonNames("statusStep") val statusStep: Int? = null,
    @SerialName("estimated_ready_at") @JsonNames("estimatedReadyAt") val estimatedReadyAt: String? = null,
    @SerialName("delivery_pin") @JsonNames("deliveryPin") val deliveryPin: String? = null,
    /** v3.4.0 RIDER_LOCATION: the rider's fix, when it was taken, and (v4.4 rider route) minutes to the door. */
    val lat: Double? = null,
    val lng: Double? = null,
    val at: String? = null,
    @JsonNames("eta_mins") val etaMins: Int? = null,
) {
    val kind: String get() = type ?: eventName ?: ""

    val orderMessage: OrderMessage?
        get() = (message as? kotlinx.serialization.json.JsonObject)?.let {
            runCatching { SandosJson.decodeFromJsonElement(OrderMessage.serializer(), it) }.getOrNull()
        }

    val messageText: String?
        get() = (message as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
}
