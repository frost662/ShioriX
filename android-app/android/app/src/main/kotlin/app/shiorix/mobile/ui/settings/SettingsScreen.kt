package app.shiorix.mobile.ui.settings

import androidx.compose.runtime.mutableIntStateOf
import app.shiorix.mobile.backend.MediaContentType
import app.shiorix.mobile.library.Libraries
import app.shiorix.mobile.translate.TranslatePrefs
import app.shiorix.mobile.library.FolderEntity
import app.shiorix.mobile.library.FolderSections
import app.shiorix.mobile.ui.library.LibraryPrefs
import app.shiorix.mobile.update.AppUpdater
import app.shiorix.mobile.ui.components.pressable
import android.content.Intent
import android.net.Uri
import android.util.Log
import app.shiorix.mobile.ui.components.ShioriToast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import app.shiorix.mobile.BuildConfig
import app.shiorix.mobile.core.CrashReports
import app.shiorix.mobile.R
import app.shiorix.mobile.remote.ServerSession
import app.shiorix.mobile.library.ContentBlockLevel
import app.shiorix.mobile.library.ContentFilterDao
import app.shiorix.mobile.library.ContentFilterRule
import app.shiorix.mobile.library.FilterField
import app.shiorix.mobile.library.LocalBackupManager
import app.shiorix.mobile.library.LocalLibraryDatabase
import app.shiorix.mobile.library.LocalStorageInfo
import app.shiorix.mobile.library.LocalStorageManager
import app.shiorix.mobile.remote.TrackerAuthLauncher
import app.shiorix.mobile.tracking.LocalTrackingRepository
import app.shiorix.mobile.tracking.TrackerInfo
import app.shiorix.mobile.ui.components.ShioriChip
import app.shiorix.mobile.ui.components.PushSwitcher
import app.shiorix.mobile.ui.components.ShioriSectionLabel
import app.shiorix.mobile.ui.search.ContentFilterController
import app.shiorix.mobile.ui.theme.ShioriRadius
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme
import app.shiorix.mobile.ui.theme.ThemeController
import app.shiorix.mobile.core.AppRestart
import app.shiorix.mobile.core.StartupNotice
import app.shiorix.mobile.library.RestoreResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "SettingsScreen"

private val LEVELS = listOf("Off", "Moderate", "Strict")
private val LEVEL_HINTS = listOf(
    "Nothing is hidden.",
    "Hides titles that match rules marked Moderate.",
    "Hides titles that match any rule.",
)

private sealed interface Page {
    data object Root : Page
    data object Appearance : Page
    data class ThemeEditor(val id: String?) : Page
    data object Library : Page
    data object Translation : Page
    data object Content : Page
    data object Trackers : Page
    data object Server : Page
    data object Sync : Page
    data object Storage : Page
    data object Backup : Page
    data object About : Page
}

@Composable
fun SettingsScreen(onOpenExtensions: () -> Unit = {}) {
    var page by remember { mutableStateOf<Page>(Page.Root) }
    BackHandler(enabled = page != Page.Root) {
        page = if (page is Page.ThemeEditor) Page.Appearance else Page.Root
    }
    val toRoot = { page = Page.Root }
    PushSwitcher(page, depth = { it.depth }) { p ->
        when (p) {
            Page.Root -> SettingsRoot(onOpen = { page = it }, onOpenExtensions = onOpenExtensions)
            Page.Appearance -> AppearancePage(onBack = toRoot, onEditTheme = { page = Page.ThemeEditor(it) })
            is Page.ThemeEditor -> ThemeEditorPage(p.id, onBack = { page = Page.Appearance })
            Page.Library -> LibraryPage(onBack = toRoot)
            Page.Translation -> TranslationPage(onBack = toRoot)
            Page.Content -> ContentFilterPage(onBack = toRoot)
            Page.Trackers -> TrackersPage(onBack = toRoot)
            Page.Server -> ServerPage(onBack = toRoot)
            Page.Sync -> SyncPage(onBack = toRoot)
            Page.Storage -> StoragePage(onBack = toRoot)
            Page.Backup -> BackupPage(onBack = toRoot)
            Page.About -> AboutPage(onBack = toRoot)
        }
    }
}

