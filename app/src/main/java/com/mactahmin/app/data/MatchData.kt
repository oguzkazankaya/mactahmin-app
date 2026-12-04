package com.mactahmin.app.data

import android.content.Context
import com.mactahmin.app.core.Lineups
import com.mactahmin.app.core.LineupPlayer
import com.mactahmin.app.core.Media
import com.mactahmin.app.core.MatchSummary
import com.mactahmin.app.core.PlayerMatchStats
import com.mactahmin.app.core.TeamLineup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** Maçta olmayacak (sakat, cezalı, kadro dışı) ya da oynaması şüpheli oyuncu */
class Absence(val id: String, val name: String, val doubtful: Boolean, val reason: String) {
    /** Türkçe açıklama ("Diz sakatlığı", "Kırmızı kart cezası" ...) */
    val reasonTr: String get() = MatchData.reasonTr(reason)
    val suspended: Boolean get() = reason.contains("card", true) || reason.contains("suspen", true)
}

/** Yaklaşan / yeni oynanmış maçın ek bilgileri (data/matchinfo/<sezon>.json) */
class MatchExtra(
    val fixtureId: Long,
    val date: LocalDate,
    val homeApi: Int,
    val awayApi: Int,
    val venue: String?,
    val city: String?,
    val referee: String?,
    /** takım (API kimliği) -> eksikler */
    val absences: Map<Int, List<Absence>>,
    /** muhtemel 11'ler (kadrolar açıklanmadan); yoksa null */
    val expected: Lineups?,
    /** muhtemel 11'in örnek alındığı maçın tarihi (takım -> tarih) */
    val expectedFrom: Map<Int, LocalDate>,
)

/** Bitmiş maçın veri deposundaki dosyası (data/match/<sezon>/<tarih>_<ev>_<deplasman>.json) */
class MatchFile(val venue: String?, val city: String?, val referee: String?, val summary: MatchSummary)

/**
 * Maç ek verileri: sakat / cezalı listesi, muhtemel 11, stadyum / hakem ve bitmiş maçların ayrıntı dosyaları
 * (kadro, teknik direktör, takım istatistikleri, oyuncuların maç istatistikleri). Hepsi veri deposundan; API'ye
 * istek atılmaz. Telefonda dosya olarak saklanır (ETag ile yalnızca değişince yeniden indirilir).
 */
object MatchData {
    private const val INFO_STALE_MS = 20L * 60 * 1000
    private const val FILE_STALE_MS = 24L * 60 * 60 * 1000
    private const val MISS_MS = 30L * 60 * 1000

    private class InfoCache(val season: String, val at: Long, val byKey: Map<String, MatchExtra>, val all: List<MatchExtra>)
    @Volatile private var info: InfoCache? = null
    private val infoLock = Mutex()
    private val files = android.util.LruCache<String, MatchFile>(24)
    private val misses = HashMap<String, Long>()

    private fun dir(ctx: Context) = File(ctx.filesDir, "data/match")

    /** Hazır metinden (ekran görüntüsü testleri için) */
    fun primeInfo(season: String, text: String) {
        val all = parseInfo(text)
        info = InfoCache(season, System.currentTimeMillis(), index(all), all)
    }

    fun primeFile(season: String, date: LocalDate, homeApi: Int, awayApi: Int, text: String) {
        parseFile(text)?.let { files.put("$season/${name(date, homeApi, awayApi)}", it) }
    }

    private fun name(date: LocalDate, h: Int, a: Int) = "${date}_${h}_$a.json"
    private fun key(date: LocalDate, h: Int, a: Int) = "$date|$h|$a"

    private fun index(all: List<MatchExtra>): Map<String, MatchExtra> {
        val m = HashMap<String, MatchExtra>()
        for (x in all) m[key(x.date, x.homeApi, x.awayApi)] = x
        return m
    }

