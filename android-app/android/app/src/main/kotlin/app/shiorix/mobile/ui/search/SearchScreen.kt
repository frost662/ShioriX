package app.shiorix.mobile.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shiorix.mobile.R
import app.shiorix.mobile.backend.BackendMedia
import app.shiorix.mobile.backend.FilteredContentBackend
import app.shiorix.mobile.backend.MediaContentType
import app.shiorix.mobile.library.ContentFilterDao
import app.shiorix.mobile.library.LocalLibraryDatabase
import app.shiorix.mobile.remote.ServerSession
import app.shiorix.mobile.ui.components.ContentTypeFilter
import app.shiorix.mobile.ui.components.ContentTypeFilterController
import app.shiorix.mobile.ui.components.MediaPosterCard
import app.shiorix.mobile.ui.components.ShioriHeaderAction
import app.shiorix.mobile.ui.components.ShioriSearchField
import app.shiorix.mobile.ui.components.ShioriTopBar
import app.shiorix.mobile.ui.components.SkeletonPosterGrid
import app.shiorix.mobile.ui.components.rememberReselectGridState
import app.shiorix.mobile.ui.extensions.SourceBrowsePage
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriRadius
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** One source's answer; null while it's still working. */
private data class SourceAnswer(val key: String, val items: List<BackendMedia>?)

// Each on-device source runs its extension's code; more than a few at once makes a phone crawl.
private const val PARALLEL_SOURCES = 4

/** Popular titles, or search results, from every source at once, with duplicates merged. */
@Composable
fun SearchScreen(
    onOpenMedia: (String, String) -> Unit = { _, _ -> },
    onOpenExtensions: () -> Unit = {},
) {
    val context = LocalContext.current
    val filterDao = remember { ContentFilterDao(LocalLibraryDatabase.get(context)) }
    var query by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    var noSources by remember { mutableStateOf(false) }
    val answers = remember { mutableStateListOf<SourceAnswer>() }
    // A source picked from the Browse button; its browse page replaces Discover until Back.
    var browsing by remember { mutableStateOf<Pair<SourceOption, MediaContentType>?>(null) }
    var pickingSource by remember { mutableStateOf(false) }

    val activeType = ContentTypeFilterController.current
    val serverMode by ServerSession.serverMode.collectAsState()
    val types = activeType.mediaType?.let(::listOf) ?: listOf(MediaContentType.MANGA, MediaContentType.NOVEL, MediaContentType.ANIME)

    LaunchedEffect(activeType, query, refresh, serverMode) {
        val q = query.trim()
        if (q.isNotEmpty()) delay(500)
        // Search still works without the filter when the library database won't open.
        val rules = try {
            filterDao.getAll()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("SearchScreen", "reading filter rules", e)
            emptyList()
        }
        val level = ContentFilterController.level
        val targets = types.flatMap { type -> SearchBackends.options(context, type).map { it to type } }
        noSources = targets.isEmpty()
        answers.clear()
        answers.addAll(targets.map { SourceAnswer(it.first.key, null) })
        val gate = Semaphore(PARALLEL_SOURCES)
        coroutineScope {
            targets.forEachIndexed { i, (option, type) ->
                launch {
                    val items = gate.withPermit {
                        try {
                            val backend = FilteredContentBackend(SearchBackends.backend(context, option, type), rules, level)
                            withContext(Dispatchers.IO) { if (q.isEmpty()) backend.popularMedia(1) else backend.search(q, page = 1) }.items
                        } catch (e: CancellationException) {
                            throw e
                        } catch (t: Throwable) {
                            android.util.Log.w("SearchScreen", "${option.name} failed", t)
                            emptyList()
                        }
                    }
                    if (i < answers.size && answers[i].key == option.key) answers[i] = SourceAnswer(option.key, items)
                }
            }
        }
    }

    val results = dedupeMedia(interleave(answers.mapNotNull { it.items }))
    val loading = answers.any { it.items == null }

    browsing?.let { (option, type) ->
        SourceBrowsePage(option, type, onBack = { browsing = null }, onOpenMedia = onOpenMedia)
        return
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        ShioriTopBar(
            title = "Discover",
            trailing = {
                ShioriHeaderAction(R.drawable.ph_globe_light, "Browse a source") { pickingSource = true }
                ShioriHeaderAction(R.drawable.ph_arrows_clockwise_light, "Refresh", active = loading) { refresh++ }
                ShioriHeaderAction(R.drawable.ph_puzzle_piece_light, "Extensions", onClick = onOpenExtensions)
            },
        )

        ShioriSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = if (activeType == ContentTypeFilter.ALL) "Search everything" else "Search ${activeType.label.lowercase()}",
            modifier = Modifier.padding(start = ShioriSpacing.Sp4, end = ShioriSpacing.Sp4, bottom = ShioriSpacing.Sp2),
        )

        when {
            noSources -> Message(if (ServerSession.active) "${ServerSession.current?.name ?: "The server"} has no sources for this yet." else "No sources installed. Add some from Extensions.")
            results.isEmpty() && loading -> SkeletonPosterGrid(modifier = Modifier.padding(ShioriSpacing.Sp4))
            results.isEmpty() -> Message("No results.")
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 110.dp),
                state = rememberReselectGridState(),
                contentPadding = PaddingValues(ShioriSpacing.Sp4),
                horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
                verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp4),
            ) {
                items(results, key = { it.originId + "\u0000" + it.id }) { media ->
                    MediaPosterCard(
                        title = media.title,
                        thumbnailUrl = media.thumbnailUrl,
                        subtitle = media.genres.firstOrNull(),
                        onClick = { onOpenMedia(media.originId, media.id) },
                    )
                }
            }
        }
    }

    if (pickingSource) {
        SourcePickerSheet(
            types = types,
            onPick = { option, type -> pickingSource = false; browsing = option to type },
            onDismiss = { pickingSource = false },
        )
    }
}

