package app.shiorix.mobile.ui.reader

import app.shiorix.mobile.ui.components.pressable
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.shiorix.mobile.R
import app.shiorix.mobile.backend.BackendUnit
import app.shiorix.mobile.ui.settings.ActionChip
import app.shiorix.mobile.ui.theme.ShioriRadius
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme

internal class ReaderNav(
    val title: String,
    val word: String,
    val current: BackendUnit?,
    val prev: BackendUnit?,
    val next: BackendUnit?,
    val onPrev: () -> Unit,
    val onNext: () -> Unit,
    val onBack: () -> Unit,
) {
    val unitLabel get() = current?.label(word) ?: word
    fun short(unit: BackendUnit?) = unit?.num()?.let { "$word ${formatNumber(it)}" } ?: unit?.label(word)
}

internal enum class ReadingMode(val label: String, @DrawableRes val icon: Int) {
    WEBTOON("Vertical", R.drawable.ph_rows_light),
    LTR("Left to right", R.drawable.ph_arrow_right_light),
    RTL("Right to left", R.drawable.ph_arrow_left_light),
}

internal enum class ReaderBackground(val label: String, val color: Color, val content: Color) {
    BLACK("Black", Color.Black, Color.White),
    GRAY("Gray", Color(0xFF2A2A2A), Color.White),
    WHITE("White", Color.White, Color.Black),
}

internal enum class PageFilter(val label: String) { NONE("Original"), GRAYSCALE("Grayscale"), INVERT("Inverted") }

internal enum class ReaderRotation(val label: String) { AUTO("Auto"), PORTRAIT("Portrait"), LANDSCAPE("Landscape") }

/** Set by the open page reader so the activity can hand it volume key presses. */
internal object ReaderKeys {
    var onVolume: ((forward: Boolean) -> Unit)? = null
}

internal enum class NovelFont(val label: String) { SANS("Sans"), SERIF("Serif") }

internal enum class NovelTheme(val label: String, val background: Color, val text: Color) {
    PAPER("Paper", Color(0xFFF5F2E9), Color(0xFF2B2622)),
    SEPIA("Sepia", Color(0xFFEFE3C8), Color(0xFF4A3C28)),
    DARK("Dark", Color(0xFF14140F), Color(0xFFCBC6BD)),
}

internal enum class NovelAlign(val label: String) { LEFT("Left"), JUSTIFY("Justify") }

internal object ReaderPrefs {
    private var prefs: SharedPreferences? = null
    private var defaultMode by mutableStateOf(ReadingMode.WEBTOON)
    private val modes = mutableStateOf(emptyMap<String, ReadingMode>())
    var textSize by mutableFloatStateOf(17f)
        private set
    var lineHeight by mutableFloatStateOf(1.7f)
        private set
    var paraSpacing by mutableFloatStateOf(1.1f)
        private set
    var font by mutableStateOf(NovelFont.SERIF)
        private set
    var theme by mutableStateOf(NovelTheme.PAPER)
        private set
    var align by mutableStateOf(NovelAlign.LEFT)
        private set

    var tapZones by mutableStateOf(true)
        private set
    var swapTapZones by mutableStateOf(false)
        private set
    var animateTurns by mutableStateOf(true)
        private set
    var volumeKeys by mutableStateOf(false)
        private set
    var pageGap by mutableStateOf(false)
        private set
    var sideMargin by mutableIntStateOf(0)
        private set
    var background by mutableStateOf(ReaderBackground.BLACK)
        private set
    var pageFilter by mutableStateOf(PageFilter.NONE)
        private set
    var rotation by mutableStateOf(ReaderRotation.AUTO)
        private set
    var keepScreenOn by mutableStateOf(true)
        private set
    var showPageNumber by mutableStateOf(false)
        private set
    /** Screen brightness from 0 to 1 while reading; negative follows the phone. */
    var brightness by mutableFloatStateOf(-1f)
        private set

