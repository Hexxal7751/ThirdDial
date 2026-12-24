package com.thirddial.app.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallScreeningService
import android.telecom.CallScreeningService.CallResponse
import android.telecom.InCallService
import android.telecom.TelecomManager
import com.thirddial.app.MainActivity
import com.thirddial.app.data.Blocked
import com.thirddial.app.data.Choice
import com.thirddial.app.data.ContactsRepo
import com.thirddial.app.data.Prefs
import com.thirddial.app.features.calling.InCallActivity

class ThirdDialInCallService : InCallService() {
    override fun onCallAdded(call: Call) {
        CallManager.service = this
        CallManager.add(call)
    }

    override fun onCallRemoved(call: Call) {
        CallManager.remove(call)
    }

    override fun onCallAudioStateChanged(state: CallAudioState?) {
        CallManager.audio = state
        CallManager.refresh()
    }

    override fun onSilenceRinger() {
        CallManager.silence()
    }

    override fun onBringToForeground(showDialpad: Boolean) {
        CallManager.openUi()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        CallManager.reset()
        return super.onUnbind(intent)
    }
}

class ScreeningService : CallScreeningService() {
    override fun onScreenCall(callDetails: Call.Details) {
        val blocked = callDetails.callDirection == Call.Details.DIRECTION_INCOMING &&
            Blocked.isBlocked(this, callDetails.handle?.schemeSpecificPart)
        val response = CallResponse.Builder()
        if (blocked) response.setDisallowCall(true).setRejectCall(true).setSkipNotification(true)
        respondToCall(callDetails, response.build())
    }
}

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val action = intent.action) {
            "MUTE" -> CallManager.toggleMute()
            "SPEAKER" -> CallManager.toggleSpeaker()
            "END" -> CallManager.end(CallManager.primary())
            else -> Choice.entries.firstOrNull { it.name == action }?.let { CallManager.choose(it) }
        }
    }
}

class MissedCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Notes.missed(
            context,
            intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT, 0),
            intent.getStringExtra(TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER),
        )
    }
}

object Notes {
    private const val CALL = 1
    private const val MISSED = 2
    private const val SICNORP = 3

    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun channels(c: Context) {
        fun make(id: String, name: String, level: Int, silent: Boolean = true) {
            val channel = NotificationChannel(id, name, level)
            if (silent) {
                channel.setSound(null, null)
                channel.enableVibration(false)
            }
            manager(c).createNotificationChannel(channel)
        }
        make("incoming", "Incoming calls", NotificationManager.IMPORTANCE_HIGH)
        make("quiet", "Incoming (floating card shown)", NotificationManager.IMPORTANCE_LOW)
        make("ongoing", "Ongoing calls", NotificationManager.IMPORTANCE_LOW)
        make("missed", "Missed calls", NotificationManager.IMPORTANCE_DEFAULT, false)
        make("sicnorp", "Sicnorp", NotificationManager.IMPORTANCE_DEFAULT)
        make("sms", "Messages", NotificationManager.IMPORTANCE_HIGH, false)
    }

    private fun post(c: Context, id: Int, notification: Notification) {
        runCatching { manager(c).notify(id, notification) }
    }

    private fun open(c: Context, code: Int, intent: Intent): PendingIntent = PendingIntent.getActivity(
        c, code, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(c: Context, name: String, title: String): Notification.Action {
        val intent = Intent(c, CallActionReceiver::class.java).setAction(name)
        val pending = PendingIntent.getBroadcast(c, name.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(null as Icon?, title, pending).build()
    }

    fun update(c: Context) {
        val call = CallManager.primary()
        if (call == null) {
            manager(c).cancel(CALL)
            return
        }
        val ringing = call.state == Call.STATE_RINGING
        if (!ringing && !Prefs.bool("notifyOngoing")) {
            manager(c).cancel(CALL)
            return
        }
        val number = CallManager.number(call)
        val who = ContactsRepo.lookup(c, number)?.name ?: number.ifEmpty { "Private number" }
        val screen = open(c, 0, Intent(c, InCallActivity::class.java))
        val channel = if (!ringing) "ongoing" else if (FloatingCall.wanted(c)) "quiet" else "incoming"
        val builder = Notification.Builder(c, channel)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(who)
            .setContentIntent(screen)
            .setCategory(Notification.CATEGORY_CALL)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
        if (ringing) {
            builder.setContentText("A call has entered the pleccative zone")
                .setFullScreenIntent(screen, true)
                .addAction(action(c, "ACCEPT", "Accept"))
                .addAction(action(c, "DECLINE", "Decline"))
                .addAction(action(c, "SICNORP", "Sicnorp"))
        } else {
            val muted = CallManager.audio?.isMuted == true
            builder.setContentText(if (call.state == Call.STATE_HOLDING) "On hold" else "Ongoing call")
                .addAction(action(c, "MUTE", if (muted) "Unmute" else "Mute"))
                .addAction(action(c, "SPEAKER", "Speaker"))
                .addAction(action(c, "END", "End"))
            if (call.state == Call.STATE_ACTIVE) {
                builder.setUsesChronometer(true).setWhen(call.details.connectTimeMillis).setShowWhen(true)
            }
        }
        post(c, CALL, builder.build())
    }

    fun missed(c: Context, count: Int, number: String?) {
        if (count <= 0 || !Prefs.bool("notifyMissed")) {
            manager(c).cancel(MISSED)
            return
        }
        val who = number?.let { ContactsRepo.lookup(c, it)?.name ?: it } ?: "Unknown"
        val intent = Intent(c, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW).setType("vnd.android.cursor.dir/calls")
        post(
            c, MISSED,
            Notification.Builder(c, "missed")
                .setSmallIcon(android.R.drawable.sym_call_missed)
                .setContentTitle(if (count == 1) "Missed call" else "$count missed calls")
                .setContentText(who)
                .setContentIntent(open(c, 1, intent))
                .setAutoCancel(true).build(),
        )
    }

    fun sicnorp(c: Context, text: String) {
        post(
            c, SICNORP,
            Notification.Builder(c, "sicnorp")
                .setSmallIcon(android.R.drawable.sym_action_call)
                .setContentTitle("Sicnorp").setContentText(text)
                .setAutoCancel(true).setTimeoutAfter(15_000).build(),
        )
    }

    fun message(c: Context, from: String, body: String) {
        val intent = Intent(c, MainActivity::class.java)
        if (from.isNotEmpty()) {
            intent.setAction(Intent.ACTION_SENDTO).setData(Uri.fromParts("smsto", from, null))
        }
        post(
            c, from.hashCode(),
            Notification.Builder(c, "sms")
                .setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle(from.ifEmpty { "Messages" }).setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(open(c, from.hashCode(), intent))
                .setAutoCancel(true).build(),
        )
    }
}