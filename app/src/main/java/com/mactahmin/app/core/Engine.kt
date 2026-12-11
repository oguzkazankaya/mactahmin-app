package com.mactahmin.app.core

import java.time.LocalDate

/** Uygulamanın indirdiği ham veri. */
class DataSet(
    val league: Map<Competition, List<Match>>,
    val fixtures: List<Match>,
    val euro: List<Match>,
    /** Veri deposunun son güncellenme zamanı (ISO, UTC). */
    val updated: String?,
    /** Bazı dosyalar indirilemedi ve önbellekten okundu. */
    val offline: Boolean,
    /** Bu sezonun Avrupa kupası lig aşaması resmi puan tabloları. */
    val euroTables: Map<Competition, List<EuroTableRow>> = emptyMap(),
    /** Lig puan silme cezaları: lig -> (takım -> ceza) */
    val deductions: Map<Competition, Map<String, Int>> = emptyMap(),
    /** Resmi puan tablosundaki sıralar (puan eşitliğinde ikili averaj vb. için): lig -> (takım -> sıra) */
    val officialRanks: Map<Competition, Map<String, Int>> = emptyMap(),
    /** Puan durumunda sıranın anlamı (resmi: API-Football açıklaması); sıra → bölge */
    val zones: Map<Competition, Map<Int, Zone>> = emptyMap(),
    /** Son veri doğrulamasının özeti (ör. veri kaynağı ve son güncelleme) */
    val verifySummary: String? = null,
    /** Doğrulamada düzeltilen maç sayısı */
    val correctionCount: Int = 0,
    /** Yerel kupa maçları (Türkiye Kupası, FA Cup, Lig Kupası, Kral Kupası ...) */
    val cup: List<Match> = emptyList(),
    /** Milli takım maçları (Dünya Kupası, Avrupa Şampiyonası, Uluslar Ligi, elemeler, hazırlık maçları) */
    val national: List<Match> = emptyList(),
    /** Milli turnuvaların resmi grup tabloları: "KOD|sezon" -> grup kodu -> sıralı satırlar */
    val nationalGroups: Map<String, Map<String, List<EuroTableRow>>> = emptyMap(),
    /** Takım kütüphanesi: veri adı -> görünen ad, kısa ad, kaynak kimliği */
    val teamInfo: Map<String, TeamInfo> = emptyMap(),
    /** Kilitli maç öncesi tahminler ([Frozen]): maç anahtarı -> tahmin */
    val frozen: FrozenStore = FrozenStore(),
)

/** Bir bahis piyasası için model ve piyasa karşılaştırması. */
data class Market(
    val label: String,
    val model: Double,
    val odds: Double?,
    /** Bahis şirketi marjı çıkarılmış piyasa olasılığı. */
    val implied: Double?,
) {
    /** Beklenen getiri: model * oran - 1 (pozitifse modele göre değerli). */
    val edge: Double? get() = odds?.let { model * it - 1 }
}

/** Bizim modelimizin beklentileri (piyasa katılmamış) */
class ModelView(val lambdaHome: Double, val lambdaAway: Double, val corners: CountPrediction?, val cards: CountPrediction?)

/** Maçın kendi oranlarından piyasa beklentisi: goller, korner ve kart toplamı (o pazarın oranı yoksa null) */
class MarketView(val lambdaHome: Double, val lambdaAway: Double, val corners: Double?, val cards: Double?)

class Analysis(
    val comp: Competition,
    val home: String,
    val away: String,
    val match: Match?,
    val prediction: Prediction,
    val method: String,
    val homeForm: List<FormItem>,
    val awayForm: List<FormItem>,
    val h2h: List<Match>,
    val homeRank: Int?,
    val awayRank: Int?,
    val homeElo: Double,
    val awayElo: Double,
    /** "Lig reytingi" ya da "Avrupa reytingi" */
    val eloLabel: String,
    /** Avrupa maçlarında tur etiketi (ör. "Son 16 · Rövanş") */
    val stageLabel: String?,
    /** Avrupa maçlarında ek bilgi (ör. ilk maç skoru, toplam skor) */
    val cupNote: String?,
    val homeRating: TeamRating?,
    val awayRating: TeamRating?,
    val markets: List<Market>,
    /** Korner tahmini (veri yetersizse null) */
    val corners: CountPrediction?,
    /** Kart (sarı + kırmızı) tahmini */
    val cards: CountPrediction?,
    /** Maç oynanmış; tahminler yalnızca maç öncesi verilerle hesaplandı. */
    val preMatch: Boolean,
    /** 10.000 maçlık simülasyon ve öneriler */
    val sim: SimResult,
    /**
     * Tahmin için yeterli veri yok (yerel kupada lig verisi olmayan alt lig takımı): olasılıklar gösterilmez.
     */
    val limited: Boolean = false,
    /** Açıklanan ilk 11'lere göre güncellendiyse kadro gücü (ev, deplasman); yoksa null */
    val lineupXi: Pair<Double, Double>? = null,
    /**
     * Yalnızca bizim modelimizin (piyasa oranı katılmamış) gol / korner / kart beklentileri. Canlı simülasyon bunları
     * kullanır (canlıda oran yok); maç öncesi tahmin ise [prediction], [corners], [cards] (piyasa harmanı).
     */
    val model: ModelView = ModelView(prediction.lambdaHome, prediction.lambdaAway, corners, cards),
    /** Maçın kendi oranlarından çıkarılan piyasa beklentisi (oranı yoksa null) */
    val market: MarketView? = null,
    /** Tahmin merkezdeki maç öncesi kayıttan geldi ([Frozen]; ilk 11 dahil, uygulamada yeniden hesaplanmaz) */
    val fromRecord: Boolean = false,
) {
    val key: String get() = match?.key ?: "${comp.code}|$home|$away"
}

/** Belirli bir tarihteki bilgiyle kurulmuş modeller. */
class MatchModels(val goals: LeagueModel?, val corners: RateModel?, val cards: RateModel?)

/** Kupa modellerinin kurulduğu sezon sayısı (bu sezon dahil); veride tutulan kupa arşivi bundan uzun olabilir. */
const val KNOCKOUT_MODEL_SEASONS = 3

