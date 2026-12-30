package app.shiorix.mobile.extension

import app.shiorix.mobile.extension.repo.ExtensionRepositoryClient
import org.junit.Assert.assertEquals
import org.junit.Test

class RepoResourceTest {
    private val index = "https://example.com/repo/index.pb"

    @Test
    fun fullUrlIsKept() {
        val url = "https://cdn.example.com/apk/a.apk"
        assertEquals(url, ExtensionRepositoryClient.resolveResource(index, url, "apk"))
    }

    @Test
    fun relativeFolderPathResolvesBesideIndex() {
        assertEquals("https://example.com/repo/apk/a.apk",
            ExtensionRepositoryClient.resolveResource(index, "apk/a.apk", "apk"))
    }

    @Test
    fun bareFileNameResolvesIntoFolder() {
        assertEquals("https://example.com/repo/apk/a.apk",
            ExtensionRepositoryClient.resolveResource(index, "a.apk", "apk"))
    }

    @Test
    fun leadingSlashIsIgnored() {
        assertEquals("https://example.com/repo/icon/a.png",
            ExtensionRepositoryClient.resolveResource(index, "/icon/a.png", "icon"))
    }

    @Test
    fun blankValueStaysBlank() {
        assertEquals("", ExtensionRepositoryClient.resolveResource(index, "", "apk"))
    }
}
