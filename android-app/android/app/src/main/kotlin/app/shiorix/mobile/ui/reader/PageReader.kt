package app.shiorix.mobile.ui.reader

import app.shiorix.mobile.ui.components.pressable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import app.shiorix.mobile.R
import app.shiorix.mobile.backend.BackendPageImage
import app.shiorix.mobile.backend.BackendUnit
import app.shiorix.mobile.backend.BackendUnitContent
import app.shiorix.mobile.ui.settings.ActionChip
import app.shiorix.mobile.ui.theme.ShioriRadius
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme
import app.shiorix.mobile.translate.PageSpeaker
import app.shiorix.mobile.translate.PageTranslator
import app.shiorix.mobile.translate.TranslationOverlay
import app.shiorix.mobile.translate.TranslationState
import app.shiorix.mobile.translate.TranslationStatus
import app.shiorix.mobile.translate.rememberPageTranslation
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.gestures.animateScrollBy

@Composable
internal fun PageReaderScreen(
    nav: ReaderNav,
    seriesKey: String,
    initial: LoadedUnit,
    startPage: Int,
    units: List<BackendUnit>,
    load: suspend (String) -> LoadedUnit?,
    onPosition: (unitId: String, index: Int, count: Int) -> Unit,
) {
    val pages = (initial.content as BackendUnitContent.Pages).pages
    val mode = ReaderPrefs.mode(seriesKey)
    var chrome by remember { mutableStateOf(true) }
    var settings by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf(Triple(initial.unitId, startPage.coerceIn(0, pages.size - 1), pages.size)) }
    var offline by remember { mutableStateOf(initial.offline) }
    var seek by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }

    // Auto scroll moves the long strip by itself. Its on/off state starts off each time the reader opens.
    var autoScrolling by remember { mutableStateOf(false) }
    val appContext = LocalContext.current.applicationContext
    remember(appContext) { AutoScrollPrefs.init(appContext) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    // Read aloud speaks the bubbles of the page in view, then moves on. Moving by hand restarts it on the new page.
    var reading by remember { mutableStateOf(false) }
    val speakerContext = LocalContext.current
    val speaker = remember { PageSpeaker(speakerContext) }
    DisposableEffect(speaker) { onDispose { speaker.shutdown() } }
    if (mode != ReadingMode.WEBTOON) {
        ReadAloudEffect(
            reading = reading,
            page = pages.getOrNull(position.second),
            speaker = speaker,
            pageNow = { pages.getOrNull(position.second)?.imageUrl },
            hasNext = { position.second + 1 < pages.size },
            atEnd = { true },
            advance = { seek = (position.second + 1) to false },
            onStop = { reading = false },
        )
    }

    ReaderSystemBars(hidden = !chrome)
    LaunchedEffect(position) { onPosition(position.first, position.second, position.third) }

    ReaderWindowPrefs()

    Box(
        Modifier
            .fillMaxSize()
            .background(ReaderPrefs.background.color)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                // S or Space starts and stops auto scroll on the long strip, as on Windows.
                val toggles = event.key == Key.S || event.key == Key.Spacebar
                if (event.type == KeyEventType.KeyDown && toggles && mode == ReadingMode.WEBTOON) {
                    autoScrolling = !autoScrolling
                    true
                } else false
            },
    ) {
        val onTap = { chrome = !chrome }
        if (mode == ReadingMode.WEBTOON) {
            LongStrip(
                initial = initial,
                start = startPage,
                units = units,
                load = load,
                seek = seek,
                onSeekDone = { seek = null },
                onTap = onTap,
                onScroll = { chrome = false },
                autoScrolling = autoScrolling,
                reading = reading,
                speaker = speaker,
                onStopReading = { reading = false },
            ) { unitId, index, count, isOffline ->
                position = Triple(unitId, index, count)
                offline = isOffline
            }
        } else {
            val context = LocalContext.current
            PagedPages(nav, pages, mode == ReadingMode.RTL, startPage, seek?.first, onSeekDone = { seek = null }, onTap = onTap) {
                position = Triple(initial.unitId, it, pages.size)
                ReaderImages.prefetch(context, pages.drop(it + 1).take(4))
            }
        }

        if (!chrome && ReaderPrefs.showPageNumber) {
            Text(
                "${position.second + 1} / ${position.third}",
                style = ShioriText.label,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = ShioriSpacing.Sp1)
                    .clip(RoundedCornerShape(ShioriRadius.Md))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = ShioriSpacing.Sp2, vertical = 2.dp),
            )
        }

        ReaderTopBar(chrome, nav.title, nav.unitLabel, nav.onBack, Modifier.align(Alignment.TopCenter)) {
            if (offline) {
                Icon(painterResource(R.drawable.ph_download_simple_fill), contentDescription = "Downloaded", tint = ShioriTheme.colors.accent, modifier = Modifier.size(14.dp))
            }
            Text("${position.second + 1} / ${position.third}", style = ShioriText.sub, color = ShioriTheme.colors.textMuted)
            if (mode == ReadingMode.WEBTOON) {
                ChromeButton(R.drawable.ph_scroll_light, if (autoScrolling) "Stop auto scroll" else "Auto scroll", active = autoScrolling) { autoScrolling = !autoScrolling }
                ChromeButton(R.drawable.ph_chat_circle_text_light, "Natural scroll", active = AutoScrollPrefs.natural) { AutoScrollPrefs.changeNatural(!AutoScrollPrefs.natural) }
            }
            ChromeButton(if (reading) R.drawable.ph_pause_light else R.drawable.ph_play_light, if (reading) "Stop reading" else "Read aloud", active = reading) { reading = !reading }
            ChromeButton(R.drawable.ph_sliders_horizontal_light, "Reader settings") { settings = true }
        }

        ReaderBottomBar(chrome, Modifier.align(Alignment.BottomCenter)) {
            val rtl = mode == ReadingMode.RTL
            NavGhostButton(R.drawable.ph_arrow_left_light, if (rtl) "Next chapter" else "Previous chapter", enabled = if (rtl) nav.next != null else nav.prev != null) {
                if (rtl) nav.onNext() else nav.onPrev()
            }
            SegmentedProgress(position.second, position.third, rtl, Modifier.weight(1f)) { index, commit ->
                position = position.copy(second = index)
                seek = index to commit
            }
            NavGhostButton(R.drawable.ph_arrow_right_light, if (rtl) "Previous chapter" else "Next chapter", enabled = if (rtl) nav.prev != null else nav.next != null) {
                if (rtl) nav.onPrev() else nav.onNext()
            }
        }
    }

    if (settings) ReaderSheet(seriesKey, mode) { settings = false }
}

