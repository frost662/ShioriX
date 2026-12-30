package app.shiorix.mobile.extension.repo

import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import uy.kohesive.injekt.injectLazy
import java.io.IOException
import java.util.zip.GZIPInputStream

class ExtensionRepositoryClient {
    private val network: NetworkHelper by injectLazy()

    suspend fun fetchIndex(indexUrl: String): List<RepoExtension> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(indexUrl).build()
            network.appClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Failed to fetch repo index: HTTP ${response.code}")
                val raw = response.body!!.bytes()
                // index.pb is a raw gzip file, not Content-Encoding: gzip, so OkHttp won't unpack it.
                val decompressed = if (raw.size >= 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte()) {
                    GZIPInputStream(raw.inputStream()).use { it.readBytes() }
                } else {
                    raw
                }
                RepoIndexParser.parse(decompressed).map { ext ->
                    ext.copy(
                        apkUrl = resolveResource(indexUrl, ext.apkUrl, "apk"),
                        iconUrl = resolveResource(indexUrl, ext.iconUrl, "icon"),
                    )
                }
            }
        }

    companion object {
        /**
         * The index may give an APK or icon as a full URL, or as a path relative to the repo (`apk/name.apk`) or a bare
         * file name. A relative value is resolved beside the index, the same way the JSON index is.
         */
        internal fun resolveResource(indexUrl: String, value: String, folder: String): String {
            if (value.isBlank()) return value
            if (value.startsWith("https://", ignoreCase = true) || value.startsWith("http://", ignoreCase = true)) return value
            val dir = indexUrl.substringBeforeLast('/') + "/"
            val path = value.removePrefix("/")
            return if (path.startsWith("$folder/")) dir + path else dir + folder + "/" + path
        }
    }
}
