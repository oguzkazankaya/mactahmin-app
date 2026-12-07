package com.mactahmin.app.data

import android.content.Context
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.Csv
import com.mactahmin.app.core.EventKind
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.MatchEvent
import com.mactahmin.app.core.Names
import com.mactahmin.app.core.Parser
import com.mactahmin.app.core.eventSeconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.format.DateTimeFormatter

/**
 * Arşiv: uygulamanın açılışta okumadığı eski sezonlar (2010-11'den bu yana) ve maç olayları
 * (goller, kartlar, oyuncu değişiklikleri; canlı veri tablosu yalnızca son 14 günü tutar).
 * Dosyalar yalnızca istenince indirilir ve telefonda saklanır; geçmiş sezonların dosyaları bir daha değişmez.
 */
class ArchiveService(context: Context) {
    private val dir = File(context.filesDir, "arsiv")
    private val lock = Mutex()
    private val texts = HashMap<String, String?>()
    private var index: Map<String, Map<String, List<Competition>>>? = null
    /** bilinen lig takımları + arşivdeki lig takımları (kupa adlarının çevrilmesi için; dizinle bir kez kurulur) */
    private var archiveKnown: Set<String>? = null
    private val parsed = HashMap<String, List<Match>>()
    private val eventFiles = HashMap<String, JSONArray>()
    /** süren sezonun olay dosyasının alındığı an (uzun açık kalan uygulamada da 3 saatte bir yenilenir) */
    private val eventLoaded = HashMap<String, Long>()

    /**
     * Dosya: telefondaki kopya [maxAgeMs] süresince (null: hiç eskimez) kullanılır, sonra yeniden indirilir.
     * İnternet yoksa eski kopya; hiç yoksa null.
     */
    private suspend fun text(path: String, maxAgeMs: Long?): String? = lock.withLock {
        if (texts.containsKey(path)) return@withLock texts[path]
        val v = withContext(Dispatchers.IO) {
            val file = File(dir, path)
            val fresh = file.isFile && (maxAgeMs == null || System.currentTimeMillis() - file.lastModified() < maxAgeMs)
            if (fresh) return@withContext file.readText()
            // veri deposunda olmayan dosya: bir gün içinde yeniden sorulmaz
            val missing = File(dir, "$path.404")
            if (!file.isFile && missing.isFile && System.currentTimeMillis() - missing.lastModified() < DAY_MS) return@withContext null
            try {
                val t = download(DataRepository.BASE + path)
                if (t != null) {
                    file.parentFile?.mkdirs()
                    val tmp = File(file.path + ".tmp")
                    tmp.writeText(t)
                    tmp.renameTo(file)
                    missing.delete()
                } else {
                    runCatching { missing.parentFile?.mkdirs(); missing.writeText("") }
                }
                t ?: file.takeIf { it.isFile }?.readText()
            } catch (e: IOException) {
                file.takeIf { it.isFile }?.readText()
            }
        }
        // indirilemeyen dosya oturumda hatırlanmaz (bağlantı gelince yeniden denensin)
        if (v != null) texts[path] = v
        v
    }

    /** Takım -> arşiv sezonu -> oynadığı yarışmalar (adlar uygulamanın kullandığı adlara çevrilir) */
    private suspend fun index(known: Set<String>): Map<String, Map<String, List<Competition>>>? {
        index?.let { return it }
        val t = text("archive/teams.csv", DAY_MS) ?: return null
        val out = withContext(Dispatchers.Default) {
            val rows = Csv.parse(t)
            // kupa dosyalarındaki adlar (ör. "Manchester United") lig adlarına çevrilir; arşivdeki lig takımları da
            // bilinen takım sayılır
            val k = known + rows.filter { r -> r["Seasons"].orEmpty().split(';').any { s -> s.substringAfter(':').split('|').any { c -> Competition.of(c)?.domestic == true } } }
                .mapNotNull { it["Team"] }
            val m = HashMap<String, HashMap<String, LinkedHashSet<Competition>>>()
            for (r in rows) {
                val name = r["Team"]?.takeIf { it.isNotBlank() } ?: continue
                val team = Names.canonical(name, k)
                for (part in r["Seasons"].orEmpty().split(';')) {
                    val season = part.substringBefore(':').takeIf { it.length == 4 && it.all(Char::isDigit) } ?: continue
                    val comps = part.substringAfter(':').split('|').mapNotNull { Competition.of(it) }
                    m.getOrPut(team) { HashMap() }.getOrPut(season) { LinkedHashSet() }.addAll(comps)
                }
            }
            k to m.mapValues { (_, v) -> v.mapValues { it.value.toList() } }
        }
        archiveKnown = out.first
        index = out.second
        return out.second
    }

