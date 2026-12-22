package app.shiorix.mobile.library

import app.shiorix.mobile.backend.MediaContentType.ANIME
import app.shiorix.mobile.backend.MediaContentType.MANGA
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderSectionsTest {
    private val unassigned = FolderEntity(name = "General")

    @Test
    fun anAssignedFolderShowsOnlyInItsSections() {
        val anime = FolderEntity(name = "A", contentTypes = setOf(ANIME))
        assertTrue(FolderSections.shows(anime, listOf(MANGA), ANIME, true))
        assertFalse(FolderSections.shows(anime, listOf(MANGA), MANGA, true))
    }

    @Test
    fun anUnassignedFolderFollowsItsTitles() {
        assertTrue(FolderSections.shows(unassigned, listOf(MANGA), MANGA, true))
        assertFalse(FolderSections.shows(unassigned, listOf(MANGA), ANIME, true))
        assertTrue(FolderSections.shows(unassigned, emptyList(), ANIME, false))
    }
}