private val Page.depth: Int
    get() = when (this) {
        Page.Root -> 0
        is Page.ThemeEditor -> 2
        else -> 1
    }

@Composable
private fun SettingsRoot(onOpen: (Page) -> Unit, onOpenExtensions: () -> Unit) {
    val context = LocalContext.current
    val filterDao = remember { ContentFilterDao(LocalLibraryDatabase.get(context)) }
    var ruleCount by remember { mutableStateOf(0) }
    var trackers by remember { mutableStateOf(emptyList<TrackerInfo>()) }
    var usedBytes by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
            TranslatePrefs.init(context)
            ContentFilterController.init(context)
            // A library database that won't open must not take Settings, where it can be restored, down with it.
            runCatching { ruleCount = filterDao.getAll().size }.onFailure { Log.w(TAG, "reading filter rules", it) }
            trackers = LocalTrackingRepository(context).getTrackers()
            runCatching { usedBytes = withContext(Dispatchers.IO) { LocalStorageManager(context).storageInfo().usedBytes } }
                .onFailure { Log.w(TAG, "reading storage use", it) }
    }

    SettingsPage("Settings") {
            item { UpdateAvailableRow { onOpen(Page.About) } }
            item { CrashReportRow() }
            item { CurrentThemeCard { onOpen(Page.Appearance) } }
            item {
                SettingsGroup("Preferences") {
                    SettingsRow("Appearance", icon = R.drawable.ph_paint_brush_light, value = ThemeController.nameFor(ThemeController.selectedId), chevron = true) { onOpen(Page.Appearance) }
                    GroupDivider()
                    SettingsRow("Library", icon = R.drawable.ph_folder_simple_light, chevron = true) { onOpen(Page.Library) }
                    GroupDivider()
                    SettingsRow("Translation", icon = R.drawable.ph_text_aa_light, value = TranslatePrefs.service.label, chevron = true) { onOpen(Page.Translation) }
                    GroupDivider()
                    SettingsRow(
                        "Content filter",
                        icon = R.drawable.ph_shield_check_light,
                        value = "${LEVELS[ContentFilterController.level]} · $ruleCount",
                        chevron = true,
                    ) { onOpen(Page.Content) }
                }
            }
            item {
                SettingsGroup("Sources") {
                    val server = ServerSession.current
                    SettingsRow(
                        "Server",
                        icon = if (server != null) R.drawable.ph_cloud_check_light else R.drawable.ph_cloud_slash_light,
                        subtitle = server?.let { it.name ?: it.baseUrl } ?: "Sync with Tsunagu on your computer",
                        value = if (server != null) (if (ServerSession.active) "On" else "Off") else null,
                        chevron = true,
                    ) { onOpen(Page.Server) }
                    GroupDivider()
                    SettingsRow("Sync", icon = R.drawable.ph_arrows_clockwise_light, subtitle = "Keep your other ShioriX devices in step", chevron = true) { onOpen(Page.Sync) }
                    GroupDivider()
                    SettingsRow("Extensions", icon = R.drawable.ph_puzzle_piece_light, subtitle = "Repositories and installed sources", chevron = true, onClick = onOpenExtensions)
                    GroupDivider()
                    val connected = trackers.count { it.isLoggedIn }
                    SettingsRow("Trackers", icon = R.drawable.ph_broadcast_light, value = if (connected > 0) "$connected connected" else "None", chevron = true) { onOpen(Page.Trackers) }
                }
            }
            item {
                SettingsGroup("Data") {
                    SettingsRow("Storage", icon = R.drawable.ph_hard_drives_light, value = usedBytes?.let(::formatBytes), chevron = true) { onOpen(Page.Storage) }
                    GroupDivider()
                    SettingsRow("Backup & restore", icon = R.drawable.ph_archive_light, chevron = true) { onOpen(Page.Backup) }
                }
            }
            item {
                SettingsGroup {
                    val update by AppUpdater.available.collectAsState()
                    SettingsRow("About ShioriX", icon = R.drawable.ph_info_light, value = if (update != null) "Update available" else BuildConfig.VERSION_NAME, chevron = true) { onOpen(Page.About) }
                }
            }
    }
}

