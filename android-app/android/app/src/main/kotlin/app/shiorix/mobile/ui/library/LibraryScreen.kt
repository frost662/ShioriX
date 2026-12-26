package app.shiorix.mobile.ui.library

import app.shiorix.mobile.library.createFolderFor
import app.shiorix.mobile.library.FolderSections
import app.shiorix.mobile.ui.components.SkeletonPosterGrid
import app.shiorix.mobile.ui.components.rememberReselectGridState
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import app.shiorix.mobile.R
import app.shiorix.mobile.library.DownloadStatus
import app.shiorix.mobile.library.FolderEntity
import app.shiorix.mobile.library.CoreMigration
import app.shiorix.mobile.library.LibraryMediaEntity
import app.shiorix.mobile.library.LocalLibraryRepository
import app.shiorix.mobile.ui.components.ContentTypeFilterController
import app.shiorix.mobile.ui.components.ShioriChip
import app.shiorix.mobile.ui.components.ShioriHeaderAction
import app.shiorix.mobile.ui.components.ShioriSearchField
import app.shiorix.mobile.ui.components.ShioriSectionLabel
import app.shiorix.mobile.ui.components.ShioriTopBar
import app.shiorix.mobile.ui.components.ShioriToast
import app.shiorix.mobile.ui.components.pressable
import app.shiorix.mobile.remote.ServerSession
import app.shiorix.mobile.library.Libraries
import androidx.compose.runtime.collectAsState
import app.shiorix.mobile.ui.theme.ShioriRadius
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LibrarySort(val label: String) { LAST_READ("Last read"), DATE_ADDED("Date added"), TITLE("Title") }

private enum class Progress(val label: String) { STARTED("Started"), NOT_STARTED("Not started") }

private enum class Status(val label: String) { ONGOING("Ongoing"), COMPLETED("Completed"), ON_HIATUS("Hiatus"), CANCELLED("Cancelled") }

private data class LibraryFilters(
    val progress: Progress? = null,
    val downloaded: Boolean = false,
    val status: Status? = null,
) {
    val active get() = progress != null || downloaded || status != null
}

private data class LibraryData(
    val items: List<LibraryMediaEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val folderMembers: Map<Long, Set<String>> = emptyMap(),
    val downloaded: Set<String> = emptySet(),
    val started: Set<String> = emptySet(),
    /** Phone titles not in the library service yet, with why, shown from the phone database meanwhile. */
    val moving: Map<String, String> = emptyMap(),
)

internal object LibraryPrefs {
    private const val NAME = "shiorix_library_prefs"

    fun sort(context: Context): Pair<LibrarySort, Boolean> {
        val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val mode = runCatching { LibrarySort.valueOf(prefs.getString("sort", null)!!) }.getOrDefault(LibrarySort.LAST_READ)
        return mode to prefs.getBoolean("descending", true)
    }

    fun setSort(context: Context, mode: LibrarySort, descending: Boolean) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("sort", mode.name).putBoolean("descending", descending).apply()
    }

    /** The All tab is hidden unless turned on; the library then opens on the first folder. */
    fun showAll(context: Context): Boolean = context.getSharedPreferences(NAME, Context.MODE_PRIVATE).getBoolean("showAll", false)

    fun setShowAll(context: Context, value: Boolean) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putBoolean("showAll", value).apply()
    }

    fun tab(context: Context): Long? = context.getSharedPreferences(NAME, Context.MODE_PRIVATE).getLong("tab", -1L).takeIf { it >= 0 }

    fun setTab(context: Context, id: Long?) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putLong("tab", id ?: -1L).apply()
    }
}

private val LibraryMediaEntity.key get() = "$originId:$mediaId"

private fun LibraryMediaEntity.statusValue(): Status? {
    val s = status?.uppercase()?.replace(' ', '_') ?: return null
    return if (s == "PUBLISHING_FINISHED") Status.COMPLETED else Status.entries.firstOrNull { it.name == s }
}

private enum class Sheet { SORT, FILTER, FOLDERS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenMedia: (String, String) -> Unit = { _, _ -> },
    onBrowse: () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = ShioriTheme.colors
    val scope = rememberCoroutineScope()
    val serverMode by ServerSession.serverMode.collectAsState()
    val reachable by ServerSession.reachable.collectAsState()
    val repo = remember(serverMode) { Libraries.active(context) }
    val device = remember { LocalLibraryRepository(context) }
    // Offline in server mode the library is the server's last answer: only what's downloaded can open.
    val offline = serverMode && !reachable
    val activeType = ContentTypeFilterController.current.mediaType
    val migrationChanges by CoreMigration.changes.collectAsState()
    var retrying by remember { mutableStateOf(false) }

