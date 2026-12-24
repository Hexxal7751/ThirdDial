package com.thirddial.app.telecom

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.telecom.Call
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.thirddial.app.data.Choice
import com.thirddial.app.data.ContactsRepo
import com.thirddial.app.data.Prefs

object FloatingCall {
    private var view: View? = null
    private var shown = ""
    private var top = 90

    fun wanted(c: Context): Boolean =
        Prefs.bool("overlay") && Settings.canDrawOverlays(c) &&
            !c.getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
            c.getSystemService(PowerManager::class.java).isInteractive

    fun update(c: Context) {
        val call = CallManager.primary()
        if (call == null || CallManager.uiVisible || !wanted(c) || call.state == Call.STATE_SELECT_PHONE_ACCOUNT) {
            hide(c)
            return
        }
        val key = "${call.hashCode()} ${call.state} ${CallManager.audio?.isMuted} ${CallManager.audio?.route}"
        if (key == shown && view != null) return
        hide(c)
        shown = key
        show(c, call)
    }

    fun hide(c: Context) {
        view?.let { runCatching { c.getSystemService(WindowManager::class.java).removeView(it) } }
        view = null
        shown = ""
    }

    private fun show(c: Context, call: Call) {
        val windows = c.getSystemService(WindowManager::class.java)
        val dp = c.resources.displayMetrics.density
        fun px(value: Int) = (value * dp).toInt()
        fun label(value: String, size: Float) = TextView(c).apply {
            text = value
            textSize = size
            setTextColor(Color.WHITE)
        }
        val number = CallManager.number(call)
        val who = ContactsRepo.lookup(c, number)?.name ?: number.ifEmpty { "Private number" }

        val card = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(14), px(16), px(14))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xEE2A2F37.toInt(), 0xEE121418.toInt()),
            ).apply {
                cornerRadius = 28 * dp
                setStroke(px(1), 0x33FFFFFF)
            }
        }
        card.addView(label(who, 18f))
        if (call.state == Call.STATE_ACTIVE) {
            card.addView(Chronometer(c).apply {
                base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - call.details.connectTimeMillis)
                setTextColor(Color.LTGRAY)
                start()
            })
        } else {
            val status = when (call.state) {
                Call.STATE_RINGING -> "Incoming: choose your state"
                Call.STATE_HOLDING -> "On hold"
                else -> "Calling"
            }
            card.addView(label(status, 13f))
        }

        val row = LinearLayout(c).apply { setPadding(0, px(10), 0, 0) }
        fun button(title: String, color: Long, onClick: () -> Unit) {
            val view = label(title, 11f).apply {
                gravity = Gravity.CENTER
                setPadding(0, px(12), 0, px(12))
                background = GradientDrawable().apply {
                    setColor(color.toInt())
                    cornerRadius = 40 * dp
                }
                setOnClickListener { onClick() }
            }
            val size = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            size.setMargins(px(2), 0, px(2), 0)
            row.addView(view, size)
        }
        if (call.state == Call.STATE_RINGING) {
            listOf(
                Choice.ACCEPT to 0xFF17A64A, Choice.DECLINE to 0xFFE04848, Choice.SICNORP to 0xFF7B5CFF,
                Choice.AC to 0xFFC98400, Choice.CLINE to 0xFF00849A,
            ).forEach { (choice, color) -> button(choice.label, color) { CallManager.choose(choice) } }
        } else {
            val muted = CallManager.audio?.isMuted == true
            button(if (muted) "Unmute" else "Mute", 0xFF3A3F47) { CallManager.toggleMute() }
            button("Speaker", 0xFF3A3F47) { CallManager.toggleSpeaker() }
            button("Open", 0xFF3A3F47) { CallManager.openUi() }
            button("End", 0xFFE04848) { CallManager.end(call) }
        }
        card.addView(row)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        )
        params.gravity = Gravity.TOP
        params.y = top
        val holder = FrameLayout(c).apply {
            setPadding(px(10), 0, px(10), 0)
            addView(card)
        }
        var startRaw = 0f
        var startY = 0
        card.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startRaw = event.rawY
                    startY = params.y
                }
                MotionEvent.ACTION_MOVE -> {
                    params.y = maxOf(0, startY + (event.rawY - startRaw).toInt())
                    top = params.y
                    runCatching { windows.updateViewLayout(holder, params) }
                }
            }
            true
        }
        runCatching {
            windows.addView(holder, params)
            view = holder
        }
    }
}