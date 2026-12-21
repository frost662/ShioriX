package app.shiorix.mobile.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import app.shiorix.mobile.R
import app.shiorix.mobile.backend.BackendUnit
import app.shiorix.mobile.backend.MediaContentType
import app.shiorix.mobile.library.DownloadEntity
import app.shiorix.mobile.library.DownloadQueueManager
import app.shiorix.mobile.library.CoreLibrary
import app.shiorix.mobile.library.DownloadStatus
import app.shiorix.mobile.library.LocalLibraryRepository
import app.shiorix.mobile.library.MediaCache
import app.shiorix.mobile.remote.ServerSession
import app.shiorix.mobile.sync.ServerDownload
import app.shiorix.mobile.sync.ServerDownloader
import app.shiorix.mobile.sync.ServerDownloads
import app.shiorix.mobile.sync.ServerOrigin
import app.shiorix.mobile.sync.ServerTitleDownloads
import app.shiorix.mobile.ui.components.ShioriChip
import app.shiorix.mobile.ui.components.ShioriHeaderAction
import app.shiorix.mobile.ui.components.ShioriToast
import app.shiorix.mobile.ui.components.SkeletonRows
import app.shiorix.mobile.ui.reader.formatNumber
import app.shiorix.mobile.ui.settings.ActionChip
import app.shiorix.mobile.ui.settings.GroupDivider
import app.shiorix.mobile.ui.settings.SettingsGroup
import app.shiorix.mobile.ui.settings.SettingsPage
import app.shiorix.mobile.ui.settings.SettingsRow
import app.shiorix.mobile.ui.settings.SettingsToggleRow
import app.shiorix.mobile.ui.theme.ShioriRadius
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the phone knows about a downloaded title: from the phone's library, or the details cached when it was opened. */
private data class TitleInfo(val title: String, val thumbnailUrl: String?, val units: List<BackendUnit>, val type: MediaContentType?)

private data class SeriesDownloads(val key: Pair<String, String>, val info: TitleInfo?, val entries: List<DownloadEntity>) {
    val bytes get() = entries.sumOf { it.bytes }
}

private enum class Tab { QUEUE, DOWNLOADED, SERVER }

private sealed interface ServerState {
    data object Loading : ServerState
    data class Ready(val downloader: ServerDownloader, val queue: List<ServerDownload>, val titles: List<ServerTitleDownloads>) : ServerState
    data class Failed(val message: String) : ServerState
}