    var loading by remember { mutableStateOf(true) }
    var data by remember { mutableStateOf(LibraryData()) }
    var reload by remember { mutableIntStateOf(0) }
    var tab by remember { mutableStateOf(LibraryPrefs.tab(context)) }
    val showAll = remember { LibraryPrefs.showAll(context) }
    val chipRow = rememberLazyListState()
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filters by remember { mutableStateOf(LibraryFilters()) }
    var sort by remember { mutableStateOf(LibraryPrefs.sort(context)) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var menuFor by remember { mutableStateOf<LibraryMediaEntity?>(null) }
    val searchFocus = remember { FocusRequester() }

    fun selectTab(id: Long?) {
        tab = id
        LibraryPrefs.setTab(context, id)
    }

    fun folders(action: suspend () -> Unit) = scope.launch {
        try {
            withContext(Dispatchers.IO) { action() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("LibraryScreen", "changing folders", e)
            ShioriToast.show("Couldn't change folders: ${e.message ?: e.javaClass.simpleName}")
        }
        reload++
    }

    LaunchedEffect(activeType, reload, serverMode, reachable, migrationChanges) {
        // A library that can't be read shows as empty instead of crashing the app on its first screen.
        val loaded = try {
            withContext(Dispatchers.IO) {
                val stored = if (activeType == null) repo.getLibrary() else repo.getLibrary(activeType)
                // Titles the library service doesn't have yet still belong to the library; they show as moving.
                val waiting = if (serverMode) emptyList() else runCatching { CoreMigration.waiting(context) }
                    .onFailure { Log.w("LibraryScreen", "listing titles still to move", it) }.getOrDefault(emptyList())
                    .filter { activeType == null || it.title.contentType == activeType }
                    .filter { w -> stored.none { it.key == w.title.key } }
                val items = stored + waiting.map { it.title }
                val folders = repo.getFolders()
                LibraryData(
                    items = items,
                    moving = waiting.associate { it.title.key to it.reason },
                    folders = folders,
                    folderMembers = folders.associate { f -> f.id to repo.getFolderContents(f.id).map { it.key }.toSet() },
                    downloaded = device.getDownloads(DownloadStatus.DONE).map { "${it.originId}:${it.mediaId}" }.toSet(),
                    started = repo.getProgressSince(0L).map { "${it.originId}:${it.mediaId}" }.toSet(),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("LibraryScreen", "loading the library", e)
            null
        }
        if (loaded != null) data = loaded
        if (tab != null && data.folders.none { it.id == tab }) selectTab(null)
        loading = false
    }

    LaunchedEffect(searchOpen) { if (searchOpen) runCatching { searchFocus.requestFocus() } }

    // In a section, only that section's folders get tabs; `data.items` is already that section's titles.
    val separate = FolderSections.separate(context)
    fun memberTypes(folderId: Long) = data.items.filter { it.key in data.folderMembers[folderId].orEmpty() }.map { it.contentType }
    val tabFolders = if (activeType == null) data.folders
    else data.folders.filter { FolderSections.shows(it, memberTypes(it.id), activeType, separate) }
    if (!loading && tab != null && tabFolders.none { it.id == tab }) LaunchedEffect(tab, activeType) { selectTab(null) }

    // With All hidden the library stands on the first folder, so the tab row and the grid always agree.
    val allVisible = showAll || tabFolders.isEmpty()
    val current: Long? = if (tab == null && !allVisible) tabFolders.firstOrNull()?.id else tab
    val tabOrder: List<Long?> = (if (allVisible) listOf<Long?>(null) else emptyList()) + tabFolders.map { it.id }
    val swipePx = with(LocalDensity.current) { 64.dp.toPx() }
    LaunchedEffect(current, tabOrder.size) {
        val index = tabOrder.indexOf(current)
        if (index >= 0) chipRow.animateScrollToItem(index)
    }

    val inTab = current?.let { id -> data.items.filter { it.key in data.folderMembers[id].orEmpty() } } ?: data.items
    val (sortMode, descending) = sort
    val shown = inTab
        .filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
        .filter {
            when (filters.progress) {
                Progress.STARTED -> it.key in data.started
                Progress.NOT_STARTED -> it.key !in data.started
                null -> true
            }
        }
        .filter { !filters.downloaded || it.key in data.downloaded }
        .filter { filters.status == null || it.statusValue() == filters.status }
        .let { list ->
            val sorted = when (sortMode) {
                LibrarySort.TITLE -> list.sortedBy { it.title.lowercase() }
                LibrarySort.LAST_READ -> list.sortedBy { it.lastViewedAt ?: 0L }
                LibrarySort.DATE_ADDED -> list.sortedBy { it.addedAt }
            }
            val ordered = if (descending) sorted.reversed() else sorted
            if (offline) ordered.sortedByDescending { it.key in data.downloaded } else ordered
        }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        ShioriTopBar(
            title = "Library",
            trailing = {
                ShioriHeaderAction(R.drawable.ph_magnifying_glass_light, "Search", active = searchOpen || query.isNotEmpty()) {
                    if (searchOpen) query = ""
                    searchOpen = !searchOpen
                }
                ShioriHeaderAction(if (descending) R.drawable.ph_sort_descending_light else R.drawable.ph_sort_ascending_light, "Sort") { sheet = Sheet.SORT }
                ShioriHeaderAction(R.drawable.ph_funnel_simple_light, "Filter", active = filters.active) { sheet = Sheet.FILTER }
            },
        )

        if (searchOpen) {
            ShioriSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search your library",
                focusRequester = searchFocus,
                modifier = Modifier.padding(start = ShioriSpacing.Sp4, end = ShioriSpacing.Sp4, bottom = ShioriSpacing.Sp2),
            )
        }

        if (data.items.isNotEmpty() || data.folders.isNotEmpty()) {
            LazyRow(
                state = chipRow,
                contentPadding = PaddingValues(horizontal = ShioriSpacing.Sp4),
                horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = ShioriSpacing.Sp2),
            ) {
                if (allVisible) item { ShioriChip("All", selected = current == null, count = data.items.size) { selectTab(null) } }
                items(tabFolders, key = { it.id }) { folder ->
                    val count = data.items.count { it.key in data.folderMembers[folder.id].orEmpty() }
                    ShioriChip(folder.name, selected = current == folder.id, count = count) { selectTab(folder.id) }
                }
                item { FolderEditChip(hasFolders = data.folders.isNotEmpty()) { sheet = Sheet.FOLDERS } }
            }
        }

        if (data.moving.isNotEmpty()) {
            MovingNotice(data.moving, retrying) {
                retrying = true
                scope.launch {
                    withContext(Dispatchers.IO) { runCatching { CoreMigration.run(context) } }
                    retrying = false
                    reload++
                }
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // Swiping sideways moves to the neighbouring folder; up and down still scroll the grid.
                .pointerInput(tabOrder, current) {
                    var drag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onHorizontalDrag = { change, amount -> change.consume(); drag += amount },
                        onDragEnd = {
                            val index = tabOrder.indexOf(current)
                            val next = when {
                                drag < -swipePx -> index + 1
                                drag > swipePx -> index - 1
                                else -> index
                            }
                            if (index >= 0 && next != index && next in tabOrder.indices) selectTab(tabOrder[next])
                        },
                    )
                },
        ) {
        when {
            loading -> SkeletonPosterGrid(modifier = Modifier.padding(start = ShioriSpacing.Sp4, end = ShioriSpacing.Sp4, top = ShioriSpacing.Sp2))
            data.items.isEmpty() -> EmptyState(
                title = "Your library is empty",
                body = "Add titles from Discover and they'll show up here",
                action = "Browse",
                onAction = onBrowse,
            )
            shown.isEmpty() -> EmptyState(
                title = "No matches",
                body = "Nothing in this view matches your search or filters",
                action = "Clear filters",
                onAction = { filters = LibraryFilters(); query = "" },
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                state = rememberReselectGridState(),
                contentPadding = PaddingValues(start = ShioriSpacing.Sp4, end = ShioriSpacing.Sp4, top = ShioriSpacing.Sp2, bottom = ShioriSpacing.Sp4),
                horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
                verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp4),
            ) {
                items(shown, key = { it.key }) { entry ->
                    LibraryCard(
                        entry = entry,
                        downloaded = entry.key in data.downloaded,
                        moving = entry.key in data.moving,
                        dimmed = offline && entry.key !in data.downloaded,
                        onClick = {
                            if (offline && entry.key !in data.downloaded) {
                                ShioriToast.show("Not downloaded, and the server can't be reached")
                            } else {
                                onOpenMedia(entry.originId, entry.mediaId)
                            }
                        },
                        onLongClick = { menuFor = entry },
                    )
                }
            }
        }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    when (sheet) {
        Sheet.SORT -> ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = sheetState, containerColor = colors.bgSurface) {
            SheetBody("Sort") {
                Row(horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                    ShioriChip("Descending", selected = descending) { sort = sortMode to true; LibraryPrefs.setSort(context, sortMode, true) }
                    ShioriChip("Ascending", selected = !descending) { sort = sortMode to false; LibraryPrefs.setSort(context, sortMode, false) }
                }
                Column {
                    LibrarySort.entries.forEach { mode ->
                        SheetRow(mode.label, selected = mode == sortMode) {
                            sort = mode to descending
                            LibraryPrefs.setSort(context, mode, descending)
                        }
                    }
                }
            }
        }
        Sheet.FILTER -> ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = sheetState, containerColor = colors.bgSurface) {
            SheetBody("Filter", trailing = if (filters.active) ({ ShioriChip("Reset", selected = false) { filters = LibraryFilters() } }) else null) {
                ShioriSectionLabel("Progress")
                ChipRow {
                    Progress.entries.forEach { p ->
                        ShioriChip(p.label, selected = filters.progress == p) {
                            filters = filters.copy(progress = if (filters.progress == p) null else p)
                        }
                    }
                    ShioriChip("Downloaded", selected = filters.downloaded) { filters = filters.copy(downloaded = !filters.downloaded) }
                }
                ShioriSectionLabel("Status")
                ChipRow {
                    ShioriChip("Any", selected = filters.status == null) { filters = filters.copy(status = null) }
                    Status.entries.forEach { s ->
                        ShioriChip(s.label, selected = filters.status == s) { filters = filters.copy(status = s) }
                    }
                }
            }
        }
        Sheet.FOLDERS -> ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = sheetState, containerColor = colors.bgSurface) {
            ManageFolders(
                folders = data.folders,
                counts = data.folders.associate { f -> f.id to data.items.count { it.key in data.folderMembers[f.id].orEmpty() } },
                onCreate = { name -> folders { repo.createFolderFor(context, name, activeType) } },
                onRename = { folder, name -> folders { repo.renameFolder(folder.id, name) } },
                onDelete = { folder -> folders { repo.deleteFolder(folder.id) } },
                onMove = { folder, delta -> folders { repo.moveFolder(folder.id, delta) } },
            )
        }
        null -> Unit
    }

    menuFor?.let { entry ->
        ModalBottomSheet(onDismissRequest = { menuFor = null }, sheetState = sheetState, containerColor = colors.bgSurface) {
            EntrySheet(
                entry = entry,
                folders = data.folders.filter { folder ->
                    val members = data.folderMembers[folder.id].orEmpty()
                    val types = data.items.filter { it.key in members }.map { it.contentType }
                    // Titles of other sections aren't loaded here, so a folder holding only those is not empty.
                    if (folder.contentTypes.isEmpty() && types.isEmpty() && members.isNotEmpty()) !separate || entry.key in members
                    else entry.key in members || FolderSections.accepts(folder, types, entry.contentType, separate)
                },
                memberOf = data.folders.filter { entry.key in data.folderMembers[it.id].orEmpty() }.map { it.id }.toSet(),
                onToggleFolder = { folder, member ->
                    folders {
                        if (member) repo.removeFromFolder(entry.originId, entry.mediaId, folder.id)
                        else repo.addToFolder(entry.originId, entry.mediaId, folder.id)
                    }
                },
                onCreateFolder = { name -> folders { repo.createFolderFor(context, name, entry.contentType)?.let { repo.addToFolder(entry.originId, entry.mediaId, it) } } },
                onRemove = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            if (entry.key in data.moving) CoreMigration.drop(context, entry.originId, entry.mediaId)
                            else repo.removeFromLibrary(entry.originId, entry.mediaId)
                        }
                        menuFor = null
                        reload++
                    }
                },
            )
        }
    }
}