    /** Takımın arşiv sezonları (en yeniden eskiye); dizin alınamazsa boş */
    suspend fun teamSeasons(team: String, known: Set<String>): List<String> =
        index(known)?.get(team)?.keys?.sortedByDescending { it.take(2).toIntOrNull() ?: -1 }.orEmpty()

    /** Takımın bir arşiv sezonundaki maçları (tarih sırasıyla); dosyalar alınamazsa null */
    suspend fun teamMatches(team: String, season: String, known: Set<String>): List<Match>? {
        val comps = index(known)?.get(team)?.get(season) ?: return null
        val out = ArrayList<Match>()
        for (c in comps) {
            val path = when {
                c.domestic -> "$season/${c.code}.csv"
                c in Competition.EURO -> "euro/$season/${c.code}.csv"
                c.national -> "national/$season/${c.code}.csv"
                else -> "cup/$season/${c.code}.csv"
            }
            val list = parsed[path] ?: run {
                val t = text(path, null) ?: return null
                withContext(Dispatchers.Default) {
                    val k = archiveKnown ?: known
                    // lig dosyalarındaki adlar da dizindeki gibi çevrilir (takım sayfası aynı adla arar)
                    if (c.domestic) Parser.league(t, season).map { x -> x.copy(home = Names.canonical(x.home, k), away = Names.canonical(x.away, k)) }
                    else Parser.euro(t, season, k)
                }.also { parsed[path] = it }
            }
            out += list.filter { it.involves(team) }
        }
        // aynı maç iki kez gelirse liste anahtarı çakışmasın
        return out.distinctBy { it.key }.sortedBy { it.kickoff }
    }

    /** Maçın olayları (gol, kart, oyuncu değişikliği): sezonun olay dosyasından; yoksa null */
    suspend fun events(m: Match, known: Set<String>, current: String): LiveScore? {
        if (!m.played) return null
        val path = "events/${m.season}/${m.comp.code}.json"
        if (m.season == current && System.currentTimeMillis() - (eventLoaded[path] ?: 0L) > FRESH_MS) {
            eventFiles.remove(path)
            lock.withLock { texts.remove(path) }
        }
        val arr = eventFiles[path] ?: run {
            // süren sezonun dosyası veri güncellemesiyle büyür
            val t = text(path, if (m.season == current) FRESH_MS else null) ?: return null
            withContext(Dispatchers.Default) { runCatching { JSONArray(t) }.getOrNull() }?.also {
                eventFiles[path] = it
                eventLoaded[path] = System.currentTimeMillis()
            } ?: return null
        }
        if (index == null) index(known)
        val k = archiveKnown ?: known
        val date = m.date.format(DMY)
        return withContext(Dispatchers.Default) {
            var hit: JSONArray? = null
            var loose: JSONArray? = null
            for (i in 0 until arr.length()) {
                val row = arr.optJSONArray(i) ?: continue
                if (row.optString(0) != date) continue
                val h = Names.canonical(row.optString(1), k)
                val a = Names.canonical(row.optString(2), k)
                if (h == m.home && a == m.away) { hit = row; break }
                if (h == m.home || a == m.away) loose = row
            }
            val row = hit ?: loose ?: return@withContext null
            scoreOf(row, m.homeGoals, m.awayGoals)
        }
    }

    private val coachFiles = HashMap<String, org.json.JSONObject>()
    private val coachLoaded = HashMap<String, Long>()

    /**
     * Maçın o maçtaki teknik direktörleri (ev sahibi, deplasman): sezonun teknik direktör dosyasından
     * (data/coaches/<sezon>.json, kadro kaydından). Kayıt yoksa null.
     */
    suspend fun coaches(m: Match, known: Set<String>, current: String): Pair<String?, String?>? {
        if (!m.played) return null
        val obj = coachFile(m.season, current) ?: return null
        val arr = obj.optJSONArray(m.comp.code) ?: return null
        if (index == null) index(known)
        val k = archiveKnown ?: known
        val date = m.date.format(DMY)
        return withContext(Dispatchers.Default) {
            for (i in 0 until arr.length()) {
                val row = arr.optJSONArray(i) ?: continue
                if (row.optString(0) != date) continue
                if (Names.canonical(row.optString(1), k) != m.home || Names.canonical(row.optString(2), k) != m.away) continue
                fun str(j: Int) = row.optString(j).takeIf { it.isNotBlank() }
                return@withContext str(3) to str(4)
            }
            null
        }
    }

