package app.shiorix.mobile.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import app.shiorix.mobile.BuildConfig
import app.shiorix.mobile.R
import androidx.core.app.NotificationCompat
import app.shiorix.mobile.ui.components.ShioriToast
import app.shiorix.mobile.net.PartDownload
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Request
import uy.kohesive.injekt.injectLazy
import java.io.File
import java.io.IOException

data class AppRelease(val version: String, val notes: String, val pageUrl: String, val apkUrl: String, val apkSize: Long)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Downloading(val release: AppRelease, val fraction: Float) : UpdateState
    data class Installing(val release: AppRelease) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Updates from the ShioriX repository's releases and nowhere else: takes the highest `vX.Y.Z` release that has
 * an APK and hands it to Android's installer. Only an APK signed with the same key installs, so data carries over.
 */
object AppUpdater {
    private const val TAG = "AppUpdater"
    private const val DOWNLOADS = "https://github.com/frost662/ShioriX/releases/download/"
    private const val LATEST_PAGE = "https://github.com/frost662/ShioriX/releases/latest"
    private const val TAG_PAGE = "https://github.com/frost662/ShioriX/releases/tag/"
    private const val APK_NAME = "ShioriX.apk"
    private val VERSION_TAG = Regex("""v?\d+\.\d+\.\d+""")
    private const val RELEASES = "https://api.github.com/repos/frost662/ShioriX/releases?per_page=100"
    private const val PREFS = "shiorix_updates"
    private const val CHECK_EVERY_MS = 12 * 60 * 60 * 1000L
    private const val CHANNEL = "updates"
    private const val NOTIFICATION_ID = 4202

    private val network: NetworkHelper by injectLazy()

    /** Debug builds are a separate package signed with another key, so a release could never update them. */
    val enabled: Boolean = !BuildConfig.DEBUG

    private val _available = MutableStateFlow<AppRelease?>(null)
    val available: StateFlow<AppRelease?> = _available

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    fun lastCheckedAt(context: Context): Long? =
        prefs(context).getLong("checkedAt", 0L).takeIf { it > 0 }

    /** Background check, at most twice a day. */
    /** Deletes downloaded APKs that are already installed, and unfinished downloads. */
    private fun removeOldDownloads(context: Context) {
        File(context.cacheDir, "updates").listFiles()?.forEach { file ->
            val version = file.name.removePrefix("shiorix-").removeSuffix(".apk")
            if (file.name.endsWith(".part") || !isNewer(version, BuildConfig.VERSION_NAME)) file.delete()
        }
    }

    suspend fun checkQuietly(context: Context) {
        withContext(Dispatchers.IO) { removeOldDownloads(context) }
        if (!enabled) return
        val last = lastCheckedAt(context) ?: 0L
        if (System.currentTimeMillis() - last < CHECK_EVERY_MS) {
            if (_available.value == null) _available.value = cachedRelease(context)
            return
        }
        runCatching { check(context) }.onFailure { Log.i(TAG, "update check failed: ${it.message}") }
    }

