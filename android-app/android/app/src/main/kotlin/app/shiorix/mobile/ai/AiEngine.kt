package app.shiorix.mobile.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface AiState {
    data object Unloaded : AiState
    data class Loading(val modelId: String) : AiState
    data class Loaded(val modelId: String) : AiState
    data class Failed(val modelId: String?, val message: String) : AiState
}

/**
 * Holds the one model that is loaded at a time. Loading takes a few seconds and a few hundred MB of memory,
 * so the reader panel loads and unloads it on purpose. Only one request runs at a time.
 */
object AiEngine {
    private const val CONTEXT_TOKENS = 2048

    private val mutex = Mutex()
    private var handle = 0L
    private var loaded: AiModel? = null

    private val _state = MutableStateFlow<AiState>(AiState.Unloaded)
    val state: StateFlow<AiState> = _state

    val loadedId: String? get() = loaded?.id

    suspend fun load(context: Context, model: AiModel): Boolean = mutex.withLock {
        if (loaded?.id == model.id) return@withLock true
        if (!LlamaNative.available) {
            _state.value = AiState.Failed(model.id, "This build doesn't include the AI engine")
            return@withLock false
        }
        if (!AiModelStore.isDownloaded(context, model)) {
            _state.value = AiState.Failed(model.id, "Download this model in Settings first")
            return@withLock false
        }
        unloadLocked()
        _state.value = AiState.Loading(model.id)
        val threads = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 4)
        val path = AiModelStore.file(context, model).absolutePath
        val newHandle = withContext(Dispatchers.IO) { LlamaNative.nativeLoad(path, threads, CONTEXT_TOKENS) }
        if (newHandle == 0L) {
            _state.value = AiState.Failed(model.id, "The model couldn't be loaded. The file may be damaged, or the phone may not have enough memory")
            return@withLock false
        }
        handle = newHandle
        loaded = model
        _state.value = AiState.Loaded(model.id)
        true
    }

    suspend fun unload() = mutex.withLock { unloadLocked() }

    private fun unloadLocked() {
        if (handle != 0L) LlamaNative.nativeFree(handle)
        handle = 0L
        loaded = null
        if (_state.value !is AiState.Failed) _state.value = AiState.Unloaded
    }

    /** Returns an empty string when nothing is loaded or generation fails. */
    suspend fun generate(system: String, user: String, maxTokens: Int): String = mutex.withLock {
        if (handle == 0L) return@withLock ""
        withContext(Dispatchers.IO) { LlamaNative.nativeGenerate(handle, system, user, maxTokens) }
    }
}
