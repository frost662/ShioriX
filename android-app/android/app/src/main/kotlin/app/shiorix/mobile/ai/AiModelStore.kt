package app.shiorix.mobile.ai

import android.content.Context
import eu.kanade.tachiyomi.network.NetworkHelper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Request
import uy.kohesive.injekt.injectLazy

/**
 * Downloads and keeps the AI model files in the app's private storage. A download that stops part way
 * is resumed the next time it's started. A finished file must start with the GGUF header and be close to the expected size.
 */
object AiModelStore {
    private val network: NetworkHelper by injectLazy()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()

    /** Download fraction per model id, for the models currently downloading. */
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress

    /** Last download error per model id. */
    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors: StateFlow<Map<String, String>> = _errors

    /** Changes whenever a file is added or removed, so screens know to read the state again. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    private fun dir(context: Context): File = File(context.filesDir, "ai-models").apply { mkdirs() }

    fun file(context: Context, model: AiModel): File = File(dir(context), model.fileName)

    fun isDownloaded(context: Context, model: AiModel): Boolean {
        val f = file(context, model)
        return f.isFile && isExpectedSize(f.length(), model)
    }

    fun isDownloading(model: AiModel): Boolean = jobs[model.id]?.isActive == true

    fun download(context: Context, model: AiModel) {
        if (isDownloading(model) || isDownloaded(context, model)) return
        val app = context.applicationContext
        _errors.update { it - model.id }
        val job = scope.launch {
            try {
                fetch(app, model)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errors.update { it + (model.id to (e.message ?: "The download failed")) }
            } finally {
                _progress.update { it - model.id }
                _version.update { it + 1 }
                jobs.remove(model.id)
            }
        }
        jobs[model.id] = job
    }

    fun cancel(model: AiModel) {
        jobs[model.id]?.cancel()
    }

    /** Removes the downloaded file and any partial download. Unload the model first. */
    fun delete(context: Context, model: AiModel) {
        cancel(model)
        file(context, model).delete()
        File(file(context, model).parentFile, model.fileName + ".part").delete()
        _version.update { it + 1 }
    }

    /** Stops any download in progress and removes every model file and partial download. Unload the model first. */
    fun clearAll(context: Context) {
        jobs.values.forEach { it.cancel() }
        dir(context).listFiles()?.forEach { it.deleteRecursively() }
        _version.update { it + 1 }
    }

    private suspend fun fetch(context: Context, model: AiModel) {
        val target = file(context, model)
        val part = File(target.parentFile, target.name + ".part")
        val existing = if (part.exists()) part.length() else 0L

        val request = Request.Builder()
            .url(model.url)
            .apply { if (existing > 0) header("Range", "bytes=$existing-") }
            .build()

        network.appClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Hugging Face said ${response.code}")
            val resume = response.code == 206 && existing > 0
            if (!resume && part.exists()) part.delete()
            val body = response.body
            val total = (if (resume) existing else 0L) + body.contentLength()
            var done = if (resume) existing else 0L
            var reported = done

            body.byteStream().use { input ->
                FileOutputStream(part, resume).use { out ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        done += read
                        if (total > 0 && done - reported >= 512 * 1024) {
                            reported = done
                            val fraction = (done.toFloat() / total).coerceIn(0f, 1f)
                            _progress.update { it + (model.id to fraction) }
                        }
                    }
                }
            }
        }

        if (!hasGgufHeader(part)) {
            part.delete()
            throw IOException("The download isn't a GGUF model file")
        }
        if (!isExpectedSize(part.length(), model)) {
            throw IOException("The download is the wrong size. Try again")
        }
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) throw IOException("The model file couldn't be saved")
    }

    private fun isExpectedSize(length: Long, model: AiModel): Boolean =
        abs(length - model.sizeBytes) <= model.sizeBytes * 0.05

    private fun hasGgufHeader(file: File): Boolean {
        if (!file.isFile || file.length() < 4) return false
        val magic = ByteArray(4)
        file.inputStream().use { it.read(magic) }
        return magic.decodeToString() == "GGUF"
    }
}
