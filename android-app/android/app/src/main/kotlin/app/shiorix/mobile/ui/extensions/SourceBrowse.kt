package app.shiorix.mobile.ui.extensions

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.shiorix.mobile.R
import app.shiorix.mobile.backend.BackendFilter
import app.shiorix.mobile.backend.BackendMedia
import app.shiorix.mobile.backend.BackendPage
import app.shiorix.mobile.backend.ContentBackend
import app.shiorix.mobile.backend.FilteredContentBackend
import app.shiorix.mobile.backend.MediaContentType
import app.shiorix.mobile.library.ContentFilterDao
import app.shiorix.mobile.library.LocalLibraryDatabase
import app.shiorix.mobile.ui.components.MediaPosterCard
import app.shiorix.mobile.ui.components.ShioriChip
import app.shiorix.mobile.ui.components.ShioriHeaderAction
import app.shiorix.mobile.ui.components.ShioriSearchField
import app.shiorix.mobile.ui.components.ShioriTopBar
import app.shiorix.mobile.ui.components.SkeletonPosterGrid
import app.shiorix.mobile.ui.search.ContentFilterController
import app.shiorix.mobile.ui.search.SearchBackends
import app.shiorix.mobile.ui.search.SourceOption
import app.shiorix.mobile.ui.theme.ShioriRadius
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The genre names a source's filters offer, each once. Groups are walked so nested tags count. */
internal fun tagNamesOf(filters: List<BackendFilter>): List<String> {
    val names = LinkedHashSet<String>()
    fun walk(list: List<BackendFilter>) {
        for (f in list) when (f) {
            is BackendFilter.Group -> walk(f.children)
            is BackendFilter.TriState, is BackendFilter.CheckBox -> names.add(f.name)
            else -> Unit
        }
    }
    walk(filters)
    return names.toList()
}

/** A copy of the source's filters with its tag boxes set to [selected]; every other filter keeps its state. */
internal fun List<BackendFilter>.withTags(selected: Set<String>, tagNames: Set<String>): List<BackendFilter> = map { f ->
    when {
        f is BackendFilter.Group -> BackendFilter.Group(f.name, f.children.withTags(selected, tagNames))
        f is BackendFilter.TriState && f.name in tagNames -> f.copy(state = if (f.name in selected) 1 else 0)
        f is BackendFilter.CheckBox && f.name in tagNames -> f.copy(state = f.name in selected)
        else -> f
    }
}

/** Browses one installed extension like the Windows source panel: popular titles, a search box and genre tags. */
@Composable
fun SourceBrowsePage(
    option: SourceOption,
    contentType: MediaContentType,
    onBack: () -> Unit,
    onOpenMedia: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = ShioriTheme.colors
    val name = option.name

    var filtered by remember { mutableStateOf<ContentBackend?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var tagFilters by remember { mutableStateOf<List<BackendFilter>>(emptyList()) }
    val tagNames = remember(tagFilters) { tagNamesOf(tagFilters) }

    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var pickingTags by remember { mutableStateOf(false) }

    var results by remember { mutableStateOf(emptyList<BackendMedia>()) }
    var nextPage by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var generation by remember { mutableIntStateOf(0) }

    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        try {
            val loaded = SearchBackends.backend(context, option, contentType)
            tagFilters = withContext(Dispatchers.IO) { loaded.filterOptions() }
            val rules = ContentFilterDao(LocalLibraryDatabase.get(context)).getAll()
            filtered = FilteredContentBackend(loaded, rules, ContentFilterController.level)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SourceBrowse", "opening $name", e)
            loadError = e.message ?: "Couldn't open this source"
        }
    }

    // Typing waits a moment before searching, so each letter doesn't start a request.
    LaunchedEffect(query) {
        delay(500)
        submitted = query.trim()
    }

    // Any change to what's searched starts again from the first page; older answers that arrive late are dropped.
    LaunchedEffect(submitted, selected, filtered) {
        val source = filtered ?: return@LaunchedEffect
        val mine = ++generation
        loading = true
        failure = null
        results = emptyList()
        try {
            val page = fetchPage(source, 1, submitted, selected, tagFilters, tagNames.toSet())
            if (mine != generation) return@LaunchedEffect
            results = page.items
            hasMore = page.hasNextPage
            nextPage = 2
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (mine == generation) failure = e.message ?: "Couldn't load this source"
        } finally {
            if (mine == generation) loading = false
        }
    }

    fun loadMore() {
        val source = filtered ?: return
        if (loading || !hasMore) return
        val mine = generation
        loading = true
        scope.launch {
            try {
                val page = fetchPage(source, nextPage, submitted, selected, tagFilters, tagNames.toSet())
                if (mine != generation) return@launch
                results = results + page.items
                hasMore = page.hasNextPage
                nextPage += 1
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (mine == generation) failure = e.message ?: "Couldn't load more"
            } finally {
                if (mine == generation) loading = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        ShioriTopBar(
            title = name,
            trailing = { ShioriHeaderAction(R.drawable.ph_arrow_left_light, "Back", onClick = onBack) },
        )

        ShioriSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = "Search $name",
            modifier = Modifier.padding(start = ShioriSpacing.Sp4, end = ShioriSpacing.Sp4, bottom = ShioriSpacing.Sp2),
        )

        if (tagNames.isNotEmpty()) {
            Column(Modifier.padding(bottom = ShioriSpacing.Sp2), verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = ShioriSpacing.Sp4),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("TAGS", style = ShioriText.label, color = colors.textFaint)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selected.isNotEmpty()) {
                            Text("Clear", style = ShioriText.sub, color = colors.accentFg, modifier = Modifier.clickable { selected = emptySet() }.padding(4.dp))
                        }
                        Text(
                            if (selected.isEmpty()) "Choose" else "Choose (${selected.size})",
                            style = ShioriText.sub,
                            color = colors.accentFg,
                            modifier = Modifier.clickable { pickingTags = true }.padding(4.dp),
                        )
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = ShioriSpacing.Sp4),
                    horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
                ) {
                    items(tagNames, key = { it }) { tag ->
                        ShioriChip(tag, selected = tag in selected) {
                            selected = if (tag in selected) selected - tag else selected + tag
                        }
                    }
                }
            }
        }

        val message = loadError ?: failure
        when {
            message != null && results.isEmpty() -> Message(message)
            results.isEmpty() && loading -> SkeletonPosterGrid(modifier = Modifier.padding(ShioriSpacing.Sp4))
            results.isEmpty() -> Message("No results.")
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 110.dp),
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
                if (hasMore) {
                    item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(vertical = ShioriSpacing.Sp3), contentAlignment = Alignment.Center) {
                            Text(
                                if (loading) "Loading…" else "Load more",
                                style = ShioriText.sub,
                                color = colors.accentFg,
                                modifier = Modifier.clickable { loadMore() }.padding(ShioriSpacing.Sp3),
                            )
                        }
                    }
                }
            }
        }
    }

    if (pickingTags) {
        TagPickerSheet(
            tags = tagNames,
            selected = selected,
            onApply = { selected = it; pickingTags = false },
            onDismiss = { pickingTags = false },
        )
    }
}

