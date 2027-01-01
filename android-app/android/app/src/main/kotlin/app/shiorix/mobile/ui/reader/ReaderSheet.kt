package app.shiorix.mobile.ui.reader

import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.shiorix.mobile.ai.AiEngine
import app.shiorix.mobile.ai.AiModelStore
import app.shiorix.mobile.ai.AiModels
import app.shiorix.mobile.ai.AiState
import app.shiorix.mobile.translate.OcrScript
import app.shiorix.mobile.translate.TranslatePrefs
import app.shiorix.mobile.ui.settings.ActionChip
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import app.shiorix.mobile.translate.TranslateService
import app.shiorix.mobile.ui.components.ShioriChip
import app.shiorix.mobile.ui.components.ShioriSectionLabel
import app.shiorix.mobile.ui.components.pressable
import app.shiorix.mobile.ui.settings.SettingsToggleRow
import kotlin.math.roundToInt
import app.shiorix.mobile.ui.theme.ShioriRadius
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme

private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
private val inverted = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

internal fun pageColorFilter(filter: PageFilter): ColorFilter? = when (filter) {
    PageFilter.NONE -> null
    PageFilter.GRAYSCALE -> grayscale
    PageFilter.INVERT -> inverted
}

/** Applies brightness, rotation and screen-on to the window while the page reader is open, then hands them back. */
@Composable
internal fun ReaderWindowPrefs() {
    val view = LocalView.current
    val activity = remember(view) { view.context.findActivity() }
    val brightness = ReaderPrefs.brightness
    val rotation = ReaderPrefs.rotation
    val keepOn = ReaderPrefs.keepScreenOn

    fun setBrightness(value: Float) {
        val window = activity?.window ?: return
        window.attributes = window.attributes.apply {
            screenBrightness = if (value < 0f) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else value
        }
    }

    LaunchedEffect(brightness) { setBrightness(brightness) }
    LaunchedEffect(keepOn) { view.keepScreenOn = keepOn }
    LaunchedEffect(rotation) {
        activity?.requestedOrientation = when (rotation) {
            ReaderRotation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ReaderRotation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            ReaderRotation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }
    DisposableEffect(activity) {
        onDispose {
            setBrightness(-1f)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderSheet(
    seriesKey: String,
    mode: ReadingMode,
    reading: Boolean,
    onReadAloud: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ShioriTheme.colors
    TranslatePrefs.init(LocalContext.current)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = colors.bgSurface) {
        SheetColumn("Reader") {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3)) {
                ShioriSectionLabel("Reading mode")
                Row(horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                    ReadingMode.entries.forEach { m ->
                        ModeTile(m, selected = m == mode, modifier = Modifier.weight(1f)) { ReaderPrefs.setMode(seriesKey, m) }
                    }
                }
                Text("Saved for this series and used as the default for new ones", style = ShioriText.meta, color = colors.textFaint)

                if (mode == ReadingMode.WEBTOON) {
                    ShioriSectionLabel("Vertical layout")
                    Group {
                        SettingsToggleRow("Gap between pages", ReaderPrefs.pageGap, { ReaderPrefs.updatePageGap(it) })
                    }
                    Choices("Side margins", listOf(0, 5, 10, 20), ReaderPrefs.sideMargin, { if (it == 0) "None" else "$it%" }) { ReaderPrefs.updateSideMargin(it) }
                }

                ShioriSectionLabel("Page turning")
                Group {
                    if (mode != ReadingMode.WEBTOON) {
                        SettingsToggleRow("Tap edges to turn pages", ReaderPrefs.tapZones, { ReaderPrefs.updateTapZones(it) })
                        if (ReaderPrefs.tapZones) SettingsToggleRow("Swap left and right taps", ReaderPrefs.swapTapZones, { ReaderPrefs.updateSwapTapZones(it) })
                        SettingsToggleRow("Animate page turns", ReaderPrefs.animateTurns, { ReaderPrefs.updateAnimateTurns(it) })
                    }
                    SettingsToggleRow("Volume keys turn pages", ReaderPrefs.volumeKeys, { ReaderPrefs.updateVolumeKeys(it) })
                }

                ShioriSectionLabel("Display")
                Choices("Background", ReaderBackground.entries, ReaderPrefs.background, { it.label }) { ReaderPrefs.updateBackground(it) }
                Choices("Page colors", PageFilter.entries, ReaderPrefs.pageFilter, { it.label }) { ReaderPrefs.updatePageFilter(it) }
                Choices("Rotation", ReaderRotation.entries, ReaderPrefs.rotation, { it.label }) { ReaderPrefs.updateRotation(it) }
                Group {
                    SettingsToggleRow("Use phone brightness", ReaderPrefs.brightness < 0f, { ReaderPrefs.updateBrightness(if (it) -1f else 0.5f) })
                    if (ReaderPrefs.brightness >= 0f) {
                        ThinSlider(ReaderPrefs.brightness, Modifier.fillMaxWidth().padding(horizontal = ShioriSpacing.Sp4)) { value, _ -> ReaderPrefs.updateBrightness(value) }
                    }
                    SettingsToggleRow("Keep screen on", ReaderPrefs.keepScreenOn, { ReaderPrefs.updateKeepScreenOn(it) })
                    SettingsToggleRow("Always show page number", ReaderPrefs.showPageNumber, { ReaderPrefs.updateShowPageNumber(it) })
                }

                ShioriSectionLabel("Translation")
                Group {
                    SettingsToggleRow(
                        "Translate text on pages",
                        TranslatePrefs.enabled,
                        { TranslatePrefs.changeEnabled(it) },
                        subtitle = "Writes the translation over the text in each page",
                    )
                    Column(Modifier.padding(horizontal = ShioriSpacing.Sp4).padding(bottom = ShioriSpacing.Sp4)) {
                        Choices("Text on the page", OcrScript.entries, TranslatePrefs.script, { it.label }) { TranslatePrefs.changeScript(it) }
                    }
                    if (TranslatePrefs.enabled) {
                        Column(Modifier.padding(horizontal = ShioriSpacing.Sp4).padding(bottom = ShioriSpacing.Sp4)) {
                            RunningStatus()
                            Choices("Service", TranslateService.entries, TranslatePrefs.service, { it.label }) { TranslatePrefs.changeService(it) }
                            if (TranslatePrefs.service == TranslateService.AI) AiModelControls()
                        }
                    }
                }
                if (mode == ReadingMode.WEBTOON) {
                    ShioriSectionLabel("Auto scroll")
                    Group {
                        val span = (AutoScrollPrefs.MAX_SPEED - AutoScrollPrefs.MIN_SPEED).toFloat()
                        Text(
                            "Speed ${AutoScrollPrefs.speed}",
                            style = ShioriText.sub,
                            color = colors.textMuted,
                            modifier = Modifier.padding(horizontal = ShioriSpacing.Sp4, vertical = ShioriSpacing.Sp2),
                        )
                        ThinSlider(
                            (AutoScrollPrefs.speed - AutoScrollPrefs.MIN_SPEED) / span,
                            Modifier.fillMaxWidth().padding(horizontal = ShioriSpacing.Sp4),
                        ) { value, _ -> AutoScrollPrefs.changeSpeed(AutoScrollPrefs.MIN_SPEED + (value * span).roundToInt()) }
                        SettingsToggleRow("Natural scroll", AutoScrollPrefs.natural, { AutoScrollPrefs.changeNatural(it) })
                    }
                    Text(
                        "Natural scroll slows auto scroll while a text bubble is on screen. Press S or Space to start and stop auto scroll on a keyboard.",
                        style = ShioriText.meta,
                        color = colors.textFaint,
                    )
                }
                ShioriSectionLabel("Read aloud")
                Group {
                    SettingsToggleRow("Read the text on the page", reading, onReadAloud)
                    ReadAloudSettings()
                }
                Text("Language, API keys and models are in Settings, Translation", style = ShioriText.meta, color = colors.textFaint)
            }
        }
    }
}

/** Says which service is translating right now, and for AI which model and whether it's loaded. */
@Composable
private fun RunningStatus() {
    val engine by AiEngine.state.collectAsState()
    val service = TranslatePrefs.service
    val text = if (service != TranslateService.AI) {
        "Running now: ${service.label}"
    } else {
        val model = AiModels.find(TranslatePrefs.aiModelId)
        val state = when {
            model == null -> "no model chosen"
            (engine as? AiState.Loaded)?.modelId == model.id -> "loaded"
            engine is AiState.Loading -> "loading…"
            engine is AiState.Failed -> "not loaded: ${(engine as AiState.Failed).message}"
            else -> "not loaded"
        }
        "Running now: AI model · ${model?.title ?: "none"} · $state"
    }
    Text(text, style = ShioriText.meta, color = ShioriTheme.colors.accentFg)
}

/** Picks a downloaded AI model and loads or unloads it. Loaded models use memory, so this is the only place that loads one. */
@Composable
private fun AiModelControls() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by AiModelStore.version.collectAsState()
    val engine by AiEngine.state.collectAsState()
    val downloaded = remember(version) { AiModels.all.filter { AiModelStore.isDownloaded(context, it) } }
    val selected = AiModels.find(TranslatePrefs.aiModelId)?.takeIf { it in downloaded }
        ?: downloaded.firstOrNull { it.recommended }
        ?: downloaded.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
        if (downloaded.isEmpty() || selected == null) {
            Text("No AI model is downloaded yet. Download one in Settings, Translation.", style = ShioriText.meta, color = ShioriTheme.colors.textFaint)
            return@Column
        }
        Choices("AI model", downloaded, selected, { it.title }) { TranslatePrefs.changeAiModel(it.id) }
        val isLoaded = (engine as? AiState.Loaded)?.modelId == selected.id
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
            if (isLoaded) {
                ActionChip("Unload") { scope.launch { AiEngine.unload() } }
            } else {
                ActionChip("Load", accent = true) { scope.launch { AiEngine.load(context, selected) } }
            }
            Text(aiStatus(engine), style = ShioriText.meta, color = ShioriTheme.colors.textFaint)
        }
    }
}

