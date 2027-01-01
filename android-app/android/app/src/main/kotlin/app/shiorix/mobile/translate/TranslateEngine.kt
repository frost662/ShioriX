package app.shiorix.mobile.translate

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import app.shiorix.mobile.ai.AiEngine
import app.shiorix.mobile.backend.BackendPageImage
import app.shiorix.mobile.ui.reader.ReaderImages
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import uy.kohesive.injekt.injectLazy
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.google.mlkit.vision.text.Text as OcrText

/** One piece of text found on a page, with its box as fractions (0 to 1) of the page size. */
data class TranslatedBlock(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val original: String, val translated: String,
)

/** [speech] has one line per bubble in reading order: the translation, or the original where there is none. */
data class PageTranslation(val imageWidth: Int, val imageHeight: Int, val blocks: List<TranslatedBlock>, val speech: List<String> = emptyList())

/** The text found on a page before translation: its size, the grouped bubbles, and each bubble's text in reading order. */
private class PageReading(val width: Int, val height: Int, val clusters: List<List<OcrLine>>, val texts: List<String>, val script: OcrScript)

/** The text to read aloud and the language tag it is in, for choosing the voice. */
class SpeechPage(val languageTag: String, val texts: List<String>)

private class OcrLine(val box: Rect, val text: String)

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { if (cont.isActive) cont.resume(it) }
    addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
}

/** On-device text recognition, one recognizer per script, created the first time it is needed. */
private object Ocr {
    private val recognizers = HashMap<OcrScript, TextRecognizer>()

    @Synchronized
    private fun recognizer(script: OcrScript): TextRecognizer = recognizers.getOrPut(script) {
        when (script) {
            OcrScript.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
            OcrScript.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            OcrScript.KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
            OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            OcrScript.AUTO -> error("Auto-detect is resolved before recognition")
        }
    }

    private suspend fun read(bitmap: Bitmap, script: OcrScript): List<OcrLine> {
        val result: OcrText = recognizer(script).process(InputImage.fromBitmap(bitmap, 0)).await()
        return result.textBlocks.mapNotNull { block ->
            val box = block.boundingBox ?: return@mapNotNull null
            OcrLine(box, block.text.trim())
        }
    }

    /**
     * Reads a page in [script], or, for [OcrScript.AUTO], works out its language first. The Japanese reader
     * also reads Latin letters, so it is tried first: Hangul means Korean, kana or Han means Japanese,
     * and a page with neither is read as English & Latin. Han-only text is read as Japanese; pick Chinese by hand for it.
     */
    suspend fun readPage(bitmap: Bitmap, script: OcrScript): Pair<OcrScript, List<OcrLine>> {
        if (script != OcrScript.AUTO) return script to read(bitmap, script)
        val japanese = read(bitmap, OcrScript.JAPANESE)
        val text = japanese.joinToString("") { it.text }
        val hangul = text.count { it in '\uAC00'..'\uD7AF' || it in '\u1100'..'\u11FF' }
        if (hangul >= 3) return OcrScript.KOREAN to read(bitmap, OcrScript.KOREAN)
        val kanaOrHan = text.count { it in '\u3040'..'\u30FF' || it in '\u4E00'..'\u9FFF' }
        if (kanaOrHan > 0) return OcrScript.JAPANESE to japanese
        return OcrScript.LATIN to read(bitmap, OcrScript.LATIN)
    }
}

private interface PageTextTranslator {
    /** Returns one translation per input, in the same order. */
    suspend fun translate(texts: List<String>, source: String, target: String): List<String>
}

private class MlKitTranslator : PageTextTranslator {
    private val translators = HashMap<String, Translator>()

    override suspend fun translate(texts: List<String>, source: String, target: String): List<String> {
        val from = TranslateLanguage.fromLanguageTag(source) ?: throw IOException("ML Kit can't translate from ${MlKitModels.name(source)}")
        val to = TranslateLanguage.fromLanguageTag(target) ?: throw IOException("ML Kit can't translate into ${MlKitModels.name(target)}")
        val translator = synchronized(translators) {
            translators.getOrPut("$from>$to") {
                Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build())
            }
        }
        // Downloads the two language models the first time; a no-op once they're on the phone.
        translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
        return texts.map { translator.translate(it).await() }
    }
}

