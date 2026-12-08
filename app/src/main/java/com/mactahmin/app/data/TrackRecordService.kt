package com.mactahmin.app.data

import android.content.Context
import com.mactahmin.app.core.TrackStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Öneri geçmişinin bir satırı: maç ve önerilen seçenek, tuttu mu (null: maç henüz bitmedi) */
data class HistoryItem(
    val date: java.time.LocalDate, val comp: String, val home: String, val away: String, val label: String, val hit: Boolean?,
    /** başlama zamanı (Türkiye saati); eski dosyada yok */
    val kickoff: java.time.LocalDateTime? = null,
)

/** record_list.json (1 Aralık 2026'dan bu yana + bitmemiş maçlar): {"gold":[["2026-12-05","T1","Galatasaray","Fenerbahçe","MS 1 · ...",1|0|null,"2026-12-05T20:00"], ...], ...} */
fun parseHistory(text: String): Map<String, List<HistoryItem>>? = runCatching {
    val o = org.json.JSONObject(text)
    // tür listesi (1 Aralık 2026'dan bu yana, dün ve bugünün bitmemişleri) + "next" alanındaki önümüzdeki günler
    val next = o.optJSONObject("next")
    listOf("gold", "ideal", "surprise", "joker").associateWith { k ->
        listOfNotNull(o.optJSONArray(k), next?.optJSONArray(k)).flatMap { arr -> (0 until arr.length()).mapNotNull { i ->
            val r = arr.optJSONArray(i) ?: return@mapNotNull null
            runCatching {
                HistoryItem(
                    java.time.LocalDate.parse(r.getString(0)), r.getString(1), r.getString(2), r.getString(3), r.getString(4),
                    if (r.isNull(5)) null else r.getInt(5) == 1,
                    r.optString(6).takeIf { it.isNotEmpty() }?.let { ks -> runCatching { java.time.LocalDateTime.parse(ks) }.getOrNull() },
                )
            }.getOrNull()
        } }
    }
}.getOrNull()

/**
 * record_list.json "days": türlerin gün gün isabeti (1 Aralık 2026'dan bu yana; karne): gün -> tür ("gold", "ideal", "surprise",
 * "joker") -> [tutan, sayılan]. Eski dosyada alan yoksa null.
 */
fun parseKindDays(text: String): Map<java.time.LocalDate, Map<String, IntArray>>? = runCatching {
    val arr = org.json.JSONObject(text).optJSONArray("days") ?: return null
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val day = runCatching { java.time.LocalDate.parse(o.getString("date")) }.getOrNull() ?: return@mapNotNull null
        day to listOf("gold", "ideal", "surprise", "joker").mapNotNull { k ->
            o.optJSONArray(k)?.takeIf { it.length() >= 2 }?.let { k to intArrayOf(it.optInt(0), it.optInt(1)) }
        }.toMap()
    }.toMap()
}.getOrNull()

/**
 * Tahmin türlerinin bugüne kadarki isabeti (data/bulletin/record.json, veri güncellemesi yazar; site de okur).
 * 15 dakikada bir indirilir (öneri geçmişiyle aynı); internet yoksa son kopya.
 */
class TrackRecordService(context: Context) {
    private val cache = File(context.filesDir, "isabet.json")

    suspend fun load(): TrackStats? = withContext(Dispatchers.IO) {
        val fresh = cache.exists() && System.currentTimeMillis() - cache.lastModified() < 15L * 60 * 1000
        val text = (if (fresh) null else runCatching { download(DataRepository.BASE + "bulletin/record.json") }.getOrNull())
            ?.takeIf { TrackStats.parse(it) != null }
            ?.also { t -> runCatching { cache.writeText(t) } }
            ?: runCatching { cache.readText() }.getOrNull()
        text?.let { TrackStats.parse(it) }
    }

    private val listCache = File(context.filesDir, "isabet_liste.json")

    /** Türlerin öneri geçmişi (data/bulletin/record_list.json): karnede türe dokununca; bugünün sonuçları için 15 dakikada bir */
    suspend fun loadHistory(): Map<String, List<HistoryItem>>? =
        listText()?.let { t -> withContext(Dispatchers.Default) { parseHistory(t) } }

    /** Karne: türlerin gün gün isabeti ve öneri geçmişi (aynı dosya, record_list.json) */
    suspend fun loadKarne(): Pair<Map<java.time.LocalDate, Map<String, IntArray>>?, Map<String, List<HistoryItem>>?> =
        listText().let { t -> withContext(Dispatchers.Default) { t?.let { parseKindDays(it) } to t?.let { parseHistory(it) } } }

    private suspend fun listText(): String? = withContext(Dispatchers.IO) {
        val fresh = listCache.exists() && System.currentTimeMillis() - listCache.lastModified() < 15L * 60 * 1000
        (if (fresh) null else runCatching { download(DataRepository.BASE + "bulletin/record_list.json") }.getOrNull())
            ?.takeIf { parseHistory(it) != null }
            ?.also { t -> runCatching { listCache.writeText(t) } }
            ?: runCatching { listCache.readText() }.getOrNull()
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
