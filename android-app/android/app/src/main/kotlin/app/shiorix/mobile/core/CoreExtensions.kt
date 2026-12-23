package app.shiorix.mobile.core

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import app.shiorix.mobile.backend.MediaContentType
import app.shiorix.mobile.extension.ExtensionInstaller
import app.shiorix.mobile.novel.NovelPluginCache
import app.shiorix.mobile.repository.LocalRepositoryManager
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import uy.kohesive.injekt.injectLazy
import java.io.File
import java.io.IOException

// The core needs each extension to create, refresh and sync its titles; the phone still browses and reads through its own copy.
/** The extension a title comes from isn't on this phone, so the core can't be given a copy. */
class ExtensionMissingException(val packageName: String) : IOException("$packageName isn't installed on this phone")

object CoreExtensions {
    private val network: NetworkHelper by injectLazy()
    private val lock = Mutex()
    @Volatile private var ids: Map<String, String>? = null
    // Repository installs that failed, so they aren't retried for every title until ShioriX restarts.
    private val failed = mutableSetOf<String>()

    /**
     * The core's ID for [packageName], giving the core the extension first when it lacks it or it changed.
     *
     * The core only learns an extension's source ID when it installs it from a repository, and without that ID a Mihon
     * import skips every title. So that's tried first; uploading the phone's file is for extensions added by hand.
     */
    suspend fun id(context: Context, packageName: String, type: MediaContentType): String = lock.withLock {
        val file = fileOf(context, packageName, type) ?: throw ExtensionMissingException(packageName)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stamp = "${file.length()}:${file.lastModified()}"
        val known = ids ?: installed(context)
        known[packageName]?.takeIf { prefs.getString(packageName, null) == stamp || "$packageName:$stamp" in failed }
            ?.let { return it }
        val repository = repositoryOf(context, packageName)
        val linked = repository != null && runCatching { installFromRepository(context, repository, packageName) }
            .onFailure {
                Log.w("CoreExtensions", "the core couldn't install $packageName from its repository", it)
                failed.add("$packageName:$stamp")
            }.isSuccess
        // The host runs the phone's own copy, so the core only needs a file when it has nothing at all.
        if (!linked && (repository == null || packageName !in known)) upload(context, file)
        if (linked || repository == null) prefs.edit { putString(packageName, stamp) }
        installed(context)[packageName] ?: throw IOException("The core didn't take $packageName")
    }

    /** Gives the core every extension on the phone, so imports and synced titles find their sources. */
    suspend fun registerAll(context: Context) {
        LocalRepositoryManager(context).getInstalledExtensions().forEach { ext ->
            runCatching { id(context, ext.packageName, ext.contentType) }
                .onFailure { Log.w("CoreExtensions", "couldn't hand ${ext.packageName} to the core", it) }
        }
    }

    private suspend fun repositoryOf(context: Context, packageName: String): String? {
        val manager = LocalRepositoryManager(context)
        val repositoryId = manager.getInstalledExtensions().firstOrNull { it.packageName == packageName }?.repositoryId
        return manager.getRepositories().firstOrNull { it.id == repositoryId }?.indexUrl
    }

    private suspend fun installFromRepository(context: Context, indexUrl: String, packageName: String) {
        Core.query(context, "mutation Repo(\$u: String!) { addRepository(indexUrl: \$u) { id } }", buildJsonObject { put("u", indexUrl) })
        Core.query(context, "mutation Install(\$p: String!) { installExtension(packageName: \$p) { id } }", buildJsonObject { put("p", packageName) })
    }

    /** Forgets what the core has, after the phone installs, updates or removes an extension. */
    fun invalidate() {
        ids = null
    }

    private fun fileOf(context: Context, packageName: String, type: MediaContentType): File? = when (type) {
        MediaContentType.NOVEL -> NovelPluginCache.file(context, packageName).takeIf { it.exists() }
        else -> ExtensionInstaller(context).takeIf { it.isInstalled(packageName) }?.installedFile(packageName)
    }

    private suspend fun installed(context: Context): Map<String, String> {
        val data = Core.query(context, "query CoreExtensions { installedExtensions { id packageName } }")
        return data["installedExtensions"]!!.jsonArray.map { it.jsonObject }
            .associate { it["packageName"]!!.jsonPrimitive.content to it["id"]!!.jsonPrimitive.content }
            .also { ids = it }
    }

    private suspend fun upload(context: Context, file: File) = withContext(Dispatchers.IO) {
        val core = Core.ready(context)
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", file.name, file.asRequestBody("application/octet-stream".toMediaType()))
            .build()
        val request = Request.Builder().url("${core.baseUrl}/api/extensions/install-file")
            .header("Authorization", "Bearer ${core.token}")
            .post(body)
            .build()
        network.appClient.newCall(request).execute().use {
            if (!it.isSuccessful) throw IOException("The core couldn't install ${file.name}: ${it.body.string().trim()}")
        }
    }

    private const val PREFS = "core_extensions_v2"
}
