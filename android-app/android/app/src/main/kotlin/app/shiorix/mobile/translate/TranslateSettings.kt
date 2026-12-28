package app.shiorix.mobile.translate

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.shiorix.mobile.core.SecurePrefs

/** Where a page's text is translated. ML Kit runs on the phone; the other two need a network. */
enum class TranslateService(val label: String, val detail: String) {
    MLKIT("ML Kit", "On this phone. Works offline once the language models are downloaded"),
    AI("AI model", "On this phone, using a model you download in Settings. Works offline, slower than ML Kit"),
    GOOGLE_FREE("Google (no key)", "Google's web translator. No key or account needed. Needs internet; Google can block it without notice"),
    INDEX("Index-Translate", "Bilibili's translation model through its free public API. No account needed. Needs internet"),
    GOOGLE("Google", "Google Cloud Translation. Needs your API key and internet"),
    LINGVA("Lingva", "A Google Translate front end. Needs internet and a Lingva server"),
}

/** The language of the text on the page; it decides which OCR model reads it. */
enum class OcrScript(val label: String, val tag: String) {
    AUTO("Auto-detect", "auto"),
    JAPANESE("Japanese", "ja"),
    CHINESE("Chinese", "zh"),
    KOREAN("Korean", "ko"),
    LATIN("English & Latin", "en"),
}

/**
 * Translation settings. Service and on/off are changed from the reader panel; the rest is in Settings.
 * The Google key is kept in encrypted storage, the rest in ordinary preferences.
 */
object TranslatePrefs {
    private const val FILE = "shiorix_translate_prefs"
    private const val SECURE = "shiorix_translate_secure"
    const val DEFAULT_LINGVA = "https://lingva.ml"

    private var prefs: SharedPreferences? = null
    private var secure: SharedPreferences? = null
    private var loaded = false

    var enabled by mutableStateOf(false)
        private set
    var service by mutableStateOf(TranslateService.MLKIT)
        private set
    var script by mutableStateOf(OcrScript.AUTO)
        private set
    var target by mutableStateOf("en")
        private set
    var googleKey by mutableStateOf("")
        private set
    var lingvaUrl by mutableStateOf(DEFAULT_LINGVA)
        private set
    /** Which downloaded AI model to use when the service is AI. Loading it is done in the reader panel. */
    var aiModelId by mutableStateOf<String?>(null)
        private set

    /** Reads saved values once. Safe to call from any screen; later calls do nothing. */
    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val app = context.applicationContext
        val p = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        secure = SecurePrefs.open(app, SECURE)
        enabled = p.getBoolean("enabled", false)
        service = p.getString("service", null)?.let { name -> TranslateService.entries.firstOrNull { it.name == name } } ?: TranslateService.MLKIT
        // Earlier versions saved Japanese as the default. Switch those installs to Auto-detect once; a choice made after this stays.
        if (!p.getBoolean("autoDefault", false)) {
            script = OcrScript.AUTO
            p.edit().putString("script", OcrScript.AUTO.name).putBoolean("autoDefault", true).apply()
        } else {
            script = p.getString("script", null)?.let { name -> OcrScript.entries.firstOrNull { it.name == name } } ?: OcrScript.AUTO
        }
        target = p.getString("target", null) ?: "en"
        lingvaUrl = p.getString("lingva", null) ?: DEFAULT_LINGVA
        googleKey = secure?.getString("googleKey", null) ?: ""
        aiModelId = p.getString("aiModel", null)
    }

    fun changeEnabled(value: Boolean) { enabled = value; prefs?.edit()?.putBoolean("enabled", value)?.apply() }
    fun changeService(value: TranslateService) { service = value; prefs?.edit()?.putString("service", value.name)?.apply() }
    fun changeScript(value: OcrScript) { script = value; prefs?.edit()?.putString("script", value.name)?.apply() }
    fun changeTarget(value: String) { target = value; prefs?.edit()?.putString("target", value)?.apply() }
    fun changeGoogleKey(value: String) {
        googleKey = value.trim()
        secure?.edit()?.putString("googleKey", googleKey)?.apply()
    }
    fun changeAiModel(value: String?) { aiModelId = value; prefs?.edit()?.putString("aiModel", value)?.apply() }
    fun changeLingvaUrl(value: String) {
        lingvaUrl = value.trim().ifBlank { DEFAULT_LINGVA }
        prefs?.edit()?.putString("lingva", lingvaUrl)?.apply()
    }

    /** Everything that changes a translation's result, so cached pages are never shown for other settings. */
    fun signature(): String = "$service|${script.tag}|$target|${lingvaUrl.hashCode()}|${googleKey.hashCode()}|$aiModelId"
}
