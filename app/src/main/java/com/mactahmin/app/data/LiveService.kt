package com.mactahmin.app.data

import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.EventKind
import com.mactahmin.app.core.FeedEvent
import com.mactahmin.app.core.LineupPlayer
import com.mactahmin.app.core.Lineups
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.MatchEvent
import com.mactahmin.app.core.MarketBook
import com.mactahmin.app.core.MatchSummary
import com.mactahmin.app.core.TeamLineup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Canlı skorlar ve maç özetleri: Santra Live sunucusundaki live_fx tablosu (sunucu lisanslı kaynaktan,
 * API-Football'dan, bütün kullanıcılar için tek yoklama yapar; telefon yalnızca bu tabloyu okur).
 */
class LiveService {
    /**
     * [matches] maçlarının günlerindeki (Türkiye saatiyle) canlı kayıtlar; kadrolar hariç.
     * Hata olursa boş liste.
     */
    suspend fun fetchFor(matches: Collection<Match>): List<FeedEvent> = withContext(Dispatchers.IO) {
        if (matches.isEmpty()) return@withContext emptyList()
        val comps = matches.map { it.comp }.toSet()
        val days = matches.map { it.kickoff.toLocalDate() }.toSet()
        runCatching {
            val q = "comp=in.(${comps.joinToString(",") { it.code }})&day=in.(${days.sorted().joinToString(",")})"
            parseArray(rowsFor(q))
        }.getOrDefault(emptyList())
    }

    /**
     * Önceki yoklamanın satırları; sonraki yoklamalarda yalnızca o zamandan beri değişen maçlar istenir
     * (sunucudaki changed_at sütunu). Çoğu 10 saniyelik yoklamada yanıt boş liste olur: binlerce kullanıcıda
     * sunucunun veri çıkışı ve telefonun interneti bunun sayesinde çok azalır.
     */
    private class Snapshot(val rows: LinkedHashMap<Long, JSONObject>, var mark: Instant?, val fullAt: Long)

    private val snapshots = HashMap<String, Snapshot>()

    /** sunucuda changed_at sütunu yoksa (veritabanı güncellemesi uygulanmadıysa) her seferinde bütün satırlar alınır */
    @Volatile private var deltaSupported = true

    private fun rowsFor(q: String): JSONArray {
        val now = System.currentTimeMillis()
        val snap = synchronized(snapshots) { snapshots[q] }
        val mark = snap?.mark
        if (deltaSupported && snap != null && mark != null && now - snap.fullAt < FULL_EVERY_MS) {
            // aynı anda yazılan kayıtlar kaçmasın diye biraz geriden başlanır
            val since = java.net.URLEncoder.encode(mark.minusSeconds(DELTA_OVERLAP_S).toString(), "UTF-8")
            val changed = getRows(",changed_at&$q&changed_at=gt.$since")
            synchronized(snapshots) {
                for (i in 0 until changed.length()) {
                    val o = changed.optJSONObject(i) ?: continue
                    snap.rows[o.optLong("id")] = o
                    parseInstant(o.optString("changed_at"))?.let { t -> if (snap.mark?.isBefore(t) != false) snap.mark = t }
                }
                return JSONArray(snap.rows.values)
            }
        }
        val arr = if (deltaSupported) {
            try {
                getRows(",changed_at&$q")
            } catch (e: HttpStatus) {
                if (e.code != 400) throw e
                deltaSupported = false
                getRows("&$q")
            }
        } else {
            getRows("&$q")
        }
        if (deltaSupported) {
            val rows = LinkedHashMap<Long, JSONObject>()
            var top: Instant? = null
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                rows[o.optLong("id")] = o
                parseInstant(o.optString("changed_at"))?.let { t -> if (top?.isBefore(t) != false) top = t }
            }
            // boş günde işaret, sunucu saatine bağlı kalmamak için alınmaz: sonraki yoklama yine tam olur
            synchronized(snapshots) {
                if (snapshots.size > 8) snapshots.clear()
                snapshots[q] = Snapshot(rows, top, now)
            }
        }
        return arr
    }

    private class HttpStatus(val code: Int) : java.io.IOException("canlı skor $code")

    @Volatile private var playerCols = 2

    /** canlı oran sütunu (v40) sunucuda yoksa sorgudan çıkarılır (eski veritabanı bozulmasın) */
    @Volatile private var oddsCol = true

    /** live_fx_v sorgusu ([rest]: seçilen sütunlardan sonrası); oran sütunu sunucuda yoksa (400) onsuz yeniden denenir */
    private fun getRows(rest: String): JSONArray = try {
        JSONArray(get("/rest/v1/live_fx_v?select=" + (if (oddsCol) "$LIST_COLS,odds" else LIST_COLS) + rest))
    } catch (e: HttpStatus) {
        if (e.code != 400 || !oddsCol) throw e
        oddsCol = false
        JSONArray(get("/rest/v1/live_fx_v?select=$LIST_COLS$rest"))
    }

    /** Maç özeti: kadrolar (açıklanmadıysa boş), ayrıntılı istatistikler ve asistler; hata olursa null. */
    suspend fun summaryOf(fxId: Long): MatchSummary? = withContext(Dispatchers.IO) {
        runCatching {
            val base = "/rest/v1/live_fx_v?select=home_id,away_id,events,home_stats,away_stats,lineups"
            // oyuncu sütunları (v34: puan + istatistik) sunucuda yoksa bir alt sorgu (eski veritabanı bozulmasın)
            var text: String? = null
            while (text == null) {
                val extra = when (playerCols) { 2 -> ",ratings,pstats"; 1 -> ",ratings"; else -> "" }
                text = try { get("$base$extra&id=eq.$fxId") } catch (e: HttpStatus) {
                    if (e.code != 400 || playerCols == 0) throw e
                    playerCols -= 1
                    null
                }
            }
            val arr = JSONArray(text)
            val o = arr.optJSONObject(0) ?: return@runCatching null
            parseSummary(o)
        }.getOrNull()
    }

    private fun get(path: String): String {
        val c = URL(SUPABASE_URL + path).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.useCaches = false
            c.setRequestProperty("apikey", SUPABASE_ANON_KEY)
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode != 200) throw HttpStatus(c.responseCode)
            return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }

    /** live_fx_v satırları -> canlı maçlar (ağdan bağımsız; testler de kullanır) */
    fun parseRows(text: String): List<FeedEvent> = parseArray(JSONArray(text))

    private fun parseArray(arr: JSONArray): List<FeedEvent> {
        val out = ArrayList<FeedEvent>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val comp = Competition.entries.firstOrNull { it.code == o.optString("comp") } ?: continue
            val kickoff = parseInstant(o.optString("kickoff")) ?: continue
            out += FeedEvent(
                comp = comp,
                home = o.optString("home_name"),
                away = o.optString("away_name"),
                kickoff = kickoff,
                live = liveOf(o),
                homeId = o.optIntOrNull("home_id"),
                awayId = o.optIntOrNull("away_id"),
            )
        }
        return out
    }

    private fun liveOf(o: JSONObject): LiveScore {
        val status = o.optString("status").uppercase()
        // ertelenen / iptal edilen / yarıda kalan maç oynanmamış sayılır (0-0 sayılmamalı)
        val notPlayed = status in NOT_PLAYED
        val state = if (notPlayed) "pre" else o.optString("state").ifEmpty { "pre" }
        val elapsed = o.optIntOrNull("elapsed")
        val extra = o.optIntOrNull("extra")
        val clock = when {
            state == "post" -> "MS"
            status == "HT" -> "İY"
            status == "BT" -> "Ara"
            status == "P" -> "Pen."
            state == "in" && elapsed != null -> "$elapsed'" + if (extra != null && extra > 0) "+$extra'" else ""
            state == "in" -> "Canlı"
            else -> ""
        }
        val homeId = o.optIntOrNull("home_id")
        val events = o.optJSONArray("events")
        val list = ArrayList<MatchEvent>()
        val subs = ArrayList<MatchEvent>()
        val missed = ArrayList<Boolean>()
        val cancelled = ArrayList<Boolean>()
        val goalsCancelled = ArrayList<Boolean>()
        if (events != null) for (j in 0 until events.length()) {
            val e = events.optJSONObject(j) ?: continue
            if (e.optString("k") == "kp") { missed += e.optBoolean("h"); continue }
            // VAR'ın iptal ettiği penaltı (olay listesinde ayrıca gösterilir)
            if (e.optString("k") == "var" && "penalty cancelled" in e.optString("d").lowercase()) cancelled += e.optBoolean("h")
            if (e.optString("k") == "var" && "goal cancelled" in e.optString("d").lowercase()) goalsCancelled += e.optBoolean("h")
            if (e.optString("k") == "deg") {
                // oyuncu değişikliği: p çıkan, a giren oyuncu
                val m = e.optString("m")
                subs += MatchEvent(
                    kind = EventKind.SUB, home = e.optBoolean("h"), minute = m, seconds = minuteSeconds(m),
                    player = e.optString("p").takeIf { it.isNotBlank() && !e.isNull("p") },
                    assist = e.optString("a").takeIf { it.isNotBlank() && !e.isNull("a") },
                    playerId = idOf(e, "pi"),
                    assistId = idOf(e, "ai"),
                )
                continue
            }
            val kind = when (e.optString("k")) {
                "gol" -> EventKind.GOAL
                "pen" -> EventKind.PENALTY
                "kk" -> EventKind.OWN_GOAL
                "sari" -> EventKind.YELLOW
                "kirmizi" -> EventKind.RED
                else -> null
            } ?: continue
            val m = e.optString("m")
            list += MatchEvent(
                kind = kind,
                home = e.optBoolean("h"),
                minute = m,
                seconds = minuteSeconds(m),
                player = e.optString("p").takeIf { it.isNotBlank() && !e.isNull("p") },
                assist = if (kind == EventKind.GOAL) e.optString("a").takeIf { it.isNotBlank() && !e.isNull("a") } else null,
                playerId = idOf(e, "pi"),
                assistId = if (kind == EventKind.GOAL) idOf(e, "ai") else null,
            )
        }
        val hs = o.optJSONObject("home_stats")
        val aws = o.optJSONObject("away_stats")
        val stats = ArrayList<Triple<String, String, String>>()
        if (hs != null && aws != null) for ((name, label) in SHORT_STATS) {
            val pair = statPairOf(hs, aws, name) ?: continue
            stats += Triple(label, pair.first, pair.second)
        }
        return LiveScore(
            state = state,
            home = if (notPlayed) null else o.optIntOrNull("home_score"),
            away = if (notPlayed) null else o.optIntOrNull("away_score"),
            clock = clock,
            events = list,
            stats = stats,
            extraTime = state == "post" && (status == "AET" || status == "PEN"),
            fxId = o.optLong("id").takeIf { it > 0 },
            postponed = notPlayed,
            penalty = if (state == "in") pendingPenalty(events, homeId) else null,
            subs = subs,
            missedPens = missed,
            cancelledPens = cancelled,
            cancelledGoals = goalsCancelled,
            odds = if (state == "in" && !o.isNull("odds")) MarketBook.parse(o.optString("odds")) else emptyMap(),
        )
    }

    /**
     * VAR'ın verdiği ve henüz kullanılmamış penaltı. "Penalty confirmed" kararından sonra gelen ilk yeni olay (gol, kaçan
     * penaltı, kart, değişiklik) penaltının kullanıldığını gösterir, yazı kalkar. Tek istisna: penaltıya sebep olan faul
     * için rakibe aynı dakikada gösterilen kart. Aynı takımın aynı ya da sonraki dakikadaki golü listede karardan önce
     * yazılmışsa da kullanılmış sayılır. Sitede aynı kural (m/live.js penalty, build.py pendPen).
     */
    private fun pendingPenalty(events: JSONArray?, homeId: Int?): Boolean? {
        if (events == null) return null
        fun minute(e: JSONObject): Double {
            val x = Regex("^(\\d+)'?(?:\\+(\\d+))?").find(e.optString("m")) ?: return -1.0
            return x.groupValues[1].toDouble() + (x.groupValues[2].toDoubleOrNull() ?: 0.0) / 100
        }
        var pending: Boolean? = null
        var pm = -1.0
        var pi = -1
        for (j in 0 until events.length()) {
            val e = events.optJSONObject(j) ?: continue
            val side = e.optBoolean("h")
            val k = e.optString("k")
            if (k == "var") {
                val d = e.optString("d").lowercase()
                if ("penalty confirmed" in d) { pending = side; pm = minute(e); pi = j }
                else if ("penalty cancelled" in d && pending == side) pending = null
                continue
            }
            if (pending == null) continue
            if ((k == "sari" || k == "kirmizi") && side != pending && minute(e) <= pm) continue
            pending = null
        }
        if (pending != null) {
            for (j in 0 until pi) {
                val e = events.optJSONObject(j) ?: continue
                if (e.optBoolean("h") == pending && e.optString("k") in setOf("gol", "pen", "kp") && minute(e) >= pm) return null
            }
        }
        return pending
    }

    /** live_fx satırından maç özeti (ağdan bağımsız; testler de kullanır) */
    fun parseSummary(o: JSONObject): MatchSummary {
        val homeId = o.optIntOrNull("home_id")
        // oyuncu değişikliği dakikaları (oyuncu kimliği -> "67'"): değişiklik olayında iki oyuncunun da dakikası aynıdır
        val subMin = HashMap<Int, String>()
        val assists = HashMap<String, String>()
        o.optJSONArray("events")?.let { ev ->
            for (j in 0 until ev.length()) {
                val e = ev.optJSONObject(j) ?: continue
                when (e.optString("k")) {
                    "deg" -> {
                        val m = e.optString("m").takeIf { it.isNotBlank() } ?: continue
                        e.optIntOrNull("pi")?.let { subMin.putIfAbsent(it, m) }
                        e.optIntOrNull("ai")?.let { subMin.putIfAbsent(it, m) }
                    }
                    "gol" -> {
                        val p = e.optString("p").takeIf { it.isNotBlank() && !e.isNull("p") } ?: continue
                        val a = e.optString("a").takeIf { it.isNotBlank() && !e.isNull("a") && it != p } ?: continue
                        assists[com.mactahmin.app.core.assistKey(e.optString("m"), p)] = a
                    }
                }
            }
        }
        var home = TeamLineup(null, emptyList())
        var away = TeamLineup(null, emptyList())
        o.optJSONArray("lineups")?.let { lus ->
            for (i in 0 until lus.length()) {
                val lu = lus.optJSONObject(i) ?: continue
                val team = lu.optJSONObject("team")
                val tid = team?.optIntOrNull("id")
                val list = ArrayList<LineupPlayer>()
                fun add(arr: JSONArray?, starter: Boolean) {
                    if (arr == null) return
                    for (j in 0 until arr.length()) {
                        val p = arr.optJSONObject(j)?.optJSONObject("player") ?: continue
                        val name = p.optString("name").takeIf { it.isNotBlank() && !p.isNull("name") } ?: continue
                        val pid = p.optIntOrNull("id")
                        val grid = p.optString("grid").takeIf { !p.isNull("grid") }?.split(':')?.mapNotNull { it.toIntOrNull() }
                        val sm = pid?.let { subMin[it] }
                        list += LineupPlayer(
                            jersey = p.optIntOrNull("number")?.toString().orEmpty(),
                            name = name,
                            position = p.optString("pos").takeIf { !p.isNull("pos") }.orEmpty(),
                            starter = starter,
                            subbedIn = !starter && sm != null,
                            subbedOut = starter && sm != null,
                            formationPlace = if (starter) j + 1 else 99,
                            shortName = name,
                            id = pid?.toString().orEmpty(),
                            photo = pid?.let { com.mactahmin.app.core.Media.player(it) },
                            subMinute = sm,
                            line = grid?.getOrNull(0),
                            slot = grid?.getOrNull(1),
                        )
                    }
                }
                add(lu.optJSONArray("startXI"), true)
                add(lu.optJSONArray("substitutes"), false)
                val colors = team?.optJSONObject("colors")?.optJSONObject("player")
                fun hex(k: String) = colors?.optString(k)?.takeIf { it.length == 6 && it.all { c -> c.isLetterOrDigit() } }
                val tl = TeamLineup(
                    lu.optString("formation").takeIf { it.isNotBlank() && !lu.isNull("formation") }, list,
                    tid?.toString(), color = hex("primary"), altColor = hex("border"),
                    coach = lu.optJSONObject("coach")?.let { c -> c.optString("name").takeIf { it.isNotBlank() && !c.isNull("name") } },
                )
                if (tid != null && tid == homeId) home = tl else away = tl
            }
        }
        val stats = ArrayList<Triple<String, String, String>>()
        val hs = o.optJSONObject("home_stats")
        val aws = o.optJSONObject("away_stats")
        if (hs != null && aws != null) stats += statRows(hs, aws)
        val ratings = HashMap<String, Double>()
        o.optJSONObject("ratings")?.let { r ->
            for (k in r.keys()) {
                val v = r.optDouble(k)
                if (!v.isNaN() && v > 0 && v <= 10) ratings[k] = v
            }
        }
        val pstats = HashMap<String, com.mactahmin.app.core.PlayerMatchStats>()
        o.optJSONObject("pstats")?.let { ps ->
            for (k in ps.keys()) {
                val a = ps.optJSONArray(k) ?: continue
                val l = (0 until a.length()).map { i -> if (a.isNull(i)) null else a.opt(i) }
                pstats[k] = com.mactahmin.app.core.PlayerMatchStats.of(l.take(12), l.drop(12))
            }
        }
        for ((k, v) in pstats) if (k !in ratings) v.rating?.let { ratings[k] = it }
        return MatchSummary(Lineups(home, away), stats, assists, ratings, pstats)
    }

    /** olaydaki oyuncu kimliği ("pi" / "ai"); yoksa ya da geçersizse null */
    private fun idOf(e: JSONObject, k: String): String? = if (e.isNull(k)) null else e.optLong(k).takeIf { it > 0 }?.toString()

    private fun JSONObject.optIntOrNull(k: String): Int? = if (!has(k) || isNull(k)) null else optString(k).toIntOrNull()

    /** "45'+2'" -> maç saati saniye (uzatmada 45' değerinde kalır; sıralama için) */
    private fun minuteSeconds(m: String): Int = com.mactahmin.app.core.eventSeconds(m)

    private fun parseInstant(s: String): Instant? =
        runCatching { OffsetDateTime.parse(s).toInstant() }.getOrNull() ?: runCatching { Instant.parse(s) }.getOrNull()

    companion object {
        private const val LIST_COLS = "id,comp,state,status,elapsed,extra,home_id,away_id,home_name,away_name,home_score,away_score,kickoff,events,home_stats,away_stats"
        /** değişenleri alma yöntemine rağmen arada bir bütün liste yeniden alınır */
        private const val FULL_EVERY_MS = 3 * 60_000L
        private const val DELTA_OVERLAP_S = 20L
        private val NOT_PLAYED = setOf("PST", "CANC", "ABD", "AWD", "WO", "TBD")

        /** Maç satırında gösterilen kısa istatistikler (kaynak adı -> Türkçe) */
        private val SHORT_STATS = listOf(
            "Ball Possession" to "Topa sahip olma %",
            "Total Shots" to "Şut",
            "Shots on Goal" to "İsabetli şut",
            "Corner Kicks" to "Korner",
            "Fouls" to "Faul",
        )

        /** Maç özetindeki ayrıntılı istatistikler */
        private val SUMMARY_STATS = listOf(
            "Ball Possession" to "Topa sahip olma %",
            "expected_goals" to "Gol beklentisi (xG)",
            "Total Shots" to "Toplam şut",
            "Shots on Goal" to "İsabetli şut",
            "Blocked Shots" to "Engellenen şut",
            "Shots off Goal" to "İsabetsiz şut",
            "Shots insidebox" to "Ceza sahası içinden şut",
            "Shots outsidebox" to "Ceza sahası dışından şut",
            "Corner Kicks" to "Korner",
            "Offsides" to "Ofsayt",
            "Fouls" to "Faul",
            "Yellow Cards" to "Sarı kart",
            "Red Cards" to "Kırmızı kart",
            "Goalkeeper Saves" to "Kurtarış",
            "Total passes" to "Pas",
            "Passes accurate" to "İsabetli pas",
            "Passes %" to "Pas isabeti %",
            "goals_prevented" to "Önlenen gol",
        )

        /** Veri deposundaki maç dosyasının kısa istatistik adları -> canlı verideki adlar */
        val FILE_STATS = mapOf(
            "pos" to "Ball Possession", "xg" to "expected_goals", "sh" to "Total Shots", "sot" to "Shots on Goal",
            "sof" to "Shots off Goal", "bsh" to "Blocked Shots", "sib" to "Shots insidebox", "sob" to "Shots outsidebox",
            "co" to "Corner Kicks", "off" to "Offsides", "fo" to "Fouls", "yc" to "Yellow Cards", "rc" to "Red Cards",
            "sav" to "Goalkeeper Saves", "pas" to "Total passes", "pac" to "Passes accurate", "pp" to "Passes %",
            "gp" to "goals_prevented",
        )

        /** İki takımın istatistik nesnelerinden (canlı verideki adlarla) ekranda gösterilecek satırlar */
        fun statRows(hs: JSONObject, aws: JSONObject): List<Triple<String, String, String>> {
            val out = ArrayList<Triple<String, String, String>>()
            for ((name, label) in SUMMARY_STATS) {
                val pair = statPairOf(hs, aws, name) ?: continue
                out += Triple(label, pair.first, pair.second)
            }
            return out
        }

        private fun statPairOf(hs: JSONObject, aws: JSONObject, name: String): Pair<String, String>? {
            fun v(o: JSONObject): String? = if (!o.has(name) || o.isNull(name)) null else o.optString(name).trim().removeSuffix("%").trim().takeIf { it.isNotEmpty() }
            val h = v(hs)
            val a = v(aws)
            if (h == null && a == null) return null
            val pct = name == "Ball Possession" || name == "Passes %"
            if (pct && (h == null || a == null)) return null
            return (h ?: "0") to (a ?: "0")
        }
    }
}
