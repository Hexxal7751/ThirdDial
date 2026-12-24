package com.thirddial.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

const val DECLINE_TEXT = "Can't talk right now. I'll call you back."

enum class CallAction(val label: String) {
    ANSWER("Answer"),
    ANSWER_SPEAKER("Answer on speaker"),
    ANSWER_MUTED("Answer, mic muted"),
    DECLINE("Instant decline"),
    DECLINE_SMS("Decline with message"),
    SILENCE("Silence, let it ring"),
    SICNORP("Sicnorp it"),
}

enum class Choice(val label: String, val default: CallAction, val allowed: List<CallAction>) {
    ACCEPT("ACCEPT", CallAction.ANSWER, listOf(CallAction.ANSWER, CallAction.ANSWER_SPEAKER)),
    DECLINE("DECLINE", CallAction.DECLINE, listOf(CallAction.DECLINE, CallAction.DECLINE_SMS)),
    SICNORP("SICNORP", CallAction.SICNORP, listOf(CallAction.SICNORP)),
    AC("AC", CallAction.ANSWER_MUTED, CallAction.entries),
    CLINE("CLINE", CallAction.SILENCE, CallAction.entries),
}

fun numberKey(number: String): String {
    val digits = number.filter { it.isDigit() }
    return if (digits.length >= 5) digits.takeLast(10) else number.trim().lowercase()
}

object Prefs {
    private lateinit var store: SharedPreferences
    private var rev by mutableIntStateOf(0)

    fun init(c: Context) {
        store = c.getSharedPreferences("thirddial", Context.MODE_PRIVATE)
    }

    fun bool(key: String, default: Boolean = true): Boolean {
        rev
        return store.getBoolean(key, default)
    }

    fun int(key: String, default: Int): Int {
        rev
        return store.getInt(key, default)
    }

    fun str(key: String, default: String = ""): String {
        rev
        return store.getString(key, default) ?: default
    }

    fun set(key: String, value: Any) {
        val editor = store.edit()
        when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            else -> editor.putString(key, value.toString())
        }
        editor.apply()
        rev++
    }

    fun action(choice: Choice): CallAction {
        val saved = str("map_${choice.name}")
        return choice.allowed.firstOrNull { it.name == saved } ?: choice.default
    }

    fun logChoice(number: String, choice: Choice) {
        val old = JSONArray(str("choices", "[]"))
        val entry = JSONObject().put("n", number).put("t", System.currentTimeMillis()).put("c", choice.name)
        val out = JSONArray().put(entry)
        for (i in 0 until minOf(old.length(), 199)) out.put(old.get(i))
        set("choices", out.toString())
    }

    fun choices(): List<Triple<String, Long, String>> {
        val all = JSONArray(str("choices", "[]"))
        return (0 until all.length()).map { all.getJSONObject(it) }
            .map { Triple(it.getString("n"), it.getLong("t"), it.getString("c")) }
    }
}