package br.com.kobbo.gara.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class HistoryItem(val url: String, val title: String, val visitedAt: Long)

data class Bookmark(val url: String, val title: String)

data class DownloadItem(
    val id: Long,
    val name: String,
    val uri: String?,
    val mime: String?,
    val size: Long,
    val status: Int,
    val createdAt: Long,
    /** Endereço de origem, para retomar. */
    val url: String? = null,
    /** Tamanho esperado (-1 se o servidor não disse). */
    val total: Long = -1,
    /** Bytes já gravados quando pausado ou interrompido. */
    val bytes: Long = 0,
) {
    companion object {
        const val RUNNING = 0
        const val DONE = 1
        const val FAILED = 2
        const val PAUSED = 3
    }
}

private class GaraDatabase(context: Context) : SQLiteOpenHelper(context, "gara.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE history (url TEXT PRIMARY KEY, title TEXT NOT NULL DEFAULT '', " +
                "visited_at INTEGER NOT NULL, visits INTEGER NOT NULL DEFAULT 1)"
        )
        db.execSQL("CREATE INDEX history_visited ON history (visited_at DESC)")
        db.execSQL(
            "CREATE TABLE bookmarks (url TEXT PRIMARY KEY, title TEXT NOT NULL, created_at INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE downloads (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, uri TEXT, " +
                "mime TEXT, size INTEGER NOT NULL DEFAULT 0, status INTEGER NOT NULL, created_at INTEGER NOT NULL)"
        )
        addDownloadResumeColumns(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) addDownloadResumeColumns(db)
    }

    // Versão 2: dados para pausar e retomar downloads.
    private fun addDownloadResumeColumns(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE downloads ADD COLUMN url TEXT")
        db.execSQL("ALTER TABLE downloads ADD COLUMN total INTEGER NOT NULL DEFAULT -1")
        db.execSQL("ALTER TABLE downloads ADD COLUMN bytes INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * Histórico, favoritos e downloads. Todas as funções bloqueiam: chame fora da thread principal.
 */
class LibraryRepository(context: Context) {

    private val db by lazy { GaraDatabase(context).writableDatabase }

    // ---- Histórico ----

    fun recordVisit(url: String, now: Long = System.currentTimeMillis()) {
        // Sem UPSERT: o SQLite do Android 8 não tem.
        db.execSQL("UPDATE history SET visited_at = ?, visits = visits + 1 WHERE url = ?", arrayOf<Any>(now, url))
        val changed = db.compileStatement("SELECT changes()").simpleQueryForLong()
        if (changed == 0L) {
            db.insert("history", null, ContentValues().apply {
                put("url", url)
                put("visited_at", now)
            })
        }
    }

    fun setTitle(url: String, title: String) {
        db.update("history", ContentValues().apply { put("title", title) }, "url = ?", arrayOf(url))
    }

    fun visited(urls: Array<String>): BooleanArray {
        if (urls.isEmpty()) return BooleanArray(0)
        val found = HashSet<String>()
        urls.toList().chunked(500).forEach { chunk ->
            val marks = chunk.joinToString(",") { "?" }
            db.rawQuery("SELECT url FROM history WHERE url IN ($marks)", chunk.toTypedArray()).use { c ->
                while (c.moveToNext()) found.add(c.getString(0))
            }
        }
        return BooleanArray(urls.size) { urls[it] in found }
    }

    fun history(query: String = "", limit: Int = 500): List<HistoryItem> {
        val like = "%${query.trim()}%"
        val sql = if (query.isBlank()) {
            "SELECT url, title, visited_at FROM history ORDER BY visited_at DESC LIMIT $limit"
        } else {
            "SELECT url, title, visited_at FROM history WHERE url LIKE ? OR title LIKE ? " +
                "ORDER BY visited_at DESC LIMIT $limit"
        }
        val args = if (query.isBlank()) null else arrayOf(like, like)
        return db.rawQuery(sql, args).use { c ->
            buildList { while (c.moveToNext()) add(HistoryItem(c.getString(0), c.getString(1), c.getLong(2))) }
        }
    }

    fun deleteHistory(url: String) {
        db.delete("history", "url = ?", arrayOf(url))
    }

    fun clearHistory() {
        db.delete("history", null, null)
    }

    // ---- Favoritos ----

    fun bookmarks(): List<Bookmark> =
        db.rawQuery("SELECT url, title FROM bookmarks ORDER BY created_at DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(Bookmark(c.getString(0), c.getString(1))) }
        }

    fun addBookmark(url: String, title: String) {
        db.insertWithOnConflict("bookmarks", null, ContentValues().apply {
            put("url", url)
            put("title", title)
            put("created_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeBookmark(url: String) {
        db.delete("bookmarks", "url = ?", arrayOf(url))
    }

    // ---- Downloads ----

    fun downloads(): List<DownloadItem> =
        db.rawQuery(
            "SELECT id, name, uri, mime, size, status, created_at, url, total, bytes " +
                "FROM downloads ORDER BY created_at DESC",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        DownloadItem(
                            id = c.getLong(0),
                            name = c.getString(1),
                            uri = c.getString(2),
                            mime = c.getString(3),
                            size = c.getLong(4),
                            status = c.getInt(5),
                            createdAt = c.getLong(6),
                            url = c.getString(7),
                            total = c.getLong(8),
                            bytes = c.getLong(9),
                        )
                    )
                }
            }
        }

    fun download(id: Long): DownloadItem? = downloads().firstOrNull { it.id == id }

    fun insertDownload(name: String, mime: String?, url: String?, total: Long, uri: String?): Long =
        db.insert("downloads", null, ContentValues().apply {
            put("name", name)
            put("mime", mime)
            put("url", url)
            put("total", total)
            put("uri", uri)
            put("status", DownloadItem.RUNNING)
            put("created_at", System.currentTimeMillis())
        })

    fun updateDownload(id: Long, status: Int, bytes: Long, total: Long? = null) {
        db.update("downloads", ContentValues().apply {
            put("status", status)
            put("bytes", bytes)
            if (total != null) put("total", total)
        }, "id = ?", arrayOf(id.toString()))
    }

    fun finishDownload(id: Long, status: Int, size: Long, uri: String?) {
        db.update("downloads", ContentValues().apply {
            put("status", status)
            put("size", size)
            put("bytes", size)
            if (uri != null) put("uri", uri)
        }, "id = ?", arrayOf(id.toString()))
    }

    /** Downloads que estavam rodando quando o app fechou ficam pausados. */
    fun pauseInterrupted(sizeOf: (String) -> Long) {
        downloads().filter { it.status == DownloadItem.RUNNING }.forEach { item ->
            updateDownload(item.id, DownloadItem.PAUSED, item.uri?.let(sizeOf) ?: 0)
        }
    }

    fun clearFinishedDownloads() {
        db.delete("downloads", "status != ?", arrayOf(DownloadItem.RUNNING.toString()))
    }

    fun deleteDownload(id: Long) {
        db.delete("downloads", "id = ?", arrayOf(id.toString()))
    }
}
