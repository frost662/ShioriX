# Changelog

## 1.6.1

- Windows and Android: the read aloud voice is picked from a dropdown in the reader settings, not a long row of buttons. The chosen voice shows on the button; the list opens when it's tapped.

## 1.6.0

- Windows and Android: the reader panel is organised so the settings used most often are at the top. Windows: Layout (with auto scroll), Read aloud, Translate, Display, then Fit, Direction, Transition, Zoom, Image, bars, per-manga settings and presets at the bottom. Android: Reading mode, Auto scroll, Read aloud, Translation, Display, Page turning, then Vertical layout. No settings were removed or renamed.

## 1.5.18

- Android: read aloud moved from the top bar to the reader settings, under "Read aloud". The top bar has room for the auto scroll and natural scroll buttons.

## 1.5.17

- Android: auto scroll for the long strip (manhwa and webtoon mode). A top bar button starts and stops it, and S or Space does the same on a keyboard. Speed is set from 1 to 30 in the reader settings.
- Android: natural scroll, a separate top bar button for the long strip. While it is on, auto scroll slows down when a speech bubble is on screen. The bubbles are found with the same text reader used for translation.

## 1.5.16

- Android: fixed pages that keep failing with "BitmapFactory returned a null bitmap" even after Retry. A page copy that couldn't be shown was kept on disk and read back on each retry. A failed copy is now removed, and page data Android can't decode is not cached. The error now says the size, type and first bytes of the data, so an unsupported format can be identified.

## 1.5.15

- Android: fixed pages that randomly fail with "BitmapFactory returned a null bitmap", where Retry didn't help. A server error or non-image response was saved to the page cache and read back on every retry. Responses that aren't successful or aren't an image are no longer cached, and a bad copy saved by an earlier version is dropped and fetched again.

## 1.5.14

- Android: fixed many extensions failing to install with "Failed to download". Repositories that publish their index as index.pb list the APK as a path relative to the repository, which was requested as is. Relative APK and icon paths are now resolved beside the index.

## 1.5.13

- Windows and Android: fixed the reader running on through chapters (11, 12, 13 ...) without loading them. A repeated click or key, or a tap that reached the reader twice, could open the next chapter again before the first one loaded. A chapter move is now ignored while the last one is still loading, or within half a second of it.

## 1.5.12

- Android: fixed Auto-detect not being used. Phones that had saved Japanese as the text language are switched to Auto-detect once. The text language choice (Auto-detect, Japanese, Chinese, Korean, English & Latin) is now also in the reader panel, under Translation, and shows even when translation is off.
- Android: read aloud speaks in the language the page was found to be in, and the voice list follows it.

## 1.5.11

- Android: the text language on the page defaults to Auto-detect. Each page is recognised as Korean, Japanese or English & Latin, and translated and read aloud in the language it was found to be. Japanese, Chinese, Korean and English can still be chosen by hand in Settings, Translation.
- Windows: read aloud is English only when translation is off. The "Text on the page is" choice in the reader panel is removed; with translation on, the page language still comes from Settings, Translation.

## 1.5.10

- Windows: Read aloud has an On/Off switch in the reader panel, and a choice of the text language on the page (Japanese, Chinese, Korean, English). The speech uses the voice for that language, so English pages use an English voice.

## 1.5.9

- Windows: read aloud. The reader's speaker button reads the bubbles of the page in view with the system voices, then moves on. In long strip it follows the image in the middle of the screen across chapters. The reader panel has voice choices for each language (with preview) and a speed setting from 0.75× to 2×.
- Android: fixed the 1.5.8 build, which failed to compile.
- Android and Windows: OCR noise (symbols, a character repeated, unreadable fragments) is no longer translated or read aloud.

## 1.5.8

