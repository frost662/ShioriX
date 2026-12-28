<script lang="ts">
  import { onMount, untrack, tick }              from "svelte";
  import { errorToast } from "#lib/state/notifications.svelte.ts";
  import { readerState, PAGE_STYLES, TRANSITIONS, ZOOM_MIN } from "#lib/state/mangaReader.svelte.ts";
  import type { PageStyle }                              from "#lib/state/mangaReader.svelte.ts";
  import { settingsState, updateSettings } from "#lib/state/settings.svelte.ts";
  import { app, appState }                 from "#lib/state/app.svelte.ts";
  import { DEFAULT_KEYBINDS }              from "#lib/core/keybinds/defaultBinds.ts";
  import { resolveUrl, preloadImage, measureAspect, measureNear, buildPageGroups } from "#lib/components/media/manga/lib/pageLoader.ts";
  import { resolvePageUrl } from "#lib/components/media/manga/lib/translatePage.svelte.ts";
  import { pageTexts, speakBubbles, stopSpeech } from "#lib/components/media/manga/lib/readAloud.ts";
  import { cancelMeasureQueue }    from "#lib/core/cache/pageCache.ts";
  import { createReaderKeyHandlers }                         from "#lib/components/media/manga/lib/readerKeybinds.ts";
  import { getTapZoneAction }                                 from "#lib/components/media/manga/lib/tapZones.ts";
  import { TapZonePreviewState }                             from "#lib/components/media/manga/lib/tapZonePreview.svelte.ts";
  import { markChapterRead, toggleBookmark }                 from "#lib/components/media/manga/lib/chapterActions.ts";
  import { goForward, goBack, jumpToPage }                   from "#lib/components/media/manga/lib/navigation.ts";
  import { clampZoom, captureZoomAnchor, restoreZoomAnchor } from "#lib/components/media/manga/lib/zoomHelpers.ts";
  import { queryInspectImage } from "#lib/components/media/manga/lib/inspectGestures.ts";
  import { loadChapter, teardownReader, getNextPrefetchUrls, getPagesForChapter } from "#lib/components/media/manga/lib/chapterLoader.ts";
  import { historyState }                                    from "#lib/state/history.svelte.ts";
  import { beforeQuit }                                      from "#lib/state/quit.svelte.ts";
  import { seriesState } from "#lib/state/series.svelte.ts";
  import { tsunagu }                                         from "#lib/server-adapters/tsunagu/index.ts";
  import { cancelQueuedFetches, preloadBlobUrls } from "#lib/core/cache/imageCache.ts";
  import type { ReaderSettings }                             from "#lib/types/settings.ts";
  import ReaderControls                                      from "#lib/components/media/manga/ReaderControls.svelte";
  import PageView, { type PageTarget }                       from "#lib/components/media/manga/PageView.svelte";
  import ContextMenu, { type MenuEntry }                     from "#lib/components/shared/ui/ContextMenu.svelte";
  import { Bookmark, DownloadSimple, ArrowClockwise }        from "phosphor-svelte";
  import { savePage }                                        from "#lib/core/savePage.ts";
  import { addToast }                                        from "#lib/state/notifications.svelte.ts";
  import { t }                                               from "#lib/i18n/index.svelte.ts";
  import TapZonePreview                                      from "#lib/components/media/manga/TapZonePreview.svelte";
  import ReaderProgressBar                                   from "#lib/components/media/manga/ReaderProgressBar.svelte";
  import ReaderOverlay                                       from "#lib/components/media/manga/ReaderOverlay.svelte";
  import { LAYOUT_CHOICES, layoutChoice, layoutPatch, medianAspect, prefersLongStrip }                  from "#lib/components/media/manga/lib/autoLayout.ts";
  import ReaderPresetPanel                                   from "#lib/components/media/manga/ReaderPresetPanel.svelte";

  const useBlob = false;
  // Defined once: a new function each render makes PageView reload its pages whenever the reader re-renders.
  const resolveReaderUrl = (url: string, priority = 0) => resolvePageUrl(url, useBlob, priority);

  const effectiveReaderSettings = $derived.by(() => {
    const mangaId  = readerState.activeManga?.id;
    const override = mangaId != null ? (settingsState.settings.mangaReaderSettings ?? {})[mangaId] : undefined;
    return override ? { ...settingsState.settings, ...override } : settingsState.settings;
  });

  const rtl            = $derived(effectiveReaderSettings.readingDirection === "rtl");
  const fit            = $derived((effectiveReaderSettings.fitMode ?? "width") as ReaderSettings["fitMode"]);
  const rawStyle       = $derived((effectiveReaderSettings.pageStyle ?? "auto") as typeof PAGE_STYLES[number]);
  const zoomMin        = $derived(effectiveReaderSettings.readerZoomMinFit ? 1 : ZOOM_MIN);
  let autoAspect = $state<number | undefined>(undefined);
  const autoStrip      = $derived(prefersLongStrip(readerState.activeManga, autoAspect));
  const style          = $derived(
    rawStyle === "auto"
      ? autoStrip ? "longstrip" : "single"
      : rawStyle === "strip" ? "longstrip"
      : effectiveReaderSettings.doublePage ? "double" : "single"
  );
  const transition     = $derived((effectiveReaderSettings.transition ?? "none") as typeof TRANSITIONS[number]);
  const zoom           = $derived(clampZoom(effectiveReaderSettings.readerZoom ?? 1.0, zoomMin));
  const markOnNext     = $derived(settingsState.settings.markReadOnNext ?? true);
  const tapToToggleBar = $derived(settingsState.settings.tapToToggleBar ?? false);
  const barPosition    = $derived((settingsState.settings.barPosition ?? "top") as "top" | "left" | "right");
  const isVerticalBar  = $derived(barPosition === "left" || barPosition === "right");
  const lastPage       = $derived(readerState.pageUrls.length);
  const effectiveWidth = $derived(readerState.containerWidth > 0 ? Math.round(readerState.containerWidth) : undefined);
  const effectiveHeight = $derived(readerState.containerHeight > 0 ? Math.round(readerState.containerHeight) : undefined);
  const zoomPct        = $derived(Math.round(zoom * 100));
  const pinchZoomEnabled = $derived(settingsState.settings.pinchZoom ?? false);
  const containerized  = $derived(settingsState.settings.readerContainerized ?? false);

  let visibleChapterId = $state<string | null>(null);

  const displayChapter = $derived(
    style === "longstrip" && visibleChapterId
      ? (readerState.activeChapterList.find(c => c.id === visibleChapterId) ?? readerState.activeChapter)
      : readerState.activeChapter
  );

  const currentGroup = $derived.by(() => {
    const group = style === "double" && readerState.pageGroups.length
      ? (readerState.pageGroups.find(g => g.includes(readerState.pageNumber)) ?? [readerState.pageNumber])
      : [readerState.pageNumber];
    return rtl ? [...group].reverse() : group;
  });

  let pageMenu = $state<{ x: number; y: number; page: PageTarget } | null>(null);

  function chapterById(id: string) {
    const mediaId = readerState.activeManga?.id;
    return readerState.activeChapterList.find(c => c.id === id)
      ?? (mediaId ? seriesState.chaptersFor(mediaId).find(c => c.id === id) : undefined)
      ?? null;
  }

  async function saveMenuPage(p: PageTarget) {
    const title = readerState.activeManga?.title ?? "";
    const chapter = chapterById(p.chapterId)?.name ?? "";
    try {
      if (await savePage(p.url, `${title} - ${chapter} - ${p.page}`)) addToast({ kind: "success", title: t("reader.pageMenu.saved") });
    } catch (e) {
      errorToast(t("reader.pageMenu.saveFailed"), e);
    }
  }

  const pageMenuItems = $derived.by((): MenuEntry[] => {
    const manga = readerState.activeManga;
    if (!pageMenu || !manga) return [];
    const { page } = pageMenu;
    const marked = seriesState.isBookmarked(manga.id, page.chapterId, page.page);
    return [
      { label: t(marked ? "reader.controls.removeBookmark" : "reader.controls.bookmarkPage"), icon: Bookmark,
        onClick: () => toggleBookmark(chapterById(page.chapterId), page.page) },
      { label: t("reader.pageMenu.save"), icon: DownloadSimple, onClick: () => void saveMenuPage(page) },
      { label: t("reader.controls.reloadPage"), icon: ArrowClockwise, onClick: () => pageViewRef.reloadPageAt(page) },
    ];
  });

  // The page menu takes the keys while it is open, so Escape closes it rather than the reader.
  function onReaderKeyDown(e: KeyboardEvent) {
    if (!pageMenu) readerKeys.onKeyDown(e);
  }

  const isBookmarked = $derived.by(() => {
    const m = readerState.activeManga, ch = displayChapter;
    return !!m && !!ch && currentGroup.some(p => seriesState.isBookmarked(m.id, ch.id, p));
  });


  const showResumeBanner = $derived(
    readerState.resumeVisible && readerState.resumePage > 1 &&
    readerState.pageNumber === readerState.resumePage &&
    readerState.uiVisible
  );

  const adjacent = $derived.by(() => {
    const ref = displayChapter ?? readerState.activeChapter;
    if (!ref || !readerState.activeChapterList.length) return { prev: null, next: null, remaining: [] };
    const idx = readerState.activeChapterList.findIndex(c => c.id === ref.id);
    if (idx === -1) return { prev: null, next: null, remaining: [] };
    return {
      prev:      idx > 0                                        ? readerState.activeChapterList[idx - 1] : null,
      next:      idx < readerState.activeChapterList.length - 1 ? readerState.activeChapterList[idx + 1] : null,
      remaining: readerState.activeChapterList.slice(idx + 1),
    };
  });

  const visibleChunkLastPage = $derived.by(() => {
    if (style !== "longstrip") return lastPage;
    const chunks = pageViewRef?.getStripChunks() ?? [];
    const chId   = visibleChapterId ?? readerState.activeChapter?.id;
    return chunks.find(c => c.chapterId === chId)?.urls.length ?? lastPage;
  });

  const imgCls = $derived([
    "img",
    fit === "width"    && "fit-width",
    fit === "height"   && "fit-height",
    fit === "screen"   && "fit-screen",
    fit === "original" && "fit-original",
    effectiveReaderSettings.optimizeContrast && "optimize-contrast",
    settingsState.settings.readerPageFilter === "grayscale" && "filter-grayscale",
    settingsState.settings.readerPageFilter === "invert" && "filter-invert",
  ].filter(Boolean).join(" "));

  const sliderPage = $derived.by(() => {
    if (style === "double" && readerState.pageGroups.length)
      return readerState.pageGroups.findIndex(g => g.includes(readerState.pageNumber)) + 1;
    return readerState.pageNumber;
  });

  const sliderMax = $derived.by(() => {
    if (style === "double" && readerState.pageGroups.length) return readerState.pageGroups.length;
    if (style === "longstrip") return visibleChunkLastPage || 1;
    return lastPage || 1;
  });

  const perMangaEnabled = $derived(
    readerState.activeManga?.id != null &&
    !!(settingsState.settings.mangaReaderSettings ?? {})[readerState.activeManga.id]
  );

  let containerEl: HTMLDivElement | null = null;
  let pageViewRef: PageView;
  let zoomAnchor = { el: null as HTMLElement | null, ratioX: 0.5, ratioY: 0.5, viewportX: 0, viewportY: 0 };
  let hideTimer: ReturnType<typeof setTimeout> | null = null;
  let markedRead         = new Set<string>();
  // Aborted when the strip reloads, so a slow fetch can't append to a different chapter's strip.
  let appendCtrl: AbortController | null = null;
  let abortCtrl          = { current: null as AbortController | null };
  let hasNavigated       = false;
  let startPosRef        = { current: "first" as "first" | "last" | "boundaryForward" | "boundaryBack" | "exact", exactPage: 1 };
  let tickTimer:     ReturnType<typeof setTimeout> | null = null;
  let progressTimer: ReturnType<typeof setTimeout> | null = null;

  // Auto looks at the shape of the first few pages; the opening one is often a cover, so it is skipped.
  $effect(() => {
    if (rawStyle !== "auto") return;
    const all = readerState.pageUrls;
    const urls = all.length > 3 ? all.slice(1, 4) : all;
    if (!urls.length) return;
    let active = true;
    void Promise.all(urls.map(url => measureAspect(url, useBlob, 999, "spread"))).then((aspects) => {
      if (active) autoAspect = medianAspect(aspects);
    });
    return () => { active = false; };
  });
  $effect(() => {
    void readerState.activeManga?.id;
    untrack(() => { autoAspect = undefined; });
  });

  function maybeMarkCurrentRead() {
    const ch = displayChapter ?? readerState.activeChapter;
    if (ch && markOnNext) markChapterRead(ch.id, markedRead);
  }

  function showUi() {
    readerState.uiVisible = true;
    if (hideTimer) clearTimeout(hideTimer);
    if (!tapToToggleBar) {
      hideTimer = setTimeout(() => {
        if (!readerState.holdUi) readerState.uiVisible = false;
      }, 3000);
    }
  }

  function toggleUiVisibility() {
    if (readerState.uiVisible) {
      if (hideTimer) { clearTimeout(hideTimer); hideTimer = null; }
      readerState.uiVisible = false;
    } else {
      readerState.uiVisible = true;
    }
  }

  function handleTap(e: MouseEvent) {
    if (!containerEl) return;
    const rect = containerEl.getBoundingClientRect();
    if (rect.width <= 0) return;
    const x = (e.clientX - rect.left) / rect.width;
    const y = (e.clientY - rect.top) / rect.height;
    const action = getTapZoneAction(
      effectiveReaderSettings.tapZoneLayout ?? "default",
      x,
      y,
      rtl,
    );
    if (action === "previous") goPrev();
    else if (action === "next") goNext();
    else if (action === "menu" && !tapToToggleBar) toggleUiVisibility();
  }

  let verticalScrollRaf: number | null = null;
  let verticalScrollDirection: -1 | 1 | null = null;
  let verticalScrollLastFrame = 0;

  function stopVerticalScroll() {
    if (verticalScrollRaf !== null) cancelAnimationFrame(verticalScrollRaf);
    verticalScrollRaf = null;
    verticalScrollLastFrame = 0;
    if (verticalScrollDirection !== null) pageViewRef.endManualScroll();
    verticalScrollDirection = null;
  }

  function startVerticalScroll(direction: -1 | 1, repeat: boolean) {
    if (style !== "longstrip") {
      moveVertical(direction, false);
      return;
    }
    if (repeat || !containerEl || verticalScrollDirection === direction) return;

    stopVerticalScroll();
    verticalScrollDirection = direction;
    pageViewRef.beginManualScroll();
    const tickScroll = (time: number) => {
      if (verticalScrollDirection !== direction || style !== "longstrip" || !containerEl) {
        stopVerticalScroll();
        return;
      }
      if (verticalScrollLastFrame !== 0) {
        const speed = Math.max(160, containerEl.clientHeight * 0.75);
        containerEl.scrollTop += direction * speed * (time - verticalScrollLastFrame) / 1000;
      }
      verticalScrollLastFrame = time;
      verticalScrollRaf = requestAnimationFrame(tickScroll);
    };
    verticalScrollRaf = requestAnimationFrame(tickScroll);
  }

  function moveVertical(direction: -1 | 1, byPage: boolean) {
    if (style !== "longstrip") {
      if (direction < 0) goPrev(); else goNext();
      return;
    }

    if (!containerEl) return;
    pageViewRef.pauseAutoScroll();
    const distance = Math.max(40, containerEl.clientHeight * (byPage ? 0.85 : 0.12));
    containerEl.scrollBy({ top: direction * distance, behavior: "smooth" });
  }

  function handleWheel(e: WheelEvent) {
    if (!e.ctrlKey) return;
    e.preventDefault();
    setReaderZoom(zoom + (e.deltaY < 0 ? 0.05 : -0.05), e.clientX, e.clientY);
  }

  function setReaderZoom(value: number, clientX?: number, clientY?: number) {
    const next = clampZoom(value, zoomMin);
    if (next === zoom) return;
    captureZoomAnchor(containerEl, style, zoomAnchor, clientX, clientY, queryInspectImage(containerEl));
    applySettings({ readerZoom: next });
    void tick().then(() => restoreZoomAnchor(containerEl, zoomAnchor));
  }

  const startAtLast          = () => { startPosRef.current = "last"; };
  const startBoundaryForward = () => { startPosRef.current = "boundaryForward"; };
  const startBoundaryBack    = () => { startPosRef.current = "boundaryBack"; };

  function crossBoundary(dir: 1 | -1, targetPage: number) {
    const ch = dir === 1 ? adjacent.next : adjacent.prev;
    if (!ch) return;
    startPosRef.current   = "exact";
    startPosRef.exactPage = targetPage;
    readerState.openReader(ch, readerState.activeManga);
  }

  function primedJump(page: number) {
    if (useBlob && style !== "longstrip") {
      cancelQueuedFetches();
      const urls = readerState.pageUrls;
      const lo   = Math.max(0, page - 2);
      const hi   = Math.min(urls.length, page + 4);
      preloadBlobUrls(urls.slice(lo, hi), 999);
    }
    jumpToPage(
      page,
      style,
      lastPage,
      style === "longstrip" ? (idx) => pageViewRef.scrollToFlatIndex(idx) : null,
      visibleChapterId ?? readerState.activeChapter?.id ?? "",
      pageViewRef?.getStripChunks() ?? [],
    );
  }

  function jumpSlot(slot: number) {
    const page = style === "double" && readerState.pageGroups[slot - 1]
      ? readerState.pageGroups[slot - 1][0]
      : slot;
    primedJump(page);
  }

  const playPeel = (dir: 1 | -1) => pageViewRef?.playPeel(dir) ?? Promise.resolve(false);

  const goNext = $derived(rtl
    ? () => goBack(style, transition, adjacent, startAtLast, startBoundaryBack, playPeel)
    : () => goForward(style, transition, adjacent, lastPage, maybeMarkCurrentRead, startAtLast, startBoundaryForward, playPeel));
  const goPrev = $derived(rtl
    ? () => goForward(style, transition, adjacent, lastPage, maybeMarkCurrentRead, startAtLast, startBoundaryForward, playPeel)
    : () => goBack(style, transition, adjacent, startAtLast, startBoundaryBack, playPeel));

  // Read aloud: the page in view is spoken, then the reader moves on (across chapters in long strip).
  // Every run has an id. Moving by hand starts a new run, and an older one that is still waiting then does nothing.
  let readAloudRunId = 0;

  function readAloudPageUrl(): string | null {
    const urls = style === "longstrip"
      ? (pageViewRef?.getStripChunks() ?? []).find(c => c.chapterId === (visibleChapterId ?? readerState.activeChapter?.id))?.urls
      : readerState.pageUrls;
    return urls?.[readerState.pageNumber - 1] ?? null;
  }

  /** Turns to the next page. Returns false when nothing comes after this page. */
  async function readAloudAdvance(id: number): Promise<boolean> {
    if (style !== "longstrip") {
      if (readerState.pageNumber >= lastPage && !adjacent.next) return false;
      goNext();
      return true;
    }
    const flat = () => (pageViewRef?.getStripChunks() ?? []).flatMap(c => c.urls.map((_, local) => ({ chapterId: c.chapterId, local })));
    const here = () => flat().findIndex(p => p.chapterId === (visibleChapterId ?? readerState.activeChapter?.id) && p.local === readerState.pageNumber - 1);
    const idx = here();
    if (idx < 0) return false;
    const chunks = pageViewRef?.getStripChunks() ?? [];
    const lastLoaded = readerState.activeChapterList.findIndex(c => c.id === chunks[chunks.length - 1]?.chapterId);
    const chaptersLeft = lastLoaded >= 0 && lastLoaded < readerState.activeChapterList.length - 1;
    // The next chapter may still be loading. Wait for it, but not forever.
    for (let waited = 0; idx + 1 >= flat().length && chaptersLeft && waited < 30; waited++) {
      await new Promise(r => setTimeout(r, 500));
      if (id !== readAloudRunId) return false;
    }
    if (idx + 1 >= flat().length) return false;
    await pageViewRef?.scrollToFlatIndex(idx + 1);
    return true;
  }

  async function readAloudRun(url: string, id: number) {
    const s = settingsState.settings;
    try {
      const texts = await pageTexts(url, s);
      if (id !== readAloudRunId) return;
      if (texts.length) {
        const result = await speakBubbles(texts, s);
        if (id !== readAloudRunId || result === "stopped") return;
        if (result !== "done") {
          readerState.reading = false;
          errorToast(t("reader.readAloud.title"), t(result === "unsupported" ? "reader.readAloud.unsupported" : "reader.readAloud.noVoice"));
          return;
        }
      }
    } catch (e) {
      if (id !== readAloudRunId) return;
      readerState.reading = false;
      errorToast(t("reader.readAloud.title"), e);
      return;
    }
    if (id !== readAloudRunId || !readerState.reading) return;
    if (!(await readAloudAdvance(id)) && id === readAloudRunId) readerState.reading = false;
  }

  $effect(() => {
    if (!readerState.reading) return;
    const url = readAloudPageUrl();
    if (!url) {
      readerState.reading = false;
      return;
    }
    const id = ++readAloudRunId;
    untrack(() => { void readAloudRun(url, id); });
    return () => {
      readAloudRunId++;
      stopSpeech();
    };
  });

  function handleSwipe(forward: boolean) {
    if (forward) goNext(); else goPrev();
  }

  function retryChapter() {
    const ch = readerState.activeChapter, manga = readerState.activeManga;
    if (!ch || !manga) return;
    loadChapter(manga.id, ch.id, useBlob, abortCtrl, startPosRef, markedRead, style === "double", effectiveReaderSettings.offsetDoubleSpreads ?? false, adjacent);
  }

  function handleCloseReader() {
    readerState.closeReader();
  }

  const readerKeys = createReaderKeyHandlers({
    goNext:           () => goNext(),
    goPrev:           () => goPrev(),
    closeReader:      () => handleCloseReader(),
    goToPage:         (p) => primedJump(p),
    scrollKeyDown:    startVerticalScroll,
    stopVerticalScroll,
    moveVertical,
    lastPage:         () => lastPage,
    adjustZoom:       (d) => setReaderZoom(zoom + d),
    resetZoom:        () => setReaderZoom(1.0),
    cycleStyle:       () => {
      const idx = LAYOUT_CHOICES.indexOf(layoutChoice(rawStyle, effectiveReaderSettings.doublePage));
      applySettings(layoutPatch(LAYOUT_CHOICES[(idx + 1) % LAYOUT_CHOICES.length]!));
    },
    toggleDirection:  () => applySettings({ readingDirection: rtl ? "ltr" : "rtl" }),
    openSettings:     () => { app.setSettingsOpen(true); },
    toggleBookmark:   () => toggleBookmark(displayChapter, readerState.pageNumber, currentGroup),
    toggleAutoScroll: () => { if (style === "longstrip") updateSettings({ autoScroll: !(settingsState.settings.autoScroll ?? false) }); },
    chapterNext: () => {
      const ch = rtl ? adjacent.prev : adjacent.next;
      if (ch) { maybeMarkCurrentRead(); readerState.openReader(ch, readerState.activeManga); }
    },
    chapterPrev: () => {
      const ch = rtl ? adjacent.next : adjacent.prev;
      if (ch) readerState.openReader(ch, readerState.activeManga);
    },
    closePopovers: () => readerState.closeAllPopovers(),
    getKeybinds:   () => ({ ...DEFAULT_KEYBINDS, ...settingsState.settings.keybinds }),
  });

  const tapZonePreview = new TapZonePreviewState();
  let previousTapZoneConfig: string | null = null;

  $effect(() => {
    const config = effectiveReaderSettings.tapZoneLayout ?? "default";
    if (previousTapZoneConfig !== null && previousTapZoneConfig !== config) tapZonePreview.flash();
    previousTapZoneConfig = config;
  });

  function bindContainer(el: HTMLDivElement) { containerEl = el; }

  function captureCurrentReaderSettings(): ReaderSettings {
    return {
      pageStyle:           rawStyle as PageStyle,
      doublePage:          effectiveReaderSettings.doublePage ?? false,
      transition,
      fitMode:             fit,
      readingDirection:    (effectiveReaderSettings.readingDirection ?? "ltr") as ReaderSettings["readingDirection"],
      readerZoom:          zoom,
      readerZoomMinFit:    effectiveReaderSettings.readerZoomMinFit ?? false,
      tapZoneLayout:       effectiveReaderSettings.tapZoneLayout ?? "default",
      pageGap:             effectiveReaderSettings.pageGap ?? true,
      optimizeContrast:    effectiveReaderSettings.optimizeContrast ?? false,
      offsetDoubleSpreads: effectiveReaderSettings.offsetDoubleSpreads ?? false,
    };
  }

  function applySettings(patch: Partial<ReaderSettings>) {
    const mangaId = readerState.activeManga?.id;
    if (mangaId != null && (settingsState.settings.mangaReaderSettings ?? {})[mangaId]) {
      readerState.setMangaReaderSettings(mangaId, { ...(settingsState.settings.mangaReaderSettings ?? {})[mangaId]!, ...patch });
    } else {
      updateSettings(patch);
    }
  }

  function handleTogglePerManga() {
    const mangaId = readerState.activeManga?.id;
    if (mangaId == null) return;
    if ((settingsState.settings.mangaReaderSettings ?? {})[mangaId]) {
      readerState.clearMangaReaderSettings(mangaId);
    } else {
      readerState.setMangaReaderSettings(mangaId, captureCurrentReaderSettings());
    }
  }

  function handleSavePreset(name: string) {
    readerState.saveReaderPreset(name, captureCurrentReaderSettings());
  }

  function handleApplyPreset(settings: ReaderSettings) {
    const mangaId = readerState.activeManga?.id;
    if (mangaId != null && (settingsState.settings.mangaReaderSettings ?? {})[mangaId]) {
      readerState.setMangaReaderSettings(mangaId, settings);
    } else {
      updateSettings(settings);
    }
  }


  $effect(() => {
    const ch = readerState.activeChapter;
    if (ch) {
      untrack(() => {
        hasNavigated = false;
        const manga = readerState.activeManga;
        if (!manga) return;
        historyState.openSession(
          manga.id, manga.title, manga.thumbnailUrl,
          ch.id, ch.name, readerState.pageNumber,
        );
        loadChapter(manga.id, ch.id, useBlob, abortCtrl, startPosRef, markedRead, style === "double", effectiveReaderSettings.offsetDoubleSpreads ?? false, adjacent);
      });
    }
  });


  $effect(() => {
    const page   = readerState.pageNumber;
    const chId   = style === "longstrip"
      ? (visibleChapterId ?? readerState.activeChapter?.id)
      : readerState.activeChapter?.id;
    const chName = style === "longstrip"
      ? (readerState.activeChapterList.find(c => c.id === chId)?.name ?? readerState.activeChapter?.name ?? "")
      : (readerState.activeChapter?.name ?? "");

    if (!chId || !readerState.activeManga) return;

    if (tickTimer) clearTimeout(tickTimer);
    tickTimer = setTimeout(() => {
      historyState.tickSession(chId, chName, page);
      tickTimer = null;
    }, 2_000);

    return () => {
      if (tickTimer) { clearTimeout(tickTimer); tickTimer = null; }
    };
  });

  $effect(() => {
    if (style === "longstrip" && readerState.pageUrls.length && readerState.activeChapter) {
      const ch       = readerState.activeChapter;
      const urls     = readerState.pageUrls;
      const resumeTo = untrack(() => readerState.resumePage);
      const offset   = untrack(() => readerState.resumeOffset);
      readerState.resumeOffset = 0;
      visibleChapterId = ch.id;
      appendCtrl?.abort();
      appendCtrl       = null;
      pageViewRef.loadStrip(ch.id, ch.name, urls, resumeTo, offset);
    }
  });

  $effect(() => {
    const chId = visibleChapterId;
    if (!chId || style !== "longstrip") return;
    if (chId === readerState.activeChapter?.id) return;
    untrack(() => {
      readerState.resumePage    = 0;
      readerState.resumeVisible = false;
    });
  });

  $effect(() => {
    if (style === "double" && readerState.pageUrls.length) {
      const snap = readerState.pageUrls;
      readerState.pageGroups = buildPageGroups(snap, effectiveReaderSettings.offsetDoubleSpreads ?? false);
      // Nearest pages first, so the spread you're on pairs up before the rest of the chapter.
      const at = Math.max(0, untrack(() => readerState.pageNumber) - 1);
      const byDistance = snap.map((url, i) => [Math.abs(i - at), url] as const).sort((a, b) => a[0] - b[0]);
      // The page list changed, so whatever the last list queued is no longer needed.
      cancelMeasureQueue("spread");
      for (const [d, url] of byDistance) void measureAspect(url, useBlob, -d, "spread");
    } else {
      readerState.pageGroups = [];
    }
  });

  // Spread measuring was queued nearest the page the chapter opened on; follow the reader as it moves.
  $effect(() => {
    if (style !== "double") return;
    const urls = readerState.pageUrls;
    const at   = readerState.pageNumber - 1;
    untrack(() => measureNear(urls, at));
  });

  $effect(() => {
    const ahead   = settingsState.settings.preloadPages ?? 3;
    const current = readerState.pageUrls[readerState.pageNumber - 1];
    const pageNum = readerState.pageNumber;
    const urls    = readerState.pageUrls;
    const nextReady = readerState.boundaryNextSrc;
    if (!current) return;
    const t = setTimeout(() => {
      const upcoming = urls.slice(pageNum, pageNum + ahead);
      if (upcoming.length < ahead && nextReady) {
        upcoming.push(...(getNextPrefetchUrls() ?? []).slice(0, ahead - upcoming.length));
      }
      const behind = urls[pageNum - 2];
      if (useBlob) {
        import("#lib/core/cache/imageCache.ts").then(({ getBlobUrl, preloadBlobUrls }) => {
          getBlobUrl(current, 999);
          preloadBlobUrls(upcoming, ahead);
          if (behind) preloadBlobUrls([behind], 0);
        });
      } else {
        for (const url of upcoming) preloadImage(url, useBlob);
        if (behind) preloadImage(behind, useBlob);
      }
    }, 150);
    return () => clearTimeout(t);
  });

  $effect(() => {
    if (readerState.holdUi) {
      readerState.uiVisible = true;
      if (hideTimer) { clearTimeout(hideTimer); hideTimer = null; }
    } else if (!tapToToggleBar) {
      showUi();
    }
  });

  $effect(() => {
    if (tapToToggleBar) {
      if (hideTimer) { clearTimeout(hideTimer); hideTimer = null; }
      readerState.uiVisible = true;
    }
  });

  let pendingProgress: { mediaId: string; chapterId: string; page: number; offset: number; total: number } | null = null;
  let settleTimer: ReturnType<typeof setTimeout> | null = null;

  function flushProgress(): Promise<unknown> | undefined {
    if (progressTimer) { clearTimeout(progressTimer); progressTimer = null; }
    const p = pendingProgress;
    pendingProgress = null;
    if (!p) return;
    return tsunagu.updateReadingProgress({
      libraryEntryId: p.mediaId,
      chapterId:      p.chapterId,
      progress:       Math.min(1, (p.page - 1 + p.offset) / p.total),
      page:           p.page,
    }).catch(console.error);
  }

  // Paged views start each page at its top; only a settled scroll says how far into it you are.
  function saveProgress(fromScroll: boolean) {
    const manga = readerState.activeManga;
    if (!manga || !readerState.pageReady) return;
    let pos: { chapterId: string; page: number; total: number; offset: number } | null;
    if (style === "longstrip") {
      pos = pageViewRef?.stripPosition() ?? null;
    } else {
      const ch = readerState.activeChapter, total = readerState.pageUrls.length;
      pos = ch && total ? { chapterId: ch.id, page: readerState.pageNumber, total, offset: fromScroll ? pageViewRef?.pageOffset() ?? 0 : 0 } : null;
    }
    if (!pos) return;
    const { chapterId, page, total, offset } = pos;
    if (page > 1 || offset >= 0.05) hasNavigated = true;
    if (!hasNavigated) return;
    // In every style, so the chapter list learns it's read; a long strip can't scroll the last page of the last chapter past the read line.
    if (page === total && (settingsState.settings.autoMarkRead ?? true)) markChapterRead(chapterId, markedRead);

    if (pendingProgress && pendingProgress.chapterId !== chapterId) void flushProgress();
    if (progressTimer) { clearTimeout(progressTimer); progressTimer = null; }
    if (markedRead.has(chapterId)) { pendingProgress = null; return; }
    seriesState.setResume(manga.id, chapterId, page, offset);
    pendingProgress = { mediaId: manga.id, chapterId, page, offset, total };
    progressTimer = setTimeout(flushProgress, 2_000);
  }

  $effect(() => {
    void displayChapter; void readerState.activeChapter; void readerState.activeManga;
    void readerState.pageNumber; void readerState.pageReady;
    untrack(() => saveProgress(false));
  });

  function onScrollSettle() {
    if (settleTimer) clearTimeout(settleTimer);
    settleTimer = setTimeout(() => { settleTimer = null; saveProgress(true); }, 400);
  }

  $effect(() => {
    if (style === "longstrip" || !readerState.pageReady) return;
    if (readerState.pageNumber !== Math.max(1, readerState.resumePage)) return;
    untrack(() => {
      const offset = readerState.resumeOffset;
      readerState.resumeOffset = 0;
      if (offset > 0) pageViewRef.restoreOffset(offset);
    });
  });

  onMount(() => {
    showUi();
    pageViewRef.focusViewer();
    window.addEventListener("keydown", onReaderKeyDown);
    window.addEventListener("keyup", readerKeys.onKeyUp);
    window.addEventListener("blur", readerKeys.onBlur);
    window.addEventListener("mousemove", pageViewRef.onInspectMouseMove);
    window.addEventListener("mouseup",  pageViewRef.onInspectMouseUp);
    window.addEventListener("pointermove", pageViewRef.onPointerMove);
    window.addEventListener("pointerup",   pageViewRef.onPointerUp);

    let roTimer: ReturnType<typeof setTimeout> | null = null;
    const ro = new ResizeObserver(entries => {
      const w = entries[0].contentRect.width;
      const h = entries[0].contentRect.height;
      if (roTimer) clearTimeout(roTimer);
      roTimer = setTimeout(() => { readerState.containerWidth = w; readerState.containerHeight = h; roTimer = null; }, 50);
    });
    if (containerEl) ro.observe(containerEl);
    containerEl?.addEventListener("scroll", onScrollSettle, { passive: true });
    const offQuit = beforeQuit(flushProgress);

    return () => {
      historyState.closeSession();
      abortCtrl.current?.abort();
      appendCtrl?.abort();
      if (hideTimer) clearTimeout(hideTimer);
      if (roTimer) clearTimeout(roTimer);
      tapZonePreview.dispose();
      stopVerticalScroll();
      if (settleTimer) clearTimeout(settleTimer);
      containerEl?.removeEventListener("scroll", onScrollSettle);
      flushProgress();
      offQuit();
      window.removeEventListener("keydown", onReaderKeyDown);
      window.removeEventListener("keyup", readerKeys.onKeyUp);
      window.removeEventListener("blur", readerKeys.onBlur);
      window.removeEventListener("mousemove", pageViewRef.onInspectMouseMove);
      window.removeEventListener("mouseup",  pageViewRef.onInspectMouseUp);
      window.removeEventListener("pointermove", pageViewRef.onPointerMove);
      window.removeEventListener("pointerup",   pageViewRef.onPointerUp);
      ro.disconnect();
      teardownReader();
    };
  });
