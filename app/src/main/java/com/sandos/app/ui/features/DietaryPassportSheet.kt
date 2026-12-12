package com.sandos.app.ui.features

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sandos.app.data.MeUpdate
import com.sandos.app.domain.features.DIETARY_PASSPORT_TAGS
import com.sandos.app.domain.features.SPICE_LEVEL_OPTIONS
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t

/** Helper returning active dietary preferences (server Me synced with local offline fallback). */
@Composable
fun activeDietaryPrefs(app: AppModel): Pair<List<String>, String?> {
    val account by app.account.state.collectAsState()
    val features by app.deps.featurePrefs.state.collectAsState()
    val prefs = account.me?.dietaryPrefs?.takeIf { it.isNotEmpty() } ?: features.localDietaryPrefs
    val spice = account.me?.defaultSpiceLevel ?: features.localDefaultSpice
    return prefs to spice
}

/** #6 Dietary Passport editor sheet (tags + default spice level). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DietaryPassportSheet(app: AppModel, onDismiss: () -> Unit) {
    val account by app.account.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    val features by app.deps.featurePrefs.state.collectAsState()
    val c = colors

    val initialTags = (account.me?.dietaryPrefs?.takeIf { it.isNotEmpty() } ?: features.localDietaryPrefs).toSet()
    val initialSpice = account.me?.defaultSpiceLevel ?: features.localDefaultSpice

    var tags by remember { mutableStateOf(initialTags) }
    var spice by remember { mutableStateOf(initialSpice) }
    val savedMsg = t("profile.saved")

    Sheet(onDismiss, footer = {
        PrimaryButton(t("profile.save"), {
            val tagList = tags.toList()
            app.deps.featurePrefs.update {
                it.copy(localDietaryPrefs = tagList, localDefaultSpice = spice)
            }
            if (signedIn) {
                app.account.updateProfile(MeUpdate(dietaryPrefs = tagList, defaultSpiceLevel = spice), savedMsg)
            } else {
                app.deps.notice.value = savedMsg
            }
            onDismiss()
        })
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.VerifiedUser, tint = c.veg, background = c.vegTint)
            Spacer(Modifier.width(12.dp))
            Text(t("diet.title"), style = MaterialTheme.typography.titleLarge)
        }
        Text(t("diet.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DIETARY_PASSPORT_TAGS.forEach { tag ->
                Chip(t("diet.tag.$tag"), tag in tags, {
                    tags = if (tag in tags) tags - tag else tags + tag
                }, height = 36.dp)
            }
        }

        SectionTitle(t("diet.defaultSpice"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SPICE_LEVEL_OPTIONS.forEach { level ->
                Chip(
                    t("diet.spice.$level"),
                    spice == level,
                    { spice = if (spice == level) null else level },
                    icon = Icons.Rounded.LocalFireDepartment,
                    iconTint = if (level == "SPICY") c.nonVeg else c.amber,
                    height = 36.dp,
                )
            }
        }
    }
}
