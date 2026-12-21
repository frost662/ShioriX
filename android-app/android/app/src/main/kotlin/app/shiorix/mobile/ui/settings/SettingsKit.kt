package app.shiorix.mobile.ui.settings

import app.shiorix.mobile.ui.components.rememberReselectListState
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import app.shiorix.mobile.R
import app.shiorix.mobile.ui.components.ShioriSectionLabel
import app.shiorix.mobile.ui.components.ShioriTopBar
import app.shiorix.mobile.ui.components.pressable
import app.shiorix.mobile.ui.components.rememberHaptics
import app.shiorix.mobile.ui.theme.ShioriRadius
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme

val Danger = Color(0xFFE5675F)

@Composable
fun SettingsPage(
    title: String,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    spacing: Dp = ShioriSpacing.Sp5,
    content: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ShioriTopBar(title = title, onBack = onBack, trailing = trailing)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = rememberReselectListState(),
            contentPadding = PaddingValues(start = ShioriSpacing.Sp4, end = ShioriSpacing.Sp4, top = ShioriSpacing.Sp1, bottom = ShioriSpacing.Sp6),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

// A [SettingsGroup] for long lists: each row is its own lazy item, drawn together as one card.
// Use it in a [SettingsPage] with `spacing = 0.dp`, or the item spacing opens gaps between rows.
fun <T> LazyListScope.settingsGroupItems(
    items: List<T>,
    key: ((T) -> Any)? = null,
    footer: String? = null,
    row: @Composable (T) -> Unit,
) {
    itemsIndexed(items, key = key?.let { k -> { _: Int, item: T -> k(item) } }) { i, item ->
        GroupSegment(first = i == 0, last = i == items.lastIndex) {
            if (i > 0) GroupDivider()
            row(item)
        }
    }
    if (footer != null && items.isNotEmpty()) item {
        Text(footer, style = ShioriText.meta, color = ShioriTheme.colors.textFaint, modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = ShioriSpacing.Sp2))
    }
}

@Composable
private fun GroupSegment(first: Boolean, last: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val colors = ShioriTheme.colors
    val radius = ShioriRadius.Xl
    val top = if (first) radius else 0.dp
    val bottom = if (last) radius else 0.dp
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgSurface)
            .drawWithContent {
                drawContent()
                drawSegmentBorder(first, last, radius.toPx(), 1.dp.toPx(), colors.borderDim)
            },
        content = content,
    )
}

/** Outline of one slice of a card: sides always, top/bottom edges only on the ends. */
private fun DrawScope.drawSegmentBorder(first: Boolean, last: Boolean, radius: Float, stroke: Float, color: Color) {
    val s = stroke / 2
    val r = (radius - s).coerceAtLeast(0f)
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(s, if (last) h - s - r else h)
        lineTo(s, if (first) s + r else 0f)
        if (first) {
            arcTo(Rect(s, s, s + 2 * r, s + 2 * r), 180f, 90f, false)
            lineTo(w - s - r, s)
            arcTo(Rect(w - s - 2 * r, s, w - s, s + 2 * r), 270f, 90f, false)
        } else {
            moveTo(w - s, 0f)
        }
        lineTo(w - s, if (last) h - s - r else h)
        if (last) {
            arcTo(Rect(w - s - 2 * r, h - s - 2 * r, w - s, h - s), 0f, 90f, false)
            lineTo(s + r, h - s)
            arcTo(Rect(s, h - s - 2 * r, s + 2 * r, h - s), 90f, 90f, false)
        }
    }
    drawPath(path, color, style = Stroke(width = stroke))
}

@Composable
fun SettingsGroup(label: String? = null, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = ShioriTheme.colors
    val shape = RoundedCornerShape(ShioriRadius.Xl)
    Column(verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
        if (label != null) ShioriSectionLabel(label, Modifier.padding(horizontal = 2.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.bgSurface)
                .border(1.dp, colors.borderDim, shape),
            content = content,
        )
        if (footer != null) Text(footer, style = ShioriText.meta, color = colors.textFaint, modifier = Modifier.padding(horizontal = 2.dp))
    }
}