/** A searchable list of the source's tags where several can be ticked and applied together. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagPickerSheet(
    tags: List<String>,
    selected: Set<String>,
    onApply: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ShioriTheme.colors
    var draft by remember { mutableStateOf(selected) }
    var filter by remember { mutableStateOf("") }
    val shown = remember(tags, filter) {
        val q = filter.trim()
        if (q.isEmpty()) tags else tags.filter { it.contains(q, ignoreCase = true) }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = colors.bgSurface) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = ShioriSpacing.Sp4).padding(bottom = ShioriSpacing.Sp4),
            verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Tags", style = ShioriText.heading, color = colors.textPrimary)
                Text("${draft.size} selected", style = ShioriText.label, color = colors.textFaint)
            }

            ShioriSearchField(value = filter, onValueChange = { filter = it }, placeholder = "Find a tag")

            if (shown.isEmpty()) {
                Text("No tags match \"${filter.trim()}\".", style = ShioriText.sub, color = colors.textMuted, modifier = Modifier.padding(vertical = ShioriSpacing.Sp4))
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(shown, key = { it }) { tag ->
                        val on = tag in draft
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { draft = if (on) draft - tag else draft + tag }
                                .padding(vertical = ShioriSpacing.Sp3),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
                        ) {
                            Icon(
                                painterResource(if (on) R.drawable.ph_check_square_fill else R.drawable.ph_square_light),
                                contentDescription = null,
                                tint = if (on) colors.accentFg else colors.textFaint,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(tag, style = ShioriText.body, color = if (on) colors.textPrimary else colors.textMuted, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Clear",
                    style = ShioriText.sub,
                    color = if (draft.isEmpty()) colors.textFaint else colors.accentFg,
                    modifier = Modifier.clickable(enabled = draft.isNotEmpty()) { draft = emptySet() }.padding(ShioriSpacing.Sp3),
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(ShioriRadius.Md))
                        .background(colors.accentMuted)
                        .clickable { onApply(draft) }
                        .padding(horizontal = ShioriSpacing.Sp5, vertical = ShioriSpacing.Sp3),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (draft.isEmpty()) "Show all titles" else "Apply ${draft.size}", style = ShioriText.sub, color = colors.accentFg)
                }
            }
        }
    }
}

// Tags go through the source's own filters; searching a tag as text would return titles that don't have it.
private suspend fun fetchPage(
    source: ContentBackend,
    page: Int,
    query: String,
    selected: Set<String>,
    tagFilters: List<BackendFilter>,
    tagNames: Set<String>,
): BackendPage<BackendMedia> = withContext(Dispatchers.IO) {
    when {
        query.isEmpty() && selected.isEmpty() -> source.popularMedia(page)
        selected.isEmpty() -> source.search(query, page)
        else -> source.search(query, page, tagFilters.withTags(selected, tagNames))
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxSize().padding(ShioriSpacing.Sp6), contentAlignment = Alignment.Center) {
        Text(text, color = ShioriTheme.colors.textMuted, style = ShioriText.sub)
    }
}
