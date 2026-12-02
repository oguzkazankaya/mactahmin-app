package com.mactahmin.app.core

import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.min

enum class EventKind { GOAL, PENALTY, OWN_GOAL, YELLOW, RED }

/**
 * Maç olayı (ESPN). [home]: olayın yazıldığı taraf (kendi kalesine golde golün lehine olduğu takım).
 * [seconds]: maç saati (uzatmalarda 45' / 90' değerinde kalır), [minute]: "45'+2'" gibi gösterim.
 */
data class MatchEvent(
    val kind: EventKind,
    val home: Boolean,
    val minute: String,
    val seconds: Int,
    val player: String?,
)

/** Canlı skor (ESPN). state: "pre" başlamadı, "in" oynanıyor, "post" bitti. */
data class LiveScore(
    val state: String,
    val home: Int?,
    val away: Int?,
    /** Dakika ya da durum: "67'", "İY", "MS" ... */
    val clock: String,
    /** Goller ve kartlar, maçtaki sırasıyla */
    val events: List<MatchEvent> = emptyList(),
    /** İstatistikler: ad -> (ev, deplasman) */
    val stats: List<Triple<String, String, String>> = emptyList(),
    /** ESPN maç kimliği (anlatım / penaltı takibi için) */
    val espnId: String? = null,
    /** ESPN'deki takım adları (anlatımda takım tanımak için) */
    val espnHome: String? = null,
    val espnAway: String? = null,
)

/**
 * Maç anlatımından (ESPN commentary) bekleyen penaltıyı bulur.
 * "Penalty <Takım>. ... draws a foul in the penalty area." penaltının verildiğini gösterir;
 * sonrasında penaltıyla ilgili başka bir satır (gol, kaçan, kurtarılan, VAR iptali) çıkarsa penaltı bitmiştir.
 * Dönüş: true = ev sahibi kullanacak, false = deplasman, null = bekleyen penaltı yok.
 */
object PenaltyWatch {
    fun pending(lines: List<String>, home: String, away: String): Boolean? {
        var pending: Boolean? = null
        val h = Names.normalize(home)
        val a = Names.normalize(away)
        for (raw in lines) {
            val t = raw.trim().removePrefix("VAR Decision:").trim()
            val low = Names.normalize(t)
            if (!low.contains("penalt")) continue
            if (low.startsWith("penalty conceded")) continue
            if (low.startsWith("penalty ") && !low.startsWith("penalty -") &&
                !low.startsWith("penalty saved") && !low.startsWith("penalty missed")
            ) {
                val team = low.removePrefix("penalty ").substringBefore(". ").trim().trimEnd('.')
                when {
                    team.isNotEmpty() && (h.startsWith(team) || team.startsWith(h)) -> { pending = true; continue }
                    team.isNotEmpty() && (a.startsWith(team) || team.startsWith(a)) -> { pending = false; continue }
                }
            }
            // penaltıyla ilgili başka bir gelişme: sonuçlandı ya da iptal edildi
            pending = null
        }
        return pending
    }
}

/** ESPN skor tablosundaki bir maç. */
class EspnEvent(
    val comp: Competition,
    val home: String,
    val away: String,
    val kickoff: Instant,
    val live: LiveScore,
)

/**
 * ESPN maçlarını uygulamadaki maçlarla eşleştirir: aynı turnuva, başlama saati en fazla 3 saat farklı,
 * takım adları benzer (önce bilinen ad eşlemeleri, sonra harf / kelime benzerliği).
 */
object LiveMatcher {
    private val STOP = setOf(
        "fc", "cf", "ac", "as", "sc", "afc", "cd", "ud", "ss", "us", "club", "de", "the", "and", "1", "sv",
        "vfb", "vfl", "tsg", "rc", "ogc", "stade", "olympique", "calcio", "sk", "fk", "bk", "kv", "05", "04", "98", "07", "1846",
    )

    private fun tokens(s: String): List<String> =
        Names.normalize(s).replace(Regex("[^a-z0-9 ]"), " ").split(' ').filter { it.isNotBlank() && it !in STOP }

    /** 0..1 arası ad benzerliği */
    fun similarity(a: String, b: String): Double {
        if (Names.normalize(a) == Names.normalize(b)) return 1.0
        val ta = tokens(a)
        val tb = tokens(b)
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        var hit = 0
        for (t in ta) {
            if (tb.any { u -> u == t || (min(u.length, t.length) >= 4 && (u.startsWith(t.take(4)) || t.startsWith(u.take(4)))) }) hit++
        }
        return hit.toDouble() / min(ta.size, tb.size) * 0.9
    }