/** Türk takımlarının ülke adı ([Competition.country]) */
const val TURKEY = "Türkiye"

class Engine(
    val data: DataSet,
    val today: LocalDate,
    /**
     * Maç öncesi tahmin merkezdeki kayıttan okunur ([Frozen]: maç öncesi motoru yazar, maç başlayınca kilitlenir).
     * false: kayıt hiç kullanılmaz, her maç yeniden hesaplanır (isabet ölçümü ve kaydı yazan bülten üreticisi için).
     */
    val useRecords: Boolean = true,
) {
    companion object {
        /**
         * Tahminler bu andan (Türkiye saati) sonra başlayan maçlar için yapılır; öncesi hiç hesaplanmaz, yalnızca skor
         * gösterilir (kullanıcı kararı: tahminler ve önerilerle ilgili her şey 1 Aralık 2026'dan başlar, önceki kayıtlar
         * silindi; isabet sayacı da bu günden)
         */
        val PREDICTIONS_SINCE: java.time.LocalDateTime = java.time.LocalDateTime.of(2026, 12, 1, 0, 0)

        /**
         * Tahmin motorunun kuşağı (kullanıcı kararı 11 Aralık 2026: "eski motorla ilgili bir şey kalmasın, bundan sonra yeni
         * motorla devam"). Veri güncellemesi (tools/bulletin/Export.kt Prematch) kilitli kayıtların hangi kuşakla yazıldığını
         * data/frozen/<sezon>/motor.txt'de tutar; kuşak değişince [PREDICTIONS_SINCE]'ten bu yana bütün kilitli tahminler
         * silinir ve maçlar bu motorla yalnızca maç öncesi verilerle (backtest gibi) bir kez yeniden tahmin edilip kilitlenir;
         * isabet sayacı, öneri geçmişi ve geçmiş gün dosyaları da yenilenir. Yalnızca kullanıcı isteyince değiştirilir.
         */
        const val GENERATION = "2026-12-11"
    }

    val currentSeason = Seasons.current(today)
    val previousSeason = Seasons.previous(today)

    private val allDomestic = data.league.values.flatten()

    /**
     * takım -> (sezon -> o sezon oynadığı en üst lig basamağı). Fikstürdeki (henüz oynanmamış) lig maçları da sayılır:
     * sezon başında, ilk lig maçından önce de yeni çıkan / düşen takımın ligi bilinsin.
     */
    private val tierBySeason: Map<String, Map<String, Int>> = run {
        val out = HashMap<String, HashMap<String, Int>>()
        val all = data.league.values.asSequence().flatten() + data.fixtures.asSequence().filter { it.comp.domestic }
        for (m in all) for (t in listOf(m.home, m.away)) {
            val bySeason = out.getOrPut(t) { HashMap() }
            val cur = bySeason[m.season]
            if (cur == null || m.comp.tier < cur) bySeason[m.season] = m.comp.tier
        }
        out
    }

    /** Bir önceki sezonun kodu ("2627" -> "2526") */
    private fun seasonBefore(season: String): String? = season.take(2).toIntOrNull()?.let { Seasons.code(2000 + it - 1) }

    /** Takımın [season] sezonunda oynadığı lig basamağı (1, 2; lig verisinde yoksa null) */
    fun tierOf(team: String, season: String): Int? = tierBySeason[team]?.get(season)

    /**
     * Takım [season] sezonundan hemen önceki sezon üst ligde mi oynadı (ikinci lige yeni düşen takım).
     * Daha eski bir üst lig geçmişi sayılmaz: iki kez düşüp geri çıkan takım yeni çıkan sayılır.
     */
    private fun wasTopBefore(team: String, season: String): Boolean =
        seasonBefore(season)?.let { tierBySeason[team]?.get(it) } == 1

    /** Bu sezon üst ligden düşüp ikinci lige gelen takımlar */
    private fun relegatedInto(season: String): Set<String> =
        tierBySeason.filter { (t, m) -> m[season] == 2 && wasTopBefore(t, season) }.keys

    val models: Map<Competition, LeagueModel> = Competition.DOMESTIC.associateWith { c ->
        LeagueModel.fit(
            c, data.league[c].orEmpty(), today, currentSeason, previousSeason,
            relegated = if (c.tier == 2) relegatedInto(currentSeason) else emptySet(),
            // sezonun ilk maçından önce de bu sezonun takımları bilinsin (yeni çıkan / düşen takım önseli)
            members = data.fixtures.filter { it.comp == c && it.season == currentSeason }.flatMap { listOf(it.home, it.away) }.toSet(),
        )
    }

    /** Lig verisindeki bütün takım adları (ad eşleştirmesi için) */
    /** Takım kimliği (veri kaynağı) -> veri adı (oyuncu verisi takımları kimlikle anar) */
    val teamById: Map<String, String> by lazy {
        val out = HashMap<String, String>()
        // aynı kimliğe birden çok ad düşerse maç verisinde geçen ad seçilir
        for ((name, info) in data.teamInfo) info.id?.let { id -> if (name in knownTeams || id !in out) out[id] = name }
        out
    }

    /** Canlı veri kaynağının (API-Football) takım kimliği -> veri adı (canlı skor eşleştirmesi) */
    val apiTeams: Map<Int, String> by lazy {
        val out = HashMap<Int, String>()
        for ((name, info) in data.teamInfo) info.apiId?.let { id -> if (name in knownTeams || id !in out) out[id] = name }
        out
    }

    val knownTeams: Set<String> = allDomestic.flatMap { listOf(it.home, it.away) }.toSet()

    /** Yalnızca üst lig maçlarından hesaplanan Elo. */
    private val topElo: EloRatings = EloRatings.league(data.league.filterKeys { it.tier == 1 }.values.flatten())

    /** Yalnızca ikinci lig maçlarından hesaplanan Elo (üst ligden düşen takım güçlü başlar). */
    private val secondElo: EloRatings = EloRatings.league(
        data.league.filterKeys { it.tier == 2 }.values.flatten(),
        relegated = { t, s -> wasTopBefore(t, s) },
        // henüz ikinci ligde maçı olmayan takım (sezon başı): üst ligden yeni düştüyse güçlü, değilse yeni çıkan gibi başlar
        unseen = { t -> EloRatings.BASE + if (wasTopBefore(t, currentSeason)) EloRatings.RELEGATED_OFFSET else EloRatings.PROMOTED_OFFSET },
    )

    /** Ligin reytingi (aynı basamaktaki takımlar birbiriyle karşılaştırılabilir). */
    fun leagueElo(comp: Competition): EloRatings = if (comp.tier == 2) secondElo else topElo

    /** Takımın bu sezon oynadığı ligin reytingindeki puanı (ligde değilse null) */
    fun leagueRating(team: String): Double? = teamLeague(team)?.let { leagueElo(it)[team] }

    /**
     * Kupa modellerinin (Elo, gol ortalaması, gol / korner / kart modelleri) kurulduğu sezonlar: son 3 sezon.
     * Veride daha eski sezon da var (3 yıllık arşiv); o yalnızca takım sayfasında, formda ve ikili rekabette görünür.
     */
    private val knockoutModelSeasons: Set<String> =
        (0 until KNOCKOUT_MODEL_SEASONS).map { Seasons.code(Seasons.startYear(today) - it) }.toSet()
    private val modelEuro: List<Match> = data.euro.filter { it.season in knockoutModelSeasons }
    private val modelCup: List<Match> = data.cup.filter { it.season in knockoutModelSeasons }

    /** Yalnızca Avrupa kupası maçlarından hesaplanan Elo (lig Elo'sundan tamamen bağımsız). */
    val euroElo: EloRatings = EloRatings.euro(modelEuro)

    /** Yalnızca yerel kupa maçlarından hesaplanan kupa reytingi (lig ve Avrupa Elo'sundan bağımsız). */
    val cupElo: EloRatings = EloRatings.cup(modelCup, currentSeason) { t, s -> tierOf(t, s) }

    /**
     * Milli takım maçları: modeller verideki bütün sezonlarla kurulur (milli takımlar yılda ~10 maç oynuyor;
     * kulüp kupalarındaki son 3 sezon sınırı az kalır).
     */
    private val modelNational: List<Match> = data.national

    /** Yalnızca milli takım maçlarından hesaplanan reyting (kulüp reytinglerinden bağımsız). */
    val nationalElo: EloRatings = EloRatings.national(modelNational)

    /** Kupa yarışmasının reytingi (Avrupa kupası, yerel kupa ya da milli takım turnuvası) */
    fun knockoutElo(comp: Competition): EloRatings = when {
        comp.localCup -> cupElo
        comp.national -> nationalElo
        else -> euroElo
    }

    /** Verideki bütün milli takımlar (son sezonların milli maçlarından) */
    fun nationalTeams(): Set<String> = nationalSet

    private val nationalSet: Set<String> by lazy { data.national.flatMap { listOf(it.home, it.away) }.toHashSet() }

    /** Takım milli takım mı (verideki milli maçlarda oynamış) */
    fun isNationalTeam(team: String): Boolean = team in nationalSet

    /** Avrupa + yerel kupa + milli takım maçları */
    private val knockoutMatches: List<Match> = data.euro + data.cup + data.national

    /** Bütün oynanmış maçlar, en yeniden eskiye. */
    val playedDesc: List<Match> = (allDomestic + knockoutMatches).filter { it.played }.sortedByDescending { it.kickoff }

    /**
     * Takım -> oynadığı maçlar ([playedDesc] sırasıyla). Form, ikili rekabet ve takım geçmişi her analizde bütün maç
     * listesini taramak yerine buradan okunur (sonuç aynı: süzme sırayı bozmaz).
     */
    private val playedByTeam: Map<String, List<Match>> by lazy {
        val out = HashMap<String, ArrayList<Match>>()
        for (m in playedDesc) {
            out.getOrPut(m.home) { ArrayList() }.add(m)
            if (m.away != m.home) out.getOrPut(m.away) { ArrayList() }.add(m)
        }
        out
    }

    private fun baseGoals(ms: List<Match>): Double {
        val p = ms.filter { it.played }
        return if (p.size < 30) 1.4 else p.sumOf { it.homeGoals!! + it.awayGoals!! }.toDouble() / p.size / 2
    }

    private val euroBaseGoals: Double = baseGoals(modelEuro)
    private val cupBaseGoals: Double = baseGoals(modelCup)
    private val nationalBaseGoals: Double = baseGoals(modelNational)

    internal fun knockoutBaseGoals(comp: Competition): Double = when {
        comp.localCup -> cupBaseGoals
        comp.national -> nationalBaseGoals
        else -> euroBaseGoals
    }

    /**
     * Yerel kupada tahmin için yeterli veri var mı: iki takım da maçın sezonunda ya da bir önceki sezonda
     * verisi olan bir ligde oynamış olmalı (alt lig takımlarının kupa dışında hiç verisi yok).
     */
    fun hasLeagueData(team: String, season: String): Boolean {
        val bySeason = tierBySeason[team] ?: return false
        val start = season.take(2).toIntOrNull()?.let { 2000 + it } ?: return season in bySeason
        return season in bySeason || Seasons.code(start - 1) in bySeason
    }

    private val standingsCache = HashMap<Competition, List<StandingRow>>()

    /** Bu sezonun kupa görünümleri (Avrupa kupaları ve yerel kupalar). */
    val cups: Map<Competition, CupView> = Competition.KNOCKOUT.associateWith { c ->
        CupView(
            comp = c,
            matches = knockoutMatches.filter { it.comp == c && it.season == currentSeason },
            officialTable = data.euroTables[c].orEmpty(),
            officialGroups = data.nationalGroups["${c.code}|$currentSeason"].orEmpty(),
            elo = knockoutElo(c),
            baseGoals = knockoutBaseGoals(c),
            predictable = if (c.localCup) { a, b -> hasLeagueData(a, currentSeason) && hasLeagueData(b, currentSeason) }
            else { _, _ -> true },
        )
    }

    // ayrı kilit: tablo ekranı (ana iş parçacığı), arka planda süren gün analizini (motor kilidi) beklemesin
    /** Puan durumunda [rank]. sıranın bölgesi (resmi açıklaması yoksa null: renk çizilmez) */
    fun zone(comp: Competition, rank: Int): Zone? = data.zones[comp]?.get(rank)

    /** Bu ligin tablosunda kullanılan bölgeler (açıklama satırı) */
    fun zoneLegend(comp: Competition): List<Zone> = Zones.legend(data.zones[comp].orEmpty())

    fun standings(comp: Competition): List<StandingRow> = synchronized(standingsCache) { standingsCache.getOrPut(comp) {
        // oynanmamış fikstür maçları da verilir: henüz maç yapmamış takım (açılış haftası, ertelenen ilk maç) tabloda 0 puanla görünür
        val rows = Stats.standings(
            data.league[comp].orEmpty().filter { it.season == currentSeason } +
                data.fixtures.filter { it.comp == comp && it.season == currentSeason && !it.played },
            data.deductions[comp].orEmpty(),
        )
        // puan eşitliğinde resmi sıra (ikili averaj gibi kurallar ligden lige değişir)
        val off = data.officialRanks[comp].orEmpty()
        if (off.isEmpty()) rows
        else rows.sortedWith(
            compareByDescending<StandingRow> { it.points }
                .thenBy { off[it.team] ?: 999 }
                .thenByDescending { it.goalDiff }
                .thenByDescending { it.goalsFor }
        )
    } }

    /** Bu sezonun oynanmış lig maçları (lig sayfasının iç saha / deplasman tabloları ve istatistikleri) */
    fun seasonPlayed(comp: Competition): List<Match> =
        data.league[comp].orEmpty().filter { it.season == currentSeason && it.played }

    private val rankCache = HashMap<Competition, Map<String, List<LeagueStats.RankPoint>>>()

    /** Bu sezon takımların oyun günlerindeki lig sırası ([LeagueStats.positions]); son gün puan durumundaki sıra */
    fun rankHistory(comp: Competition): Map<String, List<LeagueStats.RankPoint>> = synchronized(rankCache) {
        rankCache.getOrPut(comp) {
            LeagueStats.positions(seasonPlayed(comp), standings(comp).map { it.team }, data.deductions[comp].orEmpty())
        }
    }

    private val splitCache = HashMap<String, List<StandingRow>>()
    private val summaryCache = HashMap<Competition, Any>()

    /** İç saha ([home]) ya da deplasman puan durumu ([LeagueStats.split]) */
    fun splitTable(comp: Competition, home: Boolean): List<StandingRow> = synchronized(splitCache) {
        splitCache.getOrPut("${comp.code}|$home") { LeagueStats.split(seasonPlayed(comp), home) }
    }

    /** Lig istatistikleri ([LeagueStats.summary]); bu sezon maç yoksa null */
    fun leagueSummary(comp: Competition): LeagueStats.Summary? = synchronized(summaryCache) {
        summaryCache.getOrPut(comp) { LeagueStats.summary(seasonPlayed(comp)) ?: Unit } as? LeagueStats.Summary
    }

    fun teams(comp: Competition): List<String> =
        standings(comp).map { it.team }.sortedBy { Names.display(it) }

    /** Lig takımlarının model gücüne göre sıralaması. */
    fun power(comp: Competition): List<Pair<String, TeamRating>> {
        val model = models[comp] ?: return emptyList()
        return teams(comp).map { it to model.rating(it) }
            .sortedByDescending { it.second.attack / it.second.defence }
    }

    /**
     * Bu sezonun bütün maçları (oynanmış + fikstür), Türkiye saatine göre gün gün.
     * Aynı maç hem sonuç hem fikstür dosyasında varsa oynanmış olan tutulur.
     */
    val calendar: java.util.TreeMap<LocalDate, List<Match>> by lazy {
        val all = data.league.values.flatten().filter { it.season == currentSeason } +
            data.fixtures.filter { it.comp.domestic } +
            knockoutMatches.filter { it.season == currentSeason }
        val unique = all.groupBy { "${it.comp.code}|${it.home}|${it.away}|${it.date}" }
            .values.map { same -> same.firstOrNull { it.played } ?: same.first() }
        val map = java.util.TreeMap<LocalDate, List<Match>>()
        unique.groupBy { it.kickoff.toLocalDate() }.forEach { (d, list) ->
            map[d] = list.sortedWith(compareBy<Match> { it.comp.ordinal }.thenBy { it.kickoff }.thenBy { it.home })
        }
        map
    }

    /**
     * Canlı puan durumu: güncel tablo + oynanmakta olan (ya da bitmiş ama veriye girmemiş) maçlar.
     * Avrupa kupalarında yalnızca lig aşaması maçları işlenir.
     */
    fun liveTable(comp: Competition, live: Map<String, LiveScore>): List<TableLine> {
        val base: List<TableLine> = if (comp.domestic) {
            standings(comp).mapIndexed { i, r ->
                TableLine(r.team, r.played, r.won, r.drawn, r.lost, r.goalsFor, r.goalsAgainst, i + 1, deduction = r.deduction)
            }
        } else {
            cups[comp]?.table.orEmpty().map {
                TableLine(it.team, it.played, it.won, it.drawn, it.lost, it.goalsFor, it.goalsAgainst, it.rank)
            }
        }
        if (live.isEmpty()) return base
        val todays = (0..4).flatMap { calendar[today.minusDays(it.toLong())].orEmpty() }
            .filter { m ->
                m.comp == comp && !m.played &&
                    (comp.domestic || m.cup?.stage == Stages.LEAGUE_PHASE)
            }
            .mapNotNull { m -> live[m.key]?.takeIf { it.state != "pre" && it.home != null && it.away != null }?.let { m to it } }
        // puan eşitliğinde ikili averaj: Türkiye, İspanya ve İtalya (üst ve ikinci lig)
        val h2h = comp in H2H_LEAGUES
        return if (todays.isEmpty()) base else LiveTable.apply(base, todays, h2h)
    }

    /**
     * Bu maç için tahmin yapılır mı? Yalnızca bu sezon ve bir önceki sezon.
     * Daha eski sezonlar sadece modelin verisi olarak kullanılır.
     */
    fun predictable(m: Match): Boolean = m.season >= previousSeason && !m.kickoff.isBefore(PREDICTIONS_SINCE)

    /** Lig ve sezon bazında her takımın maç tarihleri (oynanmış + fikstür), hafta numarası için */
    private val seasonDates: Map<String, Map<String, List<LocalDate>>> by lazy {
        (allDomestic + data.fixtures.filter { it.comp.domestic })
            .distinctBy { "${it.comp.code}|${it.season}|${it.home}|${it.away}|${it.date}" }
            .groupBy { "${it.comp.code}|${it.season}" }
            .mapValues { (_, ms) ->
                val byTeam = HashMap<String, MutableList<LocalDate>>()
                for (m in ms) {
                    byTeam.getOrPut(m.home) { ArrayList() } += m.date
                    byTeam.getOrPut(m.away) { ArrayList() } += m.date
                }
                byTeam.mapValues { it.value.sorted() }
            }
    }

    /**
     * Lig maçının haftası: iki takımın da o sezon bu maçtan önce oynadığı (ya da oynayacağı) lig maçı sayısının
     * büyüğü + 1. Ertelenen maçı olan takım geride kalsa da rakibinin sayısı haftayı doğru verir.
     */
    fun matchweek(m: Match): Int? {
        if (!m.comp.domestic) return null
        val teams = seasonDates["${m.comp.code}|${m.season}"] ?: return null
        val h = teams[m.home]?.count { it < m.date } ?: return null
        val a = teams[m.away]?.count { it < m.date } ?: return null
        return maxOf(h, a) + 1
    }

    /** Takımın maçı olan sezonlar, en yeniden eskiye (ör. "2627", "2526") */
    fun teamSeasons(team: String): List<String> =
        (allDomestic.asSequence() + knockoutMatches.asSequence() + data.fixtures.asSequence())
            .filter { it.involves(team) }.map { it.season }.distinct().sortedDescending().toList()

    /** Takımın bir sezondaki bütün maçları (oynanmış + oynanacak, lig + Avrupa), tarih sırasıyla */
    fun teamSeasonMatches(team: String, season: String): List<Match> =
        (allDomestic + data.fixtures.filter { it.comp.domestic } + knockoutMatches)
            .filter { it.season == season && it.involves(team) }
            .groupBy { "${it.comp.code}|${it.home}|${it.away}|${it.date}" }
            .values.map { same -> same.firstOrNull { it.played } ?: same.first() }
            .sortedBy { it.kickoff }

    /** Takımın oynanmış bütün maçları (lig + Avrupa, eldeki bütün sezonlar), en yeniden eskiye. */
    fun teamHistory(team: String): List<Match> = playedByTeam[team].orEmpty()

    /** Takımın bu sezon oynadığı lig */
    fun teamLeague(team: String): Competition? = currentLeagues[team]

    /** Avrupa kupası maçında Türk takımı (bu sezon Türkiye liglerinde oynayan) var mı: maç listesinde "Türk takımları" bölümü */
    fun turkishEuro(a: Analysis): Boolean =
        a.comp.euro && (teamLeague(a.home)?.country == TURKEY || teamLeague(a.away)?.country == TURKEY)

    /** takım -> bu sezon oynadığı lig (bir kez kurulur; arama sayfası yüzlerce takım için sorar) */
    private val currentLeagues: Map<String, Competition> by lazy {
        val out = HashMap<String, Competition>()
        for ((comp, ms) in data.league) for (m in ms) {
            if (m.season != currentSeason) continue
            out.putIfAbsent(m.home, comp)
            out.putIfAbsent(m.away, comp)
        }
        out
    }

    /** Lig fikstürlerinin bilinen son günü (sonrasında yalnızca Avrupa maçları listelenir). */
    val lastDomesticFixtureDay: LocalDate? by lazy {
        data.fixtures.filter { it.comp.domestic }.maxOfOrNull { it.kickoff.toLocalDate() }
    }

    /** Açılışta gösterilecek gün: bugün, bugün maç yoksa sonraki maçlı gün. */
    fun defaultDay(): LocalDate =
        if (calendar.containsKey(today)) today
        else calendar.ceilingKey(today) ?: calendar.floorKey(today) ?: today

    /** Yaklaşan maçlar (bugün ve sonrası), Türkiye saatine göre sıralı. */
    fun upcoming(): List<Match> {
        val playedKeys = playedDesc.asSequence().map { "${it.home}|${it.away}|${it.date}" }.toHashSet()
        val domestic = data.fixtures.filter { it.comp.domestic && !it.played }
        val euro = knockoutMatches.filter { !it.played }
        return (domestic + euro)
            .filter { !it.kickoff.toLocalDate().isBefore(today) }
            .filter { "${it.home}|${it.away}|${it.date}" !in playedKeys }
            .distinctBy { it.key }
            .sortedWith(compareBy<Match> { it.kickoff }.thenBy { it.comp.ordinal })
    }

    private val currentModels = HashMap<Competition, MatchModels>()
    private val pastModels = HashMap<String, MatchModels>()
    private val dayCache = HashMap<LocalDate, List<Analysis>>()
    // ayrı kilitler: bir günün analizi sürerken maç sayfası yalnızca kendi modelini beklesin, bütün günü değil
    // (kilit sırası hep dayLock -> modelsLock / standingsCache; tersi yok)
    private val modelsLock = Any()
    private val dayLock = Any()

    /**
     * Oynanmamış maçlar için bugünkü modeller; oynanmış maçlar için yalnızca maçtan önceki
     * verilerle kurulmuş modeller (böylece geçmiş tahminler gerçekten maç öncesi tahmindir).
     */
    fun modelsFor(comp: Competition, match: Match?): MatchModels = synchronized(modelsLock) {
        if (match == null || !match.played) return currentModels.getOrPut(comp) { fitModels(comp, today) }
        val asOf = match.date.minusDays(1)
        return pastModels.getOrPut("${comp.code}|$asOf") { fitModels(comp, asOf) }
    }

    private fun fitModels(comp: Competition, asOf: LocalDate): MatchModels {
        val corners: (Match) -> Pair<Int, Int>? = { RateModel.corners(it) }
        val cards: (Match) -> Pair<Int, Int>? = { RateModel.cards(it) }
        return if (comp.domestic) {
            val ms = data.league[comp].orEmpty()
            val season = Seasons.current(asOf)
            val goals = if (asOf == today) models.getValue(comp)
            else LeagueModel.fit(
                comp, ms, asOf, season, Seasons.previous(asOf),
                relegated = if (comp.tier == 2) relegatedInto(season) else emptySet(),
            )
            val norm = ms.filter { it.season == season }.flatMap { listOf(it.home, it.away) }.toSet()
            MatchModels(goals, RateModel.fit(ms, asOf, norm, corners), RateModel.fit(ms, asOf, norm, cards, RateModel.CARD_PRIOR_MATCHES))
        } else {
            // Avrupa / yerel kupa: gol / korner / kart istatistik modelleri yalnızca o tür kupa maçlarından
            val ms = when {
                comp.localCup -> modelCup
                comp.national -> modelNational
                else -> modelEuro
            }
            MatchModels(
                LeagueModel.fit(comp, ms, asOf, "", ""),
                RateModel.fit(ms, asOf, emptySet(), corners),
                RateModel.fit(ms, asOf, emptySet(), cards, RateModel.CARD_PRIOR_MATCHES),
            )
        }
    }

    /** Bir günün bütün maçlarının analizleri (önbellekli; arka planda çağrılması önerilir). */
    /**
     * [cancelled] true dönerse hesap yarıda bırakılır (önbelleğe yazılmaz): kullanıcı hızla gün değiştirirse
     * eski günlerin hesabı yenisini bekletmesin.
     */
    fun dayAnalyses(day: LocalDate, cancelled: () -> Boolean = { false }): List<Analysis> = synchronized(dayLock) {
        dayCache[day]?.let { return it }
        val list = calendar[day].orEmpty().map {
            if (cancelled()) throw java.util.concurrent.CancellationException("gün değişti")
            analyze(it)
        }
        dayCache[day] = list
        return list
    }

    fun analyze(m: Match): Analysis = analyze(m.comp, m.home, m.away, m)

    /** Maçın merkezdeki maç öncesi tahmin kaydı (kilitli ya da maç başlayana kadar güncellenen); yoksa null */
    fun frozenFor(m: Match?): FrozenPrediction? = if (m == null || !useRecords) null else data.frozen[m.key]

    fun analyze(comp: Competition, home: String, away: String, match: Match? = null): Analysis {
        if (match != null && match.comp == comp && match.home == home && match.away == away) {
            frozenFor(match)?.let { return fromFrozen(match, it) }
        }
        val pre = match?.played == true
        val neutral = match?.neutral == true
        val mm = modelsFor(comp, match)
        val prediction: Prediction
        var method: String
        var homeRating: TeamRating? = null
        var awayRating: TeamRating? = null
        var homeRank: Int? = null
        var awayRank: Int? = null
        var stageLabel: String? = null
        var cupNote: String? = null
        var limited = false
        if (comp.domestic) {
            val model = mm.goals ?: models.getValue(comp)
            val leagueElo = leagueElo(comp)
            // Harman: istatistik (Poisson / xG) modeli + lig Elo'su
            val (sh, sa) = model.lambdas(home, away)
            val (rh, ra) = (if (pre) leagueElo.ratingBefore(match!!) else null) ?: (leagueElo[home] to leagueElo[away])
            val f = kotlin.math.exp(Blend.LEAGUE_ELO_BETA * (rh - ra) / 200.0)
            prediction = Prediction.of(
                Blend.mix(sh, model.homeBase * f, Blend.LEAGUE_STATS_WEIGHT),
                Blend.mix(sa, model.awayBase / f, Blend.LEAGUE_STATS_WEIGHT),
            )
            homeRating = model.rating(home)
            awayRating = model.rating(away)
            if (match != null) matchweek(match)?.let { stageLabel = "$it. hafta" }
            val table = standings(comp)
            homeRank = table.indexOfFirst { it.team == home }.takeIf { it >= 0 }?.plus(1)
            awayRank = table.indexOfFirst { it.team == away }.takeIf { it >= 0 }?.plus(1)
            method = "Lig reytingi %50 + maç istatistikleri %50 (son 3 sezon, yakın maçlar daha ağırlıklı" +
                (if (data.league[comp].orEmpty().any { it.homeXg != null }) ", xG destekli)" else ")")
        } else {
            val koElo = knockoutElo(comp)
            val base = knockoutBaseGoals(comp)
            val (eh, ea) = (if (pre) koElo.lambdasBefore(match!!, base) else null)
                ?: koElo.lambdas(home, away, base, match?.neutral ?: false)
            val stat = mm.goals?.lambdas(home, away, neutral)
            prediction = if (stat != null) Prediction.of(
                Blend.mix(stat.first, eh, Blend.EURO_STATS_WEIGHT),
                Blend.mix(stat.second, ea, Blend.EURO_STATS_WEIGHT),
            ) else Prediction.of(eh, ea)
            if (comp.localCup) {
                method = "Kupa reytingi %60 + kupa maç istatistikleri %40 (yalnızca yerel kupa maçları; " +
                    "kupada az maçı olan takımın başlangıç puanı ligine göre)"
                val season = match?.season ?: currentSeason
                limited = !hasLeagueData(home, season) || !hasLeagueData(away, season)
            } else if (comp.national) {
                method = "Milli takım reytingi %60 + milli maç istatistikleri %40 (kulüp maçları kullanılmaz)"
            } else {
                method = "Avrupa reytingi %60 + Avrupa maç istatistikleri %40 (lig maçları kullanılmaz)"
            }
            val cup = cups[comp]
            if (match != null && cup != null) {
                stageLabel = cup.stageLabel(match)
                cupNote = cupNote(cup, match)
                val table = cup.table
                homeRank = table.firstOrNull { it.team == home }?.rank
                awayRank = table.firstOrNull { it.team == away }?.rank
            }
        }
        val modelCorners = mm.corners?.predict(home, away, neutral)
        val modelCards = mm.cards?.predict(home, away, neutral)
        // --- maç öncesi piyasa harmanı: yalnızca bu maçın kendi oranlarından
        val modelPrediction = prediction
        // verisi yetersiz maç (kupada alt lig takımı) hesaplanmaz: tahmin ve öneri yok
        val odds = match?.odds?.takeIf { !limited }
        val mkGoals = odds?.let { MarketFit.lambdas(it, modelPrediction.lambdaHome to modelPrediction.lambdaAway) }
        val cornerScale = if (odds != null && modelCorners != null) MarketFit.countFit(modelCorners, odds, "C") else null
        val cardFit = if (odds != null && modelCards != null) MarketFit.countFit(modelCards, odds, "K") else null
        val blended = if (mkGoals == null) modelPrediction else Prediction.of(
            Blend.mix(modelPrediction.lambdaHome, mkGoals.first, 1 - Blend.MARKET_GOALS),
            Blend.mix(modelPrediction.lambdaAway, mkGoals.second, 1 - Blend.MARKET_GOALS),
        )
        val corners = Blend.scaleCounts(modelCorners, cornerScale)?.let { c -> odds?.let { MarketFit.shareFit(c, it, "C") } ?: c }
        val cards = Blend.scaleCounts(modelCards, cardFit, Blend.MARKET_CARDS)
        if (mkGoals != null) method += Blend.marketNote(cornerScale != null, cardFit != null)
        val elo = if (comp.domestic) leagueElo(comp) else knockoutElo(comp)
        val eloBefore = if (pre) elo.ratingBefore(match!!) else null
        val before = if (pre) match!!.kickoff else null
        // son maçlar: maçtan (yoksa bugünden) önceki bir yıl
        val formSince = (match?.kickoff ?: today.atStartOfDay()).minusDays(365)
        return Analysis(
            comp = comp, home = home, away = away, match = match,
            prediction = blended, method = method,
            homeForm = Stats.form(home, teamHistory(home), before = before, since = formSince),
            awayForm = Stats.form(away, teamHistory(away), before = before, since = formSince),
            h2h = Stats.headToHead(home, away, teamHistory(home), before = before),
            homeRank = homeRank, awayRank = awayRank,
            homeElo = eloBefore?.first ?: elo[home],
            awayElo = eloBefore?.second ?: elo[away],
            eloLabel = when {
                comp.domestic -> "Lig reytingi"
                comp.localCup -> "Kupa reytingi"
                comp.national -> "Milli takım reytingi"
                else -> "Avrupa reytingi"
            },
            stageLabel = stageLabel,
            cupNote = cupNote,
            homeRating = homeRating, awayRating = awayRating,
            markets = markets(blended, match?.odds),
            corners = corners,
            cards = cards,
            preMatch = pre,
            // yeterli veri yoksa öneri üretilmez (olasılıklar da gösterilmez)
            sim = if (limited) SimResult(0, emptyList(), blended.lambdaHome, blended.lambdaAway) else Simulator.run(
                blended, corners, cards, home, away, match,
                seed = (match?.key ?: "${comp.code}|$home|$away").hashCode().toLong(),
                market = preMatchFilter(match),
                sure = sureKeys(modelPrediction, odds, modelCorners, modelCards),
            ),
            limited = limited,
            model = ModelView(modelPrediction.lambdaHome, modelPrediction.lambdaAway, modelCorners, modelCards),
            market = mkGoals?.let { MarketView(it.first, it.second, corners?.expected?.takeIf { cornerScale != null }, cards?.expected?.takeIf { cardFit != null }) },
        )
    }

    /**
     * Açıklanan ilk 11'lere göre güncellenmiş tahmin: gol beklentileri [LineupEffect] çarpanlarıyla ölçeklenir,
     * simülasyon ve piyasalar yeniden hesaplanır (aynı tohum: fark yalnızca kadrolardan gelir).
     */
    fun withLineups(a: Analysis, xiHome: Double, xiAway: Double): Analysis {
        if (a.limited || a.preMatch || a.fromRecord) return a
        val (fh, fa) = LineupEffect.factors(xiHome, xiAway)
        val p = Prediction.of(a.prediction.lambdaHome * fh, a.prediction.lambdaAway * fa)
        val m = a.match
        return Analysis(
            comp = a.comp, home = a.home, away = a.away, match = m,
            prediction = p, method = a.method,
            homeForm = a.homeForm, awayForm = a.awayForm, h2h = a.h2h,
            homeRank = a.homeRank, awayRank = a.awayRank, homeElo = a.homeElo, awayElo = a.awayElo,
            eloLabel = a.eloLabel, stageLabel = a.stageLabel, cupNote = a.cupNote,
            homeRating = a.homeRating, awayRating = a.awayRating,
            markets = markets(p, m?.odds),
            corners = a.corners, cards = a.cards, preMatch = false,
            sim = Simulator.run(
                p, a.corners, a.cards, a.home, a.away, m,
                seed = (m?.key ?: "${a.comp.code}|${a.home}|${a.away}").hashCode().toLong(),
                market = preMatchFilter(m),
                // ikinci görüş de ilk 11'e göre güncellenmiş bizim model
                sure = sureKeys(Prediction.of(a.model.lambdaHome * fh, a.model.lambdaAway * fa), m?.odds, a.model.corners, a.model.cards),
            ),
            limited = false,
            lineupXi = xiHome to xiAway,
            model = ModelView(a.model.lambdaHome * fh, a.model.lambdaAway * fa, a.model.corners, a.model.cards),
            market = a.market,
        )
    }

    /**
     * Kilitli tahminden analiz: tahminin bütün sayıları kayıttan gelir (yeniden hesaplanmaz); bağlam (form, ikili
     * rekabet, sıra, reyting) eskisi gibi veriden. Öneriler maç sonucuna göre değerlendirilir.
     */
    private fun fromFrozen(m: Match, f: FrozenPrediction): Analysis {
        val comp = m.comp
        var homeRank: Int? = null
        var awayRank: Int? = null
        var stageLabel: String? = null
        var cupNote: String? = null
        if (comp.domestic) {
            matchweek(m)?.let { stageLabel = "$it. hafta" }
            val table = standings(comp)
            homeRank = table.indexOfFirst { it.team == m.home }.takeIf { it >= 0 }?.plus(1)
            awayRank = table.indexOfFirst { it.team == m.away }.takeIf { it >= 0 }?.plus(1)
        } else {
            val cup = cups[comp]
            if (cup != null) {
                stageLabel = cup.stageLabel(m)
                cupNote = cupNote(cup, m)
                homeRank = cup.table.firstOrNull { it.team == m.home }?.rank
                awayRank = cup.table.firstOrNull { it.team == m.away }?.rank
            }
        }
        val pre = m.played
        val elo = if (comp.domestic) leagueElo(comp) else knockoutElo(comp)
        val eloBefore = if (pre) elo.ratingBefore(m) else null
        val before = if (pre) m.kickoff else null
        val formSince = m.kickoff.minusDays(365)
        val prediction = Prediction.of(f.lambdaHome, f.lambdaAway)
        val corners = f.corners?.let { CountPrediction(it.first, it.second, it.third) }
        val cards = f.cards?.let { CountPrediction(it.first, it.second, it.third) }
        val played = m.takeIf { it.played }
        val actual = mapOf(
            "GOALS" to played?.let { (it.regHomeGoals ?: it.homeGoals!!) to (it.regAwayGoals ?: it.awayGoals!!) },
            "CORNERS" to played?.let { RateModel.corners(it) },
            "CARDS" to played?.let { RateModel.cards(it) },
        )
        fun rec(r: FrozenRec): Rec {
            val t = Simulator.testFor(r.key)
            return Rec(
                r.family, r.label, r.prob,
                hit = if (t == null) null else actual[r.kind]?.let { (x, y) -> t.second(x, y) },
                kind = r.kind, test = t?.second ?: { _, _ -> false }, odds = r.odds, key = r.key, sure = r.sure,
            )
        }
        val recs = f.recs.map(::rec)
        return Analysis(
            comp = comp, home = m.home, away = m.away, match = m,
            prediction = prediction, method = f.method,
            homeForm = Stats.form(m.home, teamHistory(m.home), before = before, since = formSince),
            awayForm = Stats.form(m.away, teamHistory(m.away), before = before, since = formSince),
            h2h = Stats.headToHead(m.home, m.away, teamHistory(m.home), before = before),
            homeRank = homeRank, awayRank = awayRank,
            homeElo = eloBefore?.first ?: elo[m.home],
            awayElo = eloBefore?.second ?: elo[m.away],
            eloLabel = when {
                comp.domestic -> "Lig reytingi"
                comp.localCup -> "Kupa reytingi"
                comp.national -> "Milli takım reytingi"
                else -> "Avrupa reytingi"
            },
            stageLabel = stageLabel, cupNote = cupNote,
            homeRating = f.homeRating, awayRating = f.awayRating,
            markets = markets(prediction, m.odds),
            corners = corners, cards = cards,
            preMatch = pre,
            sim = SimResult(f.runs, recs, f.goalHome, f.goalAway, f.outcomes, surprise = f.surprise?.let(::rec), joker = f.joker?.let(::rec), ideal = f.ideal?.let(::rec)),
            limited = f.limited,
            market = f.market,
            model = f.model ?: ModelView(prediction.lambdaHome, prediction.lambdaAway, corners, cards),
            fromRecord = true,
            lineupXi = f.lineupXi,
        )
    }

    /** Maç öncesi öneri süzgeci: yalnızca bu maçın piyasa oranı en az 1,50 olan seçenekleri (oranı yoksa öneri yok) */
    private fun preMatchFilter(m: Match?): MarketFilter = MarketFilter { key -> MarketBook.price(m?.odds, key) }

    /** Emin tahmin koşulunu sağlayan seçenekler ([Confidence]); [model] piyasa katılmamış bizim model */
    private fun sureKeys(model: Prediction, odds: Odds?, corners: CountPrediction?, cards: CountPrediction?): Set<String> =
        Confidence.keys(model, odds, corners, cards) { key -> MarketBook.price(odds, key) }

    private fun cupNote(cup: CupView, m: Match): String? {
        val c = m.cup ?: return null
        if (!Stages.isKnockout(c.stage)) return null
        val tie = cup.ties.firstOrNull { t -> t.legs.any { it.key == m.key } } ?: return null
        val sb = StringBuilder()
        if (c.leg == 2) {
            val first = tie.legs.firstOrNull { it.key != m.key && it.played }
            if (first != null) {
                sb.append("İlk maç: ${Names.display(first.home)} ${first.homeGoals}-${first.awayGoals} ${Names.display(first.away)}")
            }
        }
        if (tie.winner != null) {
            if (sb.isNotEmpty()) sb.append(" • ")
            sb.append("Tur atlayan: ${Names.display(tie.winner)}")
        } else if (tie.probA != null) {
            if (sb.isNotEmpty()) sb.append(" • ")
            val pa = Math.round(tie.probA * 100)
            sb.append("Tur atlama: ${Names.display(tie.teamA)} %$pa – ${Names.display(tie.teamB)} %${100 - pa}")
        }
        return sb.toString().ifEmpty { null }
    }

    private fun markets(p: Prediction, odds: Odds?): List<Market> {
        val over25 = p.over(2.5)
        val list = ArrayList<Market>()
        if (odds != null) {
            val s = 1 / odds.home + 1 / odds.draw + 1 / odds.away
            list += Market("Ev sahibi (1)", p.home, odds.home, 1 / odds.home / s)
            list += Market("Beraberlik (X)", p.draw, odds.draw, 1 / odds.draw / s)
            list += Market("Deplasman (2)", p.away, odds.away, 1 / odds.away / s)
            if (odds.over25 != null && odds.under25 != null) {
                val s2 = 1 / odds.over25 + 1 / odds.under25
                list += Market("2.5 Üst", over25, odds.over25, 1 / odds.over25 / s2)
                list += Market("2.5 Alt", 1 - over25, odds.under25, 1 / odds.under25 / s2)
            }
        } else {
            list += Market("Ev sahibi (1)", p.home, null, null)
            list += Market("Beraberlik (X)", p.draw, null, null)
            list += Market("Deplasman (2)", p.away, null, null)
            list += Market("2.5 Üst", over25, null, null)
            list += Market("2.5 Alt", 1 - over25, null, null)
        }
        return list
    }
}

private val H2H_LEAGUES = setOf(Competition.T1, Competition.T2, Competition.SP1, Competition.I1, Competition.SP2, Competition.I2)