@Composable
fun DownloadsScreen(onOpenMedia: (String, String) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = ShioriTheme.colors
    val repo = remember { LocalLibraryRepository(context) }
    val cache = remember { MediaCache(context) }
    val queue = remember { DownloadQueueManager(context, repo) }
    val serverMode by ServerSession.serverMode.collectAsState()

    var loading by remember { mutableStateOf(true) }
    var downloads by remember { mutableStateOf(emptyList<DownloadEntity>()) }
    var titles by remember { mutableStateOf(emptyMap<Pair<String, String>, TitleInfo>()) }
    var tab by remember { mutableStateOf<Tab?>(null) }
    var expanded by remember { mutableStateOf<Pair<String, String>?>(null) }
    var confirmCancel by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var server by remember { mutableStateOf<ServerState>(ServerState.Loading) }
    var serverReload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload, serverMode) {
        // Only the library on screen: the phone's titles, or the signed-in server's. A server's stay on disk until it's back.
        val showing = if (serverMode) ServerSession.current?.instanceId else null
        // The list comes from the phone's database; titles are only decoration, so a core that's down costs names, not the screen.
        downloads = try {
            repo.getDownloads()
                .filter { ServerOrigin.parse(it.originId)?.instanceId == showing }
                .sortedByDescending { it.createdAt }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("DownloadsScreen", "reading downloads", e)
            emptyList()
        }
        val library = CoreLibrary(context).getLibrary().associateBy { it.originId to it.mediaId }
        titles = downloads.map { it.originId to it.mediaId }.distinct().associateWith { key ->
            val cached = runCatching { cache.get(key.first, key.second) }.getOrNull()
            val local = library[key]
            when {
                cached != null -> TitleInfo(cached.media.title, cached.media.thumbnailUrl, cached.units, cached.media.contentType)
                local != null -> TitleInfo(local.title, local.thumbnailUrl, emptyList(), local.contentType)
                else -> null
            }
        }.filterValues { it != null }.mapValues { it.value!! }
        loading = false
    }

    val pending = downloads.filter { it.status != DownloadStatus.DONE }
    val failed = pending.filter { it.status == DownloadStatus.FAILED }
    val done = downloads.filter { it.status == DownloadStatus.DONE }
        .groupBy { it.originId to it.mediaId }
        .map { (key, entries) -> SeriesDownloads(key, titles[key], entries) }
    val current = tab?.takeIf { it != Tab.SERVER || serverMode } ?: if (pending.isNotEmpty()) Tab.QUEUE else Tab.DOWNLOADED

    // Downloads run in a background worker that can't call back here, so the list re-reads itself while any are in flight.
    val inFlight = pending.any { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING }
    LaunchedEffect(inFlight, reload) {
        if (!inFlight) return@LaunchedEffect
        delay(2_000)
        reload++
    }

    // The phone can't be told when the server's queue moves, so it's re-read every few seconds while in view.
    LaunchedEffect(current, serverReload) {
        if (current != Tab.SERVER) return@LaunchedEffect
        while (true) {
            server = runCatching {
                ServerState.Ready(ServerDownloads.downloader(), ServerDownloads.queue(), ServerDownloads.downloadedTitles())
            }.getOrElse { ServerState.Failed(it.message ?: "Couldn't reach the server") }
            delay(4_000)
        }
    }

    fun remove(entries: List<DownloadEntity>) = scope.launch {
        queue.remove(entries)
        reload++
    }

    fun onServer(action: suspend () -> Unit) = scope.launch {
        runCatching { action() }.onFailure { ShioriToast.show(it.message ?: "${ServerSession.current?.name ?: "The server"} didn't take that") }
        serverReload++
    }

    SettingsPage("Downloads", trailing = {
        if (current != Tab.SERVER) {
            ShioriHeaderAction(R.drawable.ph_arrow_clockwise_light, "Retry failed", active = failed.isNotEmpty()) {
                if (failed.isEmpty()) {
                    ShioriToast.show("Nothing failed")
                } else scope.launch {
                    failed.forEach { queue.enqueue(it.originId, it.mediaId, it.unitId) }
                    reload++
                }
            }
            ShioriHeaderAction(R.drawable.ph_x_light, "Cancel queue", active = confirmCancel) {
                when {
                    pending.isEmpty() -> ShioriToast.show("The queue is empty")
                    !confirmCancel -> {
                        confirmCancel = true
                        ShioriToast.show("Tap again to cancel ${pending.size} downloads")
                    }
                    else -> { confirmCancel = false; remove(pending) }
                }
            }
        }
    }) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                ShioriChip("Queue", selected = current == Tab.QUEUE, count = pending.size) { tab = Tab.QUEUE }
                ShioriChip("On this phone", selected = current == Tab.DOWNLOADED, count = done.sumOf { it.entries.size }) { tab = Tab.DOWNLOADED }
                if (serverMode) ShioriChip("On server", selected = current == Tab.SERVER) { tab = Tab.SERVER }
            }
        }
        when {
            current == Tab.SERVER -> serverTab(server, onOpenMedia, ::onServer)
            loading -> item { SkeletonRows(5, leading = 40.dp) }
            current == Tab.QUEUE && pending.isEmpty() -> item { Empty("Nothing downloading", "Downloads you start from a series page show up here") }
            current == Tab.DOWNLOADED && done.isEmpty() -> item { Empty("No downloads yet", "Downloaded chapters and episodes are kept here for offline use") }
            current == Tab.QUEUE -> item {
                SettingsGroup(footer = if (failed.isNotEmpty()) "${failed.size} failed · use the retry button to try them again" else null) {
                    pending.forEachIndexed { i, e ->
                        if (i > 0) GroupDivider()
                        val info = titles[e.originId to e.mediaId]
                        SettingsRow(
                            info?.title ?: e.mediaId,
                            subtitle = unitName(info, e.unitId) + " · " + when (e.status) {
                                // A server title waits for the server to finish before the phone copies it.
                                DownloadStatus.QUEUED -> if (ServerOrigin.isServer(e.originId)) "Waiting for the server" else "Queued"
                                DownloadStatus.DOWNLOADING -> if (ServerOrigin.isServer(e.originId)) "Copying from the server" else "Downloading"
                                DownloadStatus.FAILED -> "Failed" + (e.error?.let { ": $it" } ?: "")
                                DownloadStatus.DONE -> "Done"
                            },
                            leading = { Cover(info?.thumbnailUrl) },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp1)) {
                                    when (e.status) {
                                        DownloadStatus.DOWNLOADING -> CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                        DownloadStatus.FAILED -> ActionChip("Retry", accent = true) {
                                            scope.launch { queue.enqueue(e.originId, e.mediaId, e.unitId); reload++ }
                                        }
                                        else -> Unit
                                    }
                                    IconButton(R.drawable.ph_x_light, "Cancel") { remove(listOf(e)) }
                                }
                            },
                        )
                    }
                }
            }
            else -> {
                item(key = "downloaded") {
                    SettingsGroup {
                        done.forEachIndexed { i, s ->
                            if (i > 0) GroupDivider()
                            val open = expanded == s.key
                            SettingsRow(
                                s.info?.title ?: s.key.second,
                                subtitle = "${s.entries.size} downloaded · ${formatBytes(s.bytes)}",
                                leading = { Cover(s.info?.thumbnailUrl) },
                                chevron = !open,
                            ) { expanded = if (open) null else s.key }
                            if (open) {
                                Row(Modifier.fillMaxWidth().padding(start = 60.dp, end = ShioriSpacing.Sp3, bottom = ShioriSpacing.Sp2), horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                                    ActionChip("Open", icon = R.drawable.ph_book_open_light) { onOpenMedia(s.key.first, s.key.second) }
                                    ActionChip("Delete all", icon = R.drawable.ph_trash_light, danger = true) { remove(s.entries) }
                                }
                                s.entries.sortedBy { e -> s.info?.units?.indexOfFirst { it.id == e.unitId } ?: 0 }.forEach { e ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(start = 60.dp, end = ShioriSpacing.Sp3),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(unitName(s.info, e.unitId), style = ShioriText.sub, color = colors.textSecondary, modifier = Modifier.weight(1f), maxLines = 1)
                                        Text(formatBytes(e.bytes), style = ShioriText.meta, color = colors.textFaint)
                                        IconButton(R.drawable.ph_trash_light, "Delete") { remove(listOf(e)) }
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

private fun androidx.compose.foundation.lazy.LazyListScope.serverTab(
    state: ServerState,
    onOpenMedia: (String, String) -> Unit,
    act: (suspend () -> Unit) -> Unit,
) {
    when (state) {
        ServerState.Loading -> item { SkeletonRows(4, leading = 40.dp) }
        is ServerState.Failed -> item { Empty("Can't reach the server", state.message) }
        is ServerState.Ready -> {
            item {
                val d = state.downloader
                SettingsGroup(footer = "Chapters you download to this phone are downloaded here first, then copied over.") {
                    SettingsToggleRow(
                        "Server downloads",
                        checked = d.running,
                        onCheckedChange = { on -> act { ServerDownloads.setRunning(on) } },
                        icon = R.drawable.ph_hard_drives_light,
                        subtitle = listOfNotNull(
                            if (d.running) "Running" else "Paused",
                            d.downloading.takeIf { it > 0 }?.let { "$it downloading" },
                            d.queued.takeIf { it > 0 }?.let { "$it queued" },
                            d.failed.takeIf { it > 0 }?.let { "$it failed" },
                        ).joinToString(" · "),
                    )
                }
            }
            val active = state.queue.filter { it.status != "DONE" }
            if (active.isNotEmpty()) {
                item {
                    SettingsGroup("Server queue") {
                        active.forEachIndexed { i, d ->
                            if (i > 0) GroupDivider()
                            SettingsRow(
                                d.mediaTitle.ifBlank { "Title ${d.mediaId}" },
                                subtitle = listOfNotNull(
                                    d.chapterNumber?.let { "Ch. ${formatNumber(it)}" } ?: d.chapterTitle,
                                    when (d.status) {
                                        "DOWNLOADING" -> "${(d.progress * 100).toInt()}%"
                                        "FAILED" -> "Failed" + (d.error?.let { ": $it" } ?: "")
                                        else -> "Queued"
                                    },
                                ).joinToString(" · "),
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp1)) {
                                        if (d.status == "FAILED") ActionChip("Retry", accent = true) { act { ServerDownloads.retry(d.mediaId, d.chapterId) } }
                                        IconButton(R.drawable.ph_x_light, "Cancel") { act { ServerDownloads.delete(d.mediaId, listOf(d.chapterId)) } }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            if (state.queue.any { it.status == "DONE" || it.status == "FAILED" }) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        ActionChip("Clear finished", icon = R.drawable.ph_checks_light) { act { ServerDownloads.clearFinished() } }
                    }
                }
            }
            item {
                if (state.titles.isEmpty()) {
                    Empty("Nothing downloaded on the server", "Download chapters on the server from a series page, or download them to this phone")
                } else {
                    SettingsGroup("Downloaded on the server", footer = "Open a title to remove chapters from the server or copy them to this phone.") {
                        state.titles.forEachIndexed { i, t ->
                            if (i > 0) GroupDivider()
                            SettingsRow(t.title, subtitle = "${t.count} downloaded", leading = { Cover(t.thumbnailUrl) }, chevron = true) {
                                onOpenMedia(t.originId, t.mediaId)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun unitName(info: TitleInfo?, unitId: String): String {
    val unit = info?.units?.firstOrNull { it.id == unitId } ?: return unitId.substringAfterLast('/')
    val word = if (info.type == MediaContentType.ANIME) "Ep." else "Ch."
    return unit.number?.let { "$word ${formatNumber(it)}" } ?: unit.title ?: unitId.substringAfterLast('/')
}

@Composable
private fun Cover(url: String?) {
    val colors = ShioriTheme.colors
    Box(Modifier.size(width = 30.dp, height = 42.dp).clip(RoundedCornerShape(ShioriRadius.Sm)).background(colors.bgOverlay)) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun IconButton(icon: Int, label: String, onClick: () -> Unit) {
    Icon(
        painterResource(icon),
        contentDescription = label,
        tint = ShioriTheme.colors.textMuted,
        modifier = Modifier.size(30.dp).clip(RoundedCornerShape(ShioriRadius.Md)).clickable(onClick = onClick).padding(7.dp),
    )
}

@Composable
private fun Empty(title: String, body: String) {
    val colors = ShioriTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(vertical = ShioriSpacing.Sp10),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
    ) {
        Icon(painterResource(R.drawable.ph_download_simple_light), contentDescription = null, tint = colors.textFaint, modifier = Modifier.size(28.dp))
        Text(title, style = ShioriText.body, color = colors.textMuted)
        Text(body, style = ShioriText.meta, color = colors.textFaint)
    }
}

private fun formatBytes(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return when {
        mb >= 1024 -> "%.1f GB".format(mb / 1024)
        mb >= 1 -> "%.1f MB".format(mb)
        else -> "${bytes / 1024} KB"
    }
}
