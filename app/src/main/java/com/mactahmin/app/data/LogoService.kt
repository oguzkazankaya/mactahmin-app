package com.mactahmin.app.data

import android.content.Context
import com.mactahmin.app.core.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Takım logoları: lisanslı veri kaynağının (API-Football) görselleri. Takım kütüphanesi (veri deposundaki
 * data/teams.csv, veriyle birlikte indirilir) her takımın kaynak kimliğini tutar; logo adresi kimlikten kurulur.
 * Kütüphanede kimliği olmayan takımlar için veri güncellemesinin ürettiği logo listesi (sitenin de kullandığı)
 * yedektir. Logo görsellerini Coil bir kez indirir ve 30 gün önbellekte tutar.
 * Dönüş: uygulamadaki takım adı -> logo adresi.
 */
class LogoService(context: Context) {
    private val dataCache = File(context.filesDir, "logos_veri.json")

    init {
        // eski sürümün ESPN logo önbelleği
        runCatching { File(context.filesDir, "logos.json").delete() }
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun load(known: Set<String>, library: Map<String, com.mactahmin.app.core.TeamInfo> = emptyMap()): Map<String, String> = withContext(Dispatchers.IO) {
        val out = HashMap<String, String>()
        out.putAll(dataLogos())
        // en güvenilir: takım kütüphanesindeki kaynak kimliği
        for ((name, t) in library) t.apiId?.let { out[name] = Media.team(it) }
        out
    }

    /** data/bulletin/logos.json: günde bir indirilir; internet yoksa son kopya. Yalnızca lisanslı kaynağın adresleri. */
    private fun dataLogos(): Map<String, String> {
        val fresh = dataCache.exists() && System.currentTimeMillis() - dataCache.lastModified() < 24L * 60 * 60 * 1000
        val text = (if (fresh) null else runCatching { download(DataRepository.BASE + "bulletin/logos.json") }.getOrNull())
            ?.also { t -> runCatching { dataCache.writeText(t) } }
            ?: runCatching { dataCache.readText() }.getOrNull()
            ?: return emptyMap()
        return runCatching {
            val o = JSONObject(text)
            o.keys().asSequence().mapNotNull { k -> o.optString(k).takeIf { it.startsWith(MEDIA) }?.let { k to it } }.toMap()
        }.getOrDefault(emptyMap())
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

    private companion object {
        const val MEDIA = "https://media.api-sports.io/"
    }
}
