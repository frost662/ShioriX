package app.shiorix.mobile.core

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File

/**
 * The names paired devices gave their titles. Many sources leave the name off a title's details, and the core only
 * asks for details by address, so this is where the name of a synced title comes from.
 */
internal object SyncTitles {
    private const val TAG = "SyncTitles"
    private const val RELOAD_MS = 60_000L
    private var titles: Map<String, String> = emptyMap()
    private var loadedAt = 0L

    @Synchronized
    fun find(context: Context, packageName: String, externalId: String): String? {
        val key = "$packageName\u001f$externalId"
        titles[key]?.let { return it }
        if (System.currentTimeMillis() - loadedAt < RELOAD_MS) return null
        runCatching { titles = read(context) }.onFailure { Log.w(TAG, "couldn't read synced titles", it) }
        loadedAt = System.currentTimeMillis()
        return titles[key]
    }

    // Read from a snapshot: opening the core's live database from a second SQLite could damage it.
    private fun read(context: Context): Map<String, String> = runBlocking {
        val made = Core.query(context, "mutation Snapshot { createDatabaseBackup { name path } }")["createDatabaseBackup"]!!.jsonObject
        val name = made["name"]!!.jsonPrimitive.content
        try {
            val file = made["path"]?.jsonPrimitive?.contentOrNull?.let(::File)?.takeIf { it.isFile }
                ?: File(context.filesDir, "tsunagu/backups/$name")
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery("SELECT key, value FROM sync_registers WHERE kind = 'title' AND field = 'info'", null).use { c ->
                    buildMap {
                        while (c.moveToNext()) {
                            val info = Json.parseToJsonElement(c.getString(1)) as? JsonObject ?: continue
                            info["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { put(c.getString(0), it) }
                        }
                    }
                }
            }
        } finally {
            runCatching {
                Core.query(context, "mutation Drop(\$n: String!) { deleteDatabaseBackup(name: \$n) }", buildJsonObject { put("n", name) })
            }
        }
    }
}
