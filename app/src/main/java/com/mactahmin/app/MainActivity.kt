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
        com.mactahmin.app.data.Push.init(applicationContext)
        com.mactahmin.app.data.Push.dropIfSignedOut()
        // Son kullanılanlardan açılış ya da yeniden oluşturma: ilk bildirimin maçı tekrar açılmasın
        val fromHistory = intent?.flags?.and(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (savedInstanceState != null || fromHistory) intent?.removeExtra(com.mactahmin.app.data.Push.EXTRA_MATCH)
        // son kullanılanlardan açılışta eski e-posta onay bağlantısı yeniden işlenmesin
        if (savedInstanceState == null && !fromHistory) handleLink(intent)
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
        // favori maç bildirimine dokunuldu: o maçı aç
        intent?.getStringExtra(com.mactahmin.app.data.Push.EXTRA_MATCH)?.let {
            com.mactahmin.app.data.Push.pendingOpen = it
            intent.removeExtra(com.mactahmin.app.data.Push.EXTRA_MATCH)
        }
        val uri = intent?.data ?: return
        if (uri.scheme != "santralive" && uri.scheme != "mactahmin") return
        lifecycleScope.launch { com.mactahmin.app.data.Forum.handleLink(uri) }
    }
}