@Composable
private fun FolderEditChip(hasFolders: Boolean, onClick: () -> Unit) {
    val colors = ShioriTheme.colors
    val shape = RoundedCornerShape(ShioriRadius.Md)
    Row(
        Modifier
            .height(32.dp)
            .pressable(shape, pressedScale = 0.94f, onClick = onClick)
            .border(1.dp, colors.borderDim, shape)
            .padding(horizontal = ShioriSpacing.Sp3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painterResource(if (hasFolders) R.drawable.ph_pencil_simple_light else R.drawable.ph_folder_simple_plus_light),
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(13.dp),
        )
        Text(if (hasFolders) "Edit" else "New folder", style = ShioriText.meta, color = colors.textMuted, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryCard(entry: LibraryMediaEntity, downloaded: Boolean, moving: Boolean, dimmed: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = ShioriTheme.colors
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(ShioriRadius.Md)
    Column(
        modifier = Modifier.alpha(if (dimmed) 0.4f else 1f).combinedClickable(
            onClick = onClick,
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            },
        ),
        verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(colors.bgRaised)
                .border(1.dp, colors.borderDim, shape),
        ) {
            if (entry.thumbnailUrl != null) {
                AsyncImage(
                    model = entry.thumbnailUrl,
                    contentDescription = entry.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    painterResource(R.drawable.ph_book_open_light),
                    contentDescription = null,
                    tint = colors.textFaint,
                    modifier = Modifier.align(Alignment.Center).size(24.dp),
                )
            }
            if (downloaded) {
                val badge = RoundedCornerShape(ShioriRadius.Sm)
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(badge)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), badge)
                        .padding(4.dp),
                ) {
                    Icon(painterResource(R.drawable.ph_download_simple_bold), contentDescription = "Downloaded", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(10.dp))
                }
            }
            if (moving) {
                val badge = RoundedCornerShape(ShioriRadius.Sm)
                Text(
                    "Moving",
                    style = ShioriText.meta,
                    color = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                        .clip(badge)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), badge)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            entry.title,
            style = ShioriText.caption,
            color = colors.textSecondary,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Stays while titles wait to move into the library service, with how many, the usual reason, and Retry. */
@Composable
private fun MovingNotice(moving: Map<String, String>, retrying: Boolean, onRetry: () -> Unit) {
    val colors = ShioriTheme.colors
    val shape = RoundedCornerShape(ShioriRadius.Md)
    val n = moving.size
    val reason = moving.values.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
    Row(
        Modifier
            .padding(start = ShioriSpacing.Sp4, end = ShioriSpacing.Sp4, bottom = ShioriSpacing.Sp2)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgRaised)
            .border(1.dp, colors.borderDim, shape)
            .padding(start = ShioriSpacing.Sp3, end = ShioriSpacing.Sp2, top = ShioriSpacing.Sp2, bottom = ShioriSpacing.Sp2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "$n ${if (n == 1) "title is" else "titles are"} still moving into ShioriX's library service",
                style = ShioriText.caption, color = colors.textSecondary,
            )
            Text(
                if (moving.values.distinct().size > 1) "Most: ${reason.replaceFirstChar { it.lowercase() }}" else reason,
                style = ShioriText.meta, color = colors.textFaint, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        if (retrying) {
            CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        } else {
            ShioriChip("Retry", selected = false, onClick = onRetry)
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String, action: String, onAction: () -> Unit) {
    val colors = ShioriTheme.colors
    Column(
        Modifier.fillMaxSize().padding(ShioriSpacing.Sp6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2, Alignment.CenterVertically),
    ) {
        Icon(painterResource(R.drawable.ph_books_light), contentDescription = null, tint = colors.textFaint, modifier = Modifier.size(28.dp))
        Text(title, style = ShioriText.body, color = colors.textMuted)
        Text(body, style = ShioriText.meta, color = colors.textFaint)
        Box(Modifier.padding(top = ShioriSpacing.Sp2)) { ShioriChip(action, selected = false, onClick = onAction) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) { content() }
}

@Composable
private fun EntrySheet(
    entry: LibraryMediaEntity,
    folders: List<FolderEntity>,
    memberOf: Set<Long>,
    onToggleFolder: (FolderEntity, Boolean) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val colors = ShioriTheme.colors
    SheetBody(entry.title) {
        FolderPicker(folders, memberOf, onToggle = onToggleFolder, onCreate = onCreateFolder)
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.borderDim))
        SheetRow("Remove from library", selected = false, icon = R.drawable.ph_trash_light, danger = true, onClick = onRemove)
    }
}
