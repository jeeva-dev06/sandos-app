package com.sandos.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.sandos.app.data.GroupSplit
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.theme.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Loads a bill split on demand and shows it in [GroupUpiSplitSheet]; a backend without the endpoint just says so. */
@Composable
fun SplitBillButton(
    app: AppModel,
    modifier: Modifier = Modifier.fillMaxWidth(),
    paymentMethod: String? = null,
    loader: suspend () -> GroupSplit,
) {
    val scope = rememberCoroutineScope()
    var split by remember { mutableStateOf<GroupSplit?>(null) }
    var loading by remember { mutableStateOf(false) }
    val unavailable = t("split.unavailable")
    SecondaryButton(
        t("split.open"),
        {
            if (!loading) {
                loading = true
                scope.launch {
                    try {
                        split = loader()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        app.deps.notice.value = unavailable
                    } finally {
                        loading = false
                    }
                }
            }
        },
        modifier,
        enabled = !loading,
    )
    split?.let { GroupUpiSplitSheet(app, it, paymentMethod = paymentMethod) { split = null } }
}
