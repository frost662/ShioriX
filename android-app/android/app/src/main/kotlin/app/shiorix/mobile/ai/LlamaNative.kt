package app.shiorix.mobile.ai

/** The JNI bridge in cpp/ai_translate.cpp. Only call these through [AiEngine], which serializes them. */
internal object LlamaNative {
    /** False when the native library didn't load (for example on a build without it). */
    val available: Boolean = runCatching { System.loadLibrary("shiorix_ai") }.isSuccess

    external fun nativeLoad(path: String, threads: Int, nCtx: Int): Long
    external fun nativeFree(handle: Long)
    external fun nativeGenerate(handle: Long, system: String, user: String, maxTokens: Int): String
}