private fun aiStatus(state: AiState): String = when (state) {
    AiState.Unloaded -> "Not loaded. It uses memory, so load it only while you read"
    is AiState.Loading -> "Loading…"
    is AiState.Loaded -> "Loaded and ready"
    is AiState.Failed -> state.message
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(ShioriRadius.Xl)).background(ShioriTheme.colors.bgRaised)) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(label: String, options: List<T>, selected: T, text: (T) -> String, onPick: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
        Text(label, style = ShioriText.body, color = ShioriTheme.colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
            options.forEach { option -> ShioriChip(text(option), option == selected) { onPick(option) } }
        }
    }
}

@Composable
private fun ModeTile(mode: ReadingMode, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = ShioriTheme.colors
    val shape = RoundedCornerShape(ShioriRadius.Xl)
    Column(
        modifier
            .pressable(shape, onClick = onClick)
            .background(if (selected) colors.accentMuted else colors.bgRaised)
            .border(1.dp, if (selected) colors.accentDim else colors.borderDim, shape)
            .padding(vertical = ShioriSpacing.Sp4),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
    ) {
        Icon(painterResource(mode.icon), contentDescription = null, tint = if (selected) colors.accentFg else colors.textMuted, modifier = Modifier.size(22.dp))
        Text(mode.label, style = ShioriText.meta, color = if (selected) colors.accentFg else colors.textMuted)
    }
}