    private suspend fun infoFile(ctx: Context, season: String): InfoCache? = withContext(Dispatchers.IO) {
        info?.takeIf { it.season == season && System.currentTimeMillis() - it.at < INFO_STALE_MS }?.let { return@withContext it }
        infoLock.withLock {
            info?.takeIf { it.season == season && System.currentTimeMillis() - it.at < INFO_STALE_MS }?.let { return@withLock it }
            val file = File(dir(ctx), "info_$season.json")
            val got = runCatching {
                Players.fetchTo(DataRepository.BASE + "matchinfo/$season.json", file, validate = { t -> runCatching { JSONObject(t) }.isSuccess })
            }.getOrNull()
            val text = got?.text ?: runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull()
            if (got != null && !got.changed) info?.takeIf { it.season == season }?.let { old ->
                return@withLock InfoCache(season, System.currentTimeMillis(), old.byKey, old.all).also { info = it }
            }
            val all = text?.let { t -> lowPriority { runCatching { parseInfo(t) }.getOrNull() } }
            if (all == null) return@withLock info?.takeIf { it.season == season }
            // ağ yoksa telefondaki dosyayla bir süre idare edilir, sonra yeniden denenir
            val at = if (got != null) System.currentTimeMillis() else System.currentTimeMillis() - INFO_STALE_MS + 5 * 60_000L
            InfoCache(season, at, index(all), all).also { info = it }
        }
    }

    /** Maçın ek bilgileri; tarih bir gün kayabilir (saat dilimi) */
    suspend fun extra(ctx: Context, season: String, date: LocalDate, homeApi: Int, awayApi: Int): MatchExtra? {
        val c = infoFile(ctx, season) ?: return null
        return c.byKey[key(date, homeApi, awayApi)] ?: c.byKey[key(date.minusDays(1), homeApi, awayApi)]
            ?: c.byKey[key(date.plusDays(1), homeApi, awayApi)]
    }

    /** Takımın sıradaki maçındaki eksikleri (bugünden sonraki ilk maç; yoksa boş) */
    suspend fun nextAbsences(ctx: Context, season: String, teamApi: Int, today: LocalDate): Pair<MatchExtra, List<Absence>>? {
        val c = infoFile(ctx, season) ?: return null
        val x = c.all.filter { (it.homeApi == teamApi || it.awayApi == teamApi) && !it.date.isBefore(today) }.minByOrNull { it.date }
            ?: return null
        return x to x.absences[teamApi].orEmpty()
    }

    /** Oyuncunun sıradaki maçtaki durumu (sakat / cezalı / şüpheli); yoksa null */
    suspend fun playerStatus(ctx: Context, season: String, playerId: String, today: LocalDate): Pair<MatchExtra, Absence>? {
        val c = infoFile(ctx, season) ?: return null
        return c.all.filter { !it.date.isBefore(today) }.sortedBy { it.date }.firstNotNullOfOrNull { x ->
            x.absences.values.flatten().firstOrNull { it.id == playerId }?.let { x to it }
        }
    }

    /** Bitmiş maçın dosyası (kadro, istatistikler, oyuncu istatistikleri); yoksa null */
    suspend fun file(ctx: Context, season: String, date: LocalDate, homeApi: Int, awayApi: Int): MatchFile? = withContext(Dispatchers.IO) {
        val nm = name(date, homeApi, awayApi)
        val k = "$season/$nm"
        files.get(k)?.let { return@withContext it }
        synchronized(misses) { misses[k]?.let { if (System.currentTimeMillis() - it < MISS_MS) return@withContext null } }
        val file = File(dir(ctx), "$season/$nm")
        val age = if (file.isFile) System.currentTimeMillis() - file.lastModified() else Long.MAX_VALUE
        var text: String? = if (age < FILE_STALE_MS) runCatching { file.readText() }.getOrNull() else null
        if (text == null) {
            text = runCatching {
                Players.fetchTo(DataRepository.BASE + "match/$season/$nm", file, validate = { t -> runCatching { JSONObject(t) }.isSuccess })
            }.getOrNull()?.text ?: runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull()
        }
        val mf = text?.let { t -> lowPriority { runCatching { parseFile(t) }.getOrNull() } }
        if (mf == null) synchronized(misses) { misses[k] = System.currentTimeMillis() } else files.put(k, mf)
        mf
    }

