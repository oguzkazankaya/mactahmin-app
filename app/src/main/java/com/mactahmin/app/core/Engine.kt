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
    val homeRating: TeamRating?,
    val awayRating: TeamRating?,
    val markets: List<Market>,
) {
    val key: String get() = match?.key ?: "${comp.code}|$home|$away"
}

class Engine(val data: DataSet, val today: LocalDate) {
    val currentSeason = Seasons.current(today)
    val previousSeason = Seasons.previous(today)

    val models: Map<Competition, LeagueModel> = Competition.DOMESTIC.associateWith { c ->
        LeagueModel.fit(c, data.league[c].orEmpty(), today, currentSeason, previousSeason)
    }

    private val allDomestic = data.league.values.flatten()

    val elo: EloRatings = EloRatings.build(allDomestic, data.euro)

    /** Bütün oynanmış maçlar, en yeniden eskiye. */
    val playedDesc: List<Match> = (allDomestic + data.euro).filter { it.played }.sortedByDescending { it.kickoff }

    private val euroBaseGoals: Double = run {
        val p = data.euro.filter { it.played }
        if (p.size < 30) 1.4 else p.sumOf { it.homeGoals!! + it.awayGoals!! }.toDouble() / p.size / 2
    }

    private val standingsCache = HashMap<Competition, List<StandingRow>>()

    fun standings(comp: Competition): List<StandingRow> = standingsCache.getOrPut(comp) {
        Stats.standings(data.league[comp].orEmpty().filter { it.season == currentSeason })
    }

    fun teams(comp: Competition): List<String> =
        standings(comp).map { it.team }.sortedBy { Names.display(it) }

    /** Lig takımlarının model gücüne göre sıralaması. */
    fun power(comp: Competition): List<Pair<String, TeamRating>> {
        val model = models[comp] ?: return emptyList()
        return teams(comp).map { it to model.rating(it) }
            .sortedByDescending { it.second.attack / it.second.defence }
    }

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

    fun analyze(m: Match): Analysis = analyze(m.comp, m.home, m.away, m)

    fun analyze(comp: Competition, home: String, away: String, match: Match? = null): Analysis {
        val prediction: Prediction
        val method: String
        var homeRating: TeamRating? = null
        var awayRating: TeamRating? = null
        var homeRank: Int? = null
        var awayRank: Int? = null
        if (comp.domestic) {
            val model = models.getValue(comp)
            prediction = model.predict(home, away)
            homeRating = model.rating(home)
            awayRating = model.rating(away)
            val table = standings(comp)
            homeRank = table.indexOfFirst { it.team == home }.takeIf { it >= 0 }?.plus(1)
            awayRank = table.indexOfFirst { it.team == away }.takeIf { it >= 0 }?.plus(1)
            method = "Poisson modeli (son 3 sezon, yakın maçlar daha ağırlıklı" +
                (if (data.league[comp].orEmpty().any { it.homeXg != null }) ", xG destekli)" else ")")
        } else {
            val (lh, la) = elo.lambdas(home, away, euroBaseGoals)
            prediction = Prediction.of(lh, la)
            method = "Elo güç puanı (lig + Avrupa maçları)"
        }
        return Analysis(
            comp = comp, home = home, away = away, match = match,
            prediction = prediction, method = method,
            homeForm = Stats.form(home, playedDesc), awayForm = Stats.form(away, playedDesc),
            h2h = Stats.headToHead(home, away, playedDesc),
            homeRank = homeRank, awayRank = awayRank,
            homeElo = elo[home], awayElo = elo[away],
            homeRating = homeRating, awayRating = awayRating,
            markets = markets(prediction, match?.odds),
        )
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
