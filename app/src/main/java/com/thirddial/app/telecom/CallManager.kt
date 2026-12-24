package com.thirddial.app.telecom

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.thirddial.app.App
import com.thirddial.app.data.CallAction
import com.thirddial.app.data.Choice
import com.thirddial.app.data.DECLINE_TEXT
import com.thirddial.app.data.Prefs
import com.thirddial.app.features.calling.InCallActivity
import com.thirddial.app.toast

object Phone {
    fun sims(c: Context): List<PhoneAccountHandle> = runCatching {
        c.getSystemService(TelecomManager::class.java).callCapablePhoneAccounts.toList()
    }.getOrDefault(emptyList())

    fun simLabel(c: Context, handle: PhoneAccountHandle?): String = runCatching {
        c.getSystemService(TelecomManager::class.java).getPhoneAccount(handle!!).label.toString()
    }.getOrDefault("")

    fun call(c: Context, number: String) {
        if (number.isBlank()) return
        if (c.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            c.toast("Allow phone access in Setup first")
            return
        }
        val telecom = c.getSystemService(TelecomManager::class.java)
        if (number.endsWith("#") && runCatching { telecom.handleMmi(number) }.getOrDefault(false)) return
        val extras = Bundle()
        sims(c).getOrNull(Prefs.int("sim", -1))?.let {
            extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it)
        }
        if (Prefs.bool("speakerStart", false)) {
            extras.putBoolean(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, true)
        }
        val uri = if (number == "voicemail") Uri.fromParts("voicemail", "", null)
        else Uri.fromParts("tel", number, null)
        runCatching { telecom.placeCall(uri, extras) }.onFailure { c.toast("Couldn't place the call") }
    }
}

object Ringer {
    private var player: MediaPlayer? = null

    fun ring(c: Context, sicnorp: Boolean) {
        stop(c)
        val mode = c.getSystemService(AudioManager::class.java).ringerMode
        if (mode == AudioManager.RINGER_MODE_SILENT) return
        if (!sicnorp || Prefs.bool("sicnorpHaptics")) vibrate(c)
        if (mode != AudioManager.RINGER_MODE_NORMAL) return
        if (sicnorp) {
            play(c, Prefs.str("sicnorpTone"), Settings.System.DEFAULT_NOTIFICATION_URI, Prefs.int("sicnorpVolume", 80) / 100f)
        } else {
            play(c, Prefs.str("ringtone"), Settings.System.DEFAULT_RINGTONE_URI, 1f)
        }
    }

    private fun vibrate(c: Context) {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()
        @Suppress("DEPRECATION")
        c.getSystemService(Vibrator::class.java)
            .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 800), 0), attributes)
    }

    fun play(c: Context, chosen: String, fallback: Uri, volume: Float, loop: Boolean = true) {
        player?.release()
        fun make(uri: Uri): MediaPlayer? = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                setDataSource(c, uri)
                isLooping = loop
                setVolume(volume, volume)
                prepare()
                start()
            }
        }.getOrNull()
        player = (if (chosen.isNotEmpty()) make(Uri.parse(chosen)) else null) ?: make(fallback)
    }

    fun stop(c: Context) {
        player?.release()
        player = null
        c.getSystemService(Vibrator::class.java).cancel()
    }
}

object CallManager {
    var service: InCallService? = null
    private val calls = mutableListOf<Call>()
    var rev by mutableIntStateOf(0)
        private set
    var audio by mutableStateOf<CallAudioState?>(null)
    var sicnorpLeft by mutableIntStateOf(0)
        private set
    var silenced by mutableStateOf(false)
        private set
    var uiVisible = false

