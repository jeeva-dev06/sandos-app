package com.sandos.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.security.GeneralSecurityException

/** Tokens, encrypted at rest with a Keystore-backed key. */
class SecureTokenStore(context: Context) : TokenStore {
    private val prefs: SharedPreferences = open(context.applicationContext)

    private fun open(context: Context): SharedPreferences {
        fun create(): SharedPreferences = EncryptedSharedPreferences.create(
            context,
            FILE,
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        return try {
            create()
        } catch (_: GeneralSecurityException) {
            context.deleteSharedPreferences(FILE) // key lost (restore, reset): sign in again
            create()
        } catch (_: java.io.IOException) {
            context.deleteSharedPreferences(FILE)
            create()
        }
    }

    override fun read(): TokenPair? {
        val access = prefs.getString("access", null) ?: return null
        val refresh = prefs.getString("refresh", null) ?: return null
        return TokenPair(access, refresh)
    }

    override fun write(tokens: TokenPair) {
        prefs.edit().putString("access", tokens.accessToken).putString("refresh", tokens.refreshToken).commit()
    }

    override fun clear() {
        prefs.edit().clear().commit()
    }

    private companion object {
        const val FILE = "sandos_session"
    }
}

data class Settings(
    val serverUrl: String? = null,
    val language: String = "en",
    val theme: String = "system",
    val storeCode: String? = null,
    val mode: String = "DELIVERY",
    val tableNumber: String = "",
    val cartJson: String = "",
    val participantName: String = "",
    val groupKeysJson: String = "",
)

interface Preferences {
    val settings: StateFlow<Settings>
    val value: Settings get() = settings.value
    fun update(change: (Settings) -> Settings)
}

class MemoryPreferences(initial: Settings = Settings()) : Preferences {
    override val settings = MutableStateFlow(initial)
    override fun update(change: (Settings) -> Settings) {
        settings.value = change(settings.value)
    }
}

private val Context.dataStore by preferencesDataStore("sandos_settings")

/** Persisted preferences, exposed as a state flow so the UI reacts immediately. */
class SettingsStore(private val context: Context, private val scope: CoroutineScope) : Preferences {
    private val keys = listOf("serverUrl", "language", "theme", "storeCode", "mode", "tableNumber", "cart", "participant", "groupKeys")
        .associateWith { stringPreferencesKey(it) }

    private val state = MutableStateFlow(load())
    override val settings: StateFlow<Settings> = state

    private fun load(): Settings = runBlocking {
        val p = context.dataStore.data.first()
        fun get(name: String) = p[keys.getValue(name)]
        Settings(
            serverUrl = get("serverUrl"),
            language = get("language") ?: "en",
            theme = get("theme") ?: "system",
            storeCode = get("storeCode"),
            mode = get("mode") ?: "DELIVERY",
            tableNumber = get("tableNumber").orEmpty(),
            cartJson = get("cart").orEmpty(),
            participantName = get("participant").orEmpty(),
            groupKeysJson = get("groupKeys").orEmpty(),
        )
    }

    override fun update(change: (Settings) -> Settings) {
        state.value = change(state.value)
        scope.launch {
            context.dataStore.edit { p ->
                // Read here, not when queued, so writes that run out of order still save the latest.
                val next = state.value
                fun put(name: String, v: String?) {
                    val key = keys.getValue(name)
                    if (v == null) p.remove(key) else p[key] = v
                }
                put("serverUrl", next.serverUrl)
                put("language", next.language)
                put("theme", next.theme)
                put("storeCode", next.storeCode)
                put("mode", next.mode)
                put("tableNumber", next.tableNumber)
                put("cart", next.cartJson)
                put("participant", next.participantName)
                put("groupKeys", next.groupKeysJson)
            }
        }
    }
}
