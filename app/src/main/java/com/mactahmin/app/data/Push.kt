package com.mactahmin.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.mactahmin.app.MainActivity
import com.mactahmin.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Favori maç bildirimleri (Firebase Cloud Messaging). Sunucu (Supabase) favorilenen maçlarda gol, kart,
 * ilk yarı ve maç sonunu algılayıp bu cihaza gönderir. Firebase yapılandırması herkese açık değerlerdir.
 */
object Push {
    private const val API_KEY = "AIzaSyAY-fZNVSN-SO5JY_qpe_D6-JEFTNaVr28"
    private const val APP_ID = "1:399968991448:android:46bc640108a8f3f15affad"
    private const val PROJECT_ID = "santra-live"
    private const val SENDER_ID = "399968991448"
    const val CHANNEL = "favoriler"
    /** gol (tribün sevinci) ve maç sonu (bitiş düdüğü) kendi sesleriyle; Android'de ses kanala bağlıdır */
    private const val CHANNEL_GOAL = "gol_sevinci_v2"
    private const val CHANNEL_FT = "mac_sonu_v3"
    const val EXTRA_MATCH = "match_key"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var ready = false
    private var prefs: android.content.SharedPreferences? = null

    /** Bildirime dokunularak açılan maç (ana ekran bunu açar) */
    var pendingOpen by mutableStateOf<String?>(null)

    fun init(context: Context) {
        val app = context.applicationContext
        if (prefs == null) prefs = app.getSharedPreferences("bildirim", Context.MODE_PRIVATE)
        createChannel(app)
        if (ready) return
        ready = runCatching {
            if (FirebaseApp.getApps(app).isEmpty()) {
                FirebaseApp.initializeApp(
                    app,
                    FirebaseOptions.Builder()
                        .setApiKey(API_KEY)
                        .setApplicationId(APP_ID)
                        .setProjectId(PROJECT_ID)
                        .setGcmSenderId(SENDER_ID)
                        .build(),
                )
            }
            true
        }.getOrDefault(false)
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        // sesi değişen eski kanallar (v2/v1: ses kaynak numarasıyla bağlanmıştı, sürümler arasında kayabilir) (Android'de kanal sesi sonradan değiştirilemez)
        listOf("mac_sonu_v1", "mac_sonu_v2", "gol_sevinci_v1").forEach { runCatching { nm.deleteNotificationChannel(it) } }
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Favori maçlar", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Favorilediğin maçlarda kart, ilk yarı ve maç başlangıcı"
                }
            )
        }
        fun withSound(id: String, name: String, desc: String, raw: String) {
            if (nm.getNotificationChannel(id) != null) return
            val uri = android.net.Uri.parse("android.resource://${context.packageName}/raw/$raw")
            val attrs = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            nm.createNotificationChannel(
                NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                    description = desc
                    setSound(uri, attrs)
                    enableVibration(true)
                }
            )
        }
        withSound(CHANNEL_GOAL, "Goller", "Favori maçlarda gol (tribün sevinci sesiyle)", "gol_sevinci")
        withSound(CHANNEL_FT, "Maç sonucu", "Favori maçlarda maç sonucu (bitiş düdüğü sesiyle)", "bitis_dudugu")
    }

    /** bildirimin kanalı: gol ve maç sonu kendi sesleriyle */
    private fun channelFor(title: String): String = when {
        title.contains("GOL!") -> CHANNEL_GOAL
        title.contains("Maç sonucu") -> CHANNEL_FT
        else -> CHANNEL
    }

    /** Android 13+ bildirim izni var mı */
    fun permitted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private suspend fun currentToken(): String? {
        if (!ready) return null
        return suspendCancellableCoroutine { cont ->
            runCatching {
                FirebaseMessaging.getInstance().token.addOnCompleteListener { t ->
                    if (cont.isActive) cont.resume(if (t.isSuccessful) t.result else null)
                }
            }.onFailure { if (cont.isActive) cont.resume(null) }
        }
    }

    /** Oturum açıksa bu cihazı üyenin bildirim cihazı olarak kaydeder. */
    fun register(token: String? = null) {
        if (Forum.session == null) return
        scope.launch {
            runCatching {
                val t = token ?: currentToken() ?: return@launch
                Forum.registerPushToken(t)
                prefs?.edit()?.putString("token", t)?.apply()
            }
        }
    }

    /**
     * Uygulama açılışında (Forum.init'ten sonra) çağrılır: oturum yoksa ("Beni hatırla" kapalıydı ya da çıkış
     * çevrimdışı yapıldı) bu cihazın eski kaydı sunucudan silinir.
     */
    fun dropIfSignedOut() {
        if (Forum.session == null) unregister()
    }

    /** Çıkış yapılınca bu cihaz bildirim almaz. */
    fun unregister() {
        val t = prefs?.getString("token", null) ?: return
        // kayıt ancak sunucudan silinince unutulur; çevrimdışıysa sonraki açılışta yeniden denenir
        scope.launch { runCatching { Forum.dropPushToken(t) }.onSuccess { prefs?.edit()?.remove("token")?.apply() } }
    }

    /**
     * [tag]: aynı etiketli bildirim telefonda yerinde güncellenir. [silent]: yalnızca güncelleme (ör. golü atan oyuncu
     * sonradan geldi): bildirim hâlâ duruyorsa (kullanıcı dokunmadı / kaldırmadı) ses çalmadan değiştirilir, yoksa gösterilmez.
     */
    fun show(context: Context, title: String, body: String, matchKey: String?, tag: String? = null, silent: Boolean = false) {
        if (!permitted(context)) return
        createChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        if (silent) {
            if (tag == null || nm == null) return
            if (nm.activeNotifications.none { it.tag == tag }) return
        }
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply { if (matchKey != null) putExtra(EXTRA_MATCH, matchKey) }
        val pi = PendingIntent.getActivity(
            context, (matchKey ?: title).hashCode(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, channelFor(title))
            .setSmallIcon(R.drawable.ic_stat_santra)
            .setColor(0xFF13804A.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            // güncellemede tekrar ses / titreşim yok
            .setOnlyAlertOnce(true)
            .apply { if (silent) setSilent(true) }
            .build()
        try {
            if (tag != null) NotificationManagerCompat.from(context).notify(tag, 1, n)
            else NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), n)
        } catch (_: SecurityException) {
        }
    }
}

/** FCM mesajlarını alır (uygulama kapalıyken de). */
class SantraMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        Forum.init(applicationContext)
        Push.init(applicationContext)
        Push.register(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        Push.init(applicationContext)
        val title = message.data["title"] ?: message.notification?.title ?: return
        val body = message.data["body"] ?: message.notification?.body.orEmpty()
        Push.show(
            applicationContext, title, body, message.data["match_key"],
            tag = message.data["tag"]?.takeIf { it.isNotBlank() },
            silent = message.data["silent"] == "1",
        )
    }
}