    private var sicnorpCall: Call? = null
    private var muteOnAnswer: Call? = null
    private var speakerOnAnswer: Call? = null
    private var wake: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private val ctx: Context get() = App.app

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) { changed(call) }
        override fun onDetailsChanged(call: Call, details: Call.Details) { refresh() }
        override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: List<Call>) { refresh() }
        override fun onChildrenChanged(call: Call, children: List<Call>) { refresh() }
        override fun onParentChanged(call: Call, parent: Call?) { refresh() }
    }

    fun add(call: Call) {
        calls.add(call)
        call.registerCallback(callback)
        if (call.state == Call.STATE_RINGING) {
            silenced = false
            val busy = calls.any { it !== call && it.state != Call.STATE_DISCONNECTED }
            val quiet = call.details.extras?.getBoolean(Call.EXTRA_SILENT_RINGING_REQUESTED) == true
            if (!busy && !quiet) Ringer.ring(ctx, false)
            if (App.visible) openUi()
        } else {
            openUi()
        }
        refresh()
    }

    fun remove(call: Call) {
        call.unregisterCallback(callback)
        calls.remove(call)
        if (call == sicnorpCall) {
            endSicnorp()
            if (Prefs.bool("notifySicnorp")) Notes.sicnorp(ctx, "The caller left the state of uncertainty.")
        }
        if (calls.none { it.state == Call.STATE_RINGING }) {
            Ringer.stop(ctx)
            silenced = false
        }
        refresh()
    }

    fun reset() {
        endSicnorp()
        Ringer.stop(ctx)
        calls.clear()
        service = null
        silenced = false
        refresh()
    }

    private fun changed(call: Call) {
        if (call.state != Call.STATE_RINGING) {
            if (call == sicnorpCall) endSicnorp()
            if (calls.none { it.state == Call.STATE_RINGING }) Ringer.stop(ctx)
        }
        if (call.state == Call.STATE_ACTIVE) {
            if (call == muteOnAnswer) {
                muteOnAnswer = null
                service?.setMuted(true)
            }
            if (call == speakerOnAnswer) {
                speakerOnAnswer = null
                service?.setAudioRoute(CallAudioState.ROUTE_SPEAKER)
            }
        }
        refresh()
    }

    fun refresh() {
        rev++
        Notes.update(ctx)
        FloatingCall.update(ctx)
    }

    private fun top() = calls.filter { it.parent == null && it.state != Call.STATE_DISCONNECTED }

    fun primary(): Call? {
        val list = top()
        return list.firstOrNull { it.state == Call.STATE_RINGING }
            ?: list.firstOrNull { it.state != Call.STATE_HOLDING }
            ?: list.firstOrNull()
    }

    fun held(): Call? {
        val main = primary()
        return top().firstOrNull { it.state == Call.STATE_HOLDING && it != main }
    }

    fun number(call: Call): String = call.details.handle?.schemeSpecificPart.orEmpty()

    fun openUi() {
        runCatching {
            ctx.startActivity(Intent(ctx, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun choose(choice: Choice) {
        val call = calls.firstOrNull { it.state == Call.STATE_RINGING } ?: return
        val action = Prefs.action(choice)
        Prefs.logChoice(number(call), choice)
        if (choice == Choice.SICNORP) ctx.toast("Congratulations. You chose the third option.")
        if (choice == Choice.CLINE) ctx.toast("Cline: ${action.label}. Not blocked.")
        perform(action, call)
    }

    private fun perform(action: CallAction, call: Call) {
        when (action) {
            CallAction.ANSWER -> answer(call)
            CallAction.ANSWER_SPEAKER -> { speakerOnAnswer = call; answer(call) }
            CallAction.ANSWER_MUTED -> { muteOnAnswer = call; answer(call) }
            CallAction.DECLINE -> { stopRinging(); call.reject(false, null) }
            CallAction.DECLINE_SMS -> { stopRinging(); call.reject(true, Prefs.str("declineText", DECLINE_TEXT)) }
            CallAction.SILENCE -> { stopRinging(); silenced = true; refresh() }
            CallAction.SICNORP -> sicnorp(call)
        }
    }

    private fun stopRinging() {
        endSicnorp()
        Ringer.stop(ctx)
    }

    private fun answer(call: Call) {
        stopRinging()
        call.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun silence() {
        Ringer.stop(ctx)
    }

    fun unsilence() {
        endSicnorp()
        silenced = false
        Ringer.ring(ctx, false)
        refresh()
    }

    private fun sicnorp(call: Call) {
        if (!Prefs.bool("sicnorpOn")) {
            ctx.toast("Sicnorp is switched off in Settings")
            return
        }
        stopRinging()
        silenced = true
        sicnorpCall = call
        sicnorpLeft = Prefs.int("sicnorpDelay", 10)
        wake = ctx.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "thirddial:sicnorp")
            .apply { acquire((sicnorpLeft + 2) * 1000L) }
        handler.postDelayed(tick, 1000)
        if (Prefs.bool("notifySicnorp")) Notes.sicnorp(ctx, "Deciding not to decide: $sicnorpLeft seconds.")
        refresh()
    }

    private val tick = object : Runnable {
        override fun run() {
            val call = sicnorpCall ?: return
            sicnorpLeft -= 1
            if (sicnorpLeft > 0) {
                handler.postDelayed(this, 1000)
                return
            }
            sicnorpCall = null
            when (Prefs.str("sicnorpAfter", "Ring again")) {
                "Answer" -> answer(call)
                "Decline" -> call.reject(false, null)
                "Ring again" -> {
                    silenced = false
                    Ringer.ring(ctx, true)
                    val seconds = Prefs.int("sicnorpRing", 0)
                    if (seconds > 0) handler.postDelayed(quieten, seconds * 1000L)
                }
            }
            refresh()
        }
    }

    private val quieten = Runnable {
        Ringer.stop(ctx)
        silenced = true
        refresh()
    }

    private fun endSicnorp() {
        handler.removeCallbacks(tick)
        handler.removeCallbacks(quieten)
        sicnorpCall = null
        sicnorpLeft = 0
        wake?.takeIf { it.isHeld }?.release()
        wake = null
    }

    fun end(call: Call?) { call?.disconnect() }
    fun toggleMute() { service?.setMuted(audio?.isMuted != true) }
    fun route(route: Int) { service?.setAudioRoute(route) }

    fun toggleSpeaker() {
        route(
            if (audio?.route == CallAudioState.ROUTE_SPEAKER) CallAudioState.ROUTE_WIRED_OR_EARPIECE
            else CallAudioState.ROUTE_SPEAKER
        )
    }

    fun toggleHold(call: Call) {
        if (call.state == Call.STATE_HOLDING) call.unhold() else call.hold()
    }

    fun canMerge(call: Call): Boolean =
        call.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) || call.conferenceableCalls.isNotEmpty()

    fun merge(call: Call) {
        val other = call.conferenceableCalls.firstOrNull()
        if (other != null) call.conference(other) else call.mergeConference()
    }
}