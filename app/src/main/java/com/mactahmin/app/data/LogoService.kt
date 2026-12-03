package com.mactahmin.app.data

import android.content.Context
import com.mactahmin.app.core.Names
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Takım logoları. Asıl kaynak takım kütüphanesi (veri deposundaki data/teams.csv: veriyle birlikte indirilir,
 * telefonda saklanır, günde bir güncel mi diye bakılır). ESPN takım listeleri yalnızca kütüphanede olmayan takımlar
 * için yedek (haftada bir). Logo görsellerini Coil bir kez indirir ve 30 gün önbellekte tutar.
 * Dönüş: uygulamadaki takım adı -> logo adresi.
 */
class LogoService(context: Context) {
    private val cache = File(context.filesDir, "logos.json")
    private val dataCache = File(context.filesDir, "logos_veri.json")
    private val slugs = com.mactahmin.app.core.Competition.entries.filter { !it.localCup && it.espn }.map { it.slug }

    suspend fun load(known: Set<String>, library: Map<String, com.mactahmin.app.core.TeamInfo> = emptyMap()): Map<String, String> = withContext(Dispatchers.IO) {
        val fresh = cache.exists() && System.currentTimeMillis() - cache.lastModified() < 7L * 24 * 60 * 60 * 1000
        var pairs: List<Pair<String, String>> = if (fresh) readCache() else emptyList()
        if (pairs.isEmpty()) {
            val perLeague = coroutineScope {
                slugs.map { slug -> async { runCatching { fetch(slug) }.getOrDefault(emptyList()) } }.awaitAll()
            }
            val fetched = perLeague.flatten()
            if (fetched.isNotEmpty()) {
                // alınamayan liglerin logoları eski önbellekten tamamlanır
                val names = fetched.map { it.first }.toHashSet()
                pairs = fetched + readCache().filter { it.first !in names }
                val complete = perLeague.none { it.isEmpty() }
                runCatching {
                    val arr = JSONArray()
                    pairs.forEach { (n, u) -> arr.put(JSONObject().put("n", n).put("u", u)) }
                    cache.writeText(arr.toString())
                    // eksik kaldıysa bir sonraki açılışta yeniden denensin
                    if (!complete) cache.setLastModified(0L)
                }
            } else {
                pairs = readCache() // internet yoksa eski kopya
            }
        }
        val out = HashMap<String, String>()
        for ((espnName, url) in pairs) {
            out.putIfAbsent(Names.canonical(espnName, known), url)
        }
        // asıl kaynak: veri güncellemesinin ürettiği logo listesi (sitenin de kullandığı; takım adları motorla aynı,
        // eşleştirme hatası olmaz). ESPN listesi yalnızca bu dosyada olmayan takımlar için yedek.
        out.putAll(dataLogos())
        // en güvenilir: takım kütüphanesi (ESPN kimliğiyle eşlenmiş; yeni lig ve kupa takımları dahil)
        for ((name, t) in library) t.logo?.let { out[name] = it }
        out
    }

    /** data/bulletin/logos.json: günde bir indirilir; internet yoksa son kopya. */
    private fun dataLogos(): Map<String, String> {
        val fresh = dataCache.exists() && System.currentTimeMillis() - dataCache.lastModified() < 24L * 60 * 60 * 1000
        val text = (if (fresh) null else runCatching { download(DataRepository.BASE + "bulletin/logos.json") }.getOrNull())
            ?.also { t -> runCatching { dataCache.writeText(t) } }
            ?: runCatching { dataCache.readText() }.getOrNull()
            ?: return emptyMap()
        return runCatching {
            val o = JSONObject(text)
            o.keys().asSequence().mapNotNull { k -> o.optString(k).takeIf { it.startsWith("http") }?.let { k to it } }.toMap()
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

    private fun readCache(): List<Pair<String, String>> = runCatching {
        val arr = JSONArray(cache.readText())
        (0 until arr.length()).map { arr.getJSONObject(it).let { o -> o.getString("n") to o.getString("u") } }
    }.getOrDefault(emptyList())

    private fun fetch(slug: String): List<Pair<String, String>> {
        val c = URL("https://site.api.espn.com/apis/site/v2/sports/soccer/$slug/teams").openConnection() as HttpURLConnection
        val text = try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            if (c.responseCode != 200) return emptyList()
            c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
        val teams = JSONObject(text).optJSONArray("sports")?.optJSONObject(0)
            ?.optJSONArray("leagues")?.optJSONObject(0)?.optJSONArray("teams") ?: return emptyList()
        val out = ArrayList<Pair<String, String>>()
        for (i in 0 until teams.length()) {
            val t = teams.getJSONObject(i).optJSONObject("team") ?: continue
            val name = t.optString("displayName").takeIf { it.isNotBlank() } ?: continue
            val logo = t.optJSONArray("logos")?.optJSONObject(0)?.optString("href")?.takeIf { it.startsWith("http") } ?: continue
            out += name to logo
        }
        return out
    }
}