</script>

<div
  class="root"
  class:containerized
  class:ui-unzoom={!containerized}
  class:bar-left={barPosition === "left"}
  data-reader-bg={settingsState.settings.readerBackground ?? "theme"}
  class:bar-right={barPosition === "right"}
  class:pinch-active={pinchZoomEnabled}
  role="presentation"
  onmousemove={(e) => {
    if (!tapToToggleBar) {
      const rect = (e.currentTarget as HTMLElement).getBoundingClientRect();
      const x = e.clientX - rect.left;
      const y = e.clientY - rect.top;
      const w = rect.width;
      const h = rect.height;
      if (barPosition === "top" && (y < 60 || h - y < 60)) showUi();
      if (barPosition === "left" && x < 60) showUi();
      if (barPosition === "right" && w - x < 60) showUi();
    }
  }}
>
  <ReaderControls
    {displayChapter} {adjacent} {visibleChunkLastPage}
    {zoom} {zoomPct} {zoomMin} {rtl}
    {isBookmarked}
    uiVisible={readerState.uiVisible}
    {barPosition}
    progressBar={isVerticalBar ? progressBarSnippet : undefined}
    onSetZoom={setReaderZoom}
    onMaybeMarkRead={maybeMarkCurrentRead}
    onToggleBookmark={() => toggleBookmark(displayChapter, readerState.pageNumber, currentGroup)}
    onClampZoom={(z) => clampZoom(z, zoomMin)}
    onApplySettings={applySettings}
    onSettingsOpen={() => { app.setSettingsOpen(true); }}
    onOpenPreview={() => { if (readerState.activeManga) seriesState.previewManga = readerState.activeManga; }}
    onJumpToPage={(p) => primedJump(p)}
    {perMangaEnabled}
  />

  {#if readerState.presetOpen}
    <ReaderPresetPanel
      {fit} {style} {rawStyle} {transition} {rtl} {zoom} {zoomPct}
      tapZoneLayout={effectiveReaderSettings.tapZoneLayout ?? "default"}
      {perMangaEnabled}
      {barPosition}
      onTogglePerManga={handleTogglePerManga}
      onApplySettings={applySettings}
      onSavePreset={handleSavePreset}
      onApplyPreset={handleApplyPreset}
      onUpdatePreset={(id, patch) => readerState.updateReaderPreset(id, patch)}
      onDeletePreset={(id) => readerState.deleteReaderPreset(id)}
      onTapZonesHover={(source, inside) => tapZonePreview.setHovered(source, inside)}
      onSetZoom={setReaderZoom}
      onClampZoom={(z) => clampZoom(z, zoomMin)}
    />
  {/if}

  <ReaderOverlay
    {showResumeBanner}
    resumePage={readerState.resumePage}
    resumeFading={readerState.resumeFading}
    {barPosition}
    onDismissResume={() => { readerState.resumeVisible = false; readerState.resumeFading = false; }}
  />

  <PageView
    bind:this={pageViewRef}
    onPageMenu={(x, y, page) => { pageMenu = { x, y, page }; }}
    {style} {imgCls} {effectiveWidth} {effectiveHeight} fitMode={fit} {zoom}
    pageGap={effectiveReaderSettings.pageGap ?? true}
    offsetDoubleSpreads={effectiveReaderSettings.offsetDoubleSpreads ?? false}
    loading={readerState.loading}
    error={readerState.error}
    onRetry={retryChapter}
    pageReady={readerState.pageReady}
    pageGroups={readerState.pageGroups}
    {currentGroup}
    turning={readerState.turning}
    turnDir={readerState.turnDir}
    {transition}
    {rtl}
    {tapToToggleBar}
    {pinchZoomEnabled}
    {useBlob}
    {barPosition}
    onGetZoom={() => zoom}
    onSetZoom={setReaderZoom}
    resolveUrl={resolveReaderUrl}
    onTap={handleTap}
    onWheel={handleWheel}
    onToggleUi={toggleUiVisibility}
    onSwipe={handleSwipe}
    {bindContainer}
    onPageChange={(p) => { readerState.pageNumber = p; }}
    onChapterChange={(id) => { visibleChapterId = id; }}
    onCenterIdxChange={(idx) => { pageViewRef?.notifyScrollCenter(idx); }}
    onMarkRead={(id) => { if (settingsState.settings.autoMarkRead ?? true) markChapterRead(id, markedRead) }}
    onCrossBoundary={crossBoundary}
    onAppend={() => {
      if (appendCtrl) return;
      const chunks    = pageViewRef?.getStripChunks() ?? [];
      if (!chunks.length) return;
      const lastChunk = chunks[chunks.length - 1];
      const list      = readerState.activeChapterList;
      const lastIdx   = list.findIndex(c => c.id === lastChunk.chapterId);
      if (lastIdx < 0 || lastIdx >= list.length - 1) return;
      const next = list[lastIdx + 1];
      if (!next || chunks.some(c => c.chapterId === next.id)) return;
      const ctrl = appendCtrl = new AbortController();
      getPagesForChapter(readerState.activeManga?.id ?? next.mangaId, next.id, useBlob, ctrl.signal)
        .then(urls => {
          if (ctrl.signal.aborted) return;
          urls.slice(0, 6).forEach(url => preloadImage(url, useBlob));
          return pageViewRef.appendStripChunk(next.id, next.name, urls);
        })
        .catch(e => { if (!ctrl.signal.aborted) console.error(e); })
        .finally(() => { if (appendCtrl === ctrl) appendCtrl = null; });
    }}
  />

  {#if style !== "longstrip"}
    <TapZonePreview layout={effectiveReaderSettings.tapZoneLayout ?? "default"} {rtl} visible={tapZonePreview.visible} />
  {/if}

  {#snippet progressBarSnippet()}
    <ReaderProgressBar
      {style}
      loading={readerState.loading}
      {rtl} {sliderPage} {sliderMax} {lastPage}
      pageGroups={readerState.pageGroups}
      {adjacent}
      uiVisible={readerState.uiVisible}
      {barPosition}
      onGoPrev={goPrev}
      onGoNext={goNext}
      onJumpToPage={jumpSlot}
    />
  {/snippet}

  {#if !isVerticalBar}
    <ReaderProgressBar
      {style}
      loading={readerState.loading}
      {rtl} {sliderPage} {sliderMax} {lastPage}
      pageGroups={readerState.pageGroups}
      {adjacent}
      uiVisible={readerState.uiVisible}
      {barPosition}
      onGoPrev={goPrev}
      onGoNext={goNext}
      onJumpToPage={jumpSlot}
    />
  {/if}

  {#if pageMenu}
    <ContextMenu x={pageMenu.x} y={pageMenu.y} items={pageMenuItems} onClose={() => { pageMenu = null; }} />
  {/if}
</div>

<style>
  /* Near-solid frost: see-through frost washes out text over white pages */
  .root { position: fixed; inset: 0; background: var(--bg-void); display: flex; flex-direction: column; z-index: var(--z-reader); transform: translateZ(0); will-change: transform; --frost-bg: color-mix(in srgb, var(--bg-surface) 94%, transparent); }
  .root.containerized { position: relative; inset: auto; flex: 1; height: 100%; z-index: 0; transform: none; will-change: auto; }

  .root :global(.viewer) { height: 100%; }

  .root.bar-left  :global(.viewer) { margin-left: 64px; }
  .root.bar-right :global(.viewer) { margin-right: 64px; }
  .root.bar-left  :global(.tap-zone-preview) { left: 64px; }
  .root.bar-right :global(.tap-zone-preview) { right: 64px; }

  .root.pinch-active :global(.viewer) { touch-action: none; }
</style>