    fun match(events: List<EspnEvent>, matches: List<Match>, known: Set<String>): Map<String, LiveScore> {
        val out = HashMap<String, LiveScore>()
        val used = HashSet<String>()
        val scored = ArrayList<Triple<Double, EspnEvent, Match>>()
        for (e in events) {
            val h = Names.canonical(e.home, known)
            val a = Names.canonical(e.away, known)
            for (m in matches) {
                if (m.comp != e.comp) continue
                val ko = ZonedDateTime.of(m.kickoff, ISTANBUL).toInstant()
                if (abs(ko.epochSecond - e.kickoff.epochSecond) > 3 * 3600) continue
                val sh = similarity(h, m.home)
                val sa = similarity(a, m.away)
                if (sh < 0.4 || sa < 0.4) continue
                scored += Triple(sh + sa, e, m)
            }
        }
        val usedEvents = HashSet<EspnEvent>()
        for ((_, e, m) in scored.sortedByDescending { it.first }) {
            if (m.key in used || e in usedEvents) continue
            used += m.key
            usedEvents += e
            out[m.key] = e.live
        }
        return out
    }
}

/** Puan tablosu satırı (canlı skorlar işlenmiş olabilir). */
data class TableLine(
    val team: String,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    /** Canlı skorlar işlenmeden önceki sıra */
    val baseRank: Int,
    /** Takım şu an sahada mı */
    val playing: Boolean = false,
    /** Takımın gözünden canlı skor ve dakika, ör. "1-0 · 67'" */
    val liveText: String? = null,
    /** Puan silme cezası */
    val deduction: Int = 0,
) {
    val points get() = 3 * won + drawn - deduction
    val goalDiff get() = goalsFor - goalsAgainst
}

/** Oynanmakta olan (ya da bitmiş ama veriye henüz girmemiş) maçları "şu an bitse" gibi tabloya işler. */
object LiveTable {
    fun apply(base: List<TableLine>, live: List<Pair<Match, LiveScore>>): List<TableLine> {
        val map = LinkedHashMap<String, TableLine>()
        base.forEach { map[it.team] = it }
        for ((m, s) in live) {
            val hg = s.home ?: continue
            val ag = s.away ?: continue
            val playing = s.state == "in"
            val clock = if (playing) " · ${s.clock}" else " · MS"
            map[m.home]?.let { r -> map[m.home] = add(r, hg, ag, playing, "$hg-$ag$clock") }
            map[m.away]?.let { r -> map[m.away] = add(r, ag, hg, playing, "$ag-$hg$clock") }
        }
        return map.values.sortedWith(
            compareByDescending<TableLine> { it.points }
                .thenByDescending { it.goalDiff }
                .thenByDescending { it.goalsFor }
                .thenBy { it.baseRank }
        )
    }

    private fun add(r: TableLine, f: Int, a: Int, playing: Boolean, text: String) = r.copy(
        played = r.played + 1,
        won = r.won + if (f > a) 1 else 0,
        drawn = r.drawn + if (f == a) 1 else 0,
        lost = r.lost + if (f < a) 1 else 0,
        goalsFor = r.goalsFor + f,
        goalsAgainst = r.goalsAgainst + a,
        playing = playing,
        liveText = text,
    )
}

/** Maç kadrosundaki oyuncu (ESPN). */
data class LineupPlayer(
    val jersey: String,
    val name: String,
    /** ESPN mevki kısaltması (G, CD-L, DM, F ...) */
    val position: String,
    val starter: Boolean,
    val subbedIn: Boolean,
    val subbedOut: Boolean,
    val formationPlace: Int,
)

data class TeamLineup(val formation: String?, val players: List<LineupPlayer>) {
    val starters get() = players.filter { it.starter }.sortedBy { it.formationPlace }
    val subs get() = players.filter { !it.starter }
}

/** İki takımın kadroları; açıklanmadıysa takım listeleri boştur. */
data class Lineups(val home: TeamLineup, val away: TeamLineup) {
    val announced get() = home.players.isNotEmpty() || away.players.isNotEmpty()
}

/** ESPN maç özetinden: kadrolar ve ayrıntılı istatistikler (ad, ev, deplasman) */
data class MatchSummary(val lineups: Lineups?, val stats: List<Triple<String, String, String>>)