    // ------------------------------------------------------------------------------------------- ayrıştırma

    fun parseInfo(text: String): List<MatchExtra> {
        val fx = JSONObject(text).optJSONObject("fx") ?: return emptyList()
        val out = ArrayList<MatchExtra>(fx.length())
        for (id in fx.keys()) {
            val o = fx.optJSONObject(id) ?: continue
            val date = runCatching { LocalDate.parse(o.optString("d")) }.getOrNull() ?: continue
            val h = o.optInt("h").takeIf { it > 0 } ?: continue
            val a = o.optInt("a").takeIf { it > 0 } ?: continue
            val abs = HashMap<Int, List<Absence>>()
            o.optJSONObject("inj")?.let { inj ->
                for (t in inj.keys()) {
                    val arr = inj.optJSONArray(t) ?: continue
                    abs[t.toIntOrNull() ?: continue] = (0 until arr.length()).mapNotNull { i ->
                        val r = arr.optJSONArray(i) ?: return@mapNotNull null
                        val pid = r.opt(0)?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
                        Absence(pid, r.optString(1), r.optString(2) == "q", if (r.isNull(3)) "" else r.optString(3))
                    }.sortedWith(compareBy({ it.doubtful }, { it.name }))
                }
            }
            var expected: Lineups? = null
            val from = HashMap<Int, LocalDate>()
            o.optJSONObject("xi")?.let { xi ->
                fun team(tid: Int): TeamLineup {
                    val t = xi.optJSONObject(tid.toString()) ?: return TeamLineup(null, emptyList(), tid.toString())
                    runCatching { LocalDate.parse(t.optString("bd")) }.getOrNull()?.let { from[tid] = it }
                    val p = t.optJSONArray("p") ?: JSONArray()
                    val list = (0 until p.length()).mapNotNull { i ->
                        val r = p.optJSONArray(i) ?: return@mapNotNull null
                        val pid = if (r.isNull(0)) null else r.optLong(0).takeIf { it > 0 }
                        val nm = r.optString(1).takeIf { it.isNotBlank() && !r.isNull(1) } ?: return@mapNotNull null
                        val grid = if (r.isNull(4)) null else r.optString(4).split(':').mapNotNull { it.toIntOrNull() }
                        LineupPlayer(
                            jersey = if (r.isNull(2)) "" else r.optString(2),
                            name = nm, position = if (r.isNull(3)) "" else r.optString(3), starter = true,
                            subbedIn = false, subbedOut = false, formationPlace = i + 1, shortName = nm,
                            id = pid?.toString().orEmpty(), photo = pid?.let { Media.player(it.toInt()) },
                            line = grid?.getOrNull(0), slot = grid?.getOrNull(1), note = r.optInt(5),
                        )
                    }
                    return TeamLineup(
                        t.optString("f").takeIf { it.isNotBlank() && !t.isNull("f") }, list, tid.toString(),
                        coach = t.optString("c").takeIf { it.isNotBlank() && !t.isNull("c") },
                    )
                }
                val lh = team(h)
                val la = team(a)
                if (lh.players.isNotEmpty() || la.players.isNotEmpty()) expected = Lineups(lh, la)
            }
            fun str(k: String) = o.optString(k).takeIf { it.isNotBlank() && !o.isNull(k) }
            out += MatchExtra(id.toLongOrNull() ?: 0L, date, h, a, str("ven"), str("city"), str("ref"), abs, expected, from)
        }
        return out
    }

