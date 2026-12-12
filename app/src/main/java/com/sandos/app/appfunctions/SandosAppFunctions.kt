package com.sandos.app.appfunctions

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.sandos.app.MainActivity
import com.sandos.app.R
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order
import com.sandos.app.data.YourUsual
import com.sandos.app.domain.features.AppFunctionResult
import com.sandos.app.domain.features.SandosAppFunctionEngine
import com.sandos.app.i18n.tr

/** #17 AppFunctions declaration descriptors & #28 dynamic launcher shortcuts registration. */
data class AppFunctionDescriptor(
    val id: String,
    val titleKey: String,
    val samplePrompt: String,
    val actionUri: String,
)

object SandosAppFunctions {
    val declarations = listOf(
        AppFunctionDescriptor(
            id = "com.sandos.app.SearchMenu",
            titleKey = "appfn.searchTitle",
            samplePrompt = "\"Search crispy chicken sando on Sandos\"",
            actionUri = "sandos://appfunction/search?q=sando",
        ),
        AppFunctionDescriptor(
            id = "com.sandos.app.ReorderUsual",
            titleKey = "appfn.reorderTitle",
            samplePrompt = "\"Reorder my usual on Sandos\"",
            actionUri = "sandos://appfunction/reorder",
        ),
        AppFunctionDescriptor(
            id = "com.sandos.app.GetActiveOrderStatus",
            titleKey = "appfn.statusTitle",
            samplePrompt = "\"Where is my Sandos order?\"",
            actionUri = "sandos://appfunction/status",
        ),
    )

    fun invoke(
        fn: String,
        query: String?,
        items: List<MenuItem>,
        usual: YourUsual?,
        activeOrder: Order?,
        language: String,
    ): AppFunctionResult = when (fn.lowercase()) {
        "search", "searchmenu" -> SandosAppFunctionEngine.searchMenu(query.orEmpty(), items, language)
        "reorder", "reorderusual" -> SandosAppFunctionEngine.reorderUsual(usual, language)
        else -> SandosAppFunctionEngine.getActiveOrderStatus(activeOrder, language)
    }

    /** #28 Registers localized dynamic launcher shortcuts matching shortcuts.xml. */
    fun pushLauncherShortcuts(context: Context, language: String) {
        val specs = listOf(
            Triple("track_order", tr(language, "shortcut.track"), "sandos://action/track"),
            Triple("reorder_usual", tr(language, "shortcut.usual"), "sandos://action/usual"),
            Triple("voice_order", tr(language, "shortcut.voice"), "sandos://action/voice"),
            Triple("group_cart", tr(language, "shortcut.group"), "sandos://action/group"),
        )
        val list = specs.map { (id, label, uri) ->
            ShortcutInfoCompat.Builder(context, id)
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_stat_sandos))
                .setIntent(
                    Intent(Intent.ACTION_VIEW, Uri.parse(uri), context, MainActivity::class.java),
                )
                .build()
        }
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, list) }
    }
}