@Composable
private fun LongStrip(
    initial: LoadedUnit,
    start: Int,
    units: List<BackendUnit>,
    load: suspend (String) -> LoadedUnit?,
    seek: Pair<Int, Boolean>?,
    onSeekDone: () -> Unit,
    onTap: () -> Unit,
    onScroll: () -> Unit,
    autoScrolling: Boolean,
    reading: Boolean,
    speaker: PageSpeaker,
    onStopReading: () -> Unit,
    onPosition: (unitId: String, index: Int, count: Int, offline: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val colors = ShioriTheme.colors
    val strip = remember(initial.unitId) {
        StripState(Chunk(initial.unitId, (initial.content as BackendUnitContent.Pages).pages, initial.offline)) {
            (it as? BackendUnitContent.Pages)?.pages?.takeIf { p -> p.isNotEmpty() }
        }
    }
    val entries by remember { derivedStateOf { strip.entries(headers = false) } }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = start)

    val center by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2
            val idx = info.visibleItemsInfo.firstOrNull { it.offset <= middle && it.offset + it.size >= middle }?.index
                ?: listState.firstVisibleItemIndex
            entries.getOrNull(idx)
        }
    }
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf false
            val remaining = (info.totalItemsCount - 1 - last.index)
            remaining <= 4 && (last.offset + last.size - info.viewportEndOffset) < info.viewportEndOffset * 1.5f
        }
    }

    LaunchedEffect(center) {
        val e = center ?: return@LaunchedEffect
        val chunk = strip.chunks.getOrNull(e.chunk) ?: return@LaunchedEffect
        val local = (e as? StripEntry.Item)?.local ?: 0
        onPosition(chunk.unitId, local, chunk.items.size, chunk.offline)
        val flat = strip.chunks.drop(e.chunk).flatMap { it.items }
        ReaderImages.prefetch(context, flat.drop(local + 1).take(5))
    }
    LaunchedEffect(nearEnd, units, strip.chunks.size) { if (nearEnd) strip.append(units, load) }
    LaunchedEffect(seek) {
        val (index, _) = seek ?: return@LaunchedEffect
        val chunk = center?.chunk ?: 0
        val target = entries.indexOfFirst { it is StripEntry.Item && it.chunk == chunk && it.local == index }
        if (target >= 0) listState.scrollToItem(target)
        onSeekDone()
    }
    // Auto scroll keeps the strip moving on its own, so it must not hide the bars the way a finger does.
    LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress && seek == null && !autoScrolling) onScroll() }

    // Pinch to zoom the strip, double tap to jump between fit and 2x. Drags still scroll; when zoomed, a sideways drag pans.
    var stripScale by remember { mutableFloatStateOf(1f) }
    var stripPanX by remember { mutableFloatStateOf(0f) }
    var stripSize by remember { mutableStateOf(IntSize.Zero) }
    fun limitPan(s: Float, x: Float): Float {
        val maxX = stripSize.width * (s - 1f) / 2f
        return x.coerceIn(-maxX, maxX)
    }

    val scope = rememberCoroutineScope()
    if (ReaderPrefs.volumeKeys) DisposableEffect(listState) {
        ReaderKeys.onVolume = { forward ->
            scope.launch { listState.animateScrollBy(listState.layoutInfo.viewportSize.height * if (forward) 0.8f else -0.8f) }
        }
        onDispose { ReaderKeys.onVolume = null }
    }

    // Read aloud follows the image in the middle of the screen, across chapters, and scrolls to the next image.
    fun centerImage(): BackendPageImage? = (center as? StripEntry.Item)?.let { strip.chunks.getOrNull(it.chunk)?.items?.getOrNull(it.local) }
    val nextIndex by remember {
        derivedStateOf {
            center?.let { c ->
                val i = entries.indexOf(c)
                (i + 1 until entries.size).firstOrNull { entries[it] is StripEntry.Item }
            }
        }
    }
    ReadAloudEffect(
        reading = reading,
        page = centerImage(),
        speaker = speaker,
        pageNow = { centerImage()?.imageUrl },
        hasNext = { nextIndex != null },
        atEnd = { strip.atEnd },
        advance = { nextIndex?.let { target -> scope.launch { listState.animateScrollToItem(target) } } },
        onStop = onStopReading,
    )

    // Natural scroll: the bubbles of the pages on and just after the screen, from the same text reader as translation.
    fun pageAt(index: Int): BackendPageImage? {
        val item = entries.getOrNull(index) as? StripEntry.Item ?: return null
        return strip.chunks.getOrNull(item.chunk)?.items?.getOrNull(item.local)
    }
    val regions = remember { mutableStateMapOf<String, List<Pair<Float, Float>>>() }
    LaunchedEffect(autoScrolling, AutoScrollPrefs.natural) {
        if (!autoScrolling || !AutoScrollPrefs.natural) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.index } }
            .distinctUntilChanged()
            .collect { visible ->
                val ahead = visible.maxOrNull()?.let { (it + 1..it + 2).toList() }.orEmpty()
                for (index in visible + ahead) {
                    val page = pageAt(index) ?: continue
                    if (regions.containsKey(page.imageUrl)) continue
                    regions[page.imageUrl] = emptyList()
                    scope.launch {
                        regions[page.imageUrl] = runCatching { PageTranslator.textRegions(context, page) }.getOrDefault(emptyList())
                    }
                }
            }
    }
    fun slowdownNow(): Float {
        if (!AutoScrollPrefs.natural) return 1f
        val info = listState.layoutInfo
        for (item in info.visibleItemsInfo) {
            val page = pageAt(item.index) ?: continue
            for ((top, bottom) in regions[page.imageUrl].orEmpty()) {
                val y1 = item.offset + top * item.size
                val y2 = item.offset + bottom * item.size
                if (y2 > info.viewportStartOffset && y1 < info.viewportEndOffset) return NATURAL_SLOW_FACTOR
            }
        }
        return 1f
    }
    AutoScrollEffect(running = autoScrolling, listState = listState) { slowdownNow() }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(Unit) {
                stripSize = this.size
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (stripScale > 1f) {
                            stripScale = 1f
                            stripPanX = 0f
                        } else {
                            stripScale = 2f
                            stripPanX = 0f
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                stripSize = this.size
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val multi = event.changes.size > 1
                        if (multi || stripScale > 1.01f) {
                            stripScale = (stripScale * event.calculateZoom()).coerceIn(1f, 4f)
                            stripPanX = limitPan(stripScale, stripPanX + event.calculatePan().x)
                            // Only a pinch takes the touch; a one-finger drag stays with the list so it still scrolls.
                            if (multi) event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (stripScale < 1.05f) {
                        stripScale = 1f
                        stripPanX = 0f
                    }
                }
            }
            .graphicsLayer {
                scaleX = stripScale
                scaleY = stripScale
                translationX = stripPanX
            },
    ) {
        items(entries.size, key = { i ->
            when (val e = entries[i]) {
                is StripEntry.Header -> "h:${strip.chunks[e.chunk].unitId}"
                is StripEntry.Item -> "${strip.chunks[e.chunk].unitId}:${e.local}"
            }
        }) { i ->
            when (val e = entries[i]) {
                is StripEntry.Header -> ChapterDivider(units.firstOrNull { it.id == strip.chunks[e.chunk].unitId })
                is StripEntry.Item -> Box(
                    Modifier.fillMaxWidth().padding(bottom = if (ReaderPrefs.pageGap) ShioriSpacing.Sp2 else 0.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val width = 1f - ReaderPrefs.sideMargin * 2 / 100f
                    PageImage(strip.chunks[e.chunk].items[e.local], fit = false, modifier = Modifier.fillMaxWidth(width))
                }
            }
        }
        item(key = "tail") {
            Box(Modifier.fillMaxWidth().padding(vertical = 64.dp), contentAlignment = Alignment.Center) {
                when {
                    strip.appending -> CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    strip.atEnd -> Text("You're all caught up", style = ShioriText.sub, color = ReaderPrefs.background.content.copy(alpha = 0.5f))
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun ChapterDivider(unit: BackendUnit?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = ShioriSpacing.Sp5, vertical = ShioriSpacing.Sp8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp3),
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(ReaderPrefs.background.content.copy(alpha = 0.12f)))
        Text(
            (unit?.num()?.let { "Ch. ${formatNumber(it)}" } ?: unit?.title ?: "Next chapter").uppercase(),
            style = ShioriText.label,
            color = ReaderPrefs.background.content.copy(alpha = 0.45f),
        )
        Box(Modifier.weight(1f).height(1.dp).background(ReaderPrefs.background.content.copy(alpha = 0.12f)))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PagedPages(
    nav: ReaderNav,
    pages: List<BackendPageImage>,
    rtl: Boolean,
    start: Int,
    seekRequest: Int?,
    onSeekDone: () -> Unit,
    onTap: () -> Unit,
    onCurrent: (Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = start) { pages.size + 1 }
    LaunchedEffect(pager.currentPage) { onCurrent(pager.currentPage.coerceAtMost(pages.size - 1)) }
    LaunchedEffect(seekRequest) { seekRequest?.let { pager.scrollToPage(it); onSeekDone() } }

    fun step(forward: Boolean) = scope.launch {
        val target = pager.currentPage + if (forward) 1 else -1
        if (target !in 0 until pager.pageCount) return@launch
        if (ReaderPrefs.animateTurns) pager.animateScrollToPage(target) else pager.scrollToPage(target)
    }

    if (ReaderPrefs.volumeKeys) DisposableEffect(pager) {
        ReaderKeys.onVolume = { step(it) }
        onDispose { ReaderKeys.onVolume = null }
    }

    HorizontalPager(
        state = pager,
        reverseLayout = rtl,
        beyondViewportPageCount = 1,
        key = { it },
        modifier = Modifier.fillMaxSize(),
    ) { index ->
        if (index < pages.size) {
            ZoomablePage(
                page = pages[index],
                settled = pager.settledPage == index,
                onTap = { x, width ->
                    val leftGoesForward = rtl != ReaderPrefs.swapTapZones
                    when {
                        !ReaderPrefs.tapZones -> onTap()
                        x < width * 0.3f -> step(forward = leftGoesForward)
                        x > width * 0.7f -> step(forward = !leftGoesForward)
                        else -> onTap()
                    }
                },
            )
        } else {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { onTap() }) }, contentAlignment = Alignment.Center) {
                ChapterEnd(nav, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ZoomablePage(page: BackendPageImage, settled: Boolean, onTap: (x: Float, width: Float) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // The gesture detector outlives a change of reading direction, so it must call the newest handler.
    val tapped by rememberUpdatedState(onTap)

    fun clamp(o: Offset, s: Float): Offset {
        val maxX = size.width * (s - 1f) / 2f
        val maxY = size.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    LaunchedEffect(settled) {
        if (!settled) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(Unit) {
                size = this.size
                detectTapGestures(
                    onTap = { tapped(it.x, this.size.width.toFloat()) },
                    onDoubleTap = { tap ->
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                            val center = Offset(this.size.width / 2f, this.size.height / 2f)
                            offset = clamp((center - tap) * 1.5f, 2.5f)
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val multi = event.changes.size > 1
                        if (multi || scale > 1.01f) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            val wanted = offset + event.calculatePan()
                            val clamped = clamp(wanted, scale)
                            val pastEdge = !multi && kotlin.math.abs(wanted.x - clamped.x) > 0.5f
                            offset = clamped
                            if (!pastEdge) event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (scale < 1.05f) {
                        scale = 1f
                        offset = Offset.Zero
                    }
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
        contentAlignment = Alignment.Center,
    ) {
        PageImage(page, fit = true, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun PageImage(page: BackendPageImage, fit: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val colors = ShioriTheme.colors
    val loader = remember { ReaderImages.loader(context) }
    var attempt by remember(page.imageUrl) { mutableIntStateOf(0) }
    var state by remember(page.imageUrl) { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }
    val request = remember(page.imageUrl, attempt) {
        ImageRequest.Builder(context).data(page).setParameter("attempt", attempt, memoryCacheKey = null).build()
    }
    // A copy that failed to show is dropped from the disk cache, so Retry downloads the page again instead of reading it back.
    val failed = state is AsyncImagePainter.State.Error
    LaunchedEffect(page.imageUrl, failed) {
        if (failed) loader.diskCache?.remove(page.imageUrl)
    }
    val translation = rememberPageTranslation(page, loaded = state is AsyncImagePainter.State.Success)
    Box(modifier, contentAlignment = Alignment.Center) {
        AsyncImage(
            model = request,
            imageLoader = loader,
            contentDescription = "Page ${page.index + 1}",
            contentScale = if (fit) ContentScale.Fit else ContentScale.FillWidth,
            colorFilter = pageColorFilter(ReaderPrefs.pageFilter),
            onState = { state = it },
            modifier = if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        )
        (translation as? TranslationState.Ready)?.let { TranslationOverlay(it.page, fit) }
        TranslationStatus(translation)
        val placeholder = if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(520.dp)
        when (val s = state) {
            is AsyncImagePainter.State.Success -> Unit
            is AsyncImagePainter.State.Error -> Column(
                placeholder.padding(ShioriSpacing.Sp5),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2, Alignment.CenterVertically),
            ) {
                Icon(painterResource(R.drawable.ph_warning_circle_light), contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(26.dp))
                Text("Page ${page.index + 1} didn't load", style = ShioriText.body, color = colors.textSecondary)
                s.result.throwable.message?.let { Text(it, style = ShioriText.meta, color = colors.textFaint, maxLines = 2) }
                Box(Modifier.padding(top = ShioriSpacing.Sp1)) { ActionChip("Retry", icon = R.drawable.ph_arrow_clockwise_light, accent = true) { attempt++ } }
            }
            else -> Column(
                placeholder,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2, Alignment.CenterVertically),
            ) {
                CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                Text("${page.index + 1}", style = ShioriText.sub, color = ReaderPrefs.background.content.copy(alpha = 0.4f))
            }
        }
    }
}