@Composable
private fun CurrentThemeCard(onClick: () -> Unit) {
    val colors = ShioriTheme.colors
    val shape = RoundedCornerShape(ShioriRadius.Xl)
    Row(
            Modifier
                .fillMaxWidth()
                .pressable(shape, onClick = onClick)
                .background(colors.bgSurface)
                .border(1.dp, colors.borderDim, shape)
                .padding(ShioriSpacing.Sp3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
    ) {
            ThemePreview(
                colors,
                Modifier.width(92.dp).height(70.dp).clip(RoundedCornerShape(ShioriRadius.Lg)).border(1.dp, colors.borderDim, RoundedCornerShape(ShioriRadius.Lg)),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                ShioriSectionLabel("Theme")
                Text(ThemeController.nameFor(ThemeController.selectedId), style = ShioriText.heading, color = colors.textPrimary)
                Text(if (ThemeController.followSystem) "Matches system" else "Tap to change or create your own", style = ShioriText.meta, color = colors.textMuted)
            }
            Icon(painterResource(R.drawable.ph_caret_right_bold), contentDescription = null, tint = colors.textFaint, modifier = Modifier.size(12.dp))
    }
}

@Composable
private fun LibraryPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = ShioriTheme.colors
    val scope = rememberCoroutineScope()
    val repo = remember { Libraries.active(context) }
    var separate by remember { mutableStateOf(FolderSections.separate(context)) }
    var showAll by remember { mutableStateOf(LibraryPrefs.showAll(context)) }
    var folders by remember { mutableStateOf(emptyList<FolderEntity>()) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        folders = runCatching { repo.getFolders() }.onFailure { Log.w("SettingsScreen", "listing folders", it) }.getOrDefault(folders)
    }

    SettingsPage("Library", onBack = onBack) {
        item {
            SettingsGroup("Folders") {
                SettingsToggleRow(
                    "Keep folders separate",
                    checked = separate,
                    onCheckedChange = { separate = it; FolderSections.setSeparate(context, it) },
                    subtitle = "Manga, novel and anime folders only appear in their own section",
                )
                SettingsToggleRow(
                    "Show All tab",
                    checked = showAll,
                    onCheckedChange = { showAll = it; LibraryPrefs.setShowAll(context, it) },
                    subtitle = "Lists every saved title as the first tab. Off, the library opens on your first folder",
                )
            }
        }
        if (folders.isNotEmpty()) {
            item {
                SettingsGroup("Sections", footer = "An unassigned folder shows ${if (separate) "where its titles are" else "in every section"}.") {
                    folders.forEachIndexed { index, folder ->
                        if (index > 0) GroupDivider()
                        Column(Modifier.padding(ShioriSpacing.Sp3), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                            Text(folder.name, style = ShioriText.body, color = colors.textSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                                listOf(MediaContentType.MANGA to "Manga", MediaContentType.NOVEL to "Novels", MediaContentType.ANIME to "Anime").forEach { (type, label) ->
                                    ShioriChip(label, selected = type in folder.contentTypes) {
                                        val next = if (type in folder.contentTypes) folder.contentTypes - type else folder.contentTypes + type
                                        scope.launch {
                                            runCatching { repo.setFolderTypes(folder.id, next) }.onFailure { Log.w("SettingsScreen", "assigning a folder", it) }
                                            reload++
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContentFilterPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = ShioriTheme.colors
    val dao = remember { ContentFilterDao(LocalLibraryDatabase.get(context)) }
    var rules by remember { mutableStateOf(emptyList<ContentFilterRule>()) }
    var keyword by remember { mutableStateOf("") }
    var field by remember { mutableStateOf(FilterField.GENRE) }
    var level by remember { mutableStateOf(ContentBlockLevel.MODERATE) }

    fun reload() = scope.launch {
        runCatching { rules = dao.getAll() }.onFailure { ShioriToast.show("Couldn't read the filter rules") }
    }

    LaunchedEffect(Unit) { reload() }

    SettingsPage("Content filter", onBack = onBack) {
            item {
                SettingsGroup("Blocking", footer = LEVEL_HINTS[ContentFilterController.level]) {
                    Row(Modifier.padding(ShioriSpacing.Sp3), horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                        LEVELS.forEachIndexed { i, label ->
                            ShioriChip(label, selected = ContentFilterController.level == i, modifier = Modifier.weight(1f)) {
                                ContentFilterController.setLevel(context, i)
                            }
                        }
                    }
                }
            }
            item {
                SettingsGroup("Add rule") {
                    Column(Modifier.padding(ShioriSpacing.Sp3), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2), verticalAlignment = Alignment.CenterVertically) {
                            TextInput(keyword, { keyword = it }, "Keyword or genre", Modifier.weight(1f))
                            ActionChip("Add", icon = R.drawable.ph_plus_light, accent = keyword.isNotBlank()) {
                                if (keyword.isBlank()) return@ActionChip
                                val rule = ContentFilterRule(category = "custom", field = field, keyword = keyword.trim().lowercase(), blockLevel = level)
                                keyword = ""
                                scope.launch {
                                    runCatching { dao.add(rule) }.onFailure { ShioriToast.show("Couldn't add the rule") }
                                    reload()
                                }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                            FilterField.entries.filter { it != FilterField.TAG }.forEach { f ->
                                ShioriChip(f.name.lowercase().replaceFirstChar(Char::uppercase), selected = field == f) { field = f }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                            ContentBlockLevel.entries.forEach { l ->
                                ShioriChip(l.name.lowercase().replaceFirstChar(Char::uppercase), selected = level == l) { level = l }
                            }
                        }
                    }
                }
            }
            item {
                SettingsGroup("Rules") {
                    if (rules.isEmpty()) {
                        Text("No rules yet", style = ShioriText.sub, color = colors.textFaint, modifier = Modifier.padding(ShioriSpacing.Sp4))
                    }
                    rules.forEachIndexed { i, rule ->
                        if (i > 0) GroupDivider()
                        SettingsRow(
                            rule.keyword,
                            icon = R.drawable.ph_shield_check_light,
                            subtitle = "${rule.field.name.lowercase()} · ${rule.blockLevel.name.lowercase()}",
                            trailing = {
                                Icon(
                                    painterResource(R.drawable.ph_x_light),
                                    contentDescription = "Remove",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(ShioriRadius.Md)).clickable {
                                        scope.launch {
                                            runCatching { dao.remove(rule.id) }.onFailure { ShioriToast.show("Couldn't remove the rule") }
                                            reload()
                                        }
                                    }.padding(7.dp),
                                )
                            },
                        )
                    }
                }
            }
    }
}

@Composable
private fun TrackersPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = ShioriTheme.colors
    val repo = remember { LocalTrackingRepository(context) }
    var trackers by remember { mutableStateOf(repo.getTrackers()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) trackers = repo.getTrackers() }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
    }

    SettingsPage("Trackers", onBack = onBack) {
            item {
                SettingsGroup(footer = "Connected trackers sync your reading progress as you go.") {
                    trackers.forEachIndexed { i, tracker ->
                        if (i > 0) GroupDivider()
                        SettingsRow(
                            tracker.name,
                            subtitle = if (tracker.isLoggedIn) "Connected as ${tracker.username}" else "Not connected",
                            leading = {
                                AsyncImage(
                                    model = trackerIcon(tracker.key) ?: tracker.iconUrl,
                                    contentDescription = null,
                                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(ShioriRadius.Md)).background(colors.bgOverlay),
                                )
                            },
                            trailing = {
                                if (tracker.isLoggedIn) {
                                    ActionChip("Disconnect") { repo.logout(tracker.key); trackers = repo.getTrackers() }
                                } else {
                                    ActionChip("Connect", accent = true) { TrackerAuthLauncher.launch(context, tracker.authUrl) }
                                }
                            },
                        )
                    }
                }
            }
    }
}

@Composable
private fun StoragePage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = ShioriTheme.colors
    val manager = remember { LocalStorageManager(context) }
    var info by remember { mutableStateOf<LocalStorageInfo?>(null) }
    var confirming by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { runCatching { info = manager.storageInfo() }.onFailure { ShioriToast.show("Couldn't read storage use") } }

    SettingsPage("Storage", onBack = onBack) {
            info?.let { storage ->
                item {
                    val shape = RoundedCornerShape(ShioriRadius.Xl)
                    Column(
                        Modifier.fillMaxWidth().clip(shape).background(colors.bgSurface).border(1.dp, colors.borderDim, shape).padding(ShioriSpacing.Sp4),
                        verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
                    ) {
                        ShioriSectionLabel("Used by ShioriX")
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                            Text(formatBytes(storage.usedBytes), style = ShioriText.bigValue, color = colors.textPrimary)
                            Text("${formatBytes(storage.freeBytes)} free", style = ShioriText.meta, color = colors.textFaint, modifier = Modifier.padding(bottom = 3.dp))
                        }
                        val fraction = if (storage.totalBytes > 0) (storage.usedBytes.toFloat() / storage.totalBytes).coerceIn(0.01f, 1f) else 0f
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(ShioriRadius.Sm)).background(colors.bgOverlay)) {
                            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colors.accent))
                        }
                    }
                }
                item {
                    SettingsGroup("Categories", footer = "Clearing frees space without touching your library. Clearing a server you've left also removes its progress and anything else it left here.") {
                        storage.categories.forEachIndexed { i, category ->
                            if (i > 0) GroupDivider()
                            val confirm = confirming == category.key
                            SettingsRow(
                                category.label,
                                icon = R.drawable.ph_hard_drives_light,
                                subtitle = "${formatBytes(category.bytes)} · ${category.fileCount} files",
                                // The database is the library itself; it goes with Backup & restore, never from here.
                                trailing = if (category.key == "database") null else {
                                    { ActionChip(if (confirm) "Confirm" else "Clear", danger = confirm) {
                                        if (!confirm) confirming = category.key
                                        else scope.launch {
                                            runCatching { manager.clearCategory(category.key) }.onFailure { ShioriToast.show("Couldn't clear ${category.label}") }
                                            confirming = null
                                            runCatching { info = manager.storageInfo() }
                                        }
                                    } }
                                },
                            )
                        }
                    }
                }
            }
    }
}

