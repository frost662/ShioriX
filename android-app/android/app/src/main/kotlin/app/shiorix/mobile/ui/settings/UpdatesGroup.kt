package app.shiorix.mobile.ui.settings

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.shiorix.mobile.BuildConfig
import app.shiorix.mobile.R
import app.shiorix.mobile.ui.components.ShioriToast
import app.shiorix.mobile.update.AppUpdater
import app.shiorix.mobile.update.UpdateState
import kotlinx.coroutines.launch

/** The "Update to …" row that sits at the top of Settings while a newer release is out. */
@Composable
internal fun UpdateAvailableRow(onOpen: () -> Unit) {
    val release by AppUpdater.available.collectAsState()
    val r = release ?: return
    SettingsGroup {
        SettingsRow("Update to ShioriX ${r.version}", icon = R.drawable.ph_download_simple_bold, subtitle = "You have ${BuildConfig.VERSION_NAME}", chevron = true, onClick = onOpen)
    }
}

internal fun LazyListScope.updatesGroup() {
    item { UpdatesGroup() }
}

@Composable
private fun UpdatesGroup() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val release by AppUpdater.available.collectAsState()
    val state by AppUpdater.state.collectAsState()
    // Re-read the "checked … ago" stamp after a manual check.
    var checks by remember { mutableIntStateOf(0) }
    val checkedAt = remember(checks, state) { AppUpdater.lastCheckedAt(context) }

    if (!AppUpdater.enabled) {
        SettingsGroup("Updates", footer = "Debug builds install as a separate app and don't update themselves.") {
            SettingsRow("Updates are off", icon = R.drawable.ph_arrows_clockwise_light, subtitle = "ShioriX Debug ${BuildConfig.VERSION_NAME}")
        }
        return
    }

    val r = release
    SettingsGroup(
        "Updates",
        footer = when {
            r != null && r.notes.isNotBlank() -> r.notes.take(600)
            else -> "New versions come from GitHub releases. Updating keeps your library, downloads, server and settings."
        },
    ) {
        if (r == null) {
            SettingsRow(
                "Check for updates",
                icon = R.drawable.ph_arrows_clockwise_light,
                subtitle = when (val s = state) {
                    UpdateState.Checking -> "Checking…"
                    is UpdateState.Failed -> s.message
                    else -> checkedAt?.let { "Up to date · checked " + DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS) }
                        ?: "ShioriX ${BuildConfig.VERSION_NAME}"
                },
            ) {
                if (state == UpdateState.Checking) return@SettingsRow
                scope.launch {
                    runCatching { AppUpdater.check(context) }
                        .onSuccess { if (it == null) ShioriToast.show("ShioriX is up to date") }
                    checks++
                }
            }
            return@SettingsGroup
        }

        val busy = state is UpdateState.Downloading || state is UpdateState.Installing
        SettingsRow(
            "Install ShioriX ${r.version}",
            icon = R.drawable.ph_download_simple_bold,
            subtitle = when (val s = state) {
                is UpdateState.Downloading -> "Downloading… ${(s.fraction * 100).toInt()}%"
                is UpdateState.Installing -> "Waiting for Android to install it"
                is UpdateState.Failed -> s.message
                else -> "You have ${BuildConfig.VERSION_NAME}" + if (r.apkSize > 0) " · ${r.apkSize / (1024 * 1024)} MB download" else ""
            },
        ) {
            if (busy) return@SettingsRow
            if (!AppUpdater.canInstall(context)) {
                ShioriToast.show("Allow ShioriX to install updates, then tap Install again", long = true)
                AppUpdater.openInstallPermission(context)
                return@SettingsRow
            }
            scope.launch { AppUpdater.install(context, r) }
        }
        if (r.pageUrl.isNotBlank()) {
            GroupDivider()
            SettingsRow("Release notes", icon = R.drawable.ph_arrow_square_out_light, chevron = true) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.pageUrl)))
            }
        }
    }
}
