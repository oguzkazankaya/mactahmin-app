package com.mactahmin.app.data

import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.EspnEvent
import com.mactahmin.app.core.EventKind
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.MatchEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/** ESPN'in herkese açık skor tablosundan canlı skorları çeker. */
class LiveService {
    /** ESPN kısaltmaları: tek kaynak Competition.slug (yeni lig / kupa eklenince burası ayrıca değişmez) */
    private val slugs = Competition.entries.filter { it.espn }.associateWith { it.slug }

    suspend fun fetch(comps: Collection<Competition>, day: LocalDate): List<EspnEvent> = withContext(Dispatchers.IO) {
        coroutineScope {
            comps.mapNotNull { c -> slugs[c]?.let { c to it } }
                .map { (c, slug) -> async { runCatching { fetchOne(c, slug, day) }.getOrDefault(emptyList()) } }
                .awaitAll()
                .flatten()
        }
    }

    private fun fetchOne(comp: Competition, slug: String, day: LocalDate): List<EspnEvent> {
        val url = "https://site.api.espn.com/apis/site/v2/sports/soccer/$slug/scoreboard?dates=${day.format(DateTimeFormatter.BASIC_ISO_DATE)}"
        val c = URL(url).openConnection() as HttpURLConnection
        val text = try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.useCaches = false
            c.setRequestProperty("Cache-Control", "no-cache")
            if (c.responseCode != 200) return emptyList()
            c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
        val events = JSONObject(text).optJSONArray("events") ?: return emptyList()
        val out = ArrayList<EspnEvent>()
        for (i in 0 until events.length()) {
            val ev = events.getJSONObject(i)
            val kickoff = parseInstant(ev.optString("date")) ?: continue
            val comp0 = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val competitors = comp0.optJSONArray("competitors") ?: continue
            var home: JSONObject? = null
            var away: JSONObject? = null
            for (j in 0 until competitors.length()) {
                val x = competitors.getJSONObject(j)
                if (x.optString("homeAway") == "home") home = x else away = x
            }
            if (home == null || away == null) continue
            val status = ev.optJSONObject("status") ?: comp0.optJSONObject("status")
            val type = status?.optJSONObject("type")
            val statusName = type?.optString("name").orEmpty()
            // ertelenen / iptal edilen maçlar ESPN'de "post" görünür ama oynanmamıştır (0-0 sayılmamalı)
            val notPlayed = type?.optString("state") == "post" &&
                (type.optBoolean("completed", true).not() || listOf("POSTPONED", "CANCEL", "ABANDON", "SUSPEND", "FORFEIT").any { it in statusName })
            val state = if (notPlayed) "pre" else type?.optString("state")?.takeIf { it.isNotEmpty() } ?: "pre"
            val short = type?.optString("shortDetail").orEmpty()
            val clock = when {
                state == "post" -> "MS"
                state == "in" && (short.equals("HT", true) || type?.optString("name") == "STATUS_HALFTIME") -> "İY"
                state == "in" -> status?.optString("displayClock")?.takeIf { it.isNotBlank() } ?: short
                else -> ""
            }
            val homeId = home.optJSONObject("team")?.optString("id") ?: home.optString("id")
            val list = ArrayList<MatchEvent>()
            val details = comp0.optJSONArray("details")
            if (details != null) for (j in 0 until details.length()) {
                val d = details.getJSONObject(j)
                if (d.optBoolean("shootout")) continue
                val kind = when {
                    d.optBoolean("scoringPlay") && d.optBoolean("ownGoal") -> EventKind.OWN_GOAL
                    d.optBoolean("scoringPlay") && d.optBoolean("penaltyKick") -> EventKind.PENALTY
                    d.optBoolean("scoringPlay") -> EventKind.GOAL
                    d.optBoolean("redCard") -> EventKind.RED
                    d.optBoolean("yellowCard") -> EventKind.YELLOW
                    else -> null
                } ?: continue
                val clockObj = d.optJSONObject("clock")
                val athletes = d.optJSONArray("athletesInvolved")
                list += MatchEvent(
                    kind = kind,
                    home = d.optJSONObject("team")?.optString("id") == homeId,
                    minute = clockObj?.optString("displayValue").orEmpty(),
                    seconds = clockObj?.optDouble("value", 0.0)?.toInt() ?: 0,
                    player = athletes?.optJSONObject(0)?.optString("displayName")?.takeIf { it.isNotBlank() },
                )
            }
            val stats = ArrayList<Triple<String, String, String>>()
            fun stat(x: JSONObject, name: String): String? {
                val arr = x.optJSONArray("statistics") ?: return null
                for (k in 0 until arr.length()) {
                    val st = arr.getJSONObject(k)
                    if (st.optString("name") == name) return st.optString("displayValue").takeIf { it.isNotBlank() }
                }
                return null
            }
            for ((name, label) in listOf(
                "possessionPct" to "Topa sahip olma %",
                "totalShots" to "Şut",
                "shotsOnTarget" to "İsabetli şut",
                "wonCorners" to "Korner",
                "foulsCommitted" to "Faul",
            )) {
                val hv = stat(home, name)
                val av = stat(away, name)
                if (hv != null && av != null) stats += Triple(label, hv, av)
            }
            out += EspnEvent(
                comp = comp,
                home = home.optJSONObject("team")?.optString("displayName").orEmpty(),
                away = away.optJSONObject("team")?.optString("displayName").orEmpty(),
                kickoff = kickoff,
                live = LiveScore(
                    state = state,
                    home = if (notPlayed) null else home.optString("score").toIntOrNull(),
                    away = if (notPlayed) null else away.optString("score").toIntOrNull(),
                    clock = clock,
                    events = list,
                    stats = stats,
                    extraTime = state == "post" && (statusName.contains("AET") || statusName.contains("PEN")),
                    espnId = ev.optString("id").takeIf { it.isNotBlank() },
                    espnHome = home.optJSONObject("team")?.optString("displayName"),
                    espnAway = away.optJSONObject("team")?.optString("displayName"),
                    postponed = notPlayed || listOf("POSTPONED", "CANCEL").any { it in statusName },
                ),
            )
        }
        return out
    }

