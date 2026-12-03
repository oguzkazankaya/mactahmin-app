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
 * Takım logoları: lisanslı veri kaynağının (API-Football) görselleri. Veri güncellemesi her logoyu bir kez veri
 * deposuna indirir (logos/t/<kimlik>.png); bültenin logo listesi (sitenin de kullandığı) önbellekteki adresleri verir.
 * Listede olmayan takımın adresi takım kütüphanesindeki (data/teams.csv) kaynak kimliğinden kurulur. Logo görsellerini Coil bir kez indirir ve 30 gün önbellekte tutar.
 * Dönüş: uygulamadaki takım adı -> logo adresi.
 */
class LogoService(context: Context) {
    private val dataCache = File(context.filesDir, "logos_veri.json")

    init {
        // eski sürümün logo önbelleği
        runCatching { File(context.filesDir, "logos.json").delete() }
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun load(known: Set<String>, library: Map<String, com.mactahmin.app.core.TeamInfo> = emptyMap()): Map<String, String> = withContext(Dispatchers.IO) {
        val out = HashMap<String, String>()
        // takım kütüphanesindeki kaynak kimliği; bültenin logo listesi (veri deposundaki logo önbelleği) varsa onu kullanır
        for ((name, t) in library) t.apiId?.let { out[name] = Media.team(it) }
        out.putAll(dataLogos())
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
            o.keys().asSequence().mapNotNull { k -> o.optString(k).takeIf { it.startsWith(MEDIA) || it.startsWith(Media.MIRROR) }?.let { k to it } }.toMap()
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