    /**
     * Maç dosyası -> canlı veri satırı biçimi (live_fx_v) -> [LiveService.parseSummary]: kadro, olaylar ve
     * istatistikler canlı maçla aynı kodla gösterilir.
     */
    fun parseFile(text: String): MatchFile? {
        val f = JSONObject(text)
        val hid = f.optJSONArray("h")?.optInt(0) ?: return null
        val row = JSONObject().put("home_id", hid).put("away_id", f.optJSONArray("a")?.optInt(0))
        // olaylar (oyuncu değişikliği dakikaları ve asistler için)
        val ev = JSONArray()
        f.optJSONArray("ev")?.let { arr ->
            for (i in 0 until arr.length()) {
                val e = arr.optJSONArray(i) ?: continue
                val type = e.optString(3)
                val detail = e.optString(4)
                val k = when {
                    type == "Goal" && detail == "Own Goal" -> "kk"
                    type == "Goal" && detail == "Penalty" -> "pen"
                    type == "Goal" && detail == "Missed Penalty" -> "kp"
                    type == "Goal" -> "gol"
                    type == "Card" && (detail.contains("red", true) || detail.contains("second yellow", true)) -> "kirmizi"
                    type == "Card" -> "sari"
                    type == "subst" -> "deg"
                    else -> continue
                }
                val m = "${e.optInt(0)}'" + (if (!e.isNull(1) && e.optInt(1) > 0) "+${e.optInt(1)}'" else "")
                val o = JSONObject().put("k", k).put("m", m).put("h", e.optInt(2) == hid)
                if (!e.isNull(6)) o.put("p", e.optString(6))
                if (!e.isNull(5)) o.put("pi", e.optLong(5))
                if (!e.isNull(8)) o.put("a", e.optString(8))
                if (!e.isNull(7)) o.put("ai", e.optLong(7))
                ev.put(o)
            }
        }
        row.put("events", ev)
        // kadrolar
        val lus = JSONArray()
        f.optJSONArray("lu")?.let { arr ->
            for (i in 0 until arr.length()) {
                val l = arr.optJSONObject(i) ?: continue
                fun players(k: String): JSONArray {
                    val src = l.optJSONArray(k) ?: return JSONArray()
                    val out = JSONArray()
                    for (j in 0 until src.length()) {
                        val p = src.optJSONArray(j) ?: continue
                        val o = JSONObject()
                        if (!p.isNull(0)) o.put("id", p.optLong(0))
                        o.put("name", if (p.isNull(1)) JSONObject.NULL else p.optString(1))
                        if (!p.isNull(2)) o.put("number", p.optInt(2))
                        if (!p.isNull(3)) o.put("pos", p.optString(3))
                        if (!p.isNull(4)) o.put("grid", p.optString(4))
                        out.put(JSONObject().put("player", o))
                    }
                    return out
                }
                val coach = l.optJSONArray("c")?.let { c -> if (c.isNull(1)) null else c.optString(1) }
                lus.put(
                    JSONObject().put("team", JSONObject().put("id", l.optInt("t")))
                        .put("formation", if (l.isNull("f")) JSONObject.NULL else l.optString("f"))
                        .put("coach", JSONObject().put("name", coach ?: JSONObject.NULL))
                        .put("startXI", players("xi")).put("substitutes", players("sub")),
                )
            }
        }
        row.put("lineups", lus)
        // takım istatistikleri
        f.optJSONObject("s")?.let { s ->
            fun side(tid: Int?): JSONObject {
                val src = s.optJSONObject(tid.toString()) ?: return JSONObject()
                val out = JSONObject()
                for (k in src.keys()) LiveService.FILE_STATS[k]?.let { name -> if (!src.isNull(k)) out.put(name, src.opt(k)) }
                return out
            }
            row.put("home_stats", side(hid)).put("away_stats", side(f.optJSONArray("a")?.optInt(0)))
        }
        // oyuncu istatistikleri: [oyuncu, ad, dakika, mevki, yedek, gol, asist, şut, isabetli, kurtarış, yenilen, sarı, kırmızı, puan, [ayrıntı]]
        val ps = JSONObject()
        f.optJSONObject("pl")?.let { pl ->
            for (t in pl.keys()) {
                val rows = pl.optJSONArray(t) ?: continue
                for (i in 0 until rows.length()) {
                    val r = rows.optJSONArray(i) ?: continue
                    if (r.isNull(0)) continue
                    val a = JSONArray()
                    for (j in 2..13) a.put(if (j < r.length() && !r.isNull(j)) r.opt(j) else JSONObject.NULL)
                    r.optJSONArray(14)?.let { more -> for (j in 0 until more.length()) a.put(if (more.isNull(j)) JSONObject.NULL else more.opt(j)) }
                    ps.put(r.optLong(0).toString(), a)
                }
            }
        }
        row.put("pstats", ps)
        val sm = LiveService().parseSummary(row)
        fun str(k: String) = f.optString(k).takeIf { it.isNotBlank() && !f.isNull(k) }
        return MatchFile(str("ven"), str("city"), str("ref"), sm.copy(venue = str("ven"), city = str("city"), referee = str("ref")))
    }

