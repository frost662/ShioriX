package app.shiorix.mobile.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val PREFS_NAME = "shiorix_theme_prefs"
private const val KEY_THEME = "theme_id"
private const val KEY_FOLLOW_SYSTEM = "follow_system"
private const val KEY_CUSTOM = "custom_themes"
private const val KEY_TEXT_SCALE = "text_scale"
private const val KEY_CORNER_SCALE = "corner_scale"
private const val KEY_FONT = "font"
private const val KEY_ACCENT = "accent"

enum class UiFont(val label: String) { DEFAULT("Default"), SYSTEM("Phone"), SERIF("Serif"), MONO("Mono") }

data class CustomTheme(val id: String, val name: String, val palette: ShioriPalette)

object ThemeController {
    var selectedId by mutableStateOf(ShioriThemeId.SAKURA.name)
        private set
    var followSystem by mutableStateOf(false)
        private set
    val customThemes = mutableStateListOf<CustomTheme>()

    var textScale by mutableStateOf(1f)
        private set
    var cornerScale by mutableStateOf(1f)
        private set
    var font by mutableStateOf(UiFont.DEFAULT)
        private set
    /** ARGB accent chosen by the user, or null to use the theme's own. */
    var accent by mutableStateOf<Int?>(null)
        private set

    fun chooseTextScale(context: Context, value: Float) {
        textScale = value
        prefs(context).edit().putFloat(KEY_TEXT_SCALE, value).apply()
    }

    fun chooseCornerScale(context: Context, value: Float) {
        cornerScale = value
        prefs(context).edit().putFloat(KEY_CORNER_SCALE, value).apply()
    }

    fun chooseFont(context: Context, value: UiFont) {
        font = value
        prefs(context).edit().putString(KEY_FONT, value.name).apply()
    }

    fun chooseAccent(context: Context, value: Int?) {
        accent = value
        val editor = prefs(context).edit()
        if (value == null) editor.remove(KEY_ACCENT) else editor.putInt(KEY_ACCENT, value)
        editor.apply()
    }

    fun init(context: Context) {
        val prefs = prefs(context)
        followSystem = prefs.getBoolean(KEY_FOLLOW_SYSTEM, false)
        textScale = prefs.getFloat(KEY_TEXT_SCALE, 1f)
        cornerScale = prefs.getFloat(KEY_CORNER_SCALE, 1f)
        font = UiFont.entries.firstOrNull { it.name == prefs.getString(KEY_FONT, null) } ?: UiFont.DEFAULT
        accent = if (prefs.contains(KEY_ACCENT)) prefs.getInt(KEY_ACCENT, 0) else null
        customThemes.clear()
        runCatching {
            val array = JSONArray(prefs.getString(KEY_CUSTOM, "[]"))
            for (i in 0 until array.length()) customThemes += themeFromJson(array.getJSONObject(i)) ?: continue
        }
        selectedId = prefs.getString(KEY_THEME, null)?.takeIf { exists(it) } ?: ShioriThemeId.SAKURA.name
    }

    fun select(context: Context, id: String) {
        selectedId = id
        prefs(context).edit().putString(KEY_THEME, id).apply()
    }

    fun setFollowSystem(context: Context, value: Boolean) {
        followSystem = value
        prefs(context).edit().putBoolean(KEY_FOLLOW_SYSTEM, value).apply()
    }

    fun newId(): String = "custom:" + UUID.randomUUID().toString().take(8)

    fun saveCustom(context: Context, theme: CustomTheme) {
        val index = customThemes.indexOfFirst { it.id == theme.id }
        if (index >= 0) customThemes[index] = theme else customThemes += theme
        persistCustom(context)
    }

    fun deleteCustom(context: Context, id: String) {
        customThemes.removeAll { it.id == id }
        persistCustom(context)
        if (selectedId == id) select(context, ShioriThemeId.SAKURA.name)
    }

    fun paletteFor(id: String): ShioriPalette =
        builtIn(id)?.let(ShioriPalettes::of) ?: customThemes.firstOrNull { it.id == id }?.palette ?: ShioriPalettes.Sakura

    fun nameFor(id: String): String = builtIn(id)?.label ?: customThemes.firstOrNull { it.id == id }?.name ?: "Sakura"

