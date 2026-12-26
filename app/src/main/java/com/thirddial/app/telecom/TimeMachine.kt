package com.thirddial.app.telecom

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.thirddial.app.data.ContactsRepo
import com.thirddial.app.data.Prefs
import com.thirddial.app.data.numberKey
import com.thirddial.app.features.sicnorp.FutureCallActivity
import org.json.JSONArray
import org.json.JSONObject

const val SICNORP_TEXT = "Sicnorp! Your call has been sent to the future. I'll pick it up in {time} and call you back."

fun minutesLabel(minutes: Int): String = if (minutes < 60) "$minutes min" else "${minutes / 60} hour"

data class Trip(
    val id: Long, val number: String, val name: String,
    val sent: Long, val due: Long, val arrived: Boolean = false,
)

object TimeMachine {
    var trips by mutableStateOf<List<Trip>>(emptyList())
        private set

    fun message(minutes: Int): String =
        Prefs.str("sicnorpText", SICNORP_TEXT).replace("{time}", minutesLabel(minutes))

    fun restore(c: Context) {
        val saved = JSONArray(Prefs.str("trips", "[]"))
        trips = (0 until saved.length()).map { saved.getJSONObject(it) }.map {
            Trip(
                it.getLong("id"), it.getString("number"), it.getString("name"),
                it.getLong("sent"), it.getLong("due"), it.getBoolean("arrived"),
            )
        }
        trips.filter { !it.arrived && it.due > System.currentTimeMillis() }.forEach { schedule(c, it) }
    }

    private fun save(list: List<Trip>) {
        trips = list.sortedBy { it.due }
        val out = JSONArray()
        trips.forEach {
            out.put(
                JSONObject().put("id", it.id).put("number", it.number).put("name", it.name)
                    .put("sent", it.sent).put("due", it.due).put("arrived", it.arrived)
            )
        }
        Prefs.set("trips", out.toString())
    }

    private fun link(c: Context, path: String): PendingIntent = PendingIntent.getBroadcast(
        c, 0,
        Intent(c, ArrivalReceiver::class.java).setData(Uri.parse("thirddial://trip/$path")),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun schedule(c: Context, trip: Trip) {
        val alarms = c.getSystemService(AlarmManager::class.java)
        val pending = link(c, "${trip.id}")
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trip.due, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trip.due, pending)
        }
    }

    fun send(c: Context, number: String, minutes: Int) {
        cancelFor(c, number)
        val now = System.currentTimeMillis()
        val name = ContactsRepo.lookup(c, number)?.name ?: number
        val trip = Trip(now, number, name, now, now + minutes * 60_000L)
        save(trips + trip)
        schedule(c, trip)
    }

    fun find(id: Long): Trip? = trips.firstOrNull { it.id == id }

    fun pendingFor(number: String): Trip? = trips.firstOrNull { numberKey(it.number) == numberKey(number) }

    fun cancel(c: Context, trip: Trip) {
        c.getSystemService(AlarmManager::class.java).cancel(link(c, "${trip.id}"))
        c.getSystemService(NotificationManager::class.java).cancel(trip.id.toInt())
        save(trips.filter { it.id != trip.id })
    }

    fun cancelFor(c: Context, number: String) {
        trips.filter { numberKey(it.number) == numberKey(number) }.forEach { cancel(c, it) }
    }

    fun callNow(c: Context, trip: Trip) {
        cancel(c, trip)
        Phone.call(c, trip.number)
    }

    fun again(c: Context, trip: Trip) {
        c.getSystemService(NotificationManager::class.java).cancel(trip.id.toInt())
        val minutes = Prefs.int("sicnorpMinutes", 5)
        val later = trip.copy(due = System.currentTimeMillis() + minutes * 60_000L, arrived = false)
        save(trips.map { if (it.id == trip.id) later else it })
        schedule(c, later)
    }

    fun catchUp(c: Context) {
        trips.filter { !it.arrived && it.due <= System.currentTimeMillis() }.forEach { arrive(c, it.id) }
    }

    fun arrive(c: Context, id: Long) {
        val trip = find(id) ?: return
        if (CallManager.primary() != null) {
            // Already on a call, so try again shortly.
            val later = trip.copy(due = System.currentTimeMillis() + 120_000L)
            save(trips.map { if (it.id == id) later else it })
            schedule(c, later)
            return
        }
        save(trips.map { if (it.id == id) it.copy(arrived = true) else it })

        val tone = Prefs.str("sicnorpTone").ifEmpty { Settings.System.DEFAULT_RINGTONE_URI.toString() }
        val vibrate = Prefs.bool("sicnorpHaptics")
        val channelId = "future-${(tone + vibrate).hashCode()}"
        val channel = NotificationChannel(channelId, "Calls from the future", NotificationManager.IMPORTANCE_HIGH)
        channel.setSound(
            Uri.parse(tone),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build(),
        )
        channel.enableVibration(vibrate)
        if (vibrate) channel.vibrationPattern = longArrayOf(0, 700, 300, 700, 1200)
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)

        fun screen(answer: Boolean): PendingIntent = PendingIntent.getActivity(
            c, 0,
            Intent(c, FutureCallActivity::class.java)
                .setData(Uri.parse("thirddial://future/$id/$answer"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(c, channelId)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle("Call from the future: ${trip.name}")
            .setContentText("You Sicnorped this. Answer to call them back.")
            .setCategory(Notification.CATEGORY_CALL)
            .setContentIntent(screen(false))
            .setFullScreenIntent(screen(false), true)
            .setTimeoutAfter(45_000)
            .addAction(Notification.Action.Builder(null as Icon?, "Call back", screen(true)).build())
            .addAction(Notification.Action.Builder(null as Icon?, "Send further", link(c, "$id/again")).build())
            .build()
        notification.flags = notification.flags or Notification.FLAG_INSISTENT
        runCatching { manager.notify(id.toInt(), notification) }
    }
}

class ArrivalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val parts = intent.data?.pathSegments ?: return
        val id = parts.getOrNull(0)?.toLongOrNull() ?: return
        if (parts.getOrNull(1) == "again") TimeMachine.find(id)?.let { TimeMachine.again(context, it) }
        else TimeMachine.arrive(context, id)
    }
}

class RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        TimeMachine.catchUp(context)
    }
}