package app.shiorix.mobile

import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import app.shiorix.mobile.ui.reader.ReaderKeys
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import app.shiorix.mobile.backend.CoverHeaders
import app.shiorix.mobile.core.CrashReports
import app.shiorix.mobile.core.NotificationPermission
import app.shiorix.mobile.update.AppUpdater
import app.shiorix.mobile.core.SyncNsd
import app.shiorix.mobile.ui.components.ShioriToast
import app.shiorix.mobile.core.Core
import app.shiorix.mobile.core.CoreExtensions
import app.shiorix.mobile.core.TsunaguCore
import app.shiorix.mobile.core.CoreHealth
import app.shiorix.mobile.ui.components.CoreUnavailableBanner
import androidx.compose.runtime.rememberCoroutineScope
import app.shiorix.mobile.library.CoreBackup
import app.shiorix.mobile.library.CoreLibrary
import app.shiorix.mobile.library.CoreMigration
import app.shiorix.mobile.library.ReadingSessions
import android.net.wifi.WifiManager
import app.shiorix.mobile.library.LocalLibraryRepository
import app.shiorix.mobile.library.MediaCache
import app.shiorix.mobile.tracking.TrackSync
import app.shiorix.mobile.ui.components.ContentTypeFilterController
import app.shiorix.mobile.ui.components.ShioriBottomNav
import app.shiorix.mobile.ui.components.LocalReselect
import app.shiorix.mobile.ui.components.ShioriDestination
import app.shiorix.mobile.ui.components.ShioriToastHost
import app.shiorix.mobile.ui.components.MotionOverlay
import app.shiorix.mobile.ui.components.OverlayStyle
import app.shiorix.mobile.ui.components.PushSwitcher
import app.shiorix.mobile.ui.components.SlideSwitcher
import app.shiorix.mobile.ui.components.ServerUnreachableBanner
import app.shiorix.mobile.ui.downloads.DownloadsScreen
import app.shiorix.mobile.ui.extensions.ExtensionsScreen
import app.shiorix.mobile.ui.home.HomeScreen
import app.shiorix.mobile.ui.library.LibraryScreen
import app.shiorix.mobile.ui.reader.MediaDetailScreen
import app.shiorix.mobile.ui.reader.ReaderScreen
import app.shiorix.mobile.ui.search.SearchScreen
import app.shiorix.mobile.ui.settings.SettingsScreen
import app.shiorix.mobile.ui.theme.ShioriAppTheme
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriTheme
import app.shiorix.mobile.ui.theme.ThemeController
import app.shiorix.mobile.remote.ServerAuthInterceptor
import app.shiorix.mobile.remote.ServerSession
import app.shiorix.mobile.sync.ServerSync
import okhttp3.OkHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.shiorix.mobile.core.StartupNotice
import app.shiorix.mobile.library.LocalLibraryDatabase

