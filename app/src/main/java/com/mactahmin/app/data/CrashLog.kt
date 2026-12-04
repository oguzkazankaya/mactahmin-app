package com.mactahmin.app.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.mactahmin.app.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Çökme raporu: uygulama beklenmedik şekilde kapanırsa hatanın ayrıntısı telefonda saklanır, bir sonraki açılışta
 * kullanıcıya "raporu paylaş" seçeneğiyle gösterilir. Hiçbir yere kendiliğinden gönderilmez; kişisel bilgi içermez
 * (yalnızca sürüm, Android sürümü, cihaz modeli ve hata satırları).
 * Android 11 ve sonrasında sistemin kapanma kaydı da okunur: "uygulama yanıt vermiyor" (ANR) ve yerel çökmeler de yakalanır.
 */
object CrashLog {
    private const val FILE = "crash_last.txt"
    private const val PREFS = "crash"
    private const val SEEN = "exit_seen"
    private val TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss").withZone(ZoneId.of("Europe/Istanbul"))

    private fun header(): String =
        "Santra Live ${BuildConfig.VERSION_NAME} (${BuildConfig.FLAVOR}) · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · " +
            "${Build.MANUFACTURER} ${Build.MODEL}"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                val text = header() + "\n" + TIME.format(Instant.now()) + " · iş parçacığı: " + thread.name + "\n\n" +
                    sw.toString().take(60_000)
                File(app.filesDir, FILE).writeText(text)
            }
            previous?.uncaughtException(thread, e)
        }
    }

    /** Gösterilmemiş son çökme raporu (yoksa null) */
    fun pending(context: Context): String? {
        val own = runCatching { File(context.filesDir, FILE).takeIf { it.isFile }?.readText() }.getOrNull()
        val exit = if (Build.VERSION.SDK_INT >= 30) runCatching { systemExit(context) }.getOrNull() else null
        return when {
            own != null && exit != null && exit.second -> own + "\n\n--- Sistem kaydı ---\n" + exit.first
            own != null -> own
            exit != null -> header() + "\n" + exit.first
            else -> null
        }
    }

    /** Sistemin kaydettiği son anormal kapanış (ANR, çökme, yerel çökme); ikinci değer: Java çökmesi mi */
    @androidx.annotation.RequiresApi(30)
    private fun systemExit(context: Context): Pair<String, Boolean>? {
        val am = context.getSystemService(ActivityManager::class.java) ?: return null
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getLong(SEEN, 0L)
        val info = am.getHistoricalProcessExitReasons(context.packageName, 0, 5)
            .firstOrNull { it.timestamp > maxOf(seen, System.currentTimeMillis() - 7L * 86_400_000L) && it.reason in setOf(
                ApplicationExitInfo.REASON_ANR, ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE,
            ) } ?: return null
        val kind = when (info.reason) {
            ApplicationExitInfo.REASON_ANR -> "Uygulama yanıt vermedi (ANR)"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "Yerel çökme"
            else -> "Çökme"
        }
        val trace = if (info.reason == ApplicationExitInfo.REASON_ANR) {
            runCatching { info.traceInputStream?.bufferedReader()?.use { r -> r.lineSequence().take(400).joinToString("\n") } }.getOrNull()
        } else null
        val text = "$kind · ${TIME.format(Instant.ofEpochMilli(info.timestamp))}\n${info.description.orEmpty()}" +
            (trace?.let { "\n\n$it" } ?: "")
        return text to (info.reason == ApplicationExitInfo.REASON_CRASH)
    }

    /** Rapor gösterildi: bir daha sorulmaz */
    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE).delete() }
        if (Build.VERSION.SDK_INT >= 30) runCatching {
            val am = context.getSystemService(ActivityManager::class.java)
            val last = am?.getHistoricalProcessExitReasons(context.packageName, 0, 1)?.firstOrNull()?.timestamp ?: System.currentTimeMillis()
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(SEEN, last).apply()
        }
    }
}
