package app.shiorix.mobile.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

enum class ShioriThemeId(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    MIDNIGHT("Midnight"),
    ORIGINAL("Original"),
    SAKURA("Sakura"),
    WARM("Warm"),
    OCEAN("Ocean"),
    FOREST("Forest"),
    CRIMSON("Crimson"),
    VIOLET("Violet"),
    LAVENDER("Lavender"),
    NEON("Neon"),
    SUNSET("Sunset"),
    AURORA("Aurora"),
    SAPPHIRE("Sapphire"),
    GRAPE("Grape"),
    EMERALD("Emerald"),
    RUBY("Ruby"),
    BUBBLEGUM("Bubblegum"),
    CITRUS("Citrus"),
    SKY("Sky"),
}

data class ShioriPalette(
    val isLight: Boolean,
    val bgVoid: Color,
    val bgBase: Color,
    val bgSurface: Color,
    val bgRaised: Color,
    val bgOverlay: Color,
    val bgSubtle: Color,
    val borderDim: Color,
    val borderBase: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textFaint: Color,
    val accent: Color,
    val accentDim: Color,
    val accentMuted: Color,
    val accentFg: Color,
    val accentBright: Color,
)

object ShioriPalettes {
    val Dark = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF000000), bgBase = Color(0xFF080808), bgSurface = Color(0xFF0D0D0D),
        bgRaised = Color(0xFF111111), bgOverlay = Color(0xFF171717), bgSubtle = Color(0xFF1E1E1E),
        borderDim = Color(0xFF252525), borderBase = Color(0xFF303030), borderStrong = Color(0xFF3E3E3E),
        textPrimary = Color(0xFFFFFFFF), textSecondary = Color(0xFFE8E6E0), textMuted = Color(0xFFB0AEA8), textFaint = Color(0xFF6E6C68),
        accent = Color(0xFF7AAA7A), accentDim = Color(0xFF2E4A2E), accentMuted = Color(0xFF1E2E1E), accentFg = Color(0xFFBCD8BC), accentBright = Color(0xFF9FCF9F),
    )

    val Light = ShioriPalette(
        isLight = true,
        bgVoid = Color(0xFFD8D4CE), bgBase = Color(0xFFE2DEDA), bgSurface = Color(0xFFECE8E2),
        bgRaised = Color(0xFFF5F2EC), bgOverlay = Color(0xFFFFFFFF), bgSubtle = Color(0xFFE4E0D8),
        borderDim = Color(0xFFC4C0B8), borderBase = Color(0xFFB0ACA4), borderStrong = Color(0xFF989490),
        textPrimary = Color(0xFF080806), textSecondary = Color(0xFF181612), textMuted = Color(0xFF38342E), textFaint = Color(0xFF706C64),
        accent = Color(0xFF3F9142), accentDim = Color(0xFFA8D0A8), accentMuted = Color(0xFFCFE6CF), accentFg = Color(0xFF2F8A34), accentBright = Color(0xFF46A94B),
    )

    val Midnight = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF050810), bgBase = Color(0xFF080C18), bgSurface = Color(0xFF0C1020),
        bgRaised = Color(0xFF101428), bgOverlay = Color(0xFF151A30), bgSubtle = Color(0xFF1A2038),
        borderDim = Color(0xFF1A2035), borderBase = Color(0xFF222840), borderStrong = Color(0xFF2C3450),
        textPrimary = Color(0xFFEEEEF8), textSecondary = Color(0xFFC0C4D8), textMuted = Color(0xFF808498), textFaint = Color(0xFF404860),
        accent = Color(0xFF6A7AB8), accentDim = Color(0xFF252D50), accentMuted = Color(0xFF181E38), accentFg = Color(0xFFA8B4E8), accentBright = Color(0xFF8896D0),
    )

    val Original = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF080808), bgBase = Color(0xFF0C0C0C), bgSurface = Color(0xFF101010),
        bgRaised = Color(0xFF151515), bgOverlay = Color(0xFF1A1A1A), bgSubtle = Color(0xFF202020),
        borderDim = Color(0xFF1C1C1C), borderBase = Color(0xFF242424), borderStrong = Color(0xFF2E2E2E),
        textPrimary = Color(0xFFF0EFEC), textSecondary = Color(0xFFC8C6C0), textMuted = Color(0xFF8A8880), textFaint = Color(0xFF4E4D4A),
        accent = Color(0xFF6B8F6B), accentDim = Color(0xFF2A3D2A), accentMuted = Color(0xFF1A251A), accentFg = Color(0xFFA8C4A8), accentBright = Color(0xFF8FB88F),
    )

    val Warm = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF0C0A06), bgBase = Color(0xFF100E08), bgSurface = Color(0xFF16130C),
        bgRaised = Color(0xFF1C1810), bgOverlay = Color(0xFF221E14), bgSubtle = Color(0xFF28241A),
        borderDim = Color(0xFF201C10), borderBase = Color(0xFF2C2818), borderStrong = Color(0xFF3A3420),
        textPrimary = Color(0xFFF5F0E0), textSecondary = Color(0xFFD8D0B0), textMuted = Color(0xFF988C60), textFaint = Color(0xFF584E30),
        accent = Color(0xFFC0902A), accentDim = Color(0xFF3A2C10), accentMuted = Color(0xFF261E0C), accentFg = Color(0xFFE0B860), accentBright = Color(0xFFD0A040),
    )

    val Sakura = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF0B070D), bgBase = Color(0xFF110B14), bgSurface = Color(0xFF160F1A),
        bgRaised = Color(0xFF1C1321), bgOverlay = Color(0xFF231829), bgSubtle = Color(0xFF2B1E32),
        borderDim = Color(0xFF2E2036), borderBase = Color(0xFF3A2944), borderStrong = Color(0xFF4B3658),
        textPrimary = Color(0xFFFFF5FA), textSecondary = Color(0xFFECDBE6), textMuted = Color(0xFFB9A0B4), textFaint = Color(0xFF766073),
        accent = Color(0xFFD9679F), accentDim = Color(0xFF5A2A4C), accentMuted = Color(0xFF35192F), accentFg = Color(0xFFFFB7D5), accentBright = Color(0xFFF48FBE),
    )

    val Ocean = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF040B10), bgBase = Color(0xFF07121A), bgSurface = Color(0xFF0A1822), bgRaised = Color(0xFF0E1F2B), bgOverlay = Color(0xFF132735), bgSubtle = Color(0xFF193140),
        borderDim = Color(0xFF16303F), borderBase = Color(0xFF1F4053), borderStrong = Color(0xFF2A536A),
        textPrimary = Color(0xFFEEF9FC), textSecondary = Color(0xFFCDE4EC), textMuted = Color(0xFF8AADBA), textFaint = Color(0xFF4D6C78),
        accent = Color(0xFF3AA6B9), accentDim = Color(0xFF134450), accentMuted = Color(0xFF0C2C35), accentFg = Color(0xFF8FE0EE), accentBright = Color(0xFF5CC4D6),
    )

    val Forest = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF070B07), bgBase = Color(0xFF0B110B), bgSurface = Color(0xFF101810), bgRaised = Color(0xFF141F15), bgOverlay = Color(0xFF1A271B), bgSubtle = Color(0xFF213022),
        borderDim = Color(0xFF1F2E20), borderBase = Color(0xFF2B3F2C), borderStrong = Color(0xFF3A543B),
        textPrimary = Color(0xFFF1F7EC), textSecondary = Color(0xFFD5E0CD), textMuted = Color(0xFF98AB90), textFaint = Color(0xFF5A6C54),
        accent = Color(0xFF7FB05A), accentDim = Color(0xFF2C4420), accentMuted = Color(0xFF1D2D16), accentFg = Color(0xFFC0E59C), accentBright = Color(0xFF9BCC75),
    )

    val Crimson = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF090505), bgBase = Color(0xFF0F0808), bgSurface = Color(0xFF160B0C), bgRaised = Color(0xFF1D0F10), bgOverlay = Color(0xFF251315), bgSubtle = Color(0xFF2E181A),
        borderDim = Color(0xFF2E1719), borderBase = Color(0xFF3F2023), borderStrong = Color(0xFF552B2F),
        textPrimary = Color(0xFFFFF3F2), textSecondary = Color(0xFFECD6D5), textMuted = Color(0xFFB99B9B), textFaint = Color(0xFF745C5D),
        accent = Color(0xFFD14B55), accentDim = Color(0xFF54191F), accentMuted = Color(0xFF351014), accentFg = Color(0xFFFFA8AB), accentBright = Color(0xFFEE6B73),
    )

    val Violet = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF0A0914), bgBase = Color(0xFF0F0E1C), bgSurface = Color(0xFF151327), bgRaised = Color(0xFF1B1931), bgOverlay = Color(0xFF22203D), bgSubtle = Color(0xFF2A2749),
        borderDim = Color(0xFF2A2746), borderBase = Color(0xFF383460), borderStrong = Color(0xFF4A457C),
        textPrimary = Color(0xFFF5F3FF), textSecondary = Color(0xFFDCD8F2), textMuted = Color(0xFFA39DC4), textFaint = Color(0xFF665F8A),
        accent = Color(0xFF9B87E8), accentDim = Color(0xFF3A3170), accentMuted = Color(0xFF262050), accentFg = Color(0xFFCBBDFF), accentBright = Color(0xFFB3A0F7),
    )

    val Lavender = ShioriPalette(
        isLight = true,
        bgVoid = Color(0xFFD9D2E6), bgBase = Color(0xFFE5DFF0), bgSurface = Color(0xFFEFEAF7), bgRaised = Color(0xFFF8F5FD), bgOverlay = Color(0xFFFFFFFF), bgSubtle = Color(0xFFE8E2F3),
        borderDim = Color(0xFFC9BFDC), borderBase = Color(0xFFB3A6CC), borderStrong = Color(0xFF9A8BB8),
        textPrimary = Color(0xFF171024), textSecondary = Color(0xFF241A36), textMuted = Color(0xFF463A5C), textFaint = Color(0xFF776B8E),
        accent = Color(0xFF7A55C0), accentDim = Color(0xFFC9B6EE), accentMuted = Color(0xFFE2D8F7), accentFg = Color(0xFF5E3AA6), accentBright = Color(0xFF8B66D4),
    )

    val Neon = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF07030F), bgBase = Color(0xFF0D0620), bgSurface = Color(0xFF150A30), bgRaised = Color(0xFF1C0E40), bgOverlay = Color(0xFF261352), bgSubtle = Color(0xFF301A66),
        borderDim = Color(0xFF3A1F7A), borderBase = Color(0xFF4D2AA0), borderStrong = Color(0xFF6A3AD6),
        textPrimary = Color(0xFFFFFFFF), textSecondary = Color(0xFFE6DCFF), textMuted = Color(0xFFB4A3E8), textFaint = Color(0xFF7C6AB5),
        accent = Color(0xFFFF2BD6), accentDim = Color(0xFF6E0F5C), accentMuted = Color(0xFF420A3A), accentFg = Color(0xFFFF8AE8), accentBright = Color(0xFFFF5CE0),
    )

    val Sunset = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF130716), bgBase = Color(0xFF1D0B20), bgSurface = Color(0xFF2A102B), bgRaised = Color(0xFF371536), bgOverlay = Color(0xFF451B41), bgSubtle = Color(0xFF55224D),
        borderDim = Color(0xFF5A2450), borderBase = Color(0xFF753062), borderStrong = Color(0xFF99407A),
        textPrimary = Color(0xFFFFF4EC), textSecondary = Color(0xFFFFDCC8), textMuted = Color(0xFFD9A395), textFaint = Color(0xFF9C6B6C),
        accent = Color(0xFFFF7A3D), accentDim = Color(0xFF7A2F14), accentMuted = Color(0xFF4D1E10), accentFg = Color(0xFFFFB27A), accentBright = Color(0xFFFF955C),
    )

    val Aurora = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF030D14), bgBase = Color(0xFF061622), bgSurface = Color(0xFF0A2030), bgRaised = Color(0xFF0E2A3F), bgOverlay = Color(0xFF13354E), bgSubtle = Color(0xFF19425F),
        borderDim = Color(0xFF1B4A66), borderBase = Color(0xFF246187), borderStrong = Color(0xFF3180A8),
        textPrimary = Color(0xFFEFFFFB), textSecondary = Color(0xFFCCF5EA), textMuted = Color(0xFF8FC4C0), textFaint = Color(0xFF578A8C),
        accent = Color(0xFF2EF2B0), accentDim = Color(0xFF0D6B50), accentMuted = Color(0xFF0A4536), accentFg = Color(0xFF8CFFD6), accentBright = Color(0xFF58FFC4),
    )

    val Sapphire = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF040822), bgBase = Color(0xFF071033), bgSurface = Color(0xFF0B1847), bgRaised = Color(0xFF10215C), bgOverlay = Color(0xFF162B72), bgSubtle = Color(0xFF1E378A),
        borderDim = Color(0xFF22409A), borderBase = Color(0xFF2D55C4), borderStrong = Color(0xFF3D6FF0),
        textPrimary = Color(0xFFF4F7FF), textSecondary = Color(0xFFD6E0FF), textMuted = Color(0xFF9FB0E8), textFaint = Color(0xFF6A7AB5),
        accent = Color(0xFF3D8BFF), accentDim = Color(0xFF123F8F), accentMuted = Color(0xFF0D2A63), accentFg = Color(0xFFA3C8FF), accentBright = Color(0xFF6AA6FF),
    )

    val Grape = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF11041C), bgBase = Color(0xFF1A0729), bgSurface = Color(0xFF250B3B), bgRaised = Color(0xFF30104C), bgOverlay = Color(0xFF3D1560), bgSubtle = Color(0xFF4B1B75),
        borderDim = Color(0xFF521F80), borderBase = Color(0xFF6B29A6), borderStrong = Color(0xFF8A37D4),
        textPrimary = Color(0xFFFBF4FF), textSecondary = Color(0xFFEAD6FB), textMuted = Color(0xFFBD9BD9), textFaint = Color(0xFF85649F),
        accent = Color(0xFFB5E827), accentDim = Color(0xFF4A6108), accentMuted = Color(0xFF304004), accentFg = Color(0xFFD9FF70), accentBright = Color(0xFFC8F545),
    )

    val Emerald = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF02110C), bgBase = Color(0xFF041A13), bgSurface = Color(0xFF07261C), bgRaised = Color(0xFF0A3325), bgOverlay = Color(0xFF0F412F), bgSubtle = Color(0xFF14503A),
        borderDim = Color(0xFF175C43), borderBase = Color(0xFF1F7857), borderStrong = Color(0xFF2A9B70),
        textPrimary = Color(0xFFF0FFF8), textSecondary = Color(0xFFD0F5E3), textMuted = Color(0xFF93C7AE), textFaint = Color(0xFF5C8D77),
        accent = Color(0xFF14D98B), accentDim = Color(0xFF076B45), accentMuted = Color(0xFF05472E), accentFg = Color(0xFF7DFFC6), accentBright = Color(0xFF36F0A6),
    )

    val Ruby = ShioriPalette(
        isLight = false,
        bgVoid = Color(0xFF14030A), bgBase = Color(0xFF1F0510), bgSurface = Color(0xFF2D0818), bgRaised = Color(0xFF3B0C20), bgOverlay = Color(0xFF4A102A), bgSubtle = Color(0xFF5C1535),
        borderDim = Color(0xFF66183A), borderBase = Color(0xFF85204B), borderStrong = Color(0xFFAD2A61),
        textPrimary = Color(0xFFFFF2F6), textSecondary = Color(0xFFFFD6E2), textMuted = Color(0xFFD696AA), textFaint = Color(0xFF9B6175),
        accent = Color(0xFFFF2E6E), accentDim = Color(0xFF7D0F31), accentMuted = Color(0xFF520A21), accentFg = Color(0xFFFF8FB0), accentBright = Color(0xFFFF5A8C),
    )

    val Bubblegum = ShioriPalette(
        isLight = true,
        bgVoid = Color(0xFFFFC9E3), bgBase = Color(0xFFFFDAEC), bgSurface = Color(0xFFFFE8F4), bgRaised = Color(0xFFFFF5FA), bgOverlay = Color(0xFFFFFFFF), bgSubtle = Color(0xFFFFE0EF),
        borderDim = Color(0xFFFFBCDC), borderBase = Color(0xFFFF98C9), borderStrong = Color(0xFFF06AAE),
        textPrimary = Color(0xFF2B0A1F), textSecondary = Color(0xFF4A1537), textMuted = Color(0xFF7A3A63), textFaint = Color(0xFFA8698F),
        accent = Color(0xFFE0218A), accentDim = Color(0xFFFFA8D4), accentMuted = Color(0xFFFFD6EB), accentFg = Color(0xFFA30F62), accentBright = Color(0xFFF0409C),
    )

    val Citrus = ShioriPalette(
        isLight = true,
        bgVoid = Color(0xFFFFE3A3), bgBase = Color(0xFFFFEDC2), bgSurface = Color(0xFFFFF4DA), bgRaised = Color(0xFFFFFBEE), bgOverlay = Color(0xFFFFFFFF), bgSubtle = Color(0xFFFFEEC9),
        borderDim = Color(0xFFFFD98A), borderBase = Color(0xFFFFC24D), borderStrong = Color(0xFFEDA21F),
        textPrimary = Color(0xFF2A1700), textSecondary = Color(0xFF472A05), textMuted = Color(0xFF705022), textFaint = Color(0xFF9C8055),
        accent = Color(0xFFF07800), accentDim = Color(0xFFFFC266), accentMuted = Color(0xFFFFE3B3), accentFg = Color(0xFF8F4300), accentBright = Color(0xFFFF8C1A),
    )

    val Sky = ShioriPalette(
        isLight = true,
        bgVoid = Color(0xFFBFE6FF), bgBase = Color(0xFFD2EDFF), bgSurface = Color(0xFFE3F4FF), bgRaised = Color(0xFFF3FBFF), bgOverlay = Color(0xFFFFFFFF), bgSubtle = Color(0xFFDAF0FF),
        borderDim = Color(0xFFACDCFA), borderBase = Color(0xFF7CC6F5), borderStrong = Color(0xFF45A8E8),
        textPrimary = Color(0xFF04192E), textSecondary = Color(0xFF0D2D4D), textMuted = Color(0xFF34587A), textFaint = Color(0xFF6888A5),
        accent = Color(0xFF0084E8), accentDim = Color(0xFF94D0FF), accentMuted = Color(0xFFCDEAFF), accentFg = Color(0xFF00589E), accentBright = Color(0xFF1A9BFF),
    )

    fun of(id: ShioriThemeId): ShioriPalette = when (id) {
        ShioriThemeId.DARK -> Dark
        ShioriThemeId.LIGHT -> Light
        ShioriThemeId.MIDNIGHT -> Midnight
        ShioriThemeId.ORIGINAL -> Original
        ShioriThemeId.WARM -> Warm
        ShioriThemeId.SAKURA -> Sakura
        ShioriThemeId.OCEAN -> Ocean
        ShioriThemeId.FOREST -> Forest
        ShioriThemeId.CRIMSON -> Crimson
        ShioriThemeId.VIOLET -> Violet
        ShioriThemeId.LAVENDER -> Lavender
        ShioriThemeId.NEON -> Neon
        ShioriThemeId.SUNSET -> Sunset
        ShioriThemeId.AURORA -> Aurora
        ShioriThemeId.SAPPHIRE -> Sapphire
        ShioriThemeId.GRAPE -> Grape
        ShioriThemeId.EMERALD -> Emerald
        ShioriThemeId.RUBY -> Ruby
        ShioriThemeId.BUBBLEGUM -> Bubblegum
        ShioriThemeId.CITRUS -> Citrus
        ShioriThemeId.SKY -> Sky
    }
}

