package com.sandos.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t
import com.sandos.app.ui.theme.withAppLanguage

/** Minimum tap target used everywhere. */
val TAP = 48.dp
val CardShape = RoundedCornerShape(16.dp)
val PillShape = RoundedCornerShape(999.dp)

/** Soft warm shadow in light mode; dark mode is separated by hairlines instead. */
@Composable
fun Modifier.softShadow(elevation: Dp, shape: Shape = CardShape): Modifier {
    val c = colors
    return if (c.isDark) this else shadow(elevation, shape, clip = false, ambientColor = c.shadow, spotColor = c.shadow)
}

/** Diagonal sweep used by skeleton loaders. */
fun Modifier.shimmer(shape: Shape = RoundedCornerShape(12.dp)): Modifier = composed {
    val c = colors
    val sweep by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -400f, targetValue = 1200f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "sweep",
    )
    val highlight = if (c.isDark) c.hairline else Color.White.copy(alpha = 0.75f)
    clip(shape).background(c.cardSunken).background(
        Brush.linearGradient(
            listOf(Color.Transparent, highlight, Color.Transparent),
            start = Offset(sweep, 0f), end = Offset(sweep + 400f, 400f),
        ),
    )
}

@Composable
fun SandosCard(
    modifier: Modifier = Modifier,
    color: Color? = null,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    border: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth().softShadow(2.dp),
        shape = CardShape,
        color = color ?: colors.card,
        border = BorderStroke(1.dp, border ?: colors.hairline),
    ) {
        Column(
            modifier = Modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(padding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/**
 * Text that never silently cuts a label short: it first falls back through shorter [candidates], then steps
 * its font down to [minScale], then (when [maxLines] allows) wraps onto another line at full size and shrinks
 * again. Only when all of that fails does it ellipsize. Used for buttons, tabs and one-line status text that
 * must survive Tamil labels and a 1.3x system font on a 360dp phone.
 */
@Composable
fun FitText(
    candidates: List<String>,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    minScale: Float = 0.8f,
    maxLines: Int = 1,
    textAlign: TextAlign? = null,
) {
    var index by remember(candidates) { mutableIntStateOf(0) }
    var scale by remember(candidates) { mutableFloatStateOf(1f) }
    var lines by remember(candidates) { mutableIntStateOf(1) }
    val sized = if (style.fontSize.isSpecified) style.copy(fontSize = style.fontSize * scale) else style
    Text(
        candidates[index.coerceIn(0, candidates.lastIndex)], modifier,
        color = color, style = sized, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = textAlign,
        onTextLayout = { r ->
            val cut = r.hasVisualOverflow || (0 until r.lineCount).any { r.isLineEllipsized(it) }
            if (cut) when {
                index < candidates.lastIndex -> index++
                scale > minScale + 0.001f -> scale = (scale - 0.05f).coerceAtLeast(minScale)
                lines < maxLines -> { lines++; scale = 1f }
            }
        },
    )
}

@Composable
fun FitText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, minScale: Float = 0.8f, maxLines: Int = 1, textAlign: TextAlign? = null) =
    FitText(listOf(text), style, color, modifier, minScale, maxLines, textAlign)

/** The ember call to action. A gradient fill, a tabular label, an optional icon. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    color: Color? = null,
) {
    val c = colors
    val fill = when {
        !enabled -> Brush.linearGradient(listOf(c.cardSunken, c.cardSunken))
        color != null -> Brush.linearGradient(listOf(color, color))
        else -> c.accentGradient
    }
    Box(
        modifier.fillMaxWidth().heightIn(min = 52.dp)
            .then(if (enabled) Modifier.softShadow(4.dp, RoundedCornerShape(14.dp)) else Modifier)
            .clip(RoundedCornerShape(14.dp)).background(fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tint = if (enabled) c.onAccent else c.inkMuted
            if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            FitText(text, MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize), tint, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val c = colors
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = c.card,
        border = BorderStroke(1.dp, c.hairline),
        modifier = modifier.heightIn(min = 44.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            val tint = if (enabled) c.ink else c.inkMuted.copy(alpha = 0.6f)
            if (icon != null) Icon(icon, contentDescription = null, tint = if (enabled) c.accent else tint, modifier = Modifier.size(18.dp))
            FitText(text, MaterialTheme.typography.labelLarge, tint, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

/** A quiet ember text action, e.g. "Change". */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).heightIn(min = 36.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = colors.accent)
        if (icon != null) Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
    }
}

