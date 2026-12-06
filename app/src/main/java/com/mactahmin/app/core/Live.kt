package com.mactahmin.app.core

import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.min

enum class EventKind { GOAL, PENALTY, OWN_GOAL, YELLOW, RED,
    /** oyuncu değişikliği ([MatchEvent.player] çıkan, [MatchEvent.assist] giren); yalnızca [LiveScore.subs] listesinde */
    SUB }

/**
 * Maç olayı. [home]: olayın yazıldığı taraf (kendi kalesine golde golün lehine olduğu takım).
 * [seconds]: maç saati (uzatmalarda 45' / 90' değerinde kalır), [minute]: "45'+2'" gibi gösterim.
 */
data class MatchEvent(
    val kind: EventKind,
    val home: Boolean,
    val minute: String,
    val seconds: Int,
    val player: String?,
    /** golü hazırlayan oyuncu (biliniyorsa) */
    val assist: String? = null,
    /** oyuncunun kaynaktaki kimliği (biliniyorsa; adın doğru yazımı oyuncu dizininden bununla bulunur) */
    val playerId: String? = null,
    /** [assist] alanındaki oyuncunun (asist yapan / oyuna giren) kimliği */
    val assistId: String? = null,
)

/**
 * Takımın kart sayısı (sarı + kırmızı). football-data ile aynı kural: ikinci sarıdan kırmızı gören oyuncunun
 * ilk sarısı sayılmaz (canlı veri ikisini de ayrı olay olarak verebilir).
 */
fun cardCount(events: List<MatchEvent>, home: Boolean): Int {
    val mine = events.filter { it.home == home }
    val reds = mine.filter { it.kind == EventKind.RED }
    val yellows = mine.filter { it.kind == EventKind.YELLOW }
    val secondYellow = reds.count { r -> r.player != null && yellows.any { it.player == r.player } }
    return yellows.size + reds.size - secondYellow
}

/** Canlı skor. state: "pre" başlamadı, "in" oynanıyor, "post" bitti. */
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
    /** Canlı veri kaynağındaki (API-Football) maç kimliği: maç özeti ve favori bildirimleri bununla eşleşir */
    val fxId: Long? = null,
    /** VAR'ın verdiği ve henüz kullanılmamış penaltı: true ev sahibi, false deplasman, null yok */
    val penalty: Boolean? = null,
    /** Maç uzatmaya (ve penaltılara) gitti: skor 120 dakikanın skorudur */
    val extraTime: Boolean = false,
    /** Maç ertelendi / iptal edildi (oynanmayacak): canlı sorgu seyrekleşir */
    val postponed: Boolean = false,
    /** Oyuncu değişiklikleri ([EventKind.SUB]); [events] gol ve kartlardan ayrı tutulur (hesaplar onları sayar) */
    val subs: List<MatchEvent> = emptyList(),
    /**
     * Canlı piyasa oranları (pazar kodu -> oran, [MarketBook] kodları; sunucudaki live_fx.odds). Askıdaki seçenek ve
     * eskiyen oran yok; boşsa bu maç için canlı oran yok.
     */
    val odds: Map<String, Double> = emptyMap(),
    /** Kaçan penaltılar (canlı olay "kp"), maçtaki sırasıyla: true ev sahibi kaçırdı */
    val missedPens: List<Boolean> = emptyList(),
    /** VAR'ın iptal ettiği penaltılar ("Penalty cancelled"), sırasıyla: true ev sahibinin penaltısı */
    val cancelledPens: List<Boolean> = emptyList(),
    /** VAR'ın iptal ettiği goller ("Goal cancelled"), sırasıyla: true ev sahibinin golü */
    val cancelledGoals: List<Boolean> = emptyList(),
)

/** Canlı veri kaynağındaki bir maç ([homeId] / [awayId]: kaynağın takım kimlikleri). */
class FeedEvent(
    val comp: Competition,
    val home: String,
    val away: String,
    val kickoff: Instant,
    val live: LiveScore,
    val homeId: Int? = null,
    val awayId: Int? = null,
)