@Composable
private fun BackupPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmRestore by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }
    val backup = remember { LocalBackupManager(context) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
            if (uri != null) scope.launch {
                runCatching { backup.exportTo(uri) }
                    .onSuccess { ShioriToast.show("Backup saved (${formatBytes(it)})") }
                    .onFailure { ShioriToast.show("Couldn't save the backup: ${it.message ?: it.javaClass.simpleName}", long = true) }
            }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            confirmRestore = false
            if (uri != null && !restoring) scope.launch {
                restoring = true
                // Leaving the page mustn't stop a restore halfway, or skip the restart it needs.
                withContext(NonCancellable) {
                    when (val result = backup.restore(uri)) {
                        is RestoreResult.Rejected -> ShioriToast.show(result.message, long = true)
                        is RestoreResult.Restored -> {
                            ShioriToast.show(result.message, long = true)
                            if (result.restartRequired) {
                                result.afterRestart?.let { StartupNotice.post(context, it) }
                                delay(4_000)
                                AppRestart.restart(context)
                            }
                        }
                    }
                }
                restoring = false
            }
    }

    SettingsPage("Backup & restore", onBack = onBack) {
            item {
                SettingsGroup(footer = "A backup is a Tsunagu server backup (.db) of this phone's library, folders, reading progress and history. Restore one made here or on another device, such as ShioriX on your computer, or an older ShioriX phone backup. A Mihon or Tachiyomi backup (.tachibk) is added to your library. Downloads and content filters aren't included.") {
                    SettingsRow("Create backup", icon = R.drawable.ph_upload_simple_light, subtitle = "Save your library to a file you choose", chevron = true) {
                        exportLauncher.launch(backup.suggestedName())
                    }
                    GroupDivider()
                    SettingsRow(
                        when {
                            restoring -> "Restoring…"
                            confirmRestore -> "Pick a backup to restore"
                            else -> "Restore backup"
                        },
                        icon = R.drawable.ph_download_simple_light,
                        subtitle = when {
                            restoring -> "Keep ShioriX open until it finishes"
                            confirmRestore -> "Your current library will be replaced"
                            else -> "From a phone backup or a Tsunagu server backup"
                        },
                        danger = confirmRestore,
                        chevron = !restoring,
                    ) {
                        // The picker shows every file: many report .db and .tachibk files as a generic type or none at
                        // all, so narrowing it would hide them. What the file holds decides what happens to it.
                        if (restoring) return@SettingsRow
                        if (confirmRestore) importLauncher.launch(arrayOf("*/*")) else confirmRestore = true
                    }
                }
            }
    }
}