    suspend fun check(context: Context): AppRelease? = withContext(Dispatchers.IO) {
        _state.value = UpdateState.Checking
        try {
            val release = fetchLatest()?.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }
            prefs(context).edit().putLong("checkedAt", System.currentTimeMillis()).putString("release", release?.let(::encode)).apply()
            _available.value = release
            _state.value = UpdateState.Idle
            release
        } catch (e: Exception) {
            _state.value = UpdateState.Failed(e.message ?: "Couldn't check for updates")
            throw e
        }
    }

    /** Whether Android will let ShioriX hand over an APK; if not, [openInstallPermission] shows the switch. */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    suspend fun install(context: Context, release: AppRelease) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        try {
            val apk = download(app, release)
            _state.value = UpdateState.Installing(release)
            commit(app, apk)
        } catch (e: Exception) {
            Log.w(TAG, "update failed", e)
            _state.value = UpdateState.Failed(e.message ?: "The update didn't download")
        }
    }

    private fun fetchLatest(): AppRelease? {
        val request = Request.Builder().url(RELEASES).header("Accept", "application/vnd.github+json").build()
        network.appClient.newCall(request).execute().use { response ->
            if (response.code == 404) return null
            // GitHub limits anonymous API calls per internet address, which phones often share.
            if (response.code == 403 || response.code == 429) return fetchFromReleasePage()
            if (!response.isSuccessful) throw IOException("GitHub returned HTTP ${response.code}")
            return newestRelease(response.body.string())
        }
    }

    /** The "latest release" page redirects to its tag and isn't rate limited; it carries no notes or size. */
    private fun fetchFromReleasePage(): AppRelease? {
        val client = network.appClient.newBuilder().followRedirects(false).build()
        client.newCall(Request.Builder().url(LATEST_PAGE).head().build()).execute().use { response ->
            if (!response.isRedirect) throw IOException("GitHub returned HTTP ${response.code}")
            return releaseAt(response.header("Location").orEmpty())
        }
    }

    internal fun releaseAt(location: String): AppRelease? {
        if (!location.startsWith(TAG_PAGE)) return null
        val tag = location.removePrefix(TAG_PAGE)
        if (!VERSION_TAG.matches(tag)) return null
        return AppRelease(version = tag.removePrefix("v"), notes = "", pageUrl = location, apkUrl = "$DOWNLOADS$tag/$APK_NAME", apkSize = -1L)
    }

    /** Test builds and anything else not tagged like a version are ignored, as are drafts and prereleases. */
    internal fun newestRelease(body: String): AppRelease? =
        Json.parseToJsonElement(body).jsonArray.map { it.jsonObject }.mapNotNull { root ->
            val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            if (!VERSION_TAG.matches(tag)) return@mapNotNull null
            if (root["draft"]?.jsonPrimitive?.contentOrNull == "true") return@mapNotNull null
            if (root["prerelease"]?.jsonPrimitive?.contentOrNull == "true") return@mapNotNull null
            val asset = root["assets"]?.jsonArray.orEmpty().map { it.jsonObject }
                .firstOrNull { it["name"]?.jsonPrimitive?.contentOrNull == APK_NAME } ?: return@mapNotNull null
            val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.startsWith(DOWNLOADS) } ?: return@mapNotNull null
            AppRelease(
                version = tag.removePrefix("v"),
                notes = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                pageUrl = root["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                apkUrl = url,
                apkSize = asset["size"]?.jsonPrimitive?.longOrNull ?: -1L,
            )
        }.reduceOrNull { best, next -> if (isNewer(next.version, best.version)) next else best }

    private fun download(context: Context, release: AppRelease): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "shiorix-${release.version}.apk")
        if (target.length() > 0 && target.length() == release.apkSize) return target
        val part = File(dir, target.name + ".part")
        // Keep this version's partial download so a dropped connection resumes; anything older goes.
        dir.listFiles()?.filter { !it.name.startsWith(target.name) }?.forEach { it.delete() }
        _state.value = UpdateState.Downloading(release, 0f)
        val total = release.apkSize
        val result = PartDownload.fetch(network.downloadClient, Request.Builder().url(release.apkUrl).build(), part) { read, length ->
            val of = if (length > 0) length else total
            if (of > 0) _state.value = UpdateState.Downloading(release, read.toFloat() / of)
        }
        if (release.apkSize > 0 && result.bytes != release.apkSize) {
            part.delete()
            throw IOException("The download was cut short")
        }
        if (!part.renameTo(target)) throw IOException("Couldn't save the update")
        return target
    }

    private fun commit(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("shiorix.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val callback = PendingIntent.getBroadcast(
                context, id,
                Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(callback.intentSender)
        }
    }

    internal fun onInstallResult(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                // Android only lets ShioriX open the prompt itself while it's on screen; otherwise the notification does.
                runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                notifyConfirm(context, confirm)
            }
            // On success Android replaces this process, so there's nothing to do here.
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> {
                val reason = when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> "Update cancelled"
                    PackageInstaller.STATUS_FAILURE_CONFLICT -> "This update isn't signed like the installed app, so Android refused it"
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough space to install the update"
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "This update doesn't support this phone"
                    else -> intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "The update didn't install"
                }
                _state.value = UpdateState.Failed(reason)
                ShioriToast.show(reason, long = true)
            }
        }
    }

    private fun notifyConfirm(context: Context, confirm: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Updates", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(context, 0, confirm, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ph_download_simple_bold)
            .setContentTitle("ShioriX update ready")
            .setContentText("Tap to install it")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    internal fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun encode(r: AppRelease) = org.json.JSONObject()
        .put("version", r.version).put("notes", r.notes).put("pageUrl", r.pageUrl).put("apkUrl", r.apkUrl).put("apkSize", r.apkSize)
        .toString()

    private fun cachedRelease(context: Context): AppRelease? = runCatching {
        val o = org.json.JSONObject(prefs(context).getString("release", null) ?: return null)
        AppRelease(o.getString("version"), o.getString("notes"), o.getString("pageUrl"), o.getString("apkUrl"), o.getLong("apkSize"))
    }.getOrNull()?.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = AppUpdater.onInstallResult(context, intent)
}
