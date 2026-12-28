package app.shiorix.mobile.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.shiorix.mobile.R
import app.shiorix.mobile.ai.AiEngine
import app.shiorix.mobile.ai.AiModel
import app.shiorix.mobile.ai.AiModelStore
import app.shiorix.mobile.ai.AiModels
import app.shiorix.mobile.ai.AiState
import androidx.compose.runtime.collectAsState
import app.shiorix.mobile.translate.MlKitModels
import app.shiorix.mobile.translate.OcrScript
import app.shiorix.mobile.translate.TranslatePrefs
import app.shiorix.mobile.ui.components.ShioriChip
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TranslationPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = ShioriTheme.colors
    val scope = rememberCoroutineScope()
    TranslatePrefs.init(context)

    var googleKey by remember { mutableStateOf(TranslatePrefs.googleKey) }
    var lingva by remember { mutableStateOf(TranslatePrefs.lingvaUrl) }
    var pickingLanguage by remember { mutableStateOf(false) }
    var downloaded by remember { mutableStateOf(emptyMap<String, Boolean>()) }
    var downloading by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    // Auto-detect may read any of these, so each one's translation model is listed.
    val sources = if (TranslatePrefs.script == OcrScript.AUTO) listOf("ja", "ko", "en") else listOf(TranslatePrefs.script.tag)
    val target = TranslatePrefs.target
    val languages = (sources + target).distinct()

    LaunchedEffect(sources, target, reload) {
        downloaded = languages.associateWith { tag -> runCatching { MlKitModels.isDownloaded(tag) }.getOrDefault(false) }
    }

    SettingsPage("Translation", onBack = onBack) {
        item {
            SettingsGroup("Text on the page", footer = "Each page is read in this language, then translated into the language below.") {
                Column(Modifier.padding(ShioriSpacing.Sp3), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                        OcrScript.entries.forEach { script ->
                            ShioriChip(script.label, TranslatePrefs.script == script) { TranslatePrefs.changeScript(script) }
                        }
                    }
                }
                GroupDivider()
                SettingsRow("Translate into", icon = R.drawable.ph_text_aa_light, value = MlKitModels.name(target), chevron = true) { pickingLanguage = true }
            }
        }
        item {
            AiModelsGroup()
        }
        item {
            SettingsGroup("Services", footer = "Choose the service in the reader panel, under Translation.") {
                Column(Modifier.padding(ShioriSpacing.Sp3), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                    Text("ML Kit", style = ShioriText.body, color = colors.textSecondary)
                    Text(
                        "Runs on this phone and works offline. Each language downloads once, about 30 MB, the first time you use it.",
                        style = ShioriText.meta,
                        color = colors.textFaint,
                    )
                    languages.forEach { tag ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(MlKitModels.name(tag), style = ShioriText.sub, color = colors.textSecondary)
                            when {
                                downloading == tag -> Text("Downloading…", style = ShioriText.meta, color = colors.textMuted)
                                downloaded[tag] == true -> Text("On this phone", style = ShioriText.meta, color = colors.accentFg)
                                else -> ActionChip("Download", accent = true) {
                                    scope.launch {
                                        downloading = tag
                                        error = null
                                        runCatching { MlKitModels.download(tag) }.onFailure { error = it.message ?: "The download failed" }
                                        downloading = null
                                        reload++
                                    }
                                }
                            }
                        }
                    }
                    error?.let { Text(it, style = ShioriText.meta, color = Danger) }
                }
                GroupDivider()
                Column(Modifier.padding(ShioriSpacing.Sp3), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                    Text("Google Cloud Translation", style = ShioriText.body, color = colors.textSecondary)
                    Text("Paste an API key with the Cloud Translation API turned on. It's kept encrypted on this phone.", style = ShioriText.meta, color = colors.textFaint)
                    TextInput(
                        googleKey,
                        { googleKey = it; TranslatePrefs.changeGoogleKey(it) },
                        "API key",
                        Modifier.fillMaxWidth(),
                        mono = true,
                        password = true,
                    )
                }
                GroupDivider()
                Column(Modifier.padding(ShioriSpacing.Sp3), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                    Text("Lingva", style = ShioriText.body, color = colors.textSecondary)
                    Text("A free Google Translate front end. Keep the default, or use the address of a Lingva server you trust.", style = ShioriText.meta, color = colors.textFaint)
                    TextInput(
                        lingva,
                        { lingva = it; TranslatePrefs.changeLingvaUrl(it) },
                        TranslatePrefs.DEFAULT_LINGVA,
                        Modifier.fillMaxWidth(),
                        mono = true,
                        keyboard = KeyboardType.Uri,
                    )
                }
            }
        }
    }

    if (pickingLanguage) {
        LanguagePickerSheet(
            selected = target,
            onPick = { TranslatePrefs.changeTarget(it); pickingLanguage = false },
            onDismiss = { pickingLanguage = false },
        )
    }
}

