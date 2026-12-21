package app.shiorix.mobile.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.shiorix.mobile.ui.components.ShioriChip
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriTheme
import app.shiorix.mobile.ui.theme.ThemeController
import app.shiorix.mobile.ui.theme.UiFont

private val TEXT_SIZES = listOf(85, 90, 100, 110, 120, 135, 150)
private val CORNERS = listOf("Square" to 0f, "Default" to 1f, "Round" to 2f)
private val ACCENTS = listOf(0xFFD9679F, 0xFF9B6FD9, 0xFF5B8DEF, 0xFF3FB0A5, 0xFF6B8F6B, 0xFFD99A3F, 0xFFD9605B).map { it.toInt() }

fun LazyListScope.interfaceItems() {
    item {
        SettingsGroup("Text size") {
            val context = LocalContext.current
            Choices {
                TEXT_SIZES.forEach { percent ->
                    ShioriChip("$percent%", selected = Math.round(ThemeController.textScale * 100) == percent) {
                        ThemeController.chooseTextScale(context, percent / 100f)
                    }
                }
            }
        }
    }
    item {
        SettingsGroup("Font") {
            val context = LocalContext.current
            Choices {
                UiFont.entries.forEach { font ->
                    ShioriChip(font.label, selected = ThemeController.font == font) { ThemeController.chooseFont(context, font) }
                }
            }
        }
    }
    item {
        SettingsGroup("Corners") {
            val context = LocalContext.current
            Choices {
                CORNERS.forEach { (label, scale) ->
                    ShioriChip(label, selected = ThemeController.cornerScale == scale) { ThemeController.chooseCornerScale(context, scale) }
                }
            }
        }
    }
    item {
        SettingsGroup("Accent colour") {
            val context = LocalContext.current
            Choices {
                ShioriChip("Theme", selected = ThemeController.accent == null) { ThemeController.chooseAccent(context, null) }
                ACCENTS.forEach { argb ->
                    val ring = if (ThemeController.accent == argb) ShioriTheme.colors.textPrimary else Color.Transparent
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(Color(argb)).border(2.dp, ring, CircleShape)
                            .clickable { ThemeController.chooseAccent(context, argb) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.padding(ShioriSpacing.Sp3),
        horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
        verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
    ) { content() }
}
