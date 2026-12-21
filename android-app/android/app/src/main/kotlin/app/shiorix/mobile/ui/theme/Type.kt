package app.shiorix.mobile.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.shiorix.mobile.R

private val DmSans = FontFamily(
    Font(R.font.dm_sans_regular, FontWeight.Normal),
    Font(R.font.dm_sans_medium, FontWeight.Medium),
    Font(R.font.dm_sans_semibold, FontWeight.SemiBold),
    Font(R.font.dm_sans_bold, FontWeight.Bold),
)

private val DmMono = FontFamily(
    Font(R.font.dm_mono_regular, FontWeight.Normal),
    Font(R.font.dm_mono_medium, FontWeight.Medium),
)

val ShioriSansFamily: FontFamily get() = when (ThemeController.font) {
    UiFont.DEFAULT -> DmSans
    UiFont.SYSTEM -> FontFamily.Default
    UiFont.SERIF -> FontFamily.Serif
    UiFont.MONO -> DmMono
}

val ShioriMonoFamily: FontFamily get() = when (ThemeController.font) {
    UiFont.DEFAULT, UiFont.MONO -> DmMono
    UiFont.SYSTEM -> FontFamily.Default
    UiFont.SERIF -> FontFamily.Serif
}

private fun style(family: FontFamily, weight: FontWeight, size: Int, line: Int, spacing: Float = 0f): TextStyle {
    val scale = ThemeController.textScale
    return TextStyle(
        fontFamily = family, fontWeight = weight,
        fontSize = (size * scale).sp, lineHeight = (line * scale).sp,
        letterSpacing = spacing.em,
    )
}

val ShioriTypography: Typography get() = Typography(
    headlineLarge = style(ShioriSansFamily, FontWeight.Bold, 28, 34),
    headlineMedium = style(ShioriSansFamily, FontWeight.Bold, 22, 28),
    titleLarge = style(ShioriSansFamily, FontWeight.SemiBold, 20, 26),
    titleMedium = style(ShioriSansFamily, FontWeight.SemiBold, 16, 22),
    titleSmall = style(ShioriSansFamily, FontWeight.Medium, 14, 18),
    bodyLarge = style(ShioriSansFamily, FontWeight.Normal, 16, 22),
    bodyMedium = style(ShioriSansFamily, FontWeight.Normal, 14, 20),
    bodySmall = style(ShioriSansFamily, FontWeight.Normal, 12, 16),
    labelLarge = style(ShioriSansFamily, FontWeight.Medium, 14, 18),
    labelMedium = style(ShioriMonoFamily, FontWeight.Medium, 12, 16),
    labelSmall = style(ShioriMonoFamily, FontWeight.Medium, 11, 14),
)

object ShioriText {
    val title get() = style(ShioriSansFamily, FontWeight.SemiBold, 20, 24, -0.02f)
    val heading get() = style(ShioriSansFamily, FontWeight.SemiBold, 17, 22, -0.01f)
    val body get() = style(ShioriSansFamily, FontWeight.Medium, 14, 19)
    val caption get() = style(ShioriSansFamily, FontWeight.Normal, 12, 16)
    val label get() = style(ShioriMonoFamily, FontWeight.Normal, 10, 12, 0.06f)
    val meta get() = style(ShioriMonoFamily, FontWeight.Normal, 11, 15, 0.01f)
    val sub get() = style(ShioriMonoFamily, FontWeight.Normal, 12, 16, 0.01f)
    val value get() = style(ShioriMonoFamily, FontWeight.Medium, 14, 16)
    val bigValue get() = style(ShioriMonoFamily, FontWeight.Medium, 22, 24)
}
