package com.sandos.app.ui.features

import com.sandos.app.BrandConfig
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.rememberCameraPositionState
import com.sandos.app.BuildConfig
import com.sandos.app.data.SandosApi
import com.sandos.app.data.features.AutocompleteBody
import com.sandos.app.data.features.MapsPlace
import com.sandos.app.data.features.PlaceSuggestion
import com.sandos.app.data.statusCode
import com.sandos.app.domain.features.MapPoint
import com.sandos.app.domain.features.PickedAddress
import com.sandos.app.domain.features.PlacesSession
import com.sandos.app.domain.features.ReverseGeocodeDebouncer
import com.sandos.app.domain.features.canGeocode
import com.sandos.app.domain.features.pickedAddress
import com.sandos.app.domain.features.shouldAutocomplete
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** Where the picker opens without a saved pin: central Chennai, as the server biases its search. */
val PICKER_DEFAULT_CENTER = MapPoint(BrandConfig.FALLBACK_BRANCH_LAT, BrandConfig.FALLBACK_BRANCH_LNG)

/**
 * Full-screen delivery-location picker. With a Maps key it is a pin-drop map: the pin stays in the middle,
 * and each time the camera stops a debounced reverse-geocode reads the address under it. The search box uses
 * the server's Places proxy (one session token per search) with or without a key.
 */
@Composable
fun MapAddressPicker(api: SandosApi, start: MapPoint?, onPicked: (PickedAddress) -> Unit, onDismiss: () -> Unit) {
    val c = colors
    val scope = rememberCoroutineScope()
    val hasMap = BuildConfig.GOOGLE_MAPS_API_KEY.isNotBlank()
    val session = remember { PlacesSession() }
    var placesOn by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var noResults by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf<MapsPlace?>(null) }
    var locating by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val camera = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom((start ?: PICKER_DEFAULT_CENTER).toLatLng(), if (start != null) 17f else 13f)
    }

    val debouncer = remember {
        ReverseGeocodeDebouncer(
            scope,
            lookup = { p: MapPoint -> api.mapsReverseGeocode(p.lat, p.lng) },
            onResult = { _, place: MapsPlace ->
                current = place
                locating = false
                failed = false
            },
            onError = { _, _ ->
                locating = false
                failed = true
            },
        )
    }
    DisposableEffect(Unit) { onDispose { debouncer.cancel() } }

    LaunchedEffect(Unit) {
        placesOn = try {
            api.mapsConfig().placesEnabled
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            true // the calls themselves say if search is off
        }
    }

    // onCameraIdle: the camera has stopped, so look up what is under the pin (debounced 600 ms).
    if (hasMap) {
        LaunchedEffect(camera) {
            snapshotFlow { camera.isMoving }.distinctUntilChanged().filter { !it }.collect {
                if (debouncer.submit(camera.position.target.toMapPoint())) locating = true
            }
        }
    }

    // Autocomplete while typing, all in one session; a short pause keeps each keystroke from being a call.
    LaunchedEffect(query) {
        noResults = false
        if (!shouldAutocomplete(query)) {
            suggestions = emptyList()
            if (query.isBlank()) session.reset()
            return@LaunchedEffect
        }
        delay(300)
        searching = true
        try {
            suggestions = api.mapsAutocomplete(AutocompleteBody(query.trim(), session.tokenForQuery())).suggestions
            noResults = suggestions.isEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.statusCode() == 503) placesOn = false
            suggestions = emptyList()
        } finally {
            searching = false
        }
    }

    fun show(place: MapsPlace) {
        val point = MapPoint(place.lat, place.lng)
        debouncer.markKnown(point)
        current = place
        failed = false
        locating = false
        query = ""
        suggestions = emptyList()
        if (hasMap) scope.launch { camera.animate(CameraUpdateFactory.newLatLngZoom(point.toLatLng(), 17f), 600) }
    }

    fun choose(s: PlaceSuggestion) {
        scope.launch {
            locating = true
            try {
                show(api.mapsPlace(s.placeId, session.finish()))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                locating = false
                failed = true
            }
        }
    }

    fun geocodeTyped() {
        val text = query.trim()
        if (!canGeocode(text)) return
        suggestions.firstOrNull()?.let { choose(it); return }
        scope.launch {
            locating = true
            try {
                show(api.mapsGeocode(text))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                locating = false
                noResults = true
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(c.canvas).statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = t("common.back"), tint = c.ink) }
                Text(t("picker.title"), style = MaterialTheme.typography.titleLarge, color = c.ink)
            }
            if (placesOn) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(200) },
                    placeholder = { Text(t("picker.search")) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = c.inkMuted) },
                    trailingIcon = {
                        when {
                            searching -> CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                            query.isNotEmpty() -> IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = null, tint = c.inkMuted) }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { geocodeTyped() }),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.hairline, cursorColor = c.accent),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            } else {
                Text(t("picker.searchOff"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted, modifier = Modifier.padding(horizontal = 16.dp))
            }

            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                if (hasMap) {
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = camera,
                        properties = MapProperties(mapStyleOptions = rememberMapStyle(c.isDark), isBuildingEnabled = false),
                        uiSettings = MapUiSettings(compassEnabled = false, mapToolbarEnabled = false, myLocationButtonEnabled = false, tiltGesturesEnabled = false, zoomControlsEnabled = false),
                    )
                    // The pin stays in the middle; its tip marks the spot looked up.
                    Icon(
                        Icons.Rounded.Place, contentDescription = null, tint = PIN_EMBER,
                        modifier = Modifier.align(Alignment.Center).size(44.dp).offset(y = (-20).dp),
                    )
                } else if (suggestions.isEmpty()) {
                    Text(t("picker.noMap"), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted, modifier = Modifier.align(Alignment.Center).padding(24.dp))
                }
                if (suggestions.isNotEmpty() || noResults) {
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 320.dp).padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(12.dp)).background(c.card).border(1.dp, c.hairline, RoundedCornerShape(12.dp)),
                    ) {
                        if (noResults) item { Text(t("picker.noResults"), color = c.inkMuted, modifier = Modifier.padding(14.dp)) }
                        items(suggestions, key = { it.placeId }) { s ->
                            Row(
                                Modifier.fillMaxWidth().clickable { choose(s) }.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Place, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(18.dp))
                                Column(Modifier.padding(start = 10.dp)) {
                                    Text(s.mainText.ifBlank { s.text }, style = MaterialTheme.typography.titleSmall, color = c.ink)
                                    if (s.secondaryText.isNotBlank()) Text(s.secondaryText, style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                                }
                            }
                        }
                    }
                }
            }

            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    locating -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(14.dp), color = c.accent, strokeWidth = 2.dp)
                        Text(t("picker.locating"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                    failed -> Text(t("picker.error"), style = MaterialTheme.typography.bodySmall, color = c.nonVeg)
                    current != null -> Text(current!!.formattedAddress, style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    hasMap -> Text(t("picker.hint"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                }
                PrimaryButton(
                    t("picker.confirm"),
                    { current?.let { onPicked(pickedAddress(it)) } },
                    enabled = current != null && !locating,
                    icon = Icons.Rounded.Place,
                )
            }
        }
    }
}