/** Compact pill chip with optional leading icon or custom leading content. */
@Composable
fun Chip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    height: Dp = 36.dp,
    leading: (@Composable () -> Unit)? = null,
) {
    val c = colors
    val bg by animateColorAsState(if (selected) c.accentTint else c.card, label = "chipBg")
    val edge by animateColorAsState(if (selected) c.accent else c.hairline, label = "chipEdge")
    Row(
        Modifier.height(height).clip(PillShape).background(bg).border(1.dp, edge, PillShape)
            .toggleable(value = selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() })
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        leading?.invoke()
        if (icon != null) Icon(icon, contentDescription = null, tint = iconTint ?: if (selected) c.accent else c.inkMuted, modifier = Modifier.size(16.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = when {
                !enabled -> c.inkMuted.copy(alpha = 0.5f)
                selected -> c.accent
                else -> c.ink
            },
            maxLines = 1,
        )
    }
}

/** Rounded track with an animated, elevated sliding pill. */
@Composable
fun Segmented(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector>? = null,
    height: Dp = 44.dp,
) {
    val c = colors
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    BoxWithConstraints(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(12.dp)).background(c.cardSunken).padding(3.dp)) {
        val segment = maxWidth / options.size
        // Icons give way before labels do: on a 360dp phone three segments cannot carry both.
        val roomForIcons = segment >= 116.dp
        val x by animateDpAsState(segment * index, spring(dampingRatio = 0.8f, stiffness = 500f), label = "segment")
        Box(
            Modifier.offset(x = x).width(segment).fillMaxHeight()
                .softShadow(2.dp, RoundedCornerShape(10.dp))
                .clip(RoundedCornerShape(10.dp)).background(if (c.isDark) c.elevated else c.card),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, (value, label) ->
                val on = i == index
                val tint by animateColorAsState(if (on) c.ink else c.inkMuted, label = "segTint")
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                        .toggleable(value = on, role = Role.Tab) { onSelect(value) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    icons?.getOrNull(i)?.takeIf { roomForIcons }?.let {
                        Icon(it, contentDescription = null, tint = if (on) c.accent else c.inkMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    FitText(label, MaterialTheme.typography.labelLarge.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold), tint, minScale = 0.62f, modifier = Modifier.padding(horizontal = 2.dp))
                }
            }
        }
    }
}

/** The green/red square-and-dot mark used on Indian menus (FSSAI). */
@Composable
fun VegMark(isVeg: Boolean, size: Dp = 14.dp) {
    val tint = if (isVeg) colors.veg else colors.nonVeg
    val vegLabel = if (isVeg) t("a11y.veg") else t("a11y.nonVeg")
    Box(
        Modifier.size(size).border(1.5.dp, tint, RoundedCornerShape(3.dp)).background(colors.card, RoundedCornerShape(3.dp))
            .semantics { contentDescription = vegLabel },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(size * 0.43f).background(tint, CircleShape)) }
}

