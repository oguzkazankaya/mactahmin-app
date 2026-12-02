package com.mactahmin.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.mactahmin.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    /** Sürümün sıralama değeri (bkz. [Versions.order]) */
    val order: Long,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
)

/**
 * GitHub Releases'taki en son sürümü kontrol eder, APK'yı indirir ve Android'in kurulum ekranını açar.
 * Sürüm etiketi "v<ana>.<ara>.<yama>" biçimindedir (ör. v1.1.0, v1.1.1); sürümler bu üç sayıyla karşılaştırılır.
 * (1.0 serisinde yama yerine derleme numarası kullanılmıştı: v1.0.83 < v1.1.0.)
 */
class Updater(private val context: Context) {

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    /** Daha yeni bir sürüm varsa bilgisini döner, yoksa null. */
    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val c = URL(LATEST_API).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val json = JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            val tag = json.optString("tag_name")
            val order = Versions.order(tag) ?: return@withContext null
            val assets = json.optJSONArray("assets") ?: return@withContext null
            var url: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    url = a.optString("browser_download_url")
                    break
                }
            }
            if (url.isNullOrEmpty() || order <= (Versions.order(BuildConfig.VERSION_NAME) ?: 0L)) return@withContext null
            UpdateInfo(order, tag.removePrefix("v"), url, json.optString("body").trim())
        } finally {
            c.disconnect()
        }
    }

    suspend fun download(info: UpdateInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "SantraLive-${info.versionName}.apk")
        val c = URL(info.apkUrl).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    var last = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        if (total > 0 && read - last > 256 * 1024) {
                            last = read
                            onProgress(read.toFloat() / total)
                        }
                    }
                }
            }
            if (total > 0 && file.length() != total) throw IOException("İndirme yarım kaldı")
            onProgress(1f)
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally {
            c.disconnect()
        }
        file
    }

    /** "Bilinmeyen uygulamaları yükle" izni verilmiş mi? */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun permissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    companion object {
        const val LATEST_API = "https://api.github.com/repos/oguzkazankaya/mactahmin-app/releases/latest"
    }
}

/** Sürüm adlarının karşılaştırılması: "v1.1.2" / "1.0.83" → sıralanabilir sayı */
object Versions {
    fun parts(v: String): List<Int>? {
        val p = v.trim().removePrefix("v").split('.')
        if (p.size != 3) return null
        return p.map { it.toIntOrNull() ?: return null }
    }

    fun order(v: String): Long? = parts(v)?.let { (a, b, c) -> a * 1_000_000_000L + b * 1_000_000L + c }
}