    /** Maç özetini (summary) çeker */
    private fun summary(slug: String, id: String): JSONObject? {
        val c = URL("https://site.api.espn.com/apis/site/v2/sports/soccer/$slug/summary?event=$id").openConnection() as HttpURLConnection
        val text = try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.useCaches = false
            c.setRequestProperty("Cache-Control", "no-cache")
            if (c.responseCode != 200) return null
            c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
        return JSONObject(text)
    }

    /** Maç özeti: kadrolar (açıklanmadıysa boş) ve ayrıntılı istatistikler; hata olursa null. */
    suspend fun summaryOf(comp: Competition, espnId: String): com.mactahmin.app.core.MatchSummary? = withContext(Dispatchers.IO) {
        val slug = slugs[comp] ?: return@withContext null
        runCatching {
            val js = summary(slug, espnId) ?: return@runCatching null
            parseSummary(js)
        }.getOrNull()
    }

    /**
     * Gollerin asistleri: maç anlatımındaki gol olaylarında ilk katılımcı golcü, ikincisi asist yapan oyuncu.
     * Yalnızca anlatımda "Assisted by" geçen goller alınır (asistsiz gol, penaltı ve kendi kalesine gol hariç).
     */
    private fun parseAssists(js: JSONObject): Map<String, String> {
        val out = HashMap<String, String>()
        val ke = js.optJSONArray("keyEvents") ?: return out
        for (k in 0 until ke.length()) {
            val e = ke.optJSONObject(k) ?: continue
            if (!e.optBoolean("scoringPlay") || "Assisted by" !in e.optString("text")) continue
            val parts = e.optJSONArray("participants") ?: continue
            fun name(x: Int) = parts.optJSONObject(x)?.optJSONObject("athlete")?.optString("displayName")?.takeIf { it.isNotBlank() }
            val scorer = name(0) ?: continue
            val assist = name(1)?.takeIf { it != scorer } ?: continue
            val min = e.optJSONObject("clock")?.optString("displayValue").orEmpty()
            out[com.mactahmin.app.core.assistKey(min, scorer)] = assist
        }
        return out
    }

