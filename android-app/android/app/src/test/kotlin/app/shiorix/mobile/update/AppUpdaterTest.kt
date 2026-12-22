package app.shiorix.mobile.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun newerVersions() {
        assertTrue(AppUpdater.isNewer("0.1.1", "0.1.0"))
        assertTrue(AppUpdater.isNewer("0.2.0", "0.1.9"))
        assertTrue(AppUpdater.isNewer("0.10.0", "0.9.0"))
        assertTrue(AppUpdater.isNewer("1.0.0", "0.99.99"))
        assertTrue(AppUpdater.isNewer("0.1.1", "0.1.0-debug"))
    }

    @Test
    fun sameOrOlderVersions() {
        assertFalse(AppUpdater.isNewer("0.1.0", "0.1.0"))
        assertFalse(AppUpdater.isNewer("0.1.0", "0.1.1"))
        assertFalse(AppUpdater.isNewer("0.9.0", "0.10.0"))
        assertFalse(AppUpdater.isNewer("0.1", "0.1.0"))
    }

    private fun release(tag: String, asset: String = "ShioriX.apk") =
        """{"tag_name":"$tag","assets":[{"name":"$asset","size":1,
            "browser_download_url":"https://github.com/frost662/ShioriX/releases/download/$tag/$asset"}]}"""

    @Test
    fun picksTheHighestVersionRelease() {
        val body = "[${release("v1.2.0")},${release("v1.10.0")},${release("android-3")},${release("v9.0.0", "other.apk")}]"
        assertEquals("1.10.0", AppUpdater.newestRelease(body)?.version)
    }

    @Test
    fun ignoresDownloadsFromElsewhere() {
        val body = "[${release("v2.0.0").replace("frost662/ShioriX", "someone/else")}]"
        assertNull(AppUpdater.newestRelease(body))
    }

    @Test
    fun readsTheVersionFromTheLatestReleasePage() {
        val page = "https://github.com/frost662/ShioriX/releases/tag/v1.2.5"
        assertEquals("1.2.5", AppUpdater.releaseAt(page)?.version)
        assertNull(AppUpdater.releaseAt(page.replace("frost662", "someone")))
        assertNull(AppUpdater.releaseAt("https://github.com/frost662/ShioriX/releases/tag/android-3"))
    }
}
