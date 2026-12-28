package app.shiorix.mobile.translate

import android.content.Context
import android.content.SharedPreferences
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import java.util.Locale
import java.util.UUID

/**
 * Reads page text aloud with the phone's own text-to-speech engine, one bubble after another.
 * [speak] returns once everything has been said. Cancelling it stops the voice straight away, which is how the reader stops or moves on.
 */
class PageSpeaker(context: Context) {
    private val appContext = context.applicationContext
    private var engine: TextToSpeech? = null
    private var pending: CompletableDeferred<Unit>? = null

    /** The voices this phone has for [locale]'s language, in a stable order. Empty if the engine isn't available. */
    suspend fun voices(locale: Locale): List<Voice> {
        val tts = ready() ?: return emptyList()
        return tts.voices.orEmpty()
            .filter { it.locale.language == locale.language }
            .sortedBy { it.name }
    }

    /** Returns false when the phone has no voice for [locale], so the caller can tell the reader. */
    suspend fun speak(texts: List<String>, locale: Locale): Boolean {
        val tts = ready() ?: return false
        val language = tts.setLanguage(locale)
        if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) return false
        // A voice the reader picked for this language overrides the engine's default for it.
        ReadAloudPrefs.voiceFor(locale.language)?.let { name ->
            tts.voices.orEmpty().firstOrNull { it.name == name }?.let { tts.voice = it }
        }
        tts.setSpeechRate(ReadAloudPrefs.rate)
        try {
            for (text in texts) {
                val done = CompletableDeferred<Unit>()
                pending = done
                val id = UUID.randomUUID().toString()
                if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.ERROR) done.complete(Unit)
                done.await()
            }
        } finally {
            pending = null
            tts.stop()
        }
        return true
    }

    fun shutdown() {
        pending?.complete(Unit)
        pending = null
        engine?.shutdown()
        engine = null
    }

    private suspend fun ready(): TextToSpeech? {
        engine?.let { return it }
        val started = CompletableDeferred<Boolean>()
        val tts = TextToSpeech(appContext) { status -> started.complete(status == TextToSpeech.SUCCESS) }
        if (!started.await()) {
            tts.shutdown()
            return null
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                pending?.complete(Unit)
            }

            override fun onError(utteranceId: String?) {
                pending?.complete(Unit)
            }
        })
        engine = tts
        return tts
    }
}

/** Read-aloud choices: the speed, and the voice picked for each language. Kept in ordinary preferences. */
object ReadAloudPrefs {
    private const val FILE = "shiorix_read_aloud"
    private const val VOICE_KEY = "voice."

    private var prefs: SharedPreferences? = null
    private var loaded = false

    /** Speech speed; 1 is the engine's normal rate. */
    var rate by mutableFloatStateOf(1f)
        private set
    private var voices by mutableStateOf<Map<String, String>>(emptyMap())

    /** Reads saved values once. Safe to call from any screen; later calls do nothing. */
    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        rate = p.getFloat("rate", 1f)
        voices = p.all
            .mapNotNull { (key, value) -> if (key.startsWith(VOICE_KEY) && value is String) key.removePrefix(VOICE_KEY) to value else null }
            .toMap()
    }

    /** The voice name picked for [language] (a two-letter code), or null for the engine's default. */
    fun voiceFor(language: String): String? = voices[language]

    fun changeRate(value: Float) {
        rate = value
        prefs?.edit()?.putFloat("rate", value)?.apply()
    }

    fun changeVoice(language: String, name: String?) {
        voices = if (name == null) voices - language else voices + (language to name)
        val editor = prefs?.edit() ?: return
        if (name == null) editor.remove(VOICE_KEY + language) else editor.putString(VOICE_KEY + language, name)
        editor.apply()
    }
}