    /** ESPN maç özeti JSON'u -> kadrolar + istatistikler (ağdan bağımsız; ekran görüntüsü testleri de kullanır) */
    fun parseSummary(js: JSONObject): com.mactahmin.app.core.MatchSummary {
        run {
            // oyuncu değişikliği dakikaları (oyuncu kimliği -> "67'")
            val subIn = HashMap<String, String>()
            val subOut = HashMap<String, String>()
            js.optJSONArray("keyEvents")?.let { ke ->
                for (k in 0 until ke.length()) {
                    val e = ke.optJSONObject(k) ?: continue
                    if (e.optJSONObject("type")?.optString("type") != "substitution") continue
                    val min = e.optJSONObject("clock")?.optString("displayValue")?.takeIf { it.isNotBlank() } ?: continue
                    val parts = e.optJSONArray("participants") ?: continue
                    fun pid(x: Int) = parts.optJSONObject(x)?.optJSONObject("athlete")?.optString("id")?.takeIf { it.isNotBlank() }
                    pid(0)?.let { subIn.putIfAbsent(it, min) }
                    pid(1)?.let { subOut.putIfAbsent(it, min) }
                }
            }
            // kadrolar
            val rosters = js.optJSONArray("rosters")
            var home = com.mactahmin.app.core.TeamLineup(null, emptyList())
            var away = com.mactahmin.app.core.TeamLineup(null, emptyList())
            if (rosters != null) for (i in 0 until rosters.length()) {
                val r = rosters.getJSONObject(i)
                val list = ArrayList<com.mactahmin.app.core.LineupPlayer>()
                val arr = r.optJSONArray("roster")
                if (arr != null) for (j in 0 until arr.length()) {
                    val p = arr.getJSONObject(j)
                    val ath = p.optJSONObject("athlete")
                    val name = ath?.optString("displayName").orEmpty()
                    if (name.isBlank()) continue
                    val short = ath?.optString("shortName")?.takeIf { it.isNotBlank() } ?: name
                    list += com.mactahmin.app.core.LineupPlayer(
                        jersey = p.optString("jersey"),
                        name = name,
                        position = p.optJSONObject("position")?.optString("abbreviation").orEmpty(),
                        starter = p.optBoolean("starter"),
                        subbedIn = p.optBoolean("subbedIn"),
                        subbedOut = p.optBoolean("subbedOut"),
                        formationPlace = p.optString("formationPlace").toIntOrNull() ?: 99,
                        shortName = short,
                        id = ath?.optString("id").orEmpty(),
                        photo = ath?.optString("id")?.takeIf { id -> id.isNotBlank() && id.all { it.isDigit() } }
                            ?.let { PlayerPhotos.espn(it) },
                        subMinute = ath?.optString("id")?.let { id -> if (p.optBoolean("starter")) subOut[id] else subIn[id] },
                    )
                }
                val team = r.optJSONObject("team")
                fun hex(k: String) = team?.optString(k)?.takeIf { it.length == 6 && it.all { c -> c.isLetterOrDigit() } }
                val tl = com.mactahmin.app.core.TeamLineup(
                    r.optString("formation").takeIf { it.isNotBlank() && it != "null" }, list,
                    team?.optString("id")?.takeIf { it.isNotBlank() },
                    color = hex("color"), altColor = hex("alternateColor"),
                )
                if (r.optString("homeAway") == "home") home = tl else away = tl
            }
            // istatistikler (boxscore)
            val teams = js.optJSONObject("boxscore")?.optJSONArray("teams")
            val byTeam = HashMap<String, Map<String, String>>()
            if (teams != null) for (i in 0 until teams.length()) {
                val t = teams.getJSONObject(i)
                val m = HashMap<String, String>()
                val st = t.optJSONArray("statistics")
                if (st != null) for (j in 0 until st.length()) {
                    val x = st.getJSONObject(j)
                    m[x.optString("name")] = x.optString("displayValue")
                }
                byTeam[t.optString("homeAway")] = m
            }
            val stats = ArrayList<Triple<String, String, String>>()
            val hs = byTeam["home"]
            val aws = byTeam["away"]
            if (hs != null && aws != null) {
                for ((name, label, pct) in STAT_LABELS) {
                    var h = hs[name] ?: continue
                    var a = aws[name] ?: continue
                    if (pct) {
                        h = ((h.toDoubleOrNull() ?: continue) * 100).toInt().toString()
                        a = ((a.toDoubleOrNull() ?: continue) * 100).toInt().toString()
                    }
                    stats += Triple(label, h, a)
                }
            }
            return com.mactahmin.app.core.MatchSummary(com.mactahmin.app.core.Lineups(home, away), stats, parseAssists(js))
        }
    }

    /**
     * Maç anlatımını çekip bekleyen penaltıyı döner (true ev sahibi, false deplasman, null yok).
     * Hata olursa null.
     */
    suspend fun pendingPenalty(comp: Competition, live: LiveScore): Boolean? = withContext(Dispatchers.IO) {
        val slug = slugs[comp] ?: return@withContext null
        val id = live.espnId ?: return@withContext null
        val home = live.espnHome ?: return@withContext null
        val away = live.espnAway ?: return@withContext null
        runCatching {
            val js = summary(slug, id) ?: return@runCatching null
            val arr = js.optJSONArray("commentary") ?: return@runCatching null
            val items = (0 until arr.length()).map { arr.getJSONObject(it) }
                .sortedBy { it.optInt("sequence", 0) }
            com.mactahmin.app.core.PenaltyWatch.pending(items.map { it.optString("text") }, home, away)
        }.getOrNull()
    }

    companion object {
        /** ESPN istatistik adı -> Türkçe ad, oran mı (0..1 -> %) */
        private val STAT_LABELS = listOf(
            Triple("possessionPct", "Topa sahip olma %", false),
            Triple("totalShots", "Toplam şut", false),
            Triple("shotsOnTarget", "İsabetli şut", false),
            Triple("blockedShots", "Engellenen şut", false),
            Triple("wonCorners", "Korner", false),
            Triple("offsides", "Ofsayt", false),
            Triple("foulsCommitted", "Faul", false),
            Triple("yellowCards", "Sarı kart", false),
            Triple("redCards", "Kırmızı kart", false),
            Triple("saves", "Kurtarış", false),
            Triple("totalPasses", "Pas", false),
            Triple("passPct", "Pas isabeti %", true),
            Triple("totalCrosses", "Orta", false),
            Triple("totalTackles", "Müdahale", false),
            Triple("interceptions", "Top kapma", false),
            Triple("totalClearance", "Uzaklaştırma", false),
        )
    }

    private fun parseInstant(s: String): Instant? =
        runCatching { Instant.parse(s) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(s.replace("Z", ":00Z")).toInstant() }.getOrNull()
}