@Composable
private fun CrashReportRow() {
    val context = LocalContext.current
    var report by remember { mutableStateOf(CrashReports.last()) }
    if (report == null) return
    SettingsGroup("Last crash", footer = "The report holds the app version, the phone model and where ShioriX failed. It only leaves the phone if you share it.") {
        SettingsRow("Share crash report", icon = R.drawable.ph_warning_circle_light, subtitle = "ShioriX closed unexpectedly", chevron = true) {
            CrashReports.share(context)
        }
        GroupDivider()
        SettingsRow("Dismiss", icon = R.drawable.ph_x_light) {
            CrashReports.clear()
            report = null
        }
    }
}

@Composable
private fun AboutPage(onBack: () -> Unit) {
    val colors = ShioriTheme.colors

    SettingsPage("About", onBack = onBack) {
            item {
                val shape = RoundedCornerShape(ShioriRadius.Xl)
                Column(
                    Modifier.fillMaxWidth().clip(shape).background(colors.bgSurface).border(1.dp, colors.borderDim, shape).padding(ShioriSpacing.Sp5),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp1),
                ) {
                    Text("ShioriX", style = ShioriText.title, color = colors.textPrimary)
                    Text("v${BuildConfig.VERSION_NAME}", style = ShioriText.sub, color = colors.textMuted)
                    Text("Manga, novels and anime, with Tsunagu running on-device", style = ShioriText.meta, color = colors.textFaint, modifier = Modifier.padding(top = ShioriSpacing.Sp2))
                }
            }
            updatesGroup()
    }
}

private fun trackerIcon(key: String): Int? = when (key) {
    "anilist" -> R.drawable.tracker_anilist
    "mal" -> R.drawable.tracker_mal
    else -> null
}

private fun formatBytes(bytes: Long): String {
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1 -> "%.1f GB".format(gb)
        mb >= 1 -> "%.1f MB".format(mb)
        kb >= 1 -> "%.0f KB".format(kb)
        else -> "$bytes B"
    }
}