@Composable
private fun AiModelsGroup() {
    val context = LocalContext.current
    val colors = ShioriTheme.colors
    val scope = rememberCoroutineScope()
    val version by AiModelStore.version.collectAsState()
    val progress by AiModelStore.progress.collectAsState()
    val errors by AiModelStore.errors.collectAsState()
    val engine by AiEngine.state.collectAsState()
    TranslatePrefs.init(context)

    val downloaded = remember(version) { AiModels.all.filter { AiModelStore.isDownloaded(context, it) } }
    val loadedId = (engine as? AiState.Loaded)?.modelId

    // Downloaded models come first, so the one in use is easy to find.
    if (downloaded.isNotEmpty()) {
        SettingsGroup("On this phone", footer = "Load one of these from the reader panel, under Translation.") {
            downloaded.forEachIndexed { index, model ->
                if (index > 0) GroupDivider()
                val inUse = TranslatePrefs.aiModelId == model.id
                Column(Modifier.padding(ShioriSpacing.Sp3), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                        Text(model.title, style = ShioriText.sub, color = colors.textSecondary)
                        if (inUse) Text("In use", style = ShioriText.meta, color = colors.accentFg)
                    }
                    Text("${model.languages} · ${sizeLabel(model.sizeBytes)} · ${model.license} license", style = ShioriText.meta, color = colors.textFaint)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                        if (!inUse) ActionChip("Use", accent = true) { TranslatePrefs.changeAiModel(model.id) }
                        Spacer(Modifier.weight(1f))
                        ActionChip("Delete", danger = true) {
                            scope.launch {
                                if (loadedId == model.id) AiEngine.unload()
                                if (inUse) TranslatePrefs.changeAiModel(null)
                                AiModelStore.delete(context, model)
                            }
                        }
                    }
                }
            }
        }
    }

    SettingsGroup("Download a model", footer = "Each model comes in several sizes. Smaller files use less memory and run faster, but translate less accurately.") {
        AiModels.families.forEachIndexed { index, family ->
            if (index > 0) GroupDivider()
            var quant by remember(family.id) { mutableStateOf(family.models.firstOrNull { it.recommended } ?: family.models.first()) }
            val isDownloaded = remember(version, quant.id) { AiModelStore.isDownloaded(context, quant) }
            val fraction = progress[quant.id]
            Column(Modifier.padding(ShioriSpacing.Sp3), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                Text(family.title, style = ShioriText.sub, color = colors.textSecondary)
                Text("${family.languages} · ${family.license} license", style = ShioriText.meta, color = colors.textFaint)
                QuantDropdown(family.models, quant, downloadedIds = downloaded.map { it.id }.toSet()) { quant = it }
                when {
                    fraction != null -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Downloading ${(fraction * 100).toInt()}%", style = ShioriText.meta, color = colors.textMuted)
                        ActionChip("Cancel") { AiModelStore.cancel(quant) }
                    }
                    isDownloaded -> Text("On this phone. Use it from the list above", style = ShioriText.meta, color = colors.accentFg)
                    else -> ActionChip("Download ${quant.quant}", accent = true) { AiModelStore.download(context, quant) }
                }
                errors[quant.id]?.let { Text(it, style = ShioriText.meta, color = Danger) }
            }
        }
    }
}

@Composable
private fun QuantDropdown(models: List<AiModel>, selected: AiModel, downloadedIds: Set<String>, onPick: (AiModel) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ActionChip("${selected.quant} · ${sizeLabel(selected.sizeBytes)}${if (selected.id in downloadedIds) " ✓" else ""}  ▾") { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            models.forEach { model ->
                val tags = listOfNotNull(
                    if (model.recommended) "recommended" else null,
                    if (model.id in downloadedIds) "on this phone" else null,
                ).joinToString(" · ")
                DropdownMenuItem(
                    text = {
                        Text(
                            "${model.quant} · ${sizeLabel(model.sizeBytes)}" + if (tags.isNotEmpty()) "  ($tags)" else "",
                            style = ShioriText.sub,
                        )
                    },
                    onClick = { onPick(model); open = false },
                )
            }
        }
    }
}

private fun sizeLabel(bytes: Long): String =
    if (bytes >= 1_000_000_000L) "%.2f GB".format(bytes / 1_000_000_000.0) else "%d MB".format(bytes / 1_000_000)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguagePickerSheet(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = ShioriTheme.colors
    val languages = remember { MlKitModels.all() }
    var filter by remember { mutableStateOf("") }
    val shown = remember(filter, languages) { languages.filter { MlKitModels.name(it).contains(filter.trim(), ignoreCase = true) } }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = colors.bgSurface) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = ShioriSpacing.Sp4).padding(bottom = ShioriSpacing.Sp4),
            verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
        ) {
            Text("Translate into", style = ShioriText.heading, color = colors.textPrimary)
            TextInput(filter, { filter = it }, "Find a language", Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
                items(shown, key = { it }) { tag ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(tag) }.padding(vertical = ShioriSpacing.Sp3),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(MlKitModels.name(tag), style = ShioriText.body, color = if (tag == selected) colors.accentFg else colors.textPrimary)
                        if (tag == selected) {
                            Icon(painterResource(R.drawable.ph_check_square_fill), contentDescription = null, tint = colors.accentFg, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
