package app.shiorix.mobile.ui.reader

import android.content.Context
import android.graphics.BitmapFactory
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.disk.DiskCache
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.request.Options
import app.shiorix.mobile.backend.BackendPageImage
import app.shiorix.mobile.backend.fetch
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import uy.kohesive.injekt.injectLazy
import java.io.File
import java.io.IOException

internal object ReaderImages {
    @Volatile
    private var instance: ImageLoader? = null

    fun loader(context: Context): ImageLoader = instance ?: synchronized(this) {
        instance ?: ImageLoader.Builder(context.applicationContext)
            .components {
                add(PageKeyer())
                add(PageFetcher.Factory())
            }
            .memoryCache { MemoryCache.Builder(context.applicationContext).maxSizePercent(0.2).build() }
            .diskCache { DiskCache.Builder().directory(context.cacheDir.resolve("reader_pages")).maxSizeBytes(400L * 1024 * 1024).build() }
            .crossfade(120)
            .build()
            .also { instance = it }
    }

    fun prefetch(context: Context, pages: List<BackendPageImage>) {
        val loader = loader(context)
        pages.forEach { loader.enqueue(ImageRequest.Builder(context).data(it).build()) }
    }
}

private fun looksLikeImageBytes(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    val start = bytes.indexOfFirst { it != 0x20.toByte() && it != 0x0A.toByte() && it != 0x0D.toByte() && it != 0x09.toByte() }
    if (start < 0) return false
    val first = bytes[start].toInt().toChar()
    return first != '<' && first != '{' && first != '['
}

private fun decodes(bytes: ByteArray): Boolean {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    return options.outWidth > 0 && options.outHeight > 0
}

private fun looksLikeImageFile(file: File): Boolean = runCatching {
    file.inputStream().use { input ->
        val head = ByteArray(64)
        val read = input.read(head)
        read > 0 && looksLikeImageBytes(head.copyOf(read))
    }
}.getOrDefault(false)

private class PageKeyer : Keyer<BackendPageImage> {
    override fun key(data: BackendPageImage, options: Options) = data.imageUrl
}

@OptIn(ExperimentalCoilApi::class)
private class PageFetcher(
    private val page: BackendPageImage,
    private val options: Options,
    private val diskCache: DiskCache?,
) : Fetcher {
    private val network: NetworkHelper by injectLazy()

    override suspend fun fetch(): FetchResult {
        if (page.imageUrl.startsWith("/")) {
            return SourceResult(ImageSource(File(page.imageUrl).toOkioPath(), FileSystem.SYSTEM), null, DataSource.DISK)
        }
        val key = page.imageUrl
        diskCache?.openSnapshot(key)?.let { snapshot ->
            if (looksLikeImageFile(File(snapshot.data.toString()))) {
                return SourceResult(ImageSource(snapshot.data, diskCache.fileSystem, key, snapshot), null, DataSource.DISK)
            }
            // A copy saved from an error page by an earlier version. Drop it so this fetch gets the real image.
            snapshot.close()
            diskCache.remove(key)
        }
        val bytes = page.fetch(network.appClient).use { response ->
            if (!response.isSuccessful) throw IOException("The server returned HTTP ${response.code} for this page")
            val body = withContext(Dispatchers.IO) { response.body.bytes() }
            // A server error page or JSON isn't an image; caching it would make every retry fail the same way.
            if (!looksLikeImageBytes(body)) throw IOException("The server sent something other than an image")
            // Bytes Android can't decode would fail the same way on every retry, so they are not cached either.
            if (!decodes(body)) {
                val type = response.body.contentType()?.toString() ?: "no type"
                val head = body.take(4).joinToString(" ") { "%02X".format(it) }
                throw IOException("Page data couldn't be decoded (${body.size / 1024} KB, $type, starts $head)")
            }
            body
        }
        diskCache?.openEditor(key)?.let { editor ->
            try {
                diskCache.fileSystem.write(editor.data) { write(bytes) }
                editor.commitAndOpenSnapshot()?.let { snapshot ->
                    return SourceResult(ImageSource(snapshot.data, diskCache.fileSystem, key, snapshot), null, DataSource.NETWORK)
                }
            } catch (e: Exception) {
                runCatching { editor.abort() }
            }
        }
        return SourceResult(ImageSource(Buffer().write(bytes), options.context), null, DataSource.NETWORK)
    }

    class Factory : Fetcher.Factory<BackendPageImage> {
        override fun create(data: BackendPageImage, options: Options, imageLoader: ImageLoader): Fetcher =
            PageFetcher(data, options, imageLoader.diskCache)
    }
}