class MainActivity : ComponentActivity() {
    private fun isOnline(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    // The launch sync covers the first start; later returns to the app pull what other devices changed.
    @Volatile private var launched = false

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val turn = ReaderKeys.onVolume
        if (turn != null && isVolumeKey(keyCode)) {
            if (event.repeatCount == 0) turn(keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    // Swallowed too, so turning a page does not also beep.
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (ReaderKeys.onVolume != null && isVolumeKey(keyCode)) true else super.onKeyUp(keyCode, event)

    private fun isVolumeKey(keyCode: Int) = keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN

    override fun onStart() {
        super.onStart()
        if (launched) lifecycleScope.launch { ServerSync.check(this@MainActivity) }
    }

    override fun onDestroy() {
        NotificationPermission.unregister()
        super.onDestroy()
    }

    // Many phones drop multicast unless an app holds this, and ShioriX Sync finds other devices with it.
    private var multicast: WifiManager.MulticastLock? = null

    override fun onResume() {
        super.onResume()
        multicast = (applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager)
            ?.createMulticastLock("shiorix-sync")?.apply { setReferenceCounted(false); acquire() }
        SyncNsd.onForeground()
    }

    override fun onPause() {
        ReadingSessions.close(this)
        SyncNsd.onBackground()
        multicast?.release()
        multicast = null
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        SyncNsd.install(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationPermission.register(this)
        if (savedInstanceState == null && CrashReports.isNew(this)) {
            ShioriToast.show("ShioriX closed unexpectedly last time", action = "Share report") { CrashReports.share(this) }
        }
        ThemeController.init(this)
        ContentTypeFilterController.init(this)
        ServerSync.init(this)
        CoverHeaders.init(this)
        Coil.setImageLoader(
            ImageLoader.Builder(this)
                .respectCacheHeaders(false)
                .crossfade(180)
                .components { add(Core.ImageKeys) }
                .okHttpClient { OkHttpClient.Builder().addInterceptor(ServerAuthInterceptor).addInterceptor(Core.AuthInterceptor).addInterceptor(CoverHeaders).build() }
                .diskCache { DiskCache.Builder().directory(cacheDir.resolve("image_cache")).maxSizeBytes(512L * 1024 * 1024).build() }
                .build(),
        )
        lifecycleScope.launch {
            // Opening the library database now sets a broken one aside before any screen needs it.
            val notice = withContext(Dispatchers.IO) {
                runCatching { LocalLibraryDatabase.get(this@MainActivity).writableDatabase }
                    .onFailure { Log.e("MainActivity", "opening the library database failed", it) }
                StartupNotice.take(this@MainActivity)
            }
            if (notice != null) ShioriToast.show(notice, action = "OK") {}
        }
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { TsunaguCore.start(this@MainActivity) }
                .onFailure { Log.e("MainActivity", "starting Tsunagu core failed", it) }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            delay(4_000)
            launched = true
            // A phone restored from a backup brings its library as a core snapshot; that goes in before anything
            // else writes to the empty core.
            val restarting = runCatching { CoreBackup.restoreIfNeeded(this@MainActivity) }
                .onFailure { Log.w("MainActivity", "restoring the backed-up library failed", it) }.getOrDefault(false)
            if (restarting) return@launch
            runCatching {
                if (CoreMigration.recoverIfLost(this@MainActivity)) withContext(Dispatchers.Main) {
                    ShioriToast.show("Your library wasn't in ShioriX's library service, so it's being moved there again", long = true)
                }
            }.onFailure { Log.w("MainActivity", "checking the moved library failed", it) }
            runCatching { LocalLibraryRepository(this@MainActivity).dropMissingDownloads() }
            // Runs even offline: a server that can't be reached has to say so, not quietly show stale titles.
            ServerSync.check(this@MainActivity)
            if (isOnline()) {
                runCatching { CoreMigration.run(this@MainActivity) }.onFailure { Log.w("MainActivity", "moving the library into the core failed", it) }
                runCatching { CoreExtensions.registerAll(this@MainActivity) }.onFailure { Log.w("MainActivity", "handing extensions to the core failed", it) }
                runCatching { CoreLibrary(this@MainActivity).flushPendingProgress() }.onFailure { Log.w("MainActivity", "sending queued progress failed", it) }
                runCatching { MediaCache(this@MainActivity).syncLibrary() }.onFailure { Log.w("MainActivity", "library metadata sync failed", it) }
                runCatching { TrackSync(this@MainActivity).syncLibrary() }.onFailure { Log.w("MainActivity", "tracker sync failed", it) }
                AppUpdater.checkQuietly(this@MainActivity)
            } else {
                // Titles move by resolving them through their sources, so the move waits; Library says so.
                CoreMigration.noteOffline(this@MainActivity)
            }
            runCatching { CoreBackup.snapshotIfDue(this@MainActivity) }.onFailure { Log.w("MainActivity", "snapshotting the library for backup failed", it) }
        }

        setContent {
            ShioriAppTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = ShioriTheme.colors.bgVoid) {
                    ShioriApp()
                }
            }
        }
    }
}

@Composable
private fun ShioriApp() {
    var destination by remember { mutableStateOf(ShioriDestination.Home) }
    var extensionsOpen by remember { mutableStateOf(false) }
    var detailTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var readerTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var reselect by remember { mutableIntStateOf(0) }
    val tabs = rememberSaveableStateHolder()
    val onOpenMedia: (String, String) -> Unit = { originId, mediaId -> detailTarget = originId to mediaId }
    val openExtensions = { destination = ShioriDestination.Settings; extensionsOpen = true }

    BackHandler(enabled = destination != ShioriDestination.Home) { destination = ShioriDestination.Home; extensionsOpen = false }
    BackHandler(enabled = extensionsOpen) { extensionsOpen = false }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = ShioriTheme.colors.bgVoid,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                ShioriBottomNav(
                    current = destination,
                    onSelect = { destination = it; extensionsOpen = false },
                    onReselect = { if (it == ShioriDestination.Settings && extensionsOpen) extensionsOpen = false else reselect++ },
                )
            },
        ) { padding ->
            // Each screen applies the status-bar inset itself so Home can draw under it.
            CompositionLocalProvider(LocalReselect provides reselect) {
                SlideSwitcher(
                    target = destination,
                    order = { it.ordinal },
                    modifier = Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()),
                ) { tab ->
                    tabs.SaveableStateProvider(tab.name) {
                        when (tab) {
                            ShioriDestination.Home -> HomeScreen(
                                onSearchClick = { destination = ShioriDestination.Search },
                                onExtensionsClick = openExtensions,
                                onOpenMedia = onOpenMedia,
                            )
                            ShioriDestination.Search -> SearchScreen(onOpenMedia = onOpenMedia, onOpenExtensions = openExtensions)
                            ShioriDestination.Library -> LibraryScreen(onOpenMedia = onOpenMedia, onBrowse = { destination = ShioriDestination.Search })
                            ShioriDestination.Downloads -> DownloadsScreen(onOpenMedia = onOpenMedia)
                            ShioriDestination.Settings -> PushSwitcher(extensionsOpen, depth = { if (it) 1 else 0 }) { open ->
                                if (open) {
                                    ExtensionsScreen(onBack = { extensionsOpen = false }, onOpenMedia = onOpenMedia)
                                } else {
                                    SettingsScreen(onOpenExtensions = { extensionsOpen = true })
                                }
                            }
                        }
                    }
                }
            }
        }

        MotionOverlay(target = detailTarget, onBack = { detailTarget = null }) { (originId, mediaId) ->
            Box(Modifier.fillMaxSize().background(ShioriTheme.colors.bgVoid)) {
                MediaDetailScreen(
                    originId = originId,
                    mediaId = mediaId,
                    onBack = { detailTarget = null },
                    onOpenUnit = { unit -> readerTarget = Triple(originId, mediaId, unit.id) },
                    active = readerTarget == null,
                )
            }
        }

        MotionOverlay(target = readerTarget, onBack = { readerTarget = null }, style = OverlayStyle.Zoom, predictiveBack = false) { (originId, mediaId, unitId) ->
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                ReaderScreen(originId = originId, mediaId = mediaId, unitId = unitId, onBack = { readerTarget = null })
            }
        }

        val context = LocalContext.current
        val reachable by ServerSession.reachable.collectAsState()
        val sync by ServerSync.status.collectAsState()
        val serverMode by ServerSession.serverMode.collectAsState()
        val showBanner = !reachable && serverMode && readerTarget == null
        LaunchedEffect(reachable) { if (!reachable) ServerSync.scheduleRetry(context) }
        val bottom = if (detailTarget == null && readerTarget == null) 84.dp else ShioriSpacing.Sp4

        ServerUnreachableBanner(
            visible = showBanner,
            server = ServerSession.current?.name ?: ServerSession.current?.baseUrl.orEmpty(),
            retrying = sync.running,
            onRetry = { ServerSync.retryNow(context) },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = bottom),
        )

        val health by CoreHealth.state.collectAsState()
        val coreDown = health is CoreHealth.State.Failed && readerTarget == null && !showBanner
        val coreScope = rememberCoroutineScope()
        CoreUnavailableBanner(
            visible = coreDown,
            reason = (health as? CoreHealth.State.Failed)?.message,
            onRetry = {
                CoreHealth.allowRetry()
                coreScope.launch(Dispatchers.IO) { runCatching { TsunaguCore.start(context) } }
            },
            onShareLog = { CoreHealth.shareLog(context) },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = bottom),
        )

        ShioriToastHost(
            bottomPadding = bottom + if (showBanner || coreDown) 64.dp else 0.dp,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
