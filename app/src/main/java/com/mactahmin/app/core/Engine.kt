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
    /** Son veri doğrulamasının özeti (ör. "725 maç ESPN ile karşılaştırıldı | 1 düzeltme") */
    val verifySummary: String? = null,
    /** Doğrulamada düzeltilen maç sayısı */
    val correctionCount: Int = 0,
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
) {
    val key: String get() = match?.key ?: "${comp.code}|$home|$away"
}

/** Belirli bir tarihteki bilgiyle kurulmuş modeller. */
class MatchModels(val goals: LeagueModel?, val corners: RateModel?, val cards: RateModel?)

class Engine(val data: DataSet, val today: LocalDate) {
    val currentSeason = Seasons.current(today)
    val previousSeason = Seasons.previous(today)

    val models: Map<Competition, LeagueModel> = Competition.DOMESTIC.associateWith { c ->
        LeagueModel.fit(c, data.league[c].orEmpty(), today, currentSeason, previousSeason)
    }

    private val allDomestic = data.league.values.flatten()

    /** Lig verisindeki bütün takım adları (ad eşleştirmesi için) */
    val knownTeams: Set<String> = allDomestic.flatMap { listOf(it.home, it.away) }.toSet()

    /** Yalnızca lig maçlarından hesaplanan Elo. */
    val leagueElo: EloRatings = EloRatings.league(allDomestic)

    /** Yalnızca Avrupa kupası maçlarından hesaplanan Elo (lig Elo'sundan tamamen bağımsız). */
    val euroElo: EloRatings = EloRatings.euro(data.euro)

    /** Bütün oynanmış maçlar, en yeniden eskiye. */
    val playedDesc: List<Match> = (allDomestic + data.euro).filter { it.played }.sortedByDescending { it.kickoff }

    private val euroBaseGoals: Double = run {
        val p = data.euro.filter { it.played }
        if (p.size < 30) 1.4 else p.sumOf { it.homeGoals!! + it.awayGoals!! }.toDouble() / p.size / 2
    }

    private val standingsCache = HashMap<Competition, List<StandingRow>>()

    /** Bu sezonun Avrupa kupası görünümleri. */
    val cups: Map<Competition, CupView> = Competition.EURO.associateWith { c ->
        CupView(
            comp = c,
            matches = data.euro.filter { it.comp == c && it.season == currentSeason },
            officialTable = data.euroTables[c].orEmpty(),
            elo = euroElo,
            baseGoals = euroBaseGoals,
        )
    }