private class GoogleTranslator(private val client: OkHttpClient, private val key: String) : PageTextTranslator {
    override suspend fun translate(texts: List<String>, source: String, target: String): List<String> = withContext(Dispatchers.IO) {
        if (key.isBlank()) throw IOException("Add a Google Cloud Translation key in Settings, Translation")
        val body = JSONObject()
            .put("q", JSONArray(texts))
            .put("source", source)
            .put("target", target)
            .put("format", "text")
            .toString()
        val request = Request.Builder()
            .url("https://translation.googleapis.com/language/translate/v2")
            .header("X-goog-api-key", key)
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body.string()
            if (!response.isSuccessful) {
                val message = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault(text.take(120))
                throw IOException("Google said ${response.code}: $message")
            }
            val translations = JSONObject(text).getJSONObject("data").getJSONArray("translations")
            List(translations.length()) { translations.getJSONObject(it).getString("translatedText") }
        }
    }
}

/** Google's web translator. No key or account; Google can change or block it without notice. */
/**
 * Runs the AI model that is loaded in the reader panel. Texts are translated one at a time to keep memory low.
 * A text the model gives nothing for is left as it was, so no overlay is drawn over it.
 */
private class AiTranslator : PageTextTranslator {
    override suspend fun translate(texts: List<String>, source: String, target: String): List<String> {
        if (AiEngine.loadedId == null) throw IOException("Load an AI model in the reader panel first")
        val system = "You translate ${languageName(source)} text into ${languageName(target)}. Reply with only the translation."
        return texts.map { text ->
            val maxTokens = (text.length * 3).coerceIn(32, 512)
            AiEngine.generate(system, text, maxTokens).ifBlank { text }
        }
    }

    private fun languageName(code: String): String = when (code.lowercase()) {
        "ja" -> "Japanese"
        "zh", "zh-cn" -> "Chinese"
        "ko" -> "Korean"
        "en" -> "English"
        "es" -> "Spanish"
        "fr" -> "French"
        "de" -> "German"
        "pt" -> "Portuguese"
        "ru" -> "Russian"
        "vi" -> "Vietnamese"
        "id" -> "Indonesian"
        else -> code
    }
}

private class GoogleFreeTranslator(private val client: OkHttpClient) : PageTextTranslator {
    override suspend fun translate(texts: List<String>, source: String, target: String): List<String> = coroutineScope {
        val slots = Semaphore(3)
        texts.map { text ->
            async(Dispatchers.IO) {
                slots.withPermit {
                    val url = "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
                        .addQueryParameter("client", "gtx")
                        .addQueryParameter("sl", source)
                        .addQueryParameter("tl", target)
                        .addQueryParameter("dt", "t")
                        .addQueryParameter("q", text)
                        .build()
                    client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                        val body = response.body.string()
                        if (!response.isSuccessful) throw IOException("Google said ${response.code}")
                        val parts = JSONArray(body).getJSONArray(0)
                        buildString { for (i in 0 until parts.length()) append(parts.getJSONArray(i).optString(0)) }
                    }
                }
            }
        }.awaitAll()
    }
}

/** Bilibili's Index-Translate through its free public API (OpenAI-compatible chat format). No account needed. */
private class IndexTranslator(private val client: OkHttpClient) : PageTextTranslator {
    override suspend fun translate(texts: List<String>, source: String, target: String): List<String> = coroutineScope {
        val slots = Semaphore(2)
        texts.map { text ->
            async(Dispatchers.IO) {
                slots.withPermit {
                    val message = JSONObject()
                        .put("role", "user")
                        .put("content", "Translate the following text from $source to $target. Reply with only the translation.\n\n$text")
                    val body = JSONObject()
                        .put("model", "Index-Translate-35B-A3B")
                        .put("temperature", 0)
                        .put("messages", JSONArray().put(message))
                        .toString()
                    val request = Request.Builder()
                        .url("https://index-translate.bilibili.com/v1/chat/completions")
                        .header("Authorization", "Bearer shiorix")
                        .post(body.toRequestBody("application/json".toMediaType()))
                        .build()
                    client.newCall(request).execute().use { response ->
                        val raw = response.body.string()
                        if (!response.isSuccessful) throw IOException("Index-Translate said ${response.code}")
                        JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
                    }
                }
            }
        }.awaitAll()
    }
}

private class LingvaTranslator(private val client: OkHttpClient, private val base: String) : PageTextTranslator {
    override suspend fun translate(texts: List<String>, source: String, target: String): List<String> = coroutineScope {
        val root = base.toHttpUrlOrNull() ?: throw IOException("The Lingva address in Settings isn't a web address")
        // A few at a time: a public Lingva server is shared, so don't hammer it.
        val slots = Semaphore(3)
        texts.map { text ->
            async(Dispatchers.IO) {
                slots.withPermit {
                    val url = root.newBuilder()
                        .addPathSegments("api/v1")
                        .addPathSegment(source)
                        .addPathSegment(target)
                        .addPathSegment(text)
                        .build()
                    client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                        val body = response.body.string()
                        if (!response.isSuccessful) throw IOException("Lingva said ${response.code}")
                        JSONObject(body).getString("translation")
                    }
                }
            }
        }.awaitAll()
    }
}

