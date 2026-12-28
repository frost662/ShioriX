package app.shiorix.mobile.translate

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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

    /** Returns false when the phone has no voice for [locale], so the caller can tell the reader. */
    suspend fun speak(texts: List<String>, locale: Locale): Boolean {
        val tts = ready() ?: return false
        val language = tts.setLanguage(locale)
        if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) return false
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
