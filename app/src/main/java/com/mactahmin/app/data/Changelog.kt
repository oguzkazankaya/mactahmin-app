package com.mactahmin.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/** Bir sürümün yenilikleri. */
data class ReleaseNote(
    val version: String,
    /** Sıralama değeri (bkz. [Versions.order]) */
    val order: Long,
    val date: Instant?,
    val title: String,
    val items: List<String>,
)

/**
 * Sürüm geçmişi: GitHub Releases'tan okunur (internet yoksa son kayıtlı kopya).
 * İlk sürümlerin notları elle yazılmış, okunaklı metinlerle değiştirilir.
 */
class ChangelogService(context: Context) {
    private val cache = File(context.filesDir, "changelog.json")

    suspend fun load(): List<ReleaseNote> = withContext(Dispatchers.IO) {
        val text = runCatching { download() }.getOrNull()?.also { runCatching { cache.writeText(it) } }
            ?: cache.takeIf { it.exists() }?.readText()
        val fromGithub = text?.let { parse(it) }.orEmpty()
        // GitHub'da olmayan (ör. internet yokken) eski sürümler için elle yazılmış notlar
        val known = fromGithub.map { it.version }.toSet()
        val extra = CURATED.filterKeys { "1.0.$it" !in known }.map { (code, n) ->
            ReleaseNote("1.0.$code", Versions.order("1.0.$code") ?: 0L, null, n.first, n.second)
        }
        (fromGithub + extra).distinctBy { it.version }.sortedByDescending { it.order }
    }

    private fun download(): String {
        val c = URL(API).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }

    private fun parse(text: String): List<ReleaseNote> {
        val arr = JSONArray(text)
        val out = ArrayList<ReleaseNote>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optBoolean("draft") || o.optBoolean("prerelease")) continue
            val tag = o.optString("tag_name")
            if (tag in HIDDEN) continue
            val order = Versions.order(tag) ?: continue
            val date = runCatching { Instant.parse(o.optString("published_at")) }.getOrNull()
            // elle yazılmış notlar yalnızca 1.0 serisi (etiketin son sayısı derleme numarası) içindir
            val curated = if (tag.startsWith("v1.0.")) tag.substringAfterLast('.').toIntOrNull()?.let { CURATED[it] } else null
            val (title, items) = curated ?: split(o.optString("body"))
            out += ReleaseNote(tag.removePrefix("v"), order, date, title, items)
        }
        return out
    }

    /** Commit mesajı biçimindeki notu başlık + maddelere ayırır. */
    private fun split(body: String): Pair<String, List<String>> {
        val lines = body.lines().map { it.trimEnd() }
        val items = ArrayList<String>()
        var title = ""
        for (l in lines) {
            val t = l.trim()
            when {
                t.isEmpty() -> Unit
                t.startsWith("Derleme düzeltmesi") -> Unit
                t.startsWith("- ") -> items += t.removePrefix("- ")
                l.startsWith("  ") && items.isNotEmpty() -> items[items.lastIndex] = items.last() + " " + t
                title.isEmpty() -> title = t
                else -> items += t
            }
        }
        if (title.isEmpty()) title = "Hata düzeltmeleri"
        return title to items
    }

    companion object {
        const val API = "https://api.github.com/repos/oguzkazankaya/mactahmin-app/releases?per_page=100"

        /** Yanlışlıkla yeni numarayla yayınlanmış ara derleme (içeriği 1.0 serisinin aynısı) */
        private val HIDDEN = setOf("v1.1.84")

        /** İlk sürümler için okunaklı notlar (sürüm numarası -> başlık, maddeler) */
        private val CURATED: Map<Int, Pair<String, List<String>>> = mapOf(
            2 to ("İlk sürüm" to listOf(
                "Süper Lig, Premier League, La Liga, Bundesliga, Serie A, Ligue 1 ve Avrupa kupaları için maç tahminleri",
                "Lig ve Avrupa reytingleri birbirinden ayrı hesaplanır",
                "Avrupa kupalarında resmi puan tablosu, eleme turları ve kalan maçlar",
                "Uygulama içinden güncelleme",
            )),
            3 to ("Ana sayfa yenilendi" to listOf(
                "Tarih şeridi ve oklarla günler arasında gezinme",
                "Maçlar lig başlıkları altında; ligler gizlenip gösterilebilir",
                "Geçmiş günlerde maç sonuçları ve şut / korner istatistikleri",
            )),
            4 to ("Olası skor" to listOf(
                "Olası skor önce en olası sonuca (1, X, 2) göre seçilir (ör. 1-1 yerine 2-1)",
            )),
            6 to ("Korner ve kart tahminleri" to listOf(
                "Korner ve kart (sarı + kırmızı) tahminleri",
                "Belirgin tahmin kutusu ve olasılıklarıyla beklenen olaylar",
                "Geçmiş maçlarda tutan tahminlere yeşil tik, tutmayanlara kırmızı çarpı",
                "Geçmiş maç tahminleri yalnızca maç öncesi verilerle hesaplanır",
                "Puan durumunda takım adının yanında reyting",
            )),
            7 to ("10.000 maçlık simülasyon" to listOf(
                "Her maç 10.000 kez simüle edilir (reyting + maç istatistikleri)",
                "Her tahmin türünden en olası durum önerilir",
                "Tek sayfa tasarım; maç analizinde o ligin puan durumu",
                "Bütün takım adları düzeltildi (ör. Hull City, Leeds United, Bayern Münih)",
            )),
            8 to ("Canlı skorlar" to listOf(
                "Bugünün maçlarında canlı skor ve dakika (30 saniyede bir)",
                "Kompakt maç listesi",
                "Lig başlığına dokununca puan durumu, ok ile gizle / göster",
                "MS & KG kombinasyonları",
            )),
            10 to ("Yatay maç satırı ve gol efekti" to listOf(
                "Maç satırı \"Ev - Deplasman\"; biten maçta MS, canlı maçta kırmızı skor ve dakika",
                "Canlı maçta gol olunca satırda gol efekti ve \"GOL!\" etiketi",
                "Maç analizi yatay sekmelere bölündü",
            )),
            11 to ("Takım sayfası" to listOf(
                "Takım adına dokununca takım sayfası: sezon özeti, sıradaki maçlar, maç geçmişi",
                "Biten maçta skor ve altında tahminimiz (✓ / ✗)",
                "Beklenen gol Sonuç & Gol sekmesine taşındı",
                "Çifte şans önerisi kaldırıldı",
            )),
        )
    }
}