data class ThemeToken(val key: String, val label: String, val get: (ShioriPalette) -> Color, val set: (ShioriPalette, Color) -> ShioriPalette)

data class ThemeTokenGroup(val label: String, val tokens: List<ThemeToken>)

// Keys match desktop ShioriX's ThemeTokens, so theme files move between the two apps.
val ThemeTokenGroups = listOf(
    ThemeTokenGroup("Backgrounds", listOf(
        ThemeToken("bg-void", "Void", { it.bgVoid }) { p, c -> p.copy(bgVoid = c) },
        ThemeToken("bg-base", "Base", { it.bgBase }) { p, c -> p.copy(bgBase = c) },
        ThemeToken("bg-surface", "Surface", { it.bgSurface }) { p, c -> p.copy(bgSurface = c) },
        ThemeToken("bg-raised", "Raised", { it.bgRaised }) { p, c -> p.copy(bgRaised = c) },
        ThemeToken("bg-overlay", "Overlay", { it.bgOverlay }) { p, c -> p.copy(bgOverlay = c) },
        ThemeToken("bg-subtle", "Subtle", { it.bgSubtle }) { p, c -> p.copy(bgSubtle = c) },
    )),
    ThemeTokenGroup("Borders", listOf(
        ThemeToken("border-dim", "Dim", { it.borderDim }) { p, c -> p.copy(borderDim = c) },
        ThemeToken("border-base", "Base", { it.borderBase }) { p, c -> p.copy(borderBase = c) },
        ThemeToken("border-strong", "Strong", { it.borderStrong }) { p, c -> p.copy(borderStrong = c) },
    )),
    ThemeTokenGroup("Text", listOf(
        ThemeToken("text-primary", "Primary", { it.textPrimary }) { p, c -> p.copy(textPrimary = c) },
        ThemeToken("text-secondary", "Secondary", { it.textSecondary }) { p, c -> p.copy(textSecondary = c) },
        ThemeToken("text-muted", "Muted", { it.textMuted }) { p, c -> p.copy(textMuted = c) },
        ThemeToken("text-faint", "Faint", { it.textFaint }) { p, c -> p.copy(textFaint = c) },
    )),
    ThemeTokenGroup("Accent", listOf(
        ThemeToken("accent", "Accent", { it.accent }) { p, c -> p.copy(accent = c) },
        ThemeToken("accent-dim", "Dim", { it.accentDim }) { p, c -> p.copy(accentDim = c) },
        ThemeToken("accent-muted", "Muted", { it.accentMuted }) { p, c -> p.copy(accentMuted = c) },
        ThemeToken("accent-fg", "Foreground", { it.accentFg }) { p, c -> p.copy(accentFg = c) },
        ThemeToken("accent-bright", "Bright", { it.accentBright }) { p, c -> p.copy(accentBright = c) },
    )),
)

private val AllTokens = ThemeTokenGroups.flatMap { it.tokens }

fun ShioriPalette.toTokens(): Map<String, String> = AllTokens.associate { it.key to it.get(this).toHex() }

fun ShioriPalette.withTokens(tokens: Map<String, String>): ShioriPalette =
    AllTokens.fold(this) { palette, token -> tokens[token.key]?.let(::parseHexColor)?.let { token.set(palette, it) } ?: palette }
        .withDerivedLightness()

fun ShioriPalette.withDerivedLightness(): ShioriPalette = copy(isLight = bgBase.luminance() > 0.5f)

fun Color.toHex(): String = "#%06X".format(toArgb() and 0xFFFFFF)

// CSS hex: #rgb, #rrggbb or #rrggbbaa.
fun parseHexColor(raw: String): Color? {
    val hex = raw.trim().removePrefix("#")
    if (!hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    val full = when (hex.length) {
        3 -> hex.map { "$it$it" }.joinToString("")
        6, 8 -> hex
        else -> return null
    }
    val rgb = full.substring(0, 6).toLong(16)
    val alpha = if (full.length == 8) full.substring(6, 8).toInt(16) else 0xFF
    return Color(((alpha.toLong() shl 24) or rgb).toInt())
}