/** Small rounded pill: "★ Bestseller", "Spicy", "Required". */
@Composable
fun MicroBadge(text: String, tint: Color, background: Color, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(6.dp)).background(background).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Stepper(quantity: Int, onChange: (Int) -> Unit, canAdd: Boolean = true, compact: Boolean = false, filled: Boolean = false) {
    val c = colors
    val less = t("a11y.decrease")
    val more = t("a11y.increase")
    val haptic = LocalHapticFeedback.current
    val box = if (compact) 32.dp else 40.dp
    val tint = if (filled) c.onAccent else c.accent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clip(RoundedCornerShape(10.dp))
            .then(if (filled) Modifier.background(c.accentGradient) else Modifier.background(c.accentTint).border(1.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))),
    ) {
        Box(
            Modifier.size(box).clickable(role = Role.Button) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(-1) }
                .semantics { contentDescription = less },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Remove, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp)) }
        Text("$quantity", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = tint, modifier = Modifier.width(if (compact) 20.dp else 24.dp), textAlign = TextAlign.Center)
        Box(
            Modifier.size(box).clickable(enabled = canAdd, role = Role.Button) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(1) }
                .semantics { contentDescription = more },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Add, contentDescription = null, tint = if (canAdd) tint else tint.copy(alpha = 0.4f), modifier = Modifier.size(18.dp)) }
    }
}

/** Coil image with crossfade, a shimmer while loading and a lettered fallback. */
@Composable
fun DishImage(
    url: String?,
    name: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    scrim: Boolean = false,
    dimmed: Boolean = false,
) {
    val c = colors
    val context = LocalContext.current
    val lite = com.sandos.app.ui.theme.LocalBasementLite.current
    Box(modifier.clip(shape).background(c.cardSunken), contentAlignment = Alignment.Center) {
        val fallback: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().background(c.warmGradient), contentAlignment = Alignment.Center) {
                Text(name.take(1).uppercase(), style = MaterialTheme.typography.displaySmall, color = c.accent.copy(alpha = 0.55f))
            }
        }
        if (url == null || lite) {
            fallback()
        } else {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context).data(url).crossfade(260).build(),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                loading = { Box(Modifier.fillMaxSize().shimmer(RoundedCornerShape(0.dp))) },
                error = { fallback() },
            )
        }
        if (scrim) {
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.38f))))
        }
        if (dimmed) Box(Modifier.matchParentSize().background(c.canvas.copy(alpha = 0.55f)))
    }
}

/** Circular tinted badge holding an icon; used on every settings and summary row. */
@Composable
fun IconBadge(icon: ImageVector, tint: Color? = null, background: Color? = null, size: Dp = 36.dp, iconSize: Dp = 20.dp, shape: Shape = CircleShape) {
    Box(Modifier.size(size).clip(shape).background(background ?: colors.accentTint), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint ?: colors.accent, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null, icon: ImageVector? = null) {
    val c = colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = TAP).clip(RoundedCornerShape(10.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconBadge(icon, tint = if (checked) c.accent else c.inkMuted, background = if (checked) c.accentTint else c.cardSunken, size = 34.dp, iconSize = 18.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = c.onAccent, checkedTrackColor = c.accent,
                uncheckedThumbColor = c.inkMuted, uncheckedTrackColor = c.cardSunken, uncheckedBorderColor = c.hairline,
            ),
        )
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    icon: ImageVector? = null,
) {
    val c = colors
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(20.dp)) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(12.dp),
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.accent, unfocusedBorderColor = c.hairline, focusedLabelColor = c.accent,
            unfocusedLabelColor = c.inkMuted, cursorColor = c.accent, focusedContainerColor = c.card, unfocusedContainerColor = c.card,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun KeyValue(label: String, value: String, valueColor: Color? = null, strong: Boolean = false, muted: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
        Text(label, style = style, color = if (muted) colors.inkMuted else colors.ink, modifier = Modifier.weight(1f))
        Text(value, style = style.copy(fontWeight = if (strong) FontWeight.ExtraBold else FontWeight.SemiBold), color = valueColor ?: colors.ink)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = colors.ink, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun HairlineDivider(modifier: Modifier = Modifier, start: Dp = 0.dp) {
    Box(modifier.fillMaxWidth().padding(start = start).height(1.dp).background(colors.hairline))
}

/** Receipt-style dashed rule. */
@Composable
fun DashedDivider(modifier: Modifier = Modifier) {
    val line = colors.hairline
    Canvas(modifier.fillMaxWidth().height(1.dp)) {
        drawLine(line, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
    }
}

/** Breathing live dot. */
@Composable
fun PulseDot(color: Color, size: Dp = 8.dp) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f, targetValue = 2.2f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "ring",
    )
    Box(Modifier.size(size * 2.2f), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).scale(pulse).background(color.copy(alpha = (2.2f - pulse) / 3f), CircleShape))
        Box(Modifier.size(size).background(color, CircleShape))
    }
}

