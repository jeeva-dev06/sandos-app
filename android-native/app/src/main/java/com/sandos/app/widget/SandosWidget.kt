package com.sandos.app.widget

import com.sandos.app.BrandConfig
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.sandos.app.MainActivity
import com.sandos.app.data.Order
import com.sandos.app.data.SandosJson
import com.sandos.app.data.TodaysOffer
import com.sandos.app.data.YourUsual
import com.sandos.app.domain.ACTIVE_STATUSES
import com.sandos.app.domain.usualSummary
import com.sandos.app.i18n.tr
import kotlinx.serialization.Serializable

@Serializable
data class SandosWidgetSnapshot(
    val language: String = "en",
    val activeOrderId: Int? = null,
    val activeToken: String? = null,
    val activeStage: String? = null,
    val activeEtaMins: Int? = null,
    val deliveryPin: String? = null,
    val offerTitle: String? = null,
    val usualSummary: String? = null,
)

object WidgetSnapshotStore {
    private const val PREF_NAME = "sandos_widget_snapshot"
    private const val KEY_JSON = "snapshot_json"

    fun read(context: Context): SandosWidgetSnapshot {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_JSON, null)
            ?: return SandosWidgetSnapshot()
        return runCatching { SandosJson.decodeFromString(SandosWidgetSnapshot.serializer(), raw) }
            .getOrDefault(SandosWidgetSnapshot())
    }

    suspend fun sync(
        context: Context,
        language: String,
        orders: List<Order>,
        offer: TodaysOffer?,
        usual: YourUsual?,
    ) {
        val active = orders.firstOrNull { it.status in ACTIVE_STATUSES }
        val snap = SandosWidgetSnapshot(
            language = language,
            activeOrderId = active?.id,
            activeToken = active?.tokenNumber,
            activeStage = active?.let { tr(language, "tracker.status.${it.status}") },
            activeEtaMins = active?.etaMins,
            deliveryPin = active?.deliveryPin,
            offerTitle = offer?.let { if (language == "ta" && it.titleTa.isNotBlank()) it.titleTa else it.title },
            usualSummary = usual?.let { usualSummary(it, language) },
        )
        val encoded = SandosJson.encodeToString(SandosWidgetSnapshot.serializer(), snap)
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString(KEY_JSON, encoded).apply()
        runCatching { SandosWidget().updateAll(context) }
    }
}

class SandosWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetSnapshotStore.read(context)
        provideContent {
            SandosWidgetContent(context, snap)
        }
    }
}

@Composable
private fun SandosWidgetContent(context: Context, snap: SandosWidgetSnapshot) {
    val lang = snap.language
    val ember = ColorProvider(Color(0xFFE8501A))
    val ink = ColorProvider(Color(0xFF171412))
    val muted = ColorProvider(Color(0xFF6E6760))
    val card = ColorProvider(Color(0xFFF7F5F2))
    val white = ColorProvider(Color.White)
    val green = ColorProvider(Color(0xFF15803D))

    val activeId = snap.activeOrderId
    val primaryIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse(if (activeId != null) "sandos://tracker/$activeId" else "sandos://action/usual"),
        context,
        MainActivity::class.java,
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    Column(
        GlanceModifier.fillMaxSize().background(card).cornerRadius(18.dp).padding(14.dp)
            .clickable(actionStartActivity(primaryIntent)),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Text(
                BrandConfig.BRAND_NAME.uppercase(),
                style = TextStyle(color = ember, fontWeight = FontWeight.Bold, fontSize = 12.sp),
            )
            Spacer(GlanceModifier.defaultWeight())
            if (activeId != null) {
                Text(
                    "#${snap.activeToken.orEmpty().removePrefix("#")}",
                    style = TextStyle(color = green, fontWeight = FontWeight.Bold, fontSize = 12.sp),
                )
            } else {
                Text(
                    tr(lang, "widget.directBadge"),
                    style = TextStyle(color = green, fontWeight = FontWeight.Medium, fontSize = 11.sp),
                )
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        if (activeId != null) {
            Text(
                snap.activeStage ?: tr(lang, "tracker.title"),
                style = TextStyle(color = ink, fontWeight = FontWeight.Bold, fontSize = 17.sp),
                maxLines = 1,
            )
            val etaLine = listOfNotNull(
                snap.activeEtaMins?.let { tr(lang, "tracker.eta", "n" to it) },
                snap.deliveryPin?.let { "PIN: $it" },
            ).joinToString(" · ")
            if (etaLine.isNotBlank()) {
                Spacer(GlanceModifier.height(4.dp))
                Text(etaLine, style = TextStyle(color = muted, fontSize = 13.sp), maxLines = 1)
            }
            Spacer(GlanceModifier.height(10.dp))
            Box(
                GlanceModifier.fillMaxWidth().background(ember).cornerRadius(10.dp).padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    tr(lang, "widget.trackLive"),
                    style = TextStyle(color = white, fontWeight = FontWeight.Bold, fontSize = 13.sp),
                )
            }
        } else {
            Text(
                snap.offerTitle ?: tr(lang, "widget.idleTitle"),
                style = TextStyle(color = ink, fontWeight = FontWeight.Bold, fontSize = 15.sp),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(3.dp))
            Text(
                snap.usualSummary ?: tr(lang, "widget.idleSub"),
                style = TextStyle(color = muted, fontSize = 12.sp),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(10.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                Box(
                    GlanceModifier.defaultWeight().background(ember).cornerRadius(10.dp).padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tr(lang, "widget.reorderCta"),
                        style = TextStyle(color = white, fontWeight = FontWeight.Bold, fontSize = 12.sp),
                    )
                }
                Spacer(GlanceModifier.width(8.dp))
                val voiceIntent = Intent(Intent.ACTION_VIEW, Uri.parse("sandos://action/voice"), context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                Box(
                    GlanceModifier.background(ColorProvider(Color(0xFFFFF0E8))).cornerRadius(10.dp)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .clickable(actionStartActivity(voiceIntent)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tr(lang, "widget.voiceCta"),
                        style = TextStyle(color = ember, fontWeight = FontWeight.Bold, fontSize = 12.sp),
                    )
                }
            }
        }
    }
}
