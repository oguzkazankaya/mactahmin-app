package com.mactahmin.app

import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import android.graphics.Color
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.mactahmin.app.ui.MacTahminApp
import com.mactahmin.app.ui.MacTahminTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        com.mactahmin.app.data.CrashLog.install(applicationContext)
        com.mactahmin.app.data.Forum.init(applicationContext)
        com.mactahmin.app.data.Push.init(applicationContext)
        com.mactahmin.app.data.Push.dropIfSignedOut()
        // Son kullanılanlardan açılış ya da yeniden oluşturma: ilk bildirimin maçı tekrar açılmasın
        val fromHistory = intent?.flags?.and(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (savedInstanceState != null || fromHistory) intent?.removeExtra(com.mactahmin.app.data.Push.EXTRA_MATCH)
        // son kullanılanlardan açılışta eski e-posta onay bağlantısı yeniden işlenmesin
        if (savedInstanceState == null && !fromHistory) handleLink(intent)
        com.mactahmin.app.ui.ThemePrefs.init(applicationContext)
        LogoCache.install(applicationContext)
        enableEdgeToEdge()
        setContent {
            // durum ve gezinme çubuğu simgeleri seçilen temaya uysun (cihaz koyu, uygulama açık olsa da)
            val dark = com.mactahmin.app.ui.isDarkTheme()
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT), // üst çubuk her temada yeşil: simgeler beyaz
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
                )
                onDispose {}
            }
            MacTahminTheme {
                MacTahminApp()
                CrashReportDialog()
            }
        }
    }

    /** Önceki kullanımda çökme olduysa bir kez sorulur: rapor paylaşma ekranıyla gönderilebilir */
    @androidx.compose.runtime.Composable
    private fun CrashReportDialog() {
        val ctx = applicationContext
        var report by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            report = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.mactahmin.app.data.CrashLog.pending(ctx) }
        }
        val text = report ?: return
        val close = { com.mactahmin.app.data.CrashLog.clear(ctx); report = null }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = close,
            title = { androidx.compose.material3.Text("Uygulama beklenmedik şekilde kapandı") },
            text = {
                androidx.compose.material3.Text(
                    "Son kullanımda bir hata oluştu. Hata raporunu paylaşırsanız sorunu bulup düzeltebiliriz. " +
                        "Raporda kişisel bilgi yok: yalnızca sürüm, cihaz modeli ve hatanın teknik ayrıntısı."
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, "Santra Live hata raporu")
                        .putExtra(Intent.EXTRA_TEXT, text)
                    runCatching { startActivity(Intent.createChooser(send, "Hata raporunu paylaş")) }
                    close()
                }) { androidx.compose.material3.Text("Raporu paylaş") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = close) { androidx.compose.material3.Text("Kapat") } },
        )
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
        // paylaşılan maç bağlantısı (https://santralive.com/bulten#<tarih>/<maç anahtarı>): maçı uygulamada aç
        if (uri.scheme == "https" && uri.host?.removePrefix("www.") == "santralive.com") {
            val key = uri.fragment?.substringAfter('/', "")?.takeIf { it.isNotBlank() }
            if (key != null) com.mactahmin.app.data.Push.pendingOpen = key
            intent.data = null
            return
        }
        if (uri.scheme != "santralive" && uri.scheme != "mactahmin") return
        // dışarıdan gelen bağlantı: beklenmedik bir hata uygulamayı kapatmasın
        lifecycleScope.launch { runCatching { com.mactahmin.app.data.Forum.handleLink(uri) } }
    }
}

// gezinme çubuğu perdesi (androidx.activity'nin varsayılanlarıyla aynı)
private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

/**
 * Takım ve kupa logoları kalıcı disk önbelleğinde tutulur: bir kez indirilen logo sunucunun önbellek
 * başlıklarına bakılmadan yeniden kullanılır (her açılışta tekrar indirilmez, internetsizken de görünür).
 */
/**
 * Takım ve kupa logoları telefonda kalıcı saklanır (uygulama kapanıp açılınca yeniden indirilmez).
 * Logolar seyrek değiştiği için saklanan kopya 30 gün doğrudan kullanılır; sonra sunucuya "değişti mi" diye
 * sorulur (değişmediyse yalnızca kısa bir yanıt gelir, resim yeniden indirilmez).
 */
private object LogoCache {
    private var installed = false
    private const val CHECK_SECONDS = 30L * 24 * 60 * 60
    /** oyuncu fotoğrafları yılda bir kez yenilenir (yalnızca bunlar; logolar 30 günde bir) */
    private const val PHOTO_SECONDS = 365L * 24 * 60 * 60

    fun install(context: android.content.Context) {
        if (installed) return
        installed = true
        com.mactahmin.app.ui.PhotoMisses.load(context)
        com.mactahmin.app.data.MediaSwitch.load(context)
        val http = okhttp3.OkHttpClient.Builder()
            .addNetworkInterceptor { chain ->
                val res = chain.proceed(chain.request())
                if (res.isSuccessful || res.code == 304) {
                    res.newBuilder()
                        .header("Cache-Control", "public, max-age=${if (com.mactahmin.app.data.PlayerPhotos.isPhoto(chain.request().url.toString())) PHOTO_SECONDS else CHECK_SECONDS}")
                        .removeHeader("Pragma")
                        .removeHeader("Expires")
                        .build()
                } else res
            }
            .build()
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(context)
                .okHttpClient(http)
                .respectCacheHeaders(true)
                .diskCache {
                    coil.disk.DiskCache.Builder()
                        .directory(context.filesDir.resolve("logo_onbellek"))
                        .maxSizeBytes(96L * 1024 * 1024) // logolar + oyuncu fotoğrafları (~20 KB)
                        .build()
                }
                .memoryCache { coil.memory.MemoryCache.Builder(context).maxSizePercent(0.15).build() }
                .crossfade(false)
                .build(),
        )
    }
}