/**
 * Groups OCR boxes that sit close together, so a bubble's columns or lines end up in one cluster.
 * A box joins another when the other is within about one character height of it.
 */
private fun clusterLines(lines: List<OcrLine>): List<List<OcrLine>> {
    val parent = IntArray(lines.size) { it }
    fun find(i: Int): Int {
        var x = i
        while (parent[x] != x) {
            parent[x] = parent[parent[x]]
            x = parent[x]
        }
        return x
    }
    for (i in lines.indices) {
        for (j in i + 1 until lines.size) {
            val a = lines[i].box
            val b = lines[j].box
            val reach = (minOf(a.width(), a.height()) + minOf(b.width(), b.height())) / 2f
            val grown = Rect(a.left - reach.toInt(), a.top - reach.toInt(), a.right + reach.toInt(), a.bottom + reach.toInt())
            if (Rect.intersects(grown, b)) parent[find(i)] = find(j)
        }
    }
    return lines.indices.groupBy { find(it) }.values.map { indices -> indices.map { lines[it] } }
}

/** Vertical text reads right to left, column by column; horizontal text reads top to bottom. */
private fun readingOrder(cluster: List<OcrLine>): String {
    val vertical = cluster.count { it.box.height() > it.box.width() } * 2 > cluster.size
    val ordered = if (vertical) {
        cluster.sortedWith(compareByDescending<OcrLine> { it.box.centerX() }.thenBy { it.box.top })
    } else {
        cluster.sortedWith(compareBy<OcrLine> { it.box.top }.thenBy { it.box.left })
    }
    return ordered.joinToString(" ") { it.text }
}

/**
 * Tells real text from OCR noise. Drops text that is mostly symbols or digits, one character repeated, or Latin
 * letters with no word that has a vowel. It is deliberately loose: a real bubble is only dropped when it clearly isn't text.
 */
internal fun looksLikeText(text: String): Boolean {
    val chars = text.filterNot { it.isWhitespace() }
    if (chars.length < 2) return false
    if (chars.count { it.isLetter() } < chars.length * 0.6) return false
    val mostCommon = chars.groupingBy { it }.eachCount().values.maxOrNull() ?: 0
    if (chars.length >= 4 && mostCommon >= chars.length * 0.75) return false
    if (chars.all { it.code < 0x250 }) {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val hasWord = words.any { w -> w.count { it.isLetter() } >= 2 && w.any { it.lowercaseChar() in "aeiouy" } }
        if (!hasWord) return false
    }
    return true
}

/**
 * The area a translation is drawn in. Tall, narrow columns are widened so the translation
 * can run horizontally, word by word, instead of one letter per line.
 */
private fun bubbleBox(cluster: List<OcrLine>, pageW: Int): Rect {
    val union = Rect(cluster[0].box)
    cluster.forEach { union.union(it.box) }
    if (union.height() <= 1.6f * union.width()) return union
    val wanted = minOf(pageW, maxOf(union.width() * 2, minOf(union.height() * 0.8f, pageW * 0.6f).toInt()))
    val left = (union.centerX() - wanted / 2).coerceIn(0, pageW - wanted)
    return Rect(left, union.top, left + wanted, union.bottom)
}

/** Language models for ML Kit's offline translation. Each one is downloaded once and kept on the phone. */
object MlKitModels {
    fun all(): List<String> = TranslateLanguage.getAllLanguages().sortedBy { name(it) }

    fun name(tag: String): String = Locale.forLanguageTag(tag).getDisplayName(Locale.ENGLISH).ifBlank { tag }

    suspend fun isDownloaded(tag: String): Boolean {
        val code = TranslateLanguage.fromLanguageTag(tag) ?: return false
        return RemoteModelManager.getInstance().isModelDownloaded(TranslateRemoteModel.Builder(code).build()).await()
    }

    suspend fun download(tag: String) {
        val code = TranslateLanguage.fromLanguageTag(tag) ?: throw IOException("ML Kit has no model for ${name(tag)}")
        RemoteModelManager.getInstance().download(TranslateRemoteModel.Builder(code).build(), DownloadConditions.Builder().build()).await()
    }
}

