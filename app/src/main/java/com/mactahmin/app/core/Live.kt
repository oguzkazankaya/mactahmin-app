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

/**
 * Takımın kart sayısı (sarı + kırmızı). football-data ile aynı kural: ikinci sarıdan kırmızı gören oyuncunun
 * ilk sarısı sayılmaz (ESPN ikisini de ayrı olay olarak verir).
 */
fun cardCount(events: List<MatchEvent>, home: Boolean): Int {
    val mine = events.filter { it.home == home }
    val reds = mine.filter { it.kind == EventKind.RED }
    val yellows = mine.filter { it.kind == EventKind.YELLOW }
    val secondYellow = reds.count { r -> r.player != null && yellows.any { it.player == r.player } }
    return yellows.size + reds.size - secondYellow
}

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
    /** Maç uzatmaya (ve penaltılara) gitti: skor 120 dakikanın skorudur */
    val extraTime: Boolean = false,
    /** Maç ertelendi / iptal edildi (oynanmayacak): canlı sorgu seyrekleşir */
    val postponed: Boolean = false,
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
            val low = Names.normalizeText(t)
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
    private val NON_WORD = Regex("[^a-z0-9 ]")
    private val STOP = setOf(
        "fc", "cf", "ac", "as", "sc", "afc", "cd", "ud", "ss", "us", "club", "de", "the", "and", "1", "sv",
        "vfb", "vfl", "tsg", "rc", "ogc", "stade", "olympique", "calcio", "sk", "fk", "bk", "kv", "05", "04", "98", "07", "1846",
    )

    private fun tokens(s: String): List<String> =
        Names.normalize(s).replace(NON_WORD, " ").split(' ').filter { it.isNotBlank() && it !in STOP }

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
    /** Tabloya canlı (ya da veriye henüz girmemiş) bir maç işlendi mi */
    val liveApplied: Boolean = false,
    /** Puan silme cezası */
    val deduction: Int = 0,
) {
    val points get() = 3 * won + drawn - deduction
    val goalDiff get() = goalsFor - goalsAgainst
}

/** Oynanmakta olan (ya da bitmiş ama veriye henüz girmemiş) maçları "şu an bitse" gibi tabloya işler. */
object LiveTable {
    /**
     * [headToHead]: puan eşitliğinde ikili averaj kullanılan liglerde (La Liga, Serie A, Süper Lig) eşit puanlı
     * takımlar resmi sıralamadaki yerlerini korur; diğerlerinde averaj ve atılan gol belirler.
     */
    fun apply(base: List<TableLine>, live: List<Pair<Match, LiveScore>>, headToHead: Boolean = false): List<TableLine> {
        val map = LinkedHashMap<String, TableLine>()
        base.forEach { map[it.team] = it }
        for ((m, s) in live) {
            val hg = s.home ?: continue
            val ag = s.away ?: continue
            val playing = s.state == "in"
            map[m.home]?.let { r -> map[m.home] = add(r, hg, ag, playing) }
            map[m.away]?.let { r -> map[m.away] = add(r, ag, hg, playing) }
        }
        return map.values.sortedWith(
            if (headToHead) compareByDescending<TableLine> { it.points }.thenBy { it.baseRank }
            else compareByDescending<TableLine> { it.points }
                .thenByDescending { it.goalDiff }
                .thenByDescending { it.goalsFor }
                .thenBy { it.baseRank }
        )
    }

    private fun add(r: TableLine, f: Int, a: Int, playing: Boolean) = r.copy(
        played = r.played + 1,
        won = r.won + if (f > a) 1 else 0,
        drawn = r.drawn + if (f == a) 1 else 0,
        lost = r.lost + if (f < a) 1 else 0,
        goalsFor = r.goalsFor + f,
        goalsAgainst = r.goalsAgainst + a,
        // aynı takımın veriye henüz girmemiş eski bir maçı "sahada" işaretini silmesin
        playing = r.playing || playing,
        liveApplied = true,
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
    /** Kısa ad (ör. "J. Pickford") */
    val shortName: String = name,
    /** ESPN oyuncu kimliği (oyuncu sayfası için; bilinmiyorsa boş) */
    val id: String = "",
)

data class TeamLineup(val formation: String?, val players: List<LineupPlayer>, val teamId: String? = null) {
    val starters get() = players.filter { it.starter }.sortedBy { it.formationPlace }
    val subs get() = players.filter { !it.starter }

    /**
     * Saha dizilimi: ilk satır kaleci, sonra savunmadan hücuma dizilişteki çizgiler (ör. 4-2-3-1 -> 4, 2, 3, 1).
     * Her çizgide oyuncular soldan sağa (oyuncunun kendi solu). Diziliş / mevki bilgisi yetersizse null.
     */
    fun pitchRows(): List<List<LineupPlayer>>? {
        val st = starters
        if (st.size != 11) return null
        val lines = formation?.split('-')?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.isNotEmpty() && it.sum() == 10 } ?: return null
        val gk = st.firstOrNull { depth(it.position) == 0 } ?: st.minByOrNull { it.formationPlace } ?: return null
        val outfield = (st - gk).sortedWith(compareBy<LineupPlayer> { depth(it.position) }.thenBy { it.formationPlace })
        val rows = ArrayList<List<LineupPlayer>>()
        rows += listOf(gk)
        var i = 0
        for (n in lines) {
            rows += outfield.subList(i, i + n).sortedWith(compareBy<LineupPlayer> { side(it.position) }.thenBy { it.formationPlace })
            i += n
        }
        return rows
    }

    companion object {
        /** Mevki derinliği: 0 kaleci, 1 savunma, 2 ön libero, 3 orta saha, 4 ofansif orta saha / kanat, 5 forvet */
        fun depth(pos: String): Int {
            val p = pos.uppercase()
            return when {
                p.startsWith("G") -> 0
                // kanat bekleri: 3'lü savunmada orta saha, 5'li savunmada savunma hattına düşer
                p.endsWith("WB") -> 2
                p.startsWith("CD") || p == "D" || p.startsWith("SW") || p.endsWith("B") -> 1
                p.startsWith("DM") -> 2
                p.startsWith("AM") || p == "LW" || p == "RW" || p.startsWith("LW") || p.startsWith("RW") -> 4
                p.startsWith("F") || p.startsWith("CF") || p.startsWith("S") -> 5
                else -> 3
            }
        }

        /** Yatay konum (oyuncunun kendi gözünden): 0 sol kanat, 1 sol iç, 2 orta, 3 sağ iç, 4 sağ kanat */
        fun side(pos: String): Int {
            val p = pos.uppercase()
            return when {
                p.startsWith("L") && !p.contains('-') && p.length > 1 -> 0
                p.endsWith("-L") -> 1
                p.startsWith("R") && !p.contains('-') && p.length > 1 -> 4
                p.endsWith("-R") -> 3
                else -> 2
            }
        }
    }
}

/** İki takımın kadroları; açıklanmadıysa takım listeleri boştur. */
data class Lineups(val home: TeamLineup, val away: TeamLineup) {
    val announced get() = home.players.isNotEmpty() || away.players.isNotEmpty()
}

/** ESPN maç özetinden: kadrolar ve ayrıntılı istatistikler (ad, ev, deplasman) */
data class MatchSummary(val lineups: Lineups?, val stats: List<Triple<String, String, String>>)