    fun active(systemDark: Boolean): ShioriPalette {
        val base = if (followSystem && !systemDark) ShioriPalettes.Light else paletteFor(selectedId)
        val color = accent?.let { Color(it) } ?: return base
        return base.copy(
            accent = color,
            accentDim = lerp(base.bgBase, color, 0.4f),
            accentMuted = lerp(base.bgBase, color, 0.22f),
            accentFg = lerp(base.textPrimary, color, 0.6f),
            accentBright = lerp(base.textPrimary, color, 0.82f),
        )
    }

    fun exportJson(name: String, palette: ShioriPalette): String =
        JSONObject().put("name", name).put("tokens", JSONObject(palette.toTokens())).toString(2)

    fun importJson(json: String): CustomTheme {
        val obj = JSONObject(json)
        val tokens = obj.optJSONObject("tokens") ?: error("Not a ShioriX theme file: no tokens")
        val name = obj.optString("name").ifBlank { "Imported theme" }
        val map = tokens.keys().asSequence().associateWith { tokens.optString(it) }
        return CustomTheme(newId(), name, ShioriPalettes.Original.withTokens(map))
    }

    private fun builtIn(id: String) = ShioriThemeId.entries.firstOrNull { it.name == id }

    private fun exists(id: String) = builtIn(id) != null || customThemes.any { it.id == id }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun persistCustom(context: Context) {
        val array = JSONArray()
        customThemes.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name).put("tokens", JSONObject(it.palette.toTokens()))) }
        prefs(context).edit().putString(KEY_CUSTOM, array.toString()).apply()
    }

    private fun themeFromJson(obj: JSONObject): CustomTheme? {
        val tokens = obj.optJSONObject("tokens") ?: return null
        val map = tokens.keys().asSequence().associateWith { tokens.optString(it) }
        return CustomTheme(obj.optString("id").ifBlank { newId() }, obj.optString("name", "Custom"), ShioriPalettes.Original.withTokens(map))
    }
}

val LocalShioriPalette = compositionLocalOf { ShioriPalettes.Original }

object ShioriTheme {
    val colors: ShioriPalette
        @Composable get() = LocalShioriPalette.current
}

private fun colorSchemeFor(palette: ShioriPalette) = if (palette.isLight) {
    lightColorScheme(
        primary = palette.accent, onPrimary = palette.bgVoid,
        primaryContainer = palette.accentDim, onPrimaryContainer = palette.accentFg,
        secondary = palette.accentBright, onSecondary = palette.bgVoid,
        background = palette.bgVoid, onBackground = palette.textPrimary,
        surface = palette.bgSurface, onSurface = palette.textPrimary,
        surfaceVariant = palette.bgRaised, onSurfaceVariant = palette.textSecondary,
        surfaceContainer = palette.bgSurface, surfaceContainerLow = palette.bgBase,
        surfaceContainerHigh = palette.bgRaised, surfaceContainerHighest = palette.bgOverlay,
        outline = palette.borderBase, outlineVariant = palette.borderDim,
    )
} else {
    darkColorScheme(
        primary = palette.accent, onPrimary = palette.bgVoid,
        primaryContainer = palette.accentDim, onPrimaryContainer = palette.accentFg,
        secondary = palette.accentBright, onSecondary = palette.bgVoid,
        background = palette.bgVoid, onBackground = palette.textPrimary,
        surface = palette.bgSurface, onSurface = palette.textPrimary,
        surfaceVariant = palette.bgRaised, onSurfaceVariant = palette.textSecondary,
        surfaceContainer = palette.bgSurface, surfaceContainerLow = palette.bgBase,
        surfaceContainerHigh = palette.bgRaised, surfaceContainerHighest = palette.bgOverlay,
        outline = palette.borderBase, outlineVariant = palette.borderDim,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShioriAppTheme(content: @Composable () -> Unit) {
    val palette = ThemeController.active(isSystemInDarkTheme())
    CompositionLocalProvider(LocalShioriPalette provides palette) {
        MaterialTheme(
            colorScheme = colorSchemeFor(palette),
            typography = ShioriTypography,
            shapes = ShioriShapes,
        ) {
            CompositionLocalProvider(
                LocalRippleConfiguration provides RippleConfiguration(
                    color = palette.textPrimary,
                    rippleAlpha = RippleAlpha(draggedAlpha = 0.14f, focusedAlpha = 0.1f, hoveredAlpha = 0.06f, pressedAlpha = 0.14f),
                ),
                content = content,
            )
        }
    }
}
