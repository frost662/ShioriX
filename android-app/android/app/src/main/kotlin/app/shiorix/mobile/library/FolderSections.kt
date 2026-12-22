package app.shiorix.mobile.library

import android.content.Context
import app.shiorix.mobile.backend.MediaContentType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Which section (manga, novels, anime) a folder belongs to. */
object FolderSections {
    private const val PREFS = "shiorix_folders"

    fun separate(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("bySection", true)

    fun setSeparate(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("bySection", value).apply()
    }

    /** Whether the folder has a tab in [section]. Unassigned, it belongs where its titles are. */
    fun shows(folder: FolderEntity, members: Collection<MediaContentType>, section: MediaContentType, separate: Boolean): Boolean =
        if (folder.contentTypes.isNotEmpty()) section in folder.contentTypes else !separate || section in members

    /** Whether a title of [type] can be put in the folder. An empty unassigned folder takes anything. */
    fun accepts(folder: FolderEntity, members: Collection<MediaContentType>, type: MediaContentType, separate: Boolean): Boolean = when {
        !separate -> true
        folder.contentTypes.isNotEmpty() -> type in folder.contentTypes
        else -> members.isEmpty() || type in members
    }

    fun parse(folder: JsonObject): Set<MediaContentType> =
        (folder["contentTypes"] as? JsonArray).orEmpty()
            .mapNotNull { name -> MediaContentType.entries.firstOrNull { it.name == name.jsonPrimitive.content } }
            .toSet()
}
