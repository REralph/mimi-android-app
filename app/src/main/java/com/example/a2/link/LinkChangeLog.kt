package com.example.a2.link

import android.content.Context

/** Where the log is kept between runs; a fake one keeps it in memory for the unit tests. */
interface LinkChangeStorage {
    fun getLong(key: String): Long
    fun putLong(key: String, value: Long)
    fun getText(key: String): String?
    fun putText(key: String, value: String)
}

/**
 * Two small memories that let the phone and the desktop agree after the desktop has been out of reach and edited things meanwhile:
 *
 *  - **When the phone last changed each event and task** ([touch] / [stampOf]). Whenever the phone's own screens save, complete or
 *    delete one, the repositories stamp it. A change the desktop made while it couldn't reach the phone carries the moment it was made;
 *    if the phone's copy was changed *after* that, the phone's later change wins and the desktop's is dropped (and told why) — the
 *    most recent change on either side is the one kept.
 *  - **Which "add" requests were already made** ([alreadyHandled] / [remember]). The desktop gives every add a request id; if the
 *    answer was lost and it sends the same add again, the phone sees the id and does not add it twice.
 */
class LinkChangeLog(private val storage: LinkChangeStorage) {
    /** When the phone last changed the item under [key] (see [eventKey], [taskKey]); 0 if never recorded. */
    @Synchronized
    fun stampOf(key: String): Long = storage.getLong("t:$key")

    @Synchronized
    fun touch(key: String, atMillis: Long = System.currentTimeMillis()) {
        storage.putLong("t:$key", atMillis)
    }

    @Synchronized
    fun alreadyHandled(requestId: String): Boolean = requestId in handled()

    @Synchronized
    fun remember(requestId: String) {
        val kept = (handled() - requestId + requestId).takeLast(MAX_REMEMBERED)
        storage.putText("requests", kept.joinToString("\n"))
    }

    private fun handled(): List<String> = storage.getText("requests")?.split('\n')?.filter { it.isNotEmpty() } ?: emptyList()

    companion object {
        private const val MAX_REMEMBERED = 300

        fun eventKey(id: Long) = "event:$id"
        fun taskKey(id: Long) = "task:$id"

        @Volatile
        private var instance: LinkChangeLog? = null

        fun getInstance(context: Context): LinkChangeLog =
            instance ?: synchronized(this) {
                instance ?: LinkChangeLog(PrefsLinkChangeStorage(context.applicationContext)).also { instance = it }
            }
    }
}

private class PrefsLinkChangeStorage(context: Context) : LinkChangeStorage {
    private val prefs = context.getSharedPreferences("link_changes", Context.MODE_PRIVATE)
    override fun getLong(key: String): Long = prefs.getLong(key, 0L)
    override fun putLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
    }
    override fun getText(key: String): String? = prefs.getString(key, null)
    override fun putText(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
}