/** Lists every enabled source for the types Discover is showing; tapping one opens its browse page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourcePickerSheet(
    types: List<MediaContentType>,
    onPick: (SourceOption, MediaContentType) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = ShioriTheme.colors
    var sources by remember { mutableStateOf<List<Pair<SourceOption, MediaContentType>>?>(null) }
    LaunchedEffect(types) {
        sources = types.flatMap { type -> SearchBackends.options(context, type).map { it to type } }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = colors.bgSurface) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = ShioriSpacing.Sp4).padding(bottom = ShioriSpacing.Sp4),
            verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
        ) {
            Text("Browse a source", style = ShioriText.heading, color = colors.textPrimary)
            when (val list = sources) {
                null -> Text("Loading sources…", style = ShioriText.sub, color = colors.textMuted, modifier = Modifier.padding(vertical = ShioriSpacing.Sp4))
                else -> if (list.isEmpty()) {
                    Text("No sources installed. Add some from Extensions.", style = ShioriText.sub, color = colors.textMuted, modifier = Modifier.padding(vertical = ShioriSpacing.Sp4))
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                        items(list, key = { it.first.key }) { (option, type) ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onPick(option, type) }.padding(vertical = ShioriSpacing.Sp3),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                SourceIcon(option.iconUrl, option.name)
                                Text(
                                    option.name,
                                    style = ShioriText.body,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(start = ShioriSpacing.Sp3),
                                )
                                Text(sourceTypeLabel(type), style = ShioriText.label, color = colors.textFaint, modifier = Modifier.padding(start = ShioriSpacing.Sp3))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The source's icon, or its first letter while the icon loads or when there isn't one. */
@Composable
private fun SourceIcon(url: String?, name: String) {
    val colors = ShioriTheme.colors
    Box(Modifier.size(28.dp).clip(RoundedCornerShape(ShioriRadius.Md)).background(colors.bgOverlay), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = ShioriText.sub, color = colors.textMuted)
        if (url != null) AsyncImage(model = url, contentDescription = null, modifier = Modifier.size(28.dp))
    }
}

private fun sourceTypeLabel(type: MediaContentType) = when (type) {
    MediaContentType.MANGA -> "MANGA"
    MediaContentType.ANIME -> "ANIME"
    MediaContentType.NOVEL -> "NOVEL"
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxSize().padding(ShioriSpacing.Sp6), contentAlignment = Alignment.Center) {
        Text(text, color = ShioriTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)
    }
}
