package com.artikelduel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.artikelduel.integration.DuelModule
import com.artikelduel.integration.StandaloneDuel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val module = DuelModule(applicationContext)
        setContent { StandaloneDuel(module, onExit = ::finish) }
    }
}
