package com.thirddial.app.data

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import android.provider.BlockedNumberContract.BlockedNumbers
import android.provider.CallLog.Calls
import android.telephony.TelephonyManager
import org.json.JSONObject

data class LogEntry(
    val id: Long, val number: String, val name: String?, val photo: String?,
    val type: Int, val date: Long, val duration: Long, val choice: String?,
)

object CallHistory {
    fun load(c: Context): List<LogEntry> {
        val people = ContactsRepo.all(c).flatMap { p -> p.numbers.map { numberKey(it) to p } }.toMap()
        val choices = Prefs.choices()
        val uri = Calls.CONTENT_URI.buildUpon().appendQueryParameter(Calls.LIMIT_PARAM_KEY, "500").build()
        val columns = arrayOf(Calls._ID, Calls.NUMBER, Calls.TYPE, Calls.DATE, Calls.DURATION)
        return c.query(uri, columns, sort = "${Calls.DATE} DESC") {
            val number = it.getString(1) ?: ""
            val date = it.getLong(3)
            val key = numberKey(number)
            val choice = choices.firstOrNull { (n, t, _) ->
                numberKey(n) == key && t - date in -5_000L..180_000L
            }?.third
            LogEntry(
                it.getLong(0), number, people[key]?.name, people[key]?.photo,
                it.getInt(2), date, it.getLong(4), choice,
            )
        }
    }

    fun delete(c: Context, ids: List<Long>): Boolean = runCatching {
        c.contentResolver.delete(Calls.CONTENT_URI, "${Calls._ID} IN (${ids.joinToString(",")})", null)
    }.isSuccess

    fun label(type: Int): String = when (type) {
        Calls.INCOMING_TYPE -> "Incoming"
        Calls.OUTGOING_TYPE -> "Outgoing"
        Calls.MISSED_TYPE -> "Missed"
        Calls.REJECTED_TYPE -> "Rejected"
        Calls.BLOCKED_TYPE -> "Blocked"
        else -> "Call"
    }
}

data class BlockedEntry(val number: String, val label: String, val since: Long)

object Blocked {
    private fun meta() = JSONObject(Prefs.str("blockedMeta", "{}"))

    fun all(c: Context): List<BlockedEntry> {
        val meta = meta()
        val map = linkedMapOf<String, BlockedEntry>()
        meta.keys().forEach { key ->
            val o = meta.getJSONObject(key)
            map[key] = BlockedEntry(o.getString("n"), o.optString("l"), o.optLong("t"))
        }
        c.query(BlockedNumbers.CONTENT_URI, arrayOf(BlockedNumbers.COLUMN_ORIGINAL_NUMBER)) { it.getString(0) ?: "" }
            .filter { it.isNotBlank() }
            .forEach { map.getOrPut(numberKey(it)) { BlockedEntry(it, "", 0) } }
        return map.values.sortedByDescending { it.since }
    }

    fun add(c: Context, number: String, label: String = "") {
        val key = numberKey(number)
        if (key.isBlank()) return
        val meta = meta()
        val since = meta.optJSONObject(key)?.optLong("t") ?: System.currentTimeMillis()
        meta.put(key, JSONObject().put("n", number.trim()).put("l", label).put("t", since))
        Prefs.set("blockedMeta", meta.toString())
        runCatching {
            if (!BlockedNumberContract.isBlocked(c, number)) {
                val values = ContentValues().apply { put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number.trim()) }
                c.contentResolver.insert(BlockedNumbers.CONTENT_URI, values)
            }
        }
    }

    fun remove(c: Context, number: String) {
        val meta = meta()
        meta.remove(numberKey(number))
        Prefs.set("blockedMeta", meta.toString())
        runCatching { BlockedNumberContract.unblock(c, number) }
    }

    fun isBlocked(c: Context, number: String?): Boolean {
        if (number.isNullOrBlank()) return false
        val emergency = runCatching {
            c.getSystemService(TelephonyManager::class.java).isEmergencyNumber(number)
        }.getOrDefault(false)
        if (emergency) return false
        return meta().has(numberKey(number)) ||
            runCatching { BlockedNumberContract.isBlocked(c, number) }.getOrDefault(false)
    }
}