package app.shiorix.mobile.ui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import android.speech.tts.Voice
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.shiorix.mobile.backend.BackendPageImage
import app.shiorix.mobile.translate.PageSpeaker
import app.shiorix.mobile.translate.PageTranslator
import app.shiorix.mobile.translate.ReadAloudPrefs
import app.shiorix.mobile.translate.OcrScript
import app.shiorix.mobile.translate.TranslatePrefs
import app.shiorix.mobile.ui.components.ShioriToast
import app.shiorix.mobile.ui.settings.ActionChip
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import app.shiorix.mobile.ui.theme.ShioriTheme
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The language to offer voices for before a page is read: the translation's when translation is on, else the
 * original text's. With auto-detect the page's own language is only known once it is read, so English is the default here.
 */
internal fun readAloudLocale(translated: Boolean): Locale = Locale.forLanguageTag(
    when {
        translated -> TranslatePrefs.target
        TranslatePrefs.script == OcrScript.AUTO -> "en"
        else -> TranslatePrefs.script.tag
    },
)

/**
 * Reads the page at [page] aloud while [reading] is on. When the page is done it moves to the next one,
 * or calls [onStop] at the end. [pageNow] reports the page the reader is on right now, so moving by hand restarts speech on the new page.
 * [hasNext] and [atEnd] say whether another page is loaded or the chapters are finished. [advance] scrolls or turns to the next page.
 */
@Composable
internal fun ReadAloudEffect(
    reading: Boolean,
    page: BackendPageImage?,
    speaker: PageSpeaker,
    pageNow: () -> String?,
    hasNext: () -> Boolean,
    atEnd: () -> Boolean,
    advance: () -> Unit,
    onStop: () -> Unit,
) {
    val context = LocalContext.current
    val key = page?.imageUrl
    LaunchedEffect(reading, key) {
        val current = page ?: return@LaunchedEffect
        if (!reading) return@LaunchedEffect
        TranslatePrefs.init(context)
        ReadAloudPrefs.init(context)
        val translated = TranslatePrefs.enabled
        val speech = try {
            PageTranslator.speechTexts(context, current, translated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onStop()
            ShioriToast.show("Couldn't read this page: ${e.message ?: "unknown error"}", long = true)
            return@LaunchedEffect
        }
        val locale = Locale.forLanguageTag(speech.languageTag)
        if (speech.texts.isNotEmpty() && !speaker.speak(speech.texts, locale)) {
            onStop()
            ShioriToast.show("No ${locale.getDisplayLanguage(Locale.ENGLISH)} voice. Install one in Android text-to-speech settings", long = true)
            return@LaunchedEffect
        }

        // The page is done. Go on, or stop at the end of the chapters.
        if (!hasNext()) {
            if (atEnd()) {
                onStop()
                return@LaunchedEffect
            }
            // The next chapter is still loading. Wait for it, and give up if it doesn't come.
            withTimeoutOrNull(15_000) { snapshotFlow { hasNext() || atEnd() }.first { it } }
            if (!hasNext()) {
                onStop()
                return@LaunchedEffect
            }
        }
        advance()
        // Moving changes the page, which cancels this run and starts speech on the new page.
        // If the move never happens, stop rather than wait forever.
        withTimeoutOrNull(3_000) { snapshotFlow { pageNow() }.first { it != key } } ?: onStop()
    }
}

private val ReadAloudSpeeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

/** Speed and voice for read aloud, shown in the reader panel. The voice list follows the language being read. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadAloudSettings() {
    val context = LocalContext.current
    ReadAloudPrefs.init(context)
    TranslatePrefs.init(context)
    val colors = ShioriTheme.colors
    val locale = readAloudLocale(TranslatePrefs.enabled)
    val languageName = locale.getDisplayLanguage(Locale.ENGLISH)
    val speaker = remember { PageSpeaker(context) }
    DisposableEffect(speaker) { onDispose { speaker.shutdown() } }
    val scope = rememberCoroutineScope()

    var voices by remember { mutableStateOf<List<Voice>?>(null) }
    LaunchedEffect(locale.language) {
        voices = null
        voices = speaker.voices(locale)
    }

    Column(Modifier.padding(horizontal = ShioriSpacing.Sp4).padding(bottom = ShioriSpacing.Sp4)) {
        ReadAloudChoices("Speed", ReadAloudSpeeds, ReadAloudPrefs.rate, { "${it}×" }) { ReadAloudPrefs.changeRate(it) }

        val list = voices
        when {
            list == null -> Text("Loading voices…", style = ShioriText.meta, color = colors.textFaint)
            list.isEmpty() -> Text(
                "No $languageName voice on this phone. Install one in Android text-to-speech settings.",
                style = ShioriText.meta,
                color = colors.textFaint,
            )
            else -> {
                val saved = ReadAloudPrefs.voiceFor(locale.language)
                val selected: Voice? = list.firstOrNull { it.name == saved }
                val options: List<Voice?> = listOf(null) + list
                ReadAloudDropdown(
                    "Voice ($languageName)",
                    options,
                    selected,
                    { v -> if (v == null) "Default" else "Voice ${list.indexOf(v) + 1}${if (v.isNetworkConnectionRequired) " · needs internet" else ""}" },
                ) { ReadAloudPrefs.changeVoice(locale.language, it?.name) }
                ActionChip("Preview voice") {
                    val sample = if (locale.language == "ja") "こんにちは。この声で読み上げます。" else "Hello. This is how this voice reads the page."
                    scope.launch { speaker.speak(listOf(sample), locale) }
                }
            }
        }
    }
}

/** A voice picker: one chip that shows the chosen voice, and a menu with the others. Keeps a long voice list off the panel. */
@Composable
private fun <T> ReadAloudDropdown(label: String, options: List<T>, selected: T?, text: (T) -> String, onPick: (T) -> Unit) {
    Text(label, style = ShioriText.meta, color = ShioriTheme.colors.textFaint, modifier = Modifier.padding(top = ShioriSpacing.Sp2))
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(top = ShioriSpacing.Sp2)) {
        ActionChip((selected?.let { text(it) } ?: "Choose a voice") + "  ▾") { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(text(option), style = ShioriText.sub) },
                    onClick = { onPick(option); open = false },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ReadAloudChoices(label: String, options: List<T>, selected: T?, text: (T) -> String, onPick: (T) -> Unit) {
    Text(label, style = ShioriText.meta, color = ShioriTheme.colors.textFaint, modifier = Modifier.padding(top = ShioriSpacing.Sp2))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
        verticalArrangement = Arrangement.spacedBy(ShioriSpacing.Sp2),
    ) {
        options.forEach { option ->
            ActionChip(text(option), accent = option == selected) { onPick(option) }
        }
    }
}