    /** Sezonun teknik direktör dosyası (süren sezonunki 3 saatte bir yenilenir); alınamazsa null */
    private suspend fun coachFile(season: String, current: String): org.json.JSONObject? {
        val path = "coaches/$season.json"
        if (season == current && System.currentTimeMillis() - (coachLoaded[path] ?: 0L) > FRESH_MS) {
            coachFiles.remove(path)
            lock.withLock { texts.remove(path) }
        }
        coachFiles[path]?.let { return it }
        val t = text(path, if (season == current) FRESH_MS else null) ?: return null
        return withContext(Dispatchers.Default) { runCatching { org.json.JSONObject(t) }.getOrNull() }?.also {
            coachFiles[path] = it
            coachLoaded[path] = System.currentTimeMillis()
        }
    }

    /** Takımın sezondaki son maçının teknik direktörü (sezonun teknik direktör dosyasından); yoksa null */
    suspend fun latestCoach(team: String, season: String, known: Set<String>, current: String): Pair<String, java.time.LocalDate>? {
        val obj = coachFile(season, current) ?: return null
        if (index == null) index(known)
        val k = archiveKnown ?: known
        return withContext(Dispatchers.Default) {
            var best: Pair<String, java.time.LocalDate>? = null
            for (code in obj.keys()) {
                val arr = obj.optJSONArray(code) ?: continue
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONArray(i) ?: continue
                    val side = when (team) {
                        Names.canonical(row.optString(1), k) -> 3
                        Names.canonical(row.optString(2), k) -> 4
                        else -> continue
                    }
                    val coach = row.optString(side).takeIf { it.isNotBlank() && !row.isNull(side) } ?: continue
                    val date = runCatching { java.time.LocalDate.parse(row.optString(0), DMY) }.getOrNull() ?: continue
                    if (best == null || date > best.second) best = coach to date
                }
            }
            best
        }
    }

    /** Teknik direktör dosyasının bir satırı: maç ve iki takımın o maçtaki teknik direktörleri (adlar uygulamadaki adlar) */
    class CoachRow(val comp: Competition, val date: java.time.LocalDate, val home: String, val away: String, val homeCoach: String?, val awayCoach: String?)

    /** Sezonda [match] ile eşleşen teknik direktörün maçları (dosya alınamazsa null) */
    suspend fun coachRows(season: String, known: Set<String>, current: String, match: (String) -> Boolean): List<CoachRow>? {
        val obj = coachFile(season, current) ?: return null
        if (index == null) index(known)
        val k = archiveKnown ?: known
        return withContext(Dispatchers.Default) {
            val out = ArrayList<CoachRow>()
            for (code in obj.keys()) {
                val comp = Competition.of(code) ?: continue
                val arr = obj.optJSONArray(code) ?: continue
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONArray(i) ?: continue
                    fun str(j: Int) = row.optString(j).takeIf { it.isNotBlank() && !row.isNull(j) }
                    val hc = str(3)
                    val ac = str(4)
                    if ((hc == null || !match(hc)) && (ac == null || !match(ac))) continue
                    val date = runCatching { java.time.LocalDate.parse(row.optString(0), DMY) }.getOrNull() ?: continue
                    out += CoachRow(comp, date, Names.canonical(row.optString(1), k), Names.canonical(row.optString(2), k), hc, ac)
                }
            }
            out
        }
    }

    private fun download(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            val code = c.responseCode
            if (code == 404) return null
            if (code != 200) throw IOException("HTTP $code")
            return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        /** Olay dosyasındaki bir maç satırı ([tarih, ev, deplasman, olaylar]) -> bitmiş maçın olayları (ağdan bağımsız; testler de kullanır) */
        fun scoreOf(row: JSONArray, home: Int?, away: Int?): LiveScore {
            val evs = row.optJSONArray(3) ?: JSONArray()
            val list = ArrayList<MatchEvent>()
            val subs = ArrayList<MatchEvent>()
            for (j in 0 until evs.length()) {
                val e = evs.optJSONArray(j) ?: continue
                val minute = e.optString(0)
                val kind = when (e.optString(1)) {
                    "gol" -> EventKind.GOAL
                    "pen" -> EventKind.PENALTY
                    "kk" -> EventKind.OWN_GOAL
                    "sari" -> EventKind.YELLOW
                    "kirmizi" -> EventKind.RED
                    "deg" -> EventKind.SUB
                    else -> null
                } ?: continue
                fun str(i: Int) = if (e.length() > i && !e.isNull(i)) e.optString(i).takeIf { it.isNotBlank() } else null
                val ev = MatchEvent(kind, e.optInt(2) == 1, minute, eventSeconds(minute), str(3), str(4))
                if (kind == EventKind.SUB) subs += ev else list += ev
            }
            return LiveScore(state = "post", home = home, away = away, clock = "MS", events = list, subs = subs)
        }

        private const val DAY_MS = 24L * 60 * 60 * 1000
        private const val FRESH_MS = 3L * 60 * 60 * 1000
        private val DMY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    }
}