    fun updateTapZones(value: Boolean) { tapZones = value; prefs?.edit()?.putBoolean("tapZones", value)?.apply() }
    fun updateSwapTapZones(value: Boolean) { swapTapZones = value; prefs?.edit()?.putBoolean("swapTapZones", value)?.apply() }
    fun updateAnimateTurns(value: Boolean) { animateTurns = value; prefs?.edit()?.putBoolean("animateTurns", value)?.apply() }
    fun updateVolumeKeys(value: Boolean) { volumeKeys = value; prefs?.edit()?.putBoolean("volumeKeys", value)?.apply() }
    fun updatePageGap(value: Boolean) { pageGap = value; prefs?.edit()?.putBoolean("pageGap", value)?.apply() }
    fun updateSideMargin(value: Int) { sideMargin = value; prefs?.edit()?.putInt("sideMargin", value)?.apply() }
    fun updateBackground(value: ReaderBackground) { background = value; prefs?.edit()?.putString("background", value.name)?.apply() }
    fun updatePageFilter(value: PageFilter) { pageFilter = value; prefs?.edit()?.putString("pageFilter", value.name)?.apply() }
    fun updateRotation(value: ReaderRotation) { rotation = value; prefs?.edit()?.putString("rotation", value.name)?.apply() }
    fun updateKeepScreenOn(value: Boolean) { keepScreenOn = value; prefs?.edit()?.putBoolean("keepScreenOn", value)?.apply() }
    fun updateShowPageNumber(value: Boolean) { showPageNumber = value; prefs?.edit()?.putBoolean("showPageNumber", value)?.apply() }
    fun updateBrightness(value: Float) {
        brightness = if (value < 0f) -1f else value.coerceIn(0.01f, 1f)
        prefs?.edit()?.putFloat("brightness", brightness)?.apply()
    }

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("shiorix_reader_prefs", Context.MODE_PRIVATE)
        prefs = p
        defaultMode = p.enum("mode", ReadingMode.WEBTOON)
        modes.value = p.all.filterKeys { it.startsWith("mode|") }.mapNotNull { (k, v) ->
            runCatching { k.removePrefix("mode|") to ReadingMode.valueOf(v as String) }.getOrNull()
        }.toMap()
        textSize = p.getFloat("textSize", 17f)
        lineHeight = p.getFloat("lineHeight", 1.7f)
        paraSpacing = p.getFloat("paraSpacing", 1.1f)
        font = p.enum("font", NovelFont.SERIF)
        theme = p.enum("novelTheme", NovelTheme.PAPER)
        align = p.enum("align", NovelAlign.LEFT)
        tapZones = p.getBoolean("tapZones", true)
        swapTapZones = p.getBoolean("swapTapZones", false)
        animateTurns = p.getBoolean("animateTurns", true)
        volumeKeys = p.getBoolean("volumeKeys", false)
        pageGap = p.getBoolean("pageGap", false)
        sideMargin = p.getInt("sideMargin", 0)
        background = p.enum("background", ReaderBackground.BLACK)
        pageFilter = p.enum("pageFilter", PageFilter.NONE)
        rotation = p.enum("rotation", ReaderRotation.AUTO)
        keepScreenOn = p.getBoolean("keepScreenOn", true)
        showPageNumber = p.getBoolean("showPageNumber", false)
        brightness = p.getFloat("brightness", -1f)
    }

    private inline fun <reified E : Enum<E>> SharedPreferences.enum(key: String, default: E): E =
        getString(key, null)?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default

    fun mode(series: String): ReadingMode = modes.value[series] ?: defaultMode

    fun setMode(series: String, mode: ReadingMode) {
        defaultMode = mode
        modes.value = modes.value + (series to mode)
        prefs?.edit()?.putString("mode", mode.name)?.putString("mode|$series", mode.name)?.apply()
    }

    fun updateTextSize(value: Float) {
        textSize = value.coerceIn(12f, 28f)
        prefs?.edit()?.putFloat("textSize", textSize)?.apply()
    }

    fun updateLineHeight(value: Float) {
        lineHeight = (Math.round(value.coerceIn(1.2f, 2.4f) * 10f) / 10f)
        prefs?.edit()?.putFloat("lineHeight", lineHeight)?.apply()
    }

    fun updateParaSpacing(value: Float) {
        paraSpacing = (Math.round(value.coerceIn(0f, 2.5f) * 10f) / 10f)
        prefs?.edit()?.putFloat("paraSpacing", paraSpacing)?.apply()
    }

    fun updateFont(value: NovelFont) {
        font = value
        prefs?.edit()?.putString("font", value.name)?.apply()
    }

    fun updateTheme(value: NovelTheme) {
        theme = value
        prefs?.edit()?.putString("novelTheme", value.name)?.apply()
    }

    fun updateAlign(value: NovelAlign) {
        align = value
        prefs?.edit()?.putString("align", value.name)?.apply()
    }
}

internal fun Context.findActivity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

