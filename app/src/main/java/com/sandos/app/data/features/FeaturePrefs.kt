package com.sandos.app.data.features

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sandos.app.data.SandosJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable

/** Persistent v3.0 feature preferences (kept separate from core auth/cart settings for clean modularity). */
@Serializable
data class FeatureSettings(
    // Milestone 1
    val truePriceMode: Boolean = false,
    val localDietaryPrefs: List<String> = emptyList(),
    val localDefaultSpice: String? = null,
    val rainDemoMode: Boolean = false,
    val excludedUsualOrderIds: Set<Int> = emptySet(),

    // Milestone 2
    val seniorSimpleMode: Boolean = false,
    val gymNutritionMode: Boolean = false,
    val biometricLockEnabled: Boolean = false,

    // Milestone 3
    val stampCount: Int = 0,
    val stampRedeemedCount: Int = 0,
    val scratchedOrderIds: Set<Int> = emptySet(),
    val scratchPerks: List<ScratchPerkRecord> = emptyList(),
    val birthMonth: Int? = null,
    val birthDay: Int? = null,
    val birthdayTreatClaimedYear: Int? = null,
    val tasteLabVotes: Map<String, String> = emptyMap(),
    val ecoOrdersSaved: Int = 0,
    val groupPaidParticipants: Map<String, Set<String>> = emptyMap(),
    val allergenHardLockEnabled: Boolean = false,
    val lockedAllergens: Set<String> = emptySet(),
    val tippedOrders: Map<Int, Double> = emptyMap(),
    val boxQrClaimedCodes: Set<String> = emptySet(),
    val lastAbandonedNudgeEpochMs: Long = 0L,

    // Milestone 4
    val lunchSchedule: LunchScheduleConfig = LunchScheduleConfig(),
    val curbsideVehicleTag: String = "",
    val weatherOverride: String? = null, // null | HOT | RAINY
    val nightOwlDemoMode: Boolean = false,
    val basementLiteOverride: Boolean? = null, // null = auto, true/false = manual
    val giftVouchers: List<GiftVoucherRecord> = emptyList(),
    val dineInTabOrderId: Int? = null,
)

@Serializable
data class ScratchPerkRecord(
    val id: String,
    val orderId: Int,
    val titleEn: String,
    val titleTa: String,
    val code: String,
    val expiresAtEpochMs: Long,
    val redeemed: Boolean = false,
)

@Serializable
data class LunchScheduleConfig(
    val enabled: Boolean = false,
    val slotLabel: String = "12:30 PM",
    val dishId: Int? = null,
    val dishName: String = "",
    val addressLabel: String = "Work",
    val skippedIsoDate: String? = null,
)

@Serializable
data class GiftVoucherRecord(
    val code: String,
    val amount: Double,
    val recipientName: String,
    val message: String,
    val createdAtEpochMs: Long,
    val redeemed: Boolean = false,
)

interface FeaturePrefs {
    val state: StateFlow<FeatureSettings>
    val value: FeatureSettings get() = state.value
    fun update(change: (FeatureSettings) -> FeatureSettings)
}

class MemoryFeaturePrefs(initial: FeatureSettings = FeatureSettings()) : FeaturePrefs {
    override val state = MutableStateFlow(initial)
    override fun update(change: (FeatureSettings) -> FeatureSettings) {
        state.value = change(state.value)
    }
}

private val Context.featureDataStore by preferencesDataStore("sandos_features_v3")

class FeaturePrefsStore(private val context: Context, private val scope: CoroutineScope) : FeaturePrefs {
    private val key = stringPreferencesKey("settings_json")
    private val mutable = MutableStateFlow(load())
    override val state: StateFlow<FeatureSettings> = mutable

    private fun load(): FeatureSettings = runBlocking {
        val raw = context.featureDataStore.data.first()[key] ?: return@runBlocking FeatureSettings()
        runCatching { SandosJson.decodeFromString(FeatureSettings.serializer(), raw) }.getOrDefault(FeatureSettings())
    }

    override fun update(change: (FeatureSettings) -> FeatureSettings) {
        mutable.value = change(mutable.value)
        scope.launch {
            val encoded = SandosJson.encodeToString(FeatureSettings.serializer(), mutable.value)
            context.featureDataStore.edit { it[key] = encoded }
        }
    }
}
