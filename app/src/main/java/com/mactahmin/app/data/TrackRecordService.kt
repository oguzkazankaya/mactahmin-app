package com.mactahmin.app.data

import android.content.Context
import com.mactahmin.app.core.TrackStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Tahmin türlerinin bugüne kadarki isabeti (data/bulletin/record.json, veri güncellemesi yazar; site de okur).
 * 3 saatte bir indirilir; internet yoksa son kopya.
 */
class TrackRecordService(context: Context) {
    private val cache = File(context.filesDir, "isabet.json")

    suspend fun load(): TrackStats? = withContext(Dispatchers.IO) {
        val fresh = cache.exists() && System.currentTimeMillis() - cache.lastModified() < 3L * 60 * 60 * 1000
        val text = (if (fresh) null else runCatching { download(DataRepository.BASE + "bulletin/record.json") }.getOrNull())
            ?.takeIf { TrackStats.parse(it) != null }
            ?.also { t -> runCatching { cache.writeText(t) } }
            ?: runCatching { cache.readText() }.getOrNull()
        text?.let { TrackStats.parse(it) }
    }

    private fun download(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            if (c.responseCode != 200) return null
            return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }
}
