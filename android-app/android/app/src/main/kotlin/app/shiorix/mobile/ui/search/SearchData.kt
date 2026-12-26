package app.shiorix.mobile.ui.search

import android.content.Context
import android.util.Log
import app.shiorix.mobile.backend.BackendMedia
import app.shiorix.mobile.backend.ContentBackend
import app.shiorix.mobile.backend.LocalAnimeBackend
import app.shiorix.mobile.backend.LocalMangaBackend
import app.shiorix.mobile.backend.LocalNovelBackend
import app.shiorix.mobile.backend.MediaContentType
import app.shiorix.mobile.extension.ExtensionInstaller
import app.shiorix.mobile.extension.ExtensionLoader
import app.shiorix.mobile.extension.RuntimeBootstrap
import app.shiorix.mobile.novel.NovelPluginCache
import app.shiorix.mobile.novel.NovelPluginLoader
import app.shiorix.mobile.repository.InstalledExtensionEntity
import app.shiorix.mobile.repository.LocalRepositoryManager
import app.shiorix.mobile.remote.RemoteTsunaguBackend
import app.shiorix.mobile.remote.ServerSession
import app.shiorix.mobile.sync.ServerSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One place Discover can browse: an extension on the phone, or one installed on the connected server. */
data class SourceOption(val key: String, val name: String, val onServer: Boolean, val packageName: String? = null, val iconUrl: String? = null)

object SearchBackends {
    // Searches load sources in parallel, so the cache is shared between coroutines.
    private val backendCache = java.util.concurrent.ConcurrentHashMap<String, ContentBackend>()

    /** The phone's own sources, or in server mode the server's; the two are never offered side by side. */
    suspend fun options(context: Context, type: MediaContentType): List<SourceOption> = withContext(Dispatchers.IO) {
        val server = ServerSession.current
        if (ServerSession.active && server != null) {
            val sources = runCatching { ServerSources.refresh(context) }.getOrElse { ServerSources.cached(context) }
            return@withContext sources.filter { it.contentType == type }
                .map { SourceOption("server:${server.instanceId}:${it.id}", it.name, onServer = true, iconUrl = it.iconUrl) }
        }
        val manager = LocalRepositoryManager(context)
        // Installed extensions don't store an icon; the repository they came from does.
        val icons = runCatching {
            manager.getRepositories().flatMap { manager.getAvailableExtensions(it.id) }
                .mapNotNull { a -> a.iconUrl?.let { a.packageName to it } }.toMap()
        }.getOrDefault(emptyMap())
        manager.getInstalledExtensions()
            .filter { it.contentType == type && it.enabled }
            .map { SourceOption("local:${it.packageName}", it.name, onServer = false, packageName = it.packageName, iconUrl = icons[it.packageName]) }
    }

    /** Forgets loaded backends for [packageName], or all, after an extension is installed, updated or removed. */
    fun invalidate(packageName: String? = null) {
        if (packageName == null) backendCache.clear() else backendCache.remove("local:$packageName")
    }

    /** The loaded backend for [option], kept so the next search doesn't load the extension again. */
    suspend fun backend(context: Context, option: SourceOption, type: MediaContentType): ContentBackend =
        backendCache[option.key] ?: withContext(Dispatchers.IO) { load(context, option, type) }.also { backendCache[option.key] = it }

    private suspend fun load(context: Context, pick: SourceOption, type: MediaContentType): ContentBackend {
        if (pick.onServer) {
            val (_, instanceId, extensionId) = pick.key.split(":", limit = 3)
            return RemoteTsunaguBackend(ServerSession.client, instanceId, extensionId, pick.name, type)
        }
        RuntimeBootstrap.ensure(context)
        val ext = LocalRepositoryManager(context).getInstalledExtensions().first { it.packageName == pick.packageName }
        return load(context, ext)
    }

    private suspend fun load(context: Context, ext: InstalledExtensionEntity): ContentBackend {
        val file = ExtensionInstaller(context).installedFile(ext.packageName)
        return when (ext.contentType) {
            MediaContentType.MANGA -> LocalMangaBackend(ExtensionLoader.loadManga(context, file).source, ext.packageName)
            MediaContentType.ANIME -> LocalAnimeBackend(ExtensionLoader.loadAnime(context, file).source, ext.packageName)
            MediaContentType.NOVEL -> {
                val js = NovelPluginCache.load(context, ext.packageName) ?: error("${ext.name} isn't installed")
                LocalNovelBackend(NovelPluginLoader.load(context, ext.packageName, js), ext.packageName)
            }
        }
    }
}
