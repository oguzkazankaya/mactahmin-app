package com.mactahmin.app

import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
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
        handleLink(intent)
        enableEdgeToEdge()
        setContent {
            MacTahminTheme {
                MacTahminApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    /** E-posta onay bağlantısından gelindiyse oturumu açar. */
    private fun handleLink(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "santralive" && uri.scheme != "mactahmin") return
        lifecycleScope.launch { com.mactahmin.app.data.Forum.handleLink(uri) }
    }
}