    // ------------------------------------------------------------------------------------------- Türkçe

    private val REASONS = mapOf(
        "yellow cards" to "Sarı kart cezası",
        "red card" to "Kırmızı kart cezası",
        "suspended" to "Cezalı",
        "suspension" to "Cezalı",
        "inactive" to "Kadroda yok",
        "illness" to "Hastalık",
        "lacking match fitness" to "Maç eksikliği",
        "injury" to "Sakatlık",
        "rest" to "Dinlendiriliyor",
        "coach's decision" to "Teknik karar",
        "international duty" to "Milli takım görevi",
        "personal reasons" to "Kişisel nedenler",
        "loan agreement" to "Kiralık sözleşmesi gereği",
        "doping ban" to "Doping cezası",
        "covid-19" to "Covid-19",
        "broken leg" to "Bacak kırığı",
        "broken arm" to "Kol kırığı",
        "broken ankle" to "Ayak bileği kırığı",
        "broken foot" to "Ayak kırığı",
        "concussion" to "Beyin sarsıntısı",
        "knee injury - acl" to "Ön çapraz bağ sakatlığı",
    )
    private val PARTS = listOf(
        "achilles tendon" to "Aşil tendonu", "achilles" to "Aşil", "hamstring" to "Arka adale", "cruciate ligament" to "Çapraz bağ",
        "acl" to "Ön çapraz bağ", "knee" to "Diz", "ankle" to "Ayak bileği", "calf" to "Baldır", "groin" to "Kasık",
        "thigh" to "Uyluk", "muscle" to "Kas", "foot" to "Ayak", "toe" to "Ayak parmağı", "leg" to "Bacak", "hip" to "Kalça",
        "back" to "Sırt", "shoulder" to "Omuz", "wrist" to "Bilek", "hand" to "El", "finger" to "Parmak", "arm" to "Kol",
        "elbow" to "Dirsek", "head" to "Kafa", "face" to "Yüz", "nose" to "Burun", "jaw" to "Çene", "eye" to "Göz",
        "rib" to "Kaburga", "chest" to "Göğüs", "abdominal" to "Karın", "pelvis" to "Leğen kemiği", "heel" to "Topuk",
        "adductor" to "Adduktor", "quadriceps" to "Ön adale", "meniscus" to "Menisküs", "ligament" to "Bağ",
        "collarbone" to "Köprücük kemiği", "spine" to "Omurga", "neck" to "Boyun", "lumbar" to "Bel", "tendon" to "Tendon",
    )

    /** API'nin İngilizce sakatlık / ceza nedeni -> Türkçe */
    fun reasonTr(en: String): String {
        val s = en.trim()
        if (s.isEmpty()) return "Belirtilmemiş"
        val low = s.lowercase()
        REASONS[low]?.let { return it }
        val kind = when {
            "fracture" in low || "broken" in low -> "kırığı"
            "surgery" in low -> "ameliyatı"
            "strain" in low -> "zorlanması"
            "sprain" in low -> "burkulması"
            "bruise" in low || "knock" in low -> "darbesi"
            "injury" in low || "problems" in low || "problem" in low -> "sakatlığı"
            else -> null
        }
        val part = PARTS.firstOrNull { (k, _) -> Regex("\\b${Regex.escape(k)}\\b").containsMatchIn(low) }?.second
        return when {
            part != null && kind != null -> "$part $kind"
            part != null -> "$part sakatlığı"
            kind != null -> "Sakatlık"
            "suspen" in low || "card" in low -> "Cezalı"
            else -> s
        }
    }
}
