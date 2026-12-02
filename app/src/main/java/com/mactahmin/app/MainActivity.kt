package com.mactahmin.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.mactahmin.app.ui.MacTahminApp
import com.mactahmin.app.ui.MacTahminTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        com.mactahmin.app.data.Forum.init(applicationContext)
        enableEdgeToEdge()
        setContent {
            MacTahminTheme {
                MacTahminApp()
            }
        }
    }
}