/** Illustrated empty state: an icon medallion, a title and an optional action. */
@Composable
fun EmptyState(message: String, action: String? = null, icon: ImageVector = Icons.Rounded.RestaurantMenu, title: String? = null, onAction: () -> Unit = {}) {
    val c = colors
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(96.dp).clip(CircleShape).background(c.warmGradient), contentAlignment = Alignment.Center) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(c.card), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(32.dp))
            }
        }
        if (title != null) Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = c.inkMuted, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(4.dp))
            SecondaryButton(action, onAction)
        }
    }
}

/** A white grouped card of rows separated by inset hairlines, iOS settings style. */
@Composable
fun SettingsGroup(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(title.uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing * 4), color = colors.inkMuted, modifier = Modifier.padding(start = 4.dp))
        }
        SandosCard(padding = 4.dp, content = { Column(content = content) })
    }
}

@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color? = null,
    badge: Color? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint = tint ?: c.accent, background = badge ?: (tint?.copy(alpha = 0.12f) ?: c.accentTint))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = tint?.takeIf { it == c.nonVeg } ?: c.ink)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.inkMuted, maxLines = 2)
        }
        if (trailing != null) trailing() else if (onClick != null) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(22.dp))
        }
    }
}

/** A scrolling page with a back header and an optional sticky footer bar. */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)?,
    bottom: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = colors
    val backLabel = t("common.back")
    Column(Modifier.fillMaxWidth().statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = if (onBack != null) 8.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                Box(
                    Modifier.size(TAP).clip(CircleShape).clickable(onClick = onBack).semantics { contentDescription = backLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(c.card).border(1.dp, c.hairline, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = t("common.back"), tint = c.ink, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.width(6.dp))
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            actions?.invoke(this)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(2.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
        if (bottom != null) StickyFooter { bottom() }
    }
}

/** Card-coloured footer with a top hairline, for page and sheet CTAs. */
@Composable
fun StickyFooter(content: @Composable () -> Unit) {
    Surface(color = colors.card, modifier = Modifier.fillMaxWidth()) {
        Column {
            HairlineDivider()
            Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { content() }
        }
    }
}

/**
 * Bottom sheet. [header] renders edge to edge above the padded body (for hero photos);
 * [footer] stays pinned below the scrolling body.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(
    onDismiss: () -> Unit,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.canvas,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = if (header == null) {
            {
                // The sheet window brings the phone's locale; the handle's TalkBack label follows the app's language.
                val context = LocalContext.current
                val language = LocalLanguage.current
                val localized = remember(context, language) { context.withAppLanguage(language) }
                CompositionLocalProvider(LocalContext provides localized) { BottomSheetDefaults.DragHandle(color = c.hairline) }
            }
        } else {
            null
        },
    ) {
        Column(Modifier.fillMaxWidth().imePadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                header?.invoke()
                Column(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = if (header != null) 16.dp else 0.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
            if (footer != null) {
                Surface(color = c.card) {
                    Column(Modifier.navigationBarsPadding()) {
                        HairlineDivider()
                        Box(Modifier.padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp))) { footer() }
                    }
                }
            } else {
                Spacer(Modifier.navigationBarsPadding())
            }
        }
    }
}