/**
 * Canlı veri maçlarını uygulamadaki maçlarla eşleştirir: aynı turnuva, başlama saati en fazla 3 saat farklı.
 * Önce takım kimlikleri (takım kütüphanesindeki eşleme: [apiTeams] kimlik -> veri adı; ertelenen maçta tarih farkı
 * önemsiz), sonra ad benzerliği (bilinen ad eşlemeleri, harf / kelime benzerliği).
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

    fun match(events: List<FeedEvent>, matches: List<Match>, known: Set<String>, apiTeams: Map<Int, String> = emptyMap()): Map<String, LiveScore> {
        val out = HashMap<String, LiveScore>()
        val used = HashSet<String>()
        val scored = ArrayList<Triple<Double, FeedEvent, Match>>()
        for (e in events) {
            val hk = e.homeId?.let { apiTeams[it] }
            val ak = e.awayId?.let { apiTeams[it] }
            val h = hk ?: Names.canonical(e.home, known)
            val a = ak ?: Names.canonical(e.away, known)
            for (m in matches) {
                if (m.comp != e.comp) continue
                val ko = ZonedDateTime.of(m.kickoff, ISTANBUL).toInstant()
                val gap = abs(ko.epochSecond - e.kickoff.epochSecond)
                // kimlikle birebir eşleşme: saat / gün farkı 2 günü geçmedikçe kesin
                if (hk != null && ak != null && hk == m.home && ak == m.away && gap <= 2 * 86400) {
                    scored += Triple(3.0, e, m)
                    continue
                }
                if (gap > 3 * 3600) continue
                val sh = similarity(h, m.home)
                val sa = similarity(a, m.away)
                if (sh < 0.4 || sa < 0.4) continue
                scored += Triple(sh + sa, e, m)
            }
        }
        val usedEvents = HashSet<FeedEvent>()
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

/** Maç kadrosundaki oyuncu. */
data class LineupPlayer(
    val jersey: String,
    val name: String,
    /** mevki kısaltması (G, D, M, F; eski kayıtlarda ayrıntılı: CD-L, DM ...) */
    val position: String,
    val starter: Boolean,
    val subbedIn: Boolean,
    val subbedOut: Boolean,
    val formationPlace: Int,
    /** Kısa ad (ör. "J. Pickford") */
    val shortName: String = name,
    /** oyuncu kimliği (oyuncu sayfası için; bilinmiyorsa boş) */
    val id: String = "",
    /** fotoğraf adresi (yalnızca fotoğrafı olan oyuncular) */
    val photo: String? = null,
    /** ilk 11 oyuncusu için oyundan çıktığı, yedek için oyuna girdiği dakika ("67'") */
    val subMinute: String? = null,
    /** sahadaki yeri: hat (1 kaleci, 2 savunma ...) ve hattaki sıra (oyuncunun kendi solundan sağına) */
    val line: Int? = null,
    val slot: Int? = null,
    /** muhtemel 11'de: 1 eksik oyuncunun yerine konan, 2 oynaması şüpheli; açıklanmış kadroda 0 */
    val note: Int = 0,
    /** kaptan */
    val captain: Boolean = false,
)