- Android: Read aloud works in the long strip too. It follows the image in the middle of the screen, across chapters, and scrolls to the next image.
- Android: Read aloud has a voice picker for each language (the phone's voices, with a preview), and a speed setting from 0.75× to 2×. Both are in the reader panel under Read aloud.

## 1.5.7

- Android: Read aloud in the reader. The play button in the top bar reads the bubbles of the current page with the phone's text-to-speech voice, then turns to the next page. It reads the translation when translation is on, and the original text otherwise. Moving pages by hand restarts it on the new page.

## 1.5.6

- Android: Zhiyi IME Translator 0.5B added for AI translation (9 languages, Apache-2.0), with two builds: Q4_K_M and Q4_K_M-pos.
- Android: AI translation reuses the part of the prompt that repeats between text boxes (the system prompt and chat template), so each box only processes its own text. Models that can't drop part of their cache start from empty, as before.

## 1.5.5

- Android: PLaMo 3 Translate 0.8B added for AI translation (52 languages, PLaMo Community License), in four sizes from 410 MB to 573 MB.
- Android: CAT-Translate 0.8B (Japanese to English, Q4_K_M, 528 MB) added as its own entry, separate from CAT-Translate 1.4B.
- Android: LFM2 350M ENJP-MT added for English and Japanese translation (LFM 1.0 license), in seven sizes from 219 MB to 1.42 GB.
- Android: Storage has an "AI translation models" category. Clear removes the downloaded models and partial downloads, and unloads the running model first.

## 1.5.2

- Android: two more models for AI translation. Index-Translate 2B (150 languages, Apache-2.0) and HyperCLOVAX SEED 1.5B (Korean and English, HyperCLOVAX SEED license), each in the same range of sizes as CAT-Translate.

## 1.5.1

- Android: AI models are grouped. Each model has a drop-down of its sizes, and downloaded models are listed at the top of Settings, Translation.
- Android: the reader panel's Translation section shows what is running now: the service, and for AI the model and whether it is loaded.
- Android: the service choices wrap onto new lines instead of running off the edge.

## 1.5.0

- Android: AI translation on this phone, using llama.cpp. Download CAT-Translate 1.4B (Japanese to English, MIT license) in several sizes from Settings, Translation. Load one from the reader panel and unload it when you're done. The model runs offline, but it is slower than ML Kit.
- Android: Index-Translate and HyperCLOVAX models are not in this version yet. Their download links are needed first.
- Windows: the translate button and settings are unchanged from 1.4.4.

## 1.4.4

- Windows: scrolling the reader settings panel no longer reloads the pages. A page resolver was being recreated on every reader update.
- Windows: a translate icon in the reader's top bar opens the translation settings: on or off, the service, the reading and target languages, and the key or Lingva address. The layout is redone.

## 1.4.3

- Windows: Mozilla's Bergamot is available as a translation service. It translates on this PC without internet. Each language is downloaded once from Mozilla's model registry and checked against its SHA-256 before use.
- Android: Bergamot is not in this version yet. It needs a native build, which is coming next.

## 1.4.2

- Windows: translation no longer fails with "Failed to fetch". The page is now read through the app's own image loader, which also fixes the Google and Lingva errors.
- Android and Windows: new Google (no key) service, which uses Google's web translator and needs no key or account.
- Android and Windows: new Index-Translate service, Bilibili's translation model through its free public API. No account needed.
- Google (key) and Lingva are still there.

## 1.4.1

- Android: translated text in vertical Japanese bubbles is now drawn horizontally. Columns that belong to one bubble are joined and read in the right order, so the translation no longer wraps one letter per line.
- Windows: translate the text on manga pages. The page text is read with Windows text recognition, then translated with Google (your API key) or Lingva. The translated copy of each page is shown in place of the original.
- Windows reader panel, Translation: turn it on or off and pick the service. Settings, Reader, Translate text: the reading language, the language to translate into, the service, the Google key and the Lingva address.
- Windows: the Japanese OCR language must be installed in Windows language settings for Japanese pages. Offline translation (ML Kit) is Android only.

## 1.4.0

- Android: translate the text on manga and manhwa pages. The text is read on the phone, then written over the page in the language you choose.
- Reading languages: Japanese, Chinese, Korean, and English or Latin letters.
- Services: ML Kit (on this phone, works offline after a one-time model download per language), Google Cloud Translation (your API key), or Lingva (a free Google front end, with a server address you can change).
- Reader panel, Translation: turn it on or off and pick the service. Settings, Translation: the reading language, the language to translate into, the Google key, the Lingva address, and the ML Kit downloads.

## 1.3.0

- Android: the source list in Discover's Browse button shows each source's icon beside its name. Icons come from the repository the extension was installed from.

## 1.2.16

- Android: a Browse button in the Discover header opens a list of your enabled sources; tap one to browse it. The Browse option inside an extension's page still works.
- Android and Windows: a Choose button opens a tag window with a search box. Tick several tags and apply them together. Clear, or apply with none ticked, to show all titles again.

## 1.2.15

- Android: open an installed extension and tap Browse to search inside its source, with popular titles and the source's genre tags.
- Windows: the source panel has a Tags row from the source's own genre filters. Tags narrow the search; with no text typed, they show matching titles.

## 1.2.14

- Android: swipe sideways across the library to move between folders. The selected folder scrolls into view in the tab row.
- Android: the All tab is hidden by default. Turn it on in Settings, Library, "Show All tab". The library opens on your first folder when All is off.
- Android: pinch to zoom in the vertical manhwa and webtoon reader, with double tap to zoom in or reset. Pinch zoom in page mode was already there.

## 1.2.13

- Windows: the library opens on the tab you choose. Right-click any tab, or use the star in Settings, Folders. Each section (manga, anime, novels) keeps its own.
- Windows: a hidden Saved tab no longer leaves every saved title on screen; the library opens on the first visible tab.
- Windows: folders you haven't placed are listed before Downloaded.
- Windows: the home screen counts only chapters and episodes opened in the app, not everything marked as read.

## 1.2.12

- Windows: zoomed pages stay centred, and pages larger than the window scroll from the top (drag or mouse wheel).
- Windows: Fit width, height, screen and 1:1 now each size the page as named, in single and double page.
- Windows: layouts are now Auto, Single, Double and Long strip. Auto opens manga one page at a time and manhwa, manhua and webtoons as a long strip.

## 1.2.11

- Android: the reader panel now has vertical layout options (page gap, side margins), tap-zone controls, page turn animation, volume key page turning, background and page colors, rotation lock, brightness, keep screen on and an always-visible page number.
- Windows: the in-reader settings button is now labelled, and its panel adds background and page colors, toolbar position, tap to show toolbar, containerized view, auto-mark read and page preloading.

## 1.2.10

- Android: fixed synced manga failing to open with "lateinit property title has not been initialized".

## 1.2.9

- Windows: Settings > Storage can now remove covers of titles that are not in your library, or clear the whole cover cache.

## 1.2.8

- Android: fixed newer extensions failing with "No static method", which left their titles unloaded.
- Android: the Sync page lists loading problems for each extension.

## 1.2.7

- Android: fixed synced manga staying at "still loading" when a source gives no title in its details.
- Android: the Sync page shows why a title could not be loaded.

## 1.2.6

- Android: fixed Mihon backup import adding 0 titles.
- Android: fixed synced titles not appearing in the library.
- Android: the import message now says how many titles were skipped and why.

## 1.2.5

- Fixed: checking for updates no longer fails with "HTTP 403" when GitHub's request limit is reached.

## 1.2.4

- Manga, novel and anime folders now stay in their own section.
- New option under Settings > Library to keep folders separate and choose each folder's section.

## 1.2.3

- Ten new vibrant themes: Neon, Sunset, Aurora, Sapphire, Grape, Emerald, Ruby, Bubblegum, Citrus and Sky.
- Downloaded update files are now deleted after the update is installed.

## 1.2.2

- Fixed: the update notice now shows the new version number.

## 1.2.1

- New logo without the background.
- Five new themes: Ocean, Forest, Crimson, Violet and Lavender.
- First published release, with in-app updates on Windows and Android.
