package com.mactahmin.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** Hakemin yönettiği bitmiş maç (takım adları motorun adı; sayı bilinmiyorsa null) */
class RefGame(
    val date: LocalDate, val comp: String, val home: String, val away: String,
    val homeGoals: Int?, val awayGoals: Int?,
    val homeYellow: Int?, val awayYellow: Int?, val homeRed: Int?, val awayRed: Int?,
    val penalties: Int?, val fouls: Int?,
    /** VAR kararları [toplam, gol iptali, penaltı kararı, kart kararı] (API-Football maç olayları); VAR kullanılmayan turnuvada null */
    val var_: IntArray? = null,
) {
    val yellow: Int? get() = if (homeYellow != null && awayYellow != null) homeYellow + awayYellow else null
    val red: Int? get() = if (homeRed != null && awayRed != null) homeRed + awayRed else null
}

/** Atandığı yaklaşan maç */
class RefUpcoming(val date: LocalDate, val home: String, val away: String)

class Referee(val name: String, val country: String?, val games: List<RefGame>, val upcoming: List<RefUpcoming>)

/** Bu sezonun hakemleri (data/bulletin/referees.json, veri güncellemesi yazar; site de okur) */
class RefereeBook(val season: String, val refs: Map<String, Referee>) {
    fun find(raw: String): Referee? = refs[key(raw)]

    /** Turnuvanın bütün hakemlerinde maç başına sarı kart (hakemi ligin ortalamasıyla karşılaştırmak için) */
    val yellowAvg: Map<String, Double> by lazy {
        refs.values.flatMap { it.games }.groupBy { it.comp }.mapNotNull { (c, gs) ->
            val ys = gs.mapNotNull { it.yellow }
            if (ys.size < 10) null else c to ys.average()
        }.toMap()
    }

    companion object {
        /** Ad karşılaştırma anahtarı: baş harf + soyad ("Daniele Chiffi, Italy" = "D. Chiffi"); Export.kt refereeKey ile aynı */
        fun key(raw: String): String = com.mactahmin.app.ui.Coaches.key(raw.substringBefore(','))

        fun parse(text: String): RefereeBook? = runCatching {
            val o = org.json.JSONObject(text)
            val refs = o.getJSONObject("refs")
            fun intOrNull(a: org.json.JSONArray, i: Int) = if (a.isNull(i)) null else a.optInt(i)
            val out = HashMap<String, Referee>()
            for (k in refs.keys()) {
                val r = refs.optJSONObject(k) ?: continue
                val m = r.optJSONArray("m")
                val games = (0 until (m?.length() ?: 0)).mapNotNull { i ->
                    val a = m!!.optJSONArray(i) ?: return@mapNotNull null
                    runCatching {
                        RefGame(
                            LocalDate.parse(a.getString(0)), a.optString(1), a.getString(2), a.getString(3),
                            intOrNull(a, 4), intOrNull(a, 5), intOrNull(a, 6), intOrNull(a, 7), intOrNull(a, 8), intOrNull(a, 9),
                            intOrNull(a, 10), intOrNull(a, 11),
                            a.optJSONArray(12)?.let { v -> if (v.length() == 4) IntArray(4) { v.optInt(it) } else null },
                        )
                    }.getOrNull()
                }
                val u = r.optJSONArray("u")
                val upcoming = (0 until (u?.length() ?: 0)).mapNotNull { i ->
                    val a = u!!.optJSONArray(i) ?: return@mapNotNull null
                    runCatching { RefUpcoming(LocalDate.parse(a.getString(0)), a.getString(1), a.getString(2)) }.getOrNull()
                }
                out[k] = Referee(r.optString("n", k), r.optString("c").takeIf { it.isNotBlank() && it != "null" }, games, upcoming)
            }
            RefereeBook(o.optString("season"), out)
        }.getOrNull()
    }
}

/** Hakem profili verisi: istenince indirilir, 3 saat taze sayılır; internet yoksa son kopya */
class RefereeService(context: Context) {
    private val cache = File(context.filesDir, "hakemler.json")
    @Volatile private var book: RefereeBook? = null
    @Volatile private var loadedAt = 0L

    suspend fun load(): RefereeBook? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        book?.takeIf { now - loadedAt < 3L * 60 * 60 * 1000 }?.let { return@withContext it }
        fun cached() = runCatching { cache.readText() }.getOrNull()?.let { RefereeBook.parse(it) }
        // taze kopya varsa o; yoksa indirilir (başarılıysa 3 saat geçerli)
        if (cache.exists() && now - cache.lastModified() < 3L * 60 * 60 * 1000) {
            cached()?.let { book = it; loadedAt = now; return@withContext it }
        }
        val text = runCatching { download(DataRepository.BASE + "bulletin/referees.json") }.getOrNull()
        text?.let { RefereeBook.parse(it) }?.let { b ->
            runCatching { cache.writeText(text) }
            book = b; loadedAt = now
            return@withContext b
        }
        // internet yok: eski kopya gösterilir ama bir sonraki açılışta yeniden denenir
        book ?: cached()?.also { book = it }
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