/** Reads and translates a page, caching the last few results so turning back to a page is instant. */
object PageTranslator {
    /** Where the speech bubbles sit on a page, as (top, bottom) fractions of its height. Used by natural scrolling. */
    suspend fun textRegions(context: Context, page: BackendPageImage): List<Pair<Float, Float>> {
        val reading = read(context, page)
        if (reading.height <= 0) return emptyList()
        return reading.clusters.mapNotNull { lines ->
            if (lines.isEmpty()) return@mapNotNull null
            val top = lines.minOf { it.box.top }.toFloat() / reading.height
            val bottom = lines.maxOf { it.box.bottom }.toFloat() / reading.height
            top to bottom
        }
    }

    private val network: NetworkHelper by injectLazy()
    private val cache = LruCache<String, PageTranslation>(40)
    private val readings = LruCache<String, PageReading>(40)

    /** The text to read aloud, one entry per bubble in reading order: the translation when translation is on, else the original. */
    suspend fun speechTexts(context: Context, page: BackendPageImage, translated: Boolean): SpeechPage =
        if (translated) {
            val speech = translate(context, page)
            SpeechPage(TranslatePrefs.target, speech.speech.filter { it.isNotBlank() })
        } else {
            val reading = read(context, page)
            SpeechPage(reading.script.tag, reading.texts.filter { it.isNotBlank() })
        }

    /** Finds the text on a page and groups it into bubbles. Cached, so reading aloud and translating share the work. */
    private suspend fun read(context: Context, page: BackendPageImage): PageReading {
        val key = page.imageUrl + "|" + TranslatePrefs.script.tag
        readings.get(key)?.let { return it }

        val bitmap = loadBitmap(context, page)
        val (script, found) = withContext(Dispatchers.Default) { Ocr.readPage(bitmap, TranslatePrefs.script) }
        val lines = found.filter { line -> line.text.any { it.isLetterOrDigit() } }

        // One speech bubble is often several OCR boxes (one per vertical column). Translate the bubble as one sentence.
        // OCR noise (symbols, one character repeated, unreadable fragments) is dropped, so it's neither translated nor read aloud.
        val clusters = clusterLines(lines).filter { looksLikeText(readingOrder(it)) }
        val texts = clusters.map { readingOrder(it) }
        return PageReading(bitmap.width, bitmap.height, clusters, texts, script).also { readings.put(key, it) }
    }

    suspend fun translate(context: Context, page: BackendPageImage): PageTranslation {
        val key = page.imageUrl + "|" + TranslatePrefs.signature()
        cache.get(key)?.let { return it }

        val reading = read(context, page)
        val clusters = reading.clusters
        val texts = reading.texts
        val translated = if (texts.isEmpty()) emptyList() else translator().translate(texts, reading.script.tag, TranslatePrefs.target)

        val w = reading.width.toFloat()
        val h = reading.height.toFloat()
        val blocks = clusters.indices.mapNotNull { i ->
            val text = translated.getOrNull(i) ?: return@mapNotNull null
            if (text.isBlank() || text == texts[i]) return@mapNotNull null
            val box = bubbleBox(clusters[i], reading.width)
            TranslatedBlock(box.left / w, box.top / h, box.right / w, box.bottom / h, texts[i], text)
        }
        val speech = texts.indices.map { i -> translated.getOrNull(i)?.takeIf { it.isNotBlank() } ?: texts[i] }
        return PageTranslation(reading.width, reading.height, blocks, speech).also { cache.put(key, it) }
    }

    private fun translator(): PageTextTranslator = when (TranslatePrefs.service) {
        TranslateService.MLKIT -> MlKitTranslator()
        TranslateService.AI -> AiTranslator()
        TranslateService.GOOGLE_FREE -> GoogleFreeTranslator(network.appClient)
        TranslateService.INDEX -> IndexTranslator(network.appClient)
        TranslateService.GOOGLE -> GoogleTranslator(network.appClient, TranslatePrefs.googleKey)
        TranslateService.LINGVA -> LingvaTranslator(network.appClient, TranslatePrefs.lingvaUrl)
    }

    /** Decodes the page to a software bitmap, which ML Kit needs. Coil's own cache makes this quick after the page has shown. */
    private suspend fun loadBitmap(context: Context, page: BackendPageImage): Bitmap {
        val request = ImageRequest.Builder(context).data(page).allowHardware(false).build()
        val result = ReaderImages.loader(context).execute(request)
        val drawable = (result as? SuccessResult)?.drawable ?: throw IOException("Page ${page.index + 1} didn't load, so it can't be read")
        return drawable.toBitmap()
    }
}