@Composable
internal fun ReaderSystemBars(hidden: Boolean, lightContent: Boolean = true) {
    val view = LocalView.current
    val window = remember(view) { view.context.findActivity()?.window }
    DisposableEffect(window, lightContent) {
        val controller = window?.let { WindowCompat.getInsetsController(it, view) } ?: return@DisposableEffect onDispose {}
        val lightBars = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = !lightContent
        controller.isAppearanceLightNavigationBars = !lightContent
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        view.keepScreenOn = true
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.isAppearanceLightStatusBars = lightBars
            controller.isAppearanceLightNavigationBars = lightBars
            view.keepScreenOn = false
        }
    }
    LaunchedEffect(window, hidden) {
        val controller = window?.let { WindowCompat.getInsetsController(it, view) } ?: return@LaunchedEffect
        if (hidden) controller.hide(WindowInsetsCompat.Type.systemBars()) else controller.show(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
internal fun ReaderTopBar(
    visible: Boolean,
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = ShioriTheme.colors
    AnimatedVisibility(
        visible,
        modifier = modifier,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        Column(Modifier.fillMaxWidth().background(colors.bgSurface.copy(alpha = 0.96f)).statusBarsPadding()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .height(60.dp)
                    .padding(horizontal = ShioriSpacing.Sp3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
            ) {
                ChromeButton(R.drawable.ph_arrow_left_light, "Back", onClick = onBack)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(subtitle, style = ShioriText.body, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (title.isNotBlank()) Text(title, style = ShioriText.meta, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                actions()
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.borderDim))
        }
    }
}

@Composable
internal fun ReaderBottomBar(visible: Boolean, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val colors = ShioriTheme.colors
    val shape = RoundedCornerShape(ShioriRadius.Xl)
    AnimatedVisibility(
        visible,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(ShioriSpacing.Sp3),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colors.bgSurface.copy(alpha = 0.96f))
                    .border(1.dp, colors.borderDim, shape)
                    .padding(horizontal = ShioriSpacing.Sp1, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp1),
                content = content,
            )
        }
    }
}

@Composable
internal fun ChromeButton(
    @DrawableRes icon: Int,
    label: String,
    enabled: Boolean = true,
    active: Boolean = false,
    size: Dp = 40.dp,
    onClick: () -> Unit,
) {
    val colors = ShioriTheme.colors
    val shape = RoundedCornerShape(ShioriRadius.Lg)
    Box(
        Modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.35f)
            .pressable(shape, enabled = enabled, onClick = onClick)
            .background(if (active) colors.accentMuted else colors.bgRaised)
            .border(1.dp, if (active) colors.accentDim else colors.borderDim, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = label, tint = if (active) colors.accentFg else colors.textSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun ChapterEnd(nav: ReaderNav, modifier: Modifier = Modifier) {
    val colors = ShioriTheme.colors
    val shape = RoundedCornerShape(ShioriRadius.Xxl)
    Box(modifier.padding(ShioriSpacing.Sp5), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(colors.bgSurface)
                .border(1.dp, colors.borderDim, shape)
                .padding(ShioriSpacing.Sp5),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
        ) {
            Text("FINISHED", style = ShioriText.label, color = colors.textFaint)
            Text(nav.unitLabel, style = ShioriText.heading, color = colors.textPrimary, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Box(Modifier.padding(vertical = ShioriSpacing.Sp2).fillMaxWidth().height(1.dp).background(colors.borderDim))
            if (nav.next != null) {
                Text("UP NEXT", style = ShioriText.label, color = colors.textFaint)
                Text(nav.next.label(nav.word), style = ShioriText.body, color = colors.textSecondary, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = ShioriSpacing.Sp2), horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                    ActionChip("Back to series", onClick = nav.onBack)
                    ActionChip("Next ${nav.word.lowercase()}", icon = R.drawable.ph_caret_right_bold, accent = true, onClick = nav.onNext)
                }
            } else {
                Text("You're all caught up", style = ShioriText.body, color = colors.textSecondary)
                Box(Modifier.padding(top = ShioriSpacing.Sp2)) { ActionChip("Back to series", onClick = nav.onBack) }
            }
        }
    }
}

internal fun neighbours(units: List<BackendUnit>, current: BackendUnit?): Pair<BackendUnit?, BackendUnit?> {
    if (current == null) return null to null
    val n = current.num()
    if (n == null) {
        val i = units.indexOfFirst { it.id == current.id }
        return units.getOrNull(i - 1) to units.getOrNull(i + 1)
    }
    val group = current.group()
    fun pick(candidates: List<BackendUnit>) = candidates.firstOrNull { it.group() == group } ?: candidates.firstOrNull()
    val numbered = units.filter { it.num() != null }
    val prevNum = numbered.mapNotNull { it.num() }.filter { it < n }.maxOrNull()
    val nextNum = numbered.mapNotNull { it.num() }.filter { it > n }.minOrNull()
    return prevNum?.let { p -> pick(numbered.filter { it.num() == p }) } to nextNum?.let { x -> pick(numbered.filter { it.num() == x }) }
}

internal fun List<BackendUnit>.readingOrder(): List<BackendUnit> =
    withIndex().sortedWith(compareBy({ it.value.num() ?: Float.MAX_VALUE }, { -it.index })).map { it.value }