    // ayrı kilit: tablo ekranı (ana iş parçacığı), arka planda süren gün analizini (motor kilidi) beklemesin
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
            data.euro.filter { it.season == currentSeason }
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
        val h2h = comp == Competition.SP1 || comp == Competition.I1 || comp == Competition.T1
        return if (todays.isEmpty()) base else LiveTable.apply(base, todays, h2h)
    }

    /**
     * Bu maç için tahmin yapılır mı? Yalnızca bu sezon ve bir önceki sezon.
     * Daha eski sezonlar sadece modelin verisi olarak kullanılır.
     */
    fun predictable(m: Match): Boolean = m.season >= previousSeason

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
        (allDomestic.asSequence() + data.euro.asSequence() + data.fixtures.asSequence())
            .filter { it.involves(team) }.map { it.season }.distinct().sortedDescending().toList()

    /** Takımın bir sezondaki bütün maçları (oynanmış + oynanacak, lig + Avrupa), tarih sırasıyla */
    fun teamSeasonMatches(team: String, season: String): List<Match> =
        (allDomestic + data.fixtures.filter { it.comp.domestic } + data.euro)
            .filter { it.season == season && it.involves(team) }
            .groupBy { "${it.comp.code}|${it.home}|${it.away}|${it.date}" }
            .values.map { same -> same.firstOrNull { it.played } ?: same.first() }
            .sortedBy { it.kickoff }

    /** Takımın oynanmış bütün maçları (lig + Avrupa, eldeki bütün sezonlar), en yeniden eskiye. */
    fun teamHistory(team: String): List<Match> = playedDesc.filter { it.involves(team) }

    /** Takımın bu sezon listelenmiş oynanmamış maçları, tarih sırasıyla. */
    fun teamUpcoming(team: String): List<Match> =
        calendar.values.asSequence().flatten().filter { !it.played && it.involves(team) && !it.kickoff.toLocalDate().isBefore(today) }
            .sortedBy { it.kickoff }.toList()

    /** Takımın bu sezon oynadığı lig */
    fun teamLeague(team: String): Competition? =
        data.league.entries.firstOrNull { (_, ms) -> ms.any { it.season == currentSeason && it.involves(team) } }?.key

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
        val euro = data.euro.filter { !it.played }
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
            else LeagueModel.fit(comp, ms, asOf, season, Seasons.previous(asOf))
            val norm = ms.filter { it.season == season }.flatMap { listOf(it.home, it.away) }.toSet()
            MatchModels(goals, RateModel.fit(ms, asOf, norm, corners), RateModel.fit(ms, asOf, norm, cards, RateModel.CARD_PRIOR_MATCHES))
        } else {
            // Avrupa: gol / korner / kart istatistik modelleri yalnızca Avrupa kupası maçlarından
            MatchModels(
                LeagueModel.fit(Competition.UCL, data.euro, asOf, "", ""),
                RateModel.fit(data.euro, asOf, emptySet(), corners),
                RateModel.fit(data.euro, asOf, emptySet(), cards, RateModel.CARD_PRIOR_MATCHES),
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

    fun analyze(comp: Competition, home: String, away: String, match: Match? = null): Analysis {
        val pre = match?.played == true
        val neutral = match?.neutral == true
        val mm = modelsFor(comp, match)
        val prediction: Prediction
        val method: String
        var homeRating: TeamRating? = null
        var awayRating: TeamRating? = null
        var homeRank: Int? = null
        var awayRank: Int? = null
        var stageLabel: String? = null
        var cupNote: String? = null
        if (comp.domestic) {
            val model = mm.goals ?: models.getValue(comp)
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
            val (eh, ea) = (if (pre) euroElo.lambdasBefore(match!!, euroBaseGoals) else null)
                ?: euroElo.lambdas(home, away, euroBaseGoals, match?.neutral ?: false)
            val stat = mm.goals?.lambdas(home, away, neutral)
            prediction = if (stat != null) Prediction.of(
                Blend.mix(stat.first, eh, Blend.EURO_STATS_WEIGHT),
                Blend.mix(stat.second, ea, Blend.EURO_STATS_WEIGHT),
            ) else Prediction.of(eh, ea)
            method = "Avrupa reytingi %60 + Avrupa maç istatistikleri %40 (lig maçları kullanılmaz)"
            val cup = cups[comp]
            if (match != null && cup != null) {
                stageLabel = cup.stageLabel(match)
                cupNote = cupNote(cup, match)
                val table = cup.table
                homeRank = table.firstOrNull { it.team == home }?.rank
                awayRank = table.firstOrNull { it.team == away }?.rank
            }
        }
        val corners = mm.corners?.predict(home, away, neutral)
        val cards = mm.cards?.predict(home, away, neutral)
        val elo = if (comp.domestic) leagueElo else euroElo
        val eloBefore = if (pre) elo.ratingBefore(match!!) else null
        val before = if (pre) match!!.kickoff else null
        return Analysis(
            comp = comp, home = home, away = away, match = match,
            prediction = prediction, method = method,
            homeForm = Stats.form(home, playedDesc, before = before),
            awayForm = Stats.form(away, playedDesc, before = before),
            h2h = Stats.headToHead(home, away, playedDesc, before = before),
            homeRank = homeRank, awayRank = awayRank,
            homeElo = eloBefore?.first ?: elo[home],
            awayElo = eloBefore?.second ?: elo[away],
            eloLabel = if (comp.domestic) "Lig reytingi" else "Avrupa reytingi",
            stageLabel = stageLabel,
            cupNote = cupNote,
            homeRating = homeRating, awayRating = awayRating,
            markets = markets(prediction, match?.odds),
            corners = corners,
            cards = cards,
            preMatch = pre,
            sim = Simulator.run(
                prediction, corners, cards, match?.odds, home, away, match,
                seed = (match?.key ?: "${comp.code}|$home|$away").hashCode().toLong(),
            ),
        )
    }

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
