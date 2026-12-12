package com.sandos.app

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sandos.app.data.Network
import com.sandos.app.data.SecureTokenStore
import com.sandos.app.data.SettingsStore
import com.sandos.app.domain.DeepLink
import com.sandos.app.domain.parseDeepLink
import com.sandos.app.state.AccountViewModel
import com.sandos.app.data.CatalogCache
import com.sandos.app.data.CatalogSyncManager
import com.sandos.app.data.features.FeaturePrefsStore
import com.sandos.app.state.CartViewModel
import com.sandos.app.state.Deps
import com.sandos.app.state.GroupViewModel
import com.sandos.app.state.MenuViewModel
import com.sandos.app.state.OrdersViewModel
import com.sandos.app.state.PersonalViewModel
import com.sandos.app.state.RewardsViewModel
import com.sandos.app.ui.SandosRoot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

class SandosApp : Application() {
    lateinit var deps: Deps
        private set
    lateinit var network: Network
        private set

    override fun onCreate() {
        super.onCreate()
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = SettingsStore(this, ioScope)
        val featurePrefs = FeaturePrefsStore(this, ioScope)
        val tokens = SecureTokenStore(this)
        network = Network(tokens, baseUrl = { prefs.value.serverUrl ?: BuildConfig.DEFAULT_API_URL }) { deps.signedIn.value = false }
        val sync = CatalogSyncManager(network.api, CatalogCache.from(this), { prefs.value.serverUrl ?: BuildConfig.DEFAULT_API_URL })
        deps = Deps(network.api, tokens, prefs, sync, featurePrefs)
    }
}

class MainActivity : ComponentActivity() {
    private val link = MutableStateFlow<DeepLink?>(null)

    private val factory: ViewModelProvider.Factory by lazy {
        val deps = (application as SandosApp).deps
        viewModelFactory {
            initializer { MenuViewModel(deps, BuildConfig.VERSION_NAME) }
            initializer { CartViewModel(deps) }
            initializer { AccountViewModel(deps) }
            initializer { OrdersViewModel(deps) }
            initializer { GroupViewModel(deps) }
            initializer { RewardsViewModel(deps) }
            initializer { PersonalViewModel(deps) }
        }
    }

    private inline fun <reified T : ViewModel> model() = viewModels<T> { factory }

    private val menu by model<MenuViewModel>()
    private val cart by model<CartViewModel>()
    private val account by model<AccountViewModel>()
    private val orders by model<OrdersViewModel>()
    private val group by model<GroupViewModel>()
    private val rewards by model<RewardsViewModel>()
    private val personal by model<PersonalViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setBackgroundDrawableResource(R.color.canvas)
        if (savedInstanceState == null) link.value = parseDeepLink(intent?.dataString)
        val app = application as SandosApp
        setContent {
            SandosRoot(app.deps, app.network, menu, cart, account, orders, group, rewards, personal, link)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        link.value = parseDeepLink(intent.dataString)
    }
}
