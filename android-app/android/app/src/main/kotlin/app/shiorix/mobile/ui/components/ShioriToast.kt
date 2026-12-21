package app.shiorix.mobile.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shiorix.mobile.ui.theme.ShioriRadius
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme
import kotlinx.coroutines.delay

object ShioriToast {
    data class Message(val id: Long, val text: String, val long: Boolean, val action: String?, val onAction: (() -> Unit)?)

    var current by mutableStateOf<Message?>(null)
        private set
    private var counter = 0L

    fun show(text: String, long: Boolean = false, action: String? = null, onAction: (() -> Unit)? = null) {
        current = Message(++counter, text, long || action != null, action, onAction)
    }

    fun dismiss(id: Long) {
        if (current?.id == id) current = null
    }
}

@Composable
fun ShioriToastHost(bottomPadding: Dp, modifier: Modifier = Modifier) {
    val message = ShioriToast.current
    var last by remember { mutableStateOf(message) }
    if (message != null) last = message
    val haptics = rememberHaptics()

    LaunchedEffect(message?.id) {
        val m = message ?: return@LaunchedEffect
        delay(if (m.long) 4000 else 2400)
        ShioriToast.dismiss(m.id)
    }

    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = bottomPadding), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = message != null,
            enter = slideInVertically(ShioriMotion.bouncy()) { it } + fadeIn(ShioriMotion.enter(200)) + scaleIn(ShioriMotion.enter(260), initialScale = 0.92f),
            exit = slideOutVertically(ShioriMotion.exit(220)) { it / 2 } + fadeOut(ShioriMotion.exit(180)),
        ) {
            val m = last ?: return@AnimatedVisibility
            val colors = ShioriTheme.colors
            val shape = RoundedCornerShape(ShioriRadius.Xl)
            Row(
                Modifier
                    .padding(horizontal = ShioriSpacing.Sp4)
                    .widthIn(max = 480.dp)
                    .shadow(12.dp, shape, ambientColor = colors.bgVoid, spotColor = colors.bgVoid)
                    .background(colors.bgOverlay, shape)
                    .border(1.dp, colors.borderBase, shape)
                    .pointerInput(m.id) { detectVerticalDragGestures { _, drag -> if (drag > 6) ShioriToast.dismiss(m.id) } }
                    .padding(start = ShioriSpacing.Sp4, end = if (m.action != null) ShioriSpacing.Sp1 else ShioriSpacing.Sp4)
                    .padding(vertical = if (m.action != null) ShioriSpacing.Sp1 else ShioriSpacing.Sp3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
            ) {
                Text(m.text, style = ShioriText.sub, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (m.action != null) {
                    Text(
                        m.action,
                        style = ShioriText.label,
                        color = colors.accentFg,
                        modifier = Modifier
                            .pressable(RoundedCornerShape(ShioriRadius.Lg)) { haptics.click(); m.onAction?.invoke(); ShioriToast.dismiss(m.id) }
                            .padding(horizontal = ShioriSpacing.Sp3, vertical = ShioriSpacing.Sp2 + 2.dp),
                    )
                }
            }
        }
    }
}
