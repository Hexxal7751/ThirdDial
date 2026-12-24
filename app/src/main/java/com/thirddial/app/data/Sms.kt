package com.thirddial.app.data

import android.app.Activity
import android.app.PendingIntent
import android.app.Service
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SmsManager
import android.widget.Toast
import com.thirddial.app.telecom.Notes

data class Message(val thread: Long, val address: String, val body: String, val date: Long, val type: Int)

object SmsRepo {
    fun isDefault(c: Context): Boolean =
        c.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_SMS)

    fun all(c: Context): List<Message> {
        val columns = arrayOf(
            Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY,
            Telephony.Sms.DATE, Telephony.Sms.TYPE,
        )
        return c.query(Telephony.Sms.CONTENT_URI, columns, sort = "${Telephony.Sms.DATE} DESC") {
            Message(it.getLong(0), it.getString(1) ?: "", it.getString(2) ?: "", it.getLong(3), it.getInt(4))
        }
    }

    fun markRead(c: Context, thread: Long) {
        runCatching {
            val values = ContentValues().apply { put(Telephony.Sms.READ, 1) }
            c.contentResolver.update(
                Telephony.Sms.CONTENT_URI, values,
                "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.READ}=0", arrayOf("$thread"),
            )
        }
    }

    fun send(c: Context, number: String, text: String): Boolean = runCatching {
        val manager = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java)
        else @Suppress("DEPRECATION") SmsManager.getDefault()
        var row: Uri? = null
        if (isDefault(c)) {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, number)
                put(Telephony.Sms.BODY, text)
                put(Telephony.Sms.DATE, System.currentTimeMillis())
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            }
            row = c.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
        }
        val parts = manager.divideMessage(text)
        val sent = ArrayList(parts.indices.map { i ->
            PendingIntent.getBroadcast(
                c, (System.nanoTime() + i).toInt(),
                Intent(c, SmsSentReceiver::class.java).setData(row).putExtra("last", i == parts.lastIndex),
                PendingIntent.FLAG_IMMUTABLE,
            )
        })
        manager.sendMultipartTextMessage(number, null, parts, sent, null)
    }.isSuccess
}

class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ok = resultCode == Activity.RESULT_OK
        intent.data?.let { row ->
            val type = if (ok) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_FAILED
            val values = ContentValues().apply { put(Telephony.Sms.TYPE, type) }
            runCatching { context.contentResolver.update(row, values, null, null) }
        }
        if (!ok) Toast.makeText(context, "SMS failed to send", Toast.LENGTH_LONG).show()
        else if (intent.getBooleanExtra("last", false)) Toast.makeText(context, "SMS sent", Toast.LENGTH_SHORT).show()
    }
}

class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val from = parts.firstOrNull()?.displayOriginatingAddress ?: return
        val body = parts.joinToString("") { it.displayMessageBody.orEmpty() }
        runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, from)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, System.currentTimeMillis())
                put(Telephony.Sms.READ, 0)
            }
            context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
        }
        if (Prefs.bool("notifySms")) Notes.message(context, from, body)
    }
}

class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Notes.message(context, "", "An MMS arrived. Third Dial can't download it; switch default SMS app for MMS.")
    }
}

class RespondViaMessageService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val number = intent?.data?.schemeSpecificPart?.substringBefore('?')
        val text = intent?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        if (!number.isNullOrBlank() && !text.isNullOrBlank()) SmsRepo.send(this, number, text)
        stopSelf(startId)
        return START_NOT_STICKY
    }
}