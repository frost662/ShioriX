package app.shiorix.mobile.ui.extensions

import app.shiorix.mobile.extension.ExtensionSignerChangedException
import app.shiorix.mobile.ui.components.ShioriToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Shows why an install failed. A new signing key is the one failure the user can overrule, and only by tapping
 * the toast's action, which runs [installAnyway].
 */
internal fun showInstallFailure(scope: CoroutineScope, error: Throwable, fallback: String, installAnyway: suspend () -> Unit) {
    if (error is ExtensionSignerChangedException) {
        ShioriToast.show(
            "${error.packageName.substringAfterLast('.')} has a new signing key. Install only if you trust it.",
            action = "Install anyway",
            onAction = { scope.launch { installAnyway() } },
        )
    } else {
        ShioriToast.show(error.message ?: fallback, long = true)
    }
}
