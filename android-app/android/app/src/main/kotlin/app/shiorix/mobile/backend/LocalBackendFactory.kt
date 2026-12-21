package app.shiorix.mobile.backend

import android.content.Context
import app.shiorix.mobile.extension.ExtensionInstaller
import app.shiorix.mobile.extension.ExtensionLoader
import app.shiorix.mobile.extension.RuntimeBootstrap
import app.shiorix.mobile.novel.NovelPluginCache
import app.shiorix.mobile.novel.NovelPluginLoader
import app.shiorix.mobile.remote.RemoteTsunaguBackend
import app.shiorix.mobile.remote.ServerSession
import app.shiorix.mobile.sync.ServerOrigin
import app.shiorix.mobile.sync.ServerSources

/** Rebuilds a backend from its originId, `local:<type>:<packageName>`, e.g. for a download resumed after a restart. */
object LocalBackendFactory {
    class UnresolvableOriginException(originId: String, message: String = "Cannot reconstruct local backend for originId=$originId") : Exception(message)

    suspend fun reconstruct(context: Context, originId: String): ContentBackend {
        ServerOrigin.parse(originId)?.let { ref ->
            ServerSession.init(context)
            val server = ServerSession.current
            if (server?.instanceId != ref.instanceId) {
                val name = ServerSession.nameOf(ref.instanceId) ?: "a server"
                throw UnresolvableOriginException(originId, "This title is from $name, which this phone isn't signed in to")
            }
            return RemoteTsunaguBackend(ServerSession.client, ref.instanceId, ref.extensionId, ServerSources.name(context, ref.extensionId) ?: server.name ?: "Server", ref.type)
        }
        val parts = originId.split(":", limit = 3)
        require(parts.size == 3 && parts[0] == "local") { "Not a local originId: $originId" }
        val (_, kind, packageName) = parts
        RuntimeBootstrap.ensure(context)
        val installer = ExtensionInstaller(context)

        return when (kind) {
            "manga" -> {
                if (!installer.isInstalled(packageName)) throw UnresolvableOriginException(originId)
                val loaded = ExtensionLoader.loadManga(context, installer.installedFile(packageName))
                LocalMangaBackend(loaded.source, loaded.packageName)
            }
            "anime" -> {
                if (!installer.isInstalled(packageName)) throw UnresolvableOriginException(originId)
                val loaded = ExtensionLoader.loadAnime(context, installer.installedFile(packageName))
                LocalAnimeBackend(loaded.source, loaded.packageName)
            }
            "novel" -> {
                val jsCode = NovelPluginCache.load(context, packageName) ?: throw UnresolvableOriginException(originId)
                val loaded = NovelPluginLoader.load(context, packageName, jsCode)
                LocalNovelBackend(loaded, packageName)
            }
            else -> throw UnresolvableOriginException(originId)
        }
    }
}
