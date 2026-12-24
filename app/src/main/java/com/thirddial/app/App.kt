package com.thirddial.app

import android.app.Application
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.thirddial.app.data.Prefs
import com.thirddial.app.telecom.Notes

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        app = this
        Prefs.init(this)
        Notes.channels(this)
    }

    companion object {
        lateinit var app: App
        var resumed by mutableIntStateOf(0)
        var visible = false
    }
}

fun Context.toast(message: String) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}