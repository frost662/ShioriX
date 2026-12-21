package app.shiorix.mobile.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// Mirrors desktop's --radius-* and --sp-* tokens.
object ShioriRadius {
    val Sm get() = 3.dp * ThemeController.cornerScale
    val Md get() = 5.dp * ThemeController.cornerScale
    val Lg get() = 7.dp * ThemeController.cornerScale
    val Xl get() = 10.dp * ThemeController.cornerScale
    val Xxl get() = 14.dp * ThemeController.cornerScale
    val Card get() = 24.dp * ThemeController.cornerScale
    val Full = 9999.dp
}

val ShioriShapes: Shapes get() = Shapes(
    extraSmall = RoundedCornerShape(ShioriRadius.Sm),
    small = RoundedCornerShape(ShioriRadius.Md),
    medium = RoundedCornerShape(ShioriRadius.Lg),
    large = RoundedCornerShape(ShioriRadius.Xl),
    extraLarge = RoundedCornerShape(ShioriRadius.Xxl),
)

object ShioriSpacing {
    val Sp1 = 4.dp
    val Sp2 = 8.dp
    val Sp3 = 12.dp
    val Sp4 = 16.dp
    val Sp5 = 20.dp
    val Sp6 = 24.dp
    val Sp8 = 32.dp
    val Sp10 = 40.dp
}