data class TeamLineup(
    val formation: String?,
    val players: List<LineupPlayer>,
    val teamId: String? = null,
    /** takımın forma renkleri ("rrggbb"); bilinmiyorsa null */
    val color: String? = null,
    val altColor: String? = null,
    /** teknik direktör */
    val coach: String? = null,
) {
    val starters get() = players.filter { it.starter }.sortedBy { it.formationPlace }
    val subs get() = players.filter { !it.starter }

    /**
     * Saha dizilimi: ilk satır kaleci, sonra savunmadan hücuma dizilişteki çizgiler (ör. 4-2-3-1 -> 4, 2, 3, 1).
     * Her çizgide oyuncular soldan sağa (oyuncunun kendi solu). Diziliş / mevki bilgisi yetersizse null.
     */
    fun pitchRows(): List<List<LineupPlayer>>? {
        val st = starters
        if (st.size != 11) return null
        // sahadaki yerler biliniyorsa (canlı veri): hat hat, her hatta soldan sağa
        if (st.all { it.line != null && it.slot != null }) {
            val rows = st.groupBy { it.line!! }.toSortedMap().values.map { r -> r.sortedBy { it.slot } }
            if (rows.first().size == 1) return rows
        }
        // eski kayıtlar (Opta) diziliş yuvaları: her dizilişte yuva numarası hattı ve yatay sırayı kesin belirler
        // (mevki etiketleri yanıltıcı olabilir: 3-4-2-1'de iki on numara "CF-R / CF-L" diye gelir)
        val slots = SLOTS[formation?.trim()?.lowercase()]
        if (slots != null) {
            val byPlace = st.associateBy { it.formationPlace }
            if (byPlace.size == 11 && (1..11).all { it in byPlace }) {
                return listOf(listOf(byPlace.getValue(1))) + slots.map { row -> row.map { byPlace.getValue(it) } }
            }
        }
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
        /** Diziliş -> hatlar (savunmadan hücuma), her hatta yuvalar oyuncunun kendi solundan sağına */
        private val SLOTS: Map<String, List<List<Int>>> = mapOf(
            "4-2-3-1" to listOf(listOf(3, 6, 5, 2), listOf(4, 8), listOf(11, 10, 7), listOf(9)),
            "4-3-3" to listOf(listOf(3, 6, 5, 2), listOf(8, 4, 7), listOf(11, 9, 10)),
            "3-4-2-1" to listOf(listOf(4, 5, 6), listOf(3, 8, 7, 2), listOf(11, 10), listOf(9)),
            "4-4-2" to listOf(listOf(3, 6, 5, 2), listOf(11, 8, 4, 7), listOf(9, 10)),
            "3-5-2" to listOf(listOf(4, 5, 6), listOf(3, 8, 11, 7, 2), listOf(9, 10)),
            "4-1-4-1" to listOf(listOf(3, 6, 5, 2), listOf(4), listOf(11, 10, 8, 7), listOf(9)),
            "5-3-2" to listOf(listOf(3, 4, 5, 6, 2), listOf(11, 8, 7), listOf(9, 10)),
            "3-4-3" to listOf(listOf(4, 5, 6), listOf(3, 8, 7, 2), listOf(11, 9, 10)),
            "3-1-4-2" to listOf(listOf(6, 4, 5), listOf(8), listOf(3, 11, 7, 2), listOf(10, 9)),
            "3-4-1-2" to listOf(listOf(4, 5, 6), listOf(3, 8, 7, 2), listOf(9), listOf(11, 10)),
            "5-4-1" to listOf(listOf(3, 4, 5, 6, 2), listOf(11, 10, 8, 7), listOf(9)),
            "4-1-3-2" to listOf(listOf(3, 6, 5, 2), listOf(4), listOf(11, 8, 7), listOf(10, 9)),
            "4-5-1" to listOf(listOf(3, 6, 5, 2), listOf(11, 8, 10, 4, 7), listOf(9)),
            "3-5-1-1" to listOf(listOf(4, 5, 6), listOf(3, 8, 11, 7, 2), listOf(10), listOf(9)),
            "4-4-1-1" to listOf(listOf(3, 6, 5, 2), listOf(11, 8, 4, 7), listOf(10), listOf(9)),
            "4-3-1-2" to listOf(listOf(3, 6, 5, 2), listOf(11, 4, 7), listOf(8), listOf(10, 9)),
            "4-3-2-1" to listOf(listOf(3, 6, 5, 2), listOf(7, 4, 8), listOf(11, 10), listOf(9)),
            "4-2-2-2" to listOf(listOf(3, 6, 5, 2), listOf(8, 4), listOf(11, 7), listOf(9, 10)),
            "4-1-2-1-2" to listOf(listOf(3, 6, 5, 2), listOf(4), listOf(11, 7), listOf(8), listOf(9, 10)),
            "3-4-3-d" to listOf(listOf(4, 5, 8), listOf(6), listOf(3, 2), listOf(7), listOf(11, 9, 10)),
            "3-3-3-1" to listOf(listOf(4, 5, 6), listOf(3, 8, 2), listOf(11, 7, 10), listOf(9))
        )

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

/** Maç özeti: kadrolar ve ayrıntılı istatistikler (ad, ev, deplasman) */
data class MatchSummary(
    val lineups: Lineups?,
    val stats: List<Triple<String, String, String>>,
    /** Golü hazırlayan oyuncu: [assistKey] (dakika + golcü) -> asist yapan (asist yoksa kayıt yok) */
    val assists: Map<String, String> = emptyMap(),
    /** Bu maçtaki oyuncu puanları (oyuncu kimliği -> 0-10; canlıda güncellenir, yoksa boş) */
    val ratings: Map<String, Double> = emptyMap(),
    /** Bu maçtaki oyuncu istatistikleri (oyuncu kimliği -> istatistikler) */
    val pstats: Map<String, PlayerMatchStats> = emptyMap(),
    /** stadyum, şehir, hakem (veri deposundaki maç dosyasından; canlı veride yok) */
    val venue: String? = null,
    val city: String? = null,
    val referee: String? = null,
)

/**
 * Oyuncunun bir maçtaki istatistikleri (API-Football). Bilinmeyen değer null; sayılar maç içi toplam.
 * Kaynak: canlıda live_fx.pstats, bitmiş maçta veri deposundaki maç dosyası.
 */
data class PlayerMatchStats(
    val minutes: Int?,
    val position: String?,
    val substitute: Boolean,
    val goals: Int?, val assists: Int?,
    val shots: Int?, val shotsOn: Int?,
    val saves: Int?, val conceded: Int?,
    val yellow: Int?, val red: Int?,
    val rating: Double?,
    val passes: Int?, val keyPasses: Int?, val passesAccurate: Int?,
    val tackles: Int?, val blocks: Int?, val interceptions: Int?,
    val duels: Int?, val duelsWon: Int?,
    val dribbles: Int?, val dribblesWon: Int?, val dribbledPast: Int?,
    val foulsDrawn: Int?, val foulsCommitted: Int?, val offsides: Int?,
    val penaltyWon: Int?, val penaltyCommitted: Int?, val penaltyScored: Int?, val penaltyMissed: Int?, val penaltySaved: Int?,
    val captain: Boolean,
) {
    companion object {
        /**
         * [base]: [dakika, mevki, yedek, gol, asist, şut, isabetli, kurtarış, yenilen, sarı, kırmızı, puan];
         * [more]: ayrıntılı 20 alan (pas, kilit pas, isabetli pas, top kapma, şut engelleme, pas arası, ikili, kazanılan ikili,
         * çalım, başarılı çalım, geçilme, maruz kalınan faul, yapılan faul, ofsayt, penaltı: kazandırdığı, yaptırdığı, gol,
         * kaçan, kurtarılan; kaptan). Değer yoksa null.
         */
        fun of(base: List<Any?>, more: List<Any?>?): PlayerMatchStats {
            fun n(l: List<Any?>?, i: Int): Double? = (l?.getOrNull(i) as? Number)?.toDouble()?.takeIf { !it.isNaN() }
            fun b(i: Int) = n(base, i)?.toInt()
            fun m(i: Int) = n(more, i)?.toInt()
            return PlayerMatchStats(
                minutes = b(0), position = base.getOrNull(1) as? String, substitute = b(2) == 1,
                goals = b(3), assists = b(4), shots = b(5), shotsOn = b(6), saves = b(7), conceded = b(8),
                yellow = b(9), red = b(10), rating = n(base, 11)?.takeIf { it > 0 && it <= 10 },
                passes = m(0), keyPasses = m(1), passesAccurate = m(2), tackles = m(3), blocks = m(4), interceptions = m(5),
                duels = m(6), duelsWon = m(7), dribbles = m(8), dribblesWon = m(9), dribbledPast = m(10),
                foulsDrawn = m(11), foulsCommitted = m(12), offsides = m(13), penaltyWon = m(14), penaltyCommitted = m(15),
                penaltyScored = m(16), penaltyMissed = m(17), penaltySaved = m(18), captain = m(19) == 1,
            )
        }
    }
}

/** "45'+2'" -> maç saati saniye (uzatmada 45' değerinde kalır; sıralama için) */
fun eventSeconds(m: String): Int {
    val base = m.substringBefore('\'').substringBefore('+').trim().toIntOrNull() ?: return 0
    val plus = m.substringAfter('+', "").filter { it.isDigit() }.toIntOrNull() ?: 0
    return base * 60 + plus
}

/** Gol ile asistini eşleştiren anahtar: dakikanın rakamları ("45'+2'" -> "452") ve golcünün adı */
fun assistKey(minute: String, scorer: String): String = minute.filter { it.isDigit() } + "|" + scorer.trim()
