package com.thirddial.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.thirddial.app.core.theme.ThirdDialTheme
import com.thirddial.app.features.keypad.KeypadScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ThirdDialTheme { KeypadScreen() }
        }
    }
}