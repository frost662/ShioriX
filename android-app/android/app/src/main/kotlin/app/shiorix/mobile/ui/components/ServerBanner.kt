package app.shiorix.mobile.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shiorix.mobile.R
import app.shiorix.mobile.ui.theme.ShioriRadius
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme

private val Warning = Color(0xFFE5675F)

/** Stays up for as long as the connected server can't be reached, on every screen but the reader. */
@Composable
fun ServerUnreachableBanner(visible: Boolean, server: String, retrying: Boolean, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(ShioriMotion.bouncy()) { it } + fadeIn(ShioriMotion.enter(200)),
        exit = slideOutVertically(ShioriMotion.exit(220)) { it / 2 } + fadeOut(ShioriMotion.exit(180)),
    ) {
        val colors = ShioriTheme.colors
        val shape = RoundedCornerShape(ShioriRadius.Xl)
        Row(
            Modifier
                .padding(horizontal = ShioriSpacing.Sp4)
                .widthIn(max = 480.dp)
                .shadow(12.dp, shape, ambientColor = colors.bgVoid, spotColor = colors.bgVoid)
                .background(colors.bgOverlay, shape)
                .border(1.dp, Warning.copy(alpha = 0.5f), shape)
                .padding(start = ShioriSpacing.Sp4, end = ShioriSpacing.Sp1)
                .padding(vertical = ShioriSpacing.Sp2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
        ) {
            Icon(painterResource(R.drawable.ph_cloud_slash_light), null, tint = Warning, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text("Can't connect to $server", style = ShioriText.sub, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Its titles can't load right now", style = ShioriText.meta, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                if (retrying) "Trying…" else "Retry",
                style = ShioriText.label,
                color = colors.accentFg,
                modifier = Modifier
                    .pressable(RoundedCornerShape(ShioriRadius.Lg)) { if (!retrying) { haptics.click(); onRetry() } }
                    .padding(horizontal = ShioriSpacing.Sp3, vertical = ShioriSpacing.Sp2 + 2.dp),
            )
        }
    }
}