@Composable
fun GroupDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 58.dp).height(1.dp).background(ShioriTheme.colors.borderDim))
}

@Composable
fun IconTile(@DrawableRes icon: Int, tint: Color = ShioriTheme.colors.textMuted, background: Color = ShioriTheme.colors.bgOverlay) {
    Box(
        Modifier.size(30.dp).clip(RoundedCornerShape(ShioriRadius.Md)).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun SettingsRow(
    title: String,
    @DrawableRes icon: Int? = null,
    subtitle: String? = null,
    value: String? = null,
    danger: Boolean = false,
    chevron: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = ShioriTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = ShioriSpacing.Sp4 - 2.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
    ) {
        when {
            leading != null -> leading()
            icon != null -> IconTile(icon, tint = if (danger) Danger else colors.textMuted, background = if (danger) Danger.copy(alpha = 0.12f) else colors.bgOverlay)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = ShioriText.body, color = if (danger) Danger else colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = ShioriText.meta, color = colors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (value != null) Text(value, style = ShioriText.sub, color = colors.textMuted, maxLines = 1)
        trailing?.invoke()
        if (chevron) Icon(painterResource(R.drawable.ph_caret_right_bold), contentDescription = null, tint = colors.textFaint, modifier = Modifier.size(12.dp))
    }
}

@Composable
fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    @DrawableRes icon: Int? = null,
    subtitle: String? = null,
) {
    val haptics = rememberHaptics()
    SettingsRow(title = title, icon = icon, subtitle = subtitle, onClick = { haptics.tick(); onCheckedChange(!checked) }, trailing = { ShioriSwitch(checked) })
}

@Composable
fun ShioriSwitch(checked: Boolean) {
    val colors = ShioriTheme.colors
    val track by animateColorAsState(if (checked) colors.accentDim else colors.bgOverlay, label = "track")
    val edge by animateColorAsState(if (checked) colors.accent else colors.borderBase, label = "edge")
    val thumb by animateColorAsState(if (checked) colors.accentBright else colors.textFaint, label = "thumb")
    val offset by animateDpAsState(if (checked) 18.dp else 0.dp, spring(dampingRatio = 0.6f, stiffness = 700f), label = "offset")
    val shape = RoundedCornerShape(ShioriRadius.Lg)
    Box(
        Modifier
            .width(42.dp)
            .height(24.dp)
            .clip(shape)
            .background(track)
            .border(1.dp, edge, shape)
            .padding(3.dp),
    ) {
        Box(Modifier.offset(x = offset).size(18.dp).clip(RoundedCornerShape(ShioriRadius.Md)).background(thumb))
    }
}

@Composable
fun ActionChip(text: String, @DrawableRes icon: Int? = null, accent: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val colors = ShioriTheme.colors
    val shape = RoundedCornerShape(ShioriRadius.Md)
    val (bg, edge, fg) = when {
        danger -> Triple(Danger.copy(alpha = 0.12f), Danger.copy(alpha = 0.4f), Danger)
        accent -> Triple(colors.accentMuted, colors.accentDim, colors.accentFg)
        else -> Triple(colors.bgRaised, colors.borderDim, colors.textMuted)
    }
    Row(
        Modifier
            .height(32.dp)
            .pressable(shape, pressedScale = 0.94f, onClick = onClick)
            .background(bg)
            .border(1.dp, edge, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
        Text(text, style = ShioriText.meta, color = fg, maxLines = 1)
    }
}

@Composable
fun TextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    password: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    format: VisualTransformation = VisualTransformation.None,
) {
    val colors = ShioriTheme.colors
    val shape = RoundedCornerShape(ShioriRadius.Lg)
    val style = if (mono) ShioriText.sub else ShioriText.body
    Box(
        modifier
            .height(42.dp)
            .clip(shape)
            .background(colors.bgRaised)
            .border(1.dp, colors.borderDim, shape)
            .padding(horizontal = ShioriSpacing.Sp3),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) Text(placeholder, style = style, color = colors.textFaint, maxLines = 1)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = style.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accent),
            visualTransformation = if (password) PasswordVisualTransformation() else format,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
