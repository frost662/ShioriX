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

data class PageTranslation(val imageWidth: Int, val imageHeight: Int, val blocks: List<TranslatedBlock>)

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
        }
    }

    suspend fun read(bitmap: Bitmap, script: OcrScript): List<OcrLine> {
        val result: OcrText = recognizer(script).process(InputImage.fromBitmap(bitmap, 0)).await()
        return result.textBlocks.mapNotNull { block ->
            val box = block.boundingBox ?: return@mapNotNull null
            OcrLine(box, block.text.trim())
        }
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
    private val network: NetworkHelper by injectLazy()
    private val cache = LruCache<String, PageTranslation>(40)

    suspend fun translate(context: Context, page: BackendPageImage): PageTranslation {
        val key = page.imageUrl + "|" + TranslatePrefs.signature()
        cache.get(key)?.let { return it }

        val bitmap = loadBitmap(context, page)
        val script = TranslatePrefs.script
        val lines = withContext(Dispatchers.Default) { Ocr.read(bitmap, script) }
            .filter { line -> line.text.any { it.isLetterOrDigit() } }

        val translated = if (lines.isEmpty()) emptyList() else translator().translate(lines.map { it.text }, script.tag, TranslatePrefs.target)

        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val blocks = lines.zip(translated)
            .filter { (line, text) -> text.isNotBlank() && text != line.text }
            .map { (line, text) ->
                TranslatedBlock(line.box.left / w, line.box.top / h, line.box.right / w, line.box.bottom / h, line.text, text)
            }
        return PageTranslation(bitmap.width, bitmap.height, blocks).also { cache.put(key, it) }
    }

    private fun translator(): PageTextTranslator = when (TranslatePrefs.service) {
        TranslateService.MLKIT -> MlKitTranslator()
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
