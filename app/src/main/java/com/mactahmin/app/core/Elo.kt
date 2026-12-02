package com.mactahmin.app.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * Bütün ligler ve Avrupa kupaları üzerinden hesaplanan ortak Elo puanı.
 * Ligler arası güç farkı başlangıç puanlarıyla ve Avrupa maçlarıyla oluşur.
 */
class EloRatings(private val ratings: Map<String, Double>) {

    operator fun get(team: String): Double = ratings[team] ?: DEFAULT

    fun has(team: String) = team in ratings

    /** Elo farkından beklenen goller (Avrupa maçları için). */
    fun lambdas(home: String, away: String, baseGoals: Double, neutral: Boolean = false): Pair<Double, Double> {
        val dr = this[home] + (if (neutral) 0.0 else HOME_ADV_EURO) - this[away]
        val f = exp(GOAL_BETA * dr / 100.0)
        return baseGoals * f to baseGoals / f
    }

    fun top(n: Int): List<Pair<String, Double>> =
        ratings.entries.sortedByDescending { it.value }.take(n).map { it.key to it.value }

    companion object {
        const val DEFAULT = 1450.0
        const val HOME_ADV = 60.0
        const val HOME_ADV_EURO = 70.0
        const val K_LEAGUE = 20.0
        const val K_EURO = 30.0
        const val GOAL_BETA = 0.19

        private val LEAGUE_START = mapOf(
            Competition.E0 to 1620.0,
            Competition.SP1 to 1590.0,
            Competition.D1 to 1580.0,
            Competition.I1 to 1580.0,
            Competition.F1 to 1550.0,
            Competition.T1 to 1480.0,
        )

        /** Lig verisinde olmayan bazı köklü Avrupa takımları için başlangıç puanı. */
        private val EURO_START = mapOf(
            "Benfica" to 1560.0, "FC Porto" to 1560.0, "Sporting CP" to 1560.0, "Braga" to 1500.0,
            "PSV Eindhoven" to 1540.0, "Ajax Amsterdam" to 1530.0, "Feyenoord Rotterdam" to 1530.0,
            "AZ Alkmaar" to 1490.0, "FC Twente" to 1470.0, "FC Utrecht" to 1460.0,
            "Celtic" to 1500.0, "Rangers" to 1480.0, "Club Brugge" to 1520.0,
            "Union St.-Gilloise" to 1490.0, "Anderlecht" to 1470.0, "Racing Genk" to 1470.0,
            "Olympiacos" to 1500.0, "PAOK" to 1480.0, "Panathinaikos" to 1470.0, "AEK Athens" to 1470.0,
            "Shakhtar Donetsk" to 1490.0, "Dynamo Kyiv" to 1470.0, "RB Salzburg" to 1500.0,
            "SK Sturm Graz" to 1470.0, "Red Star Belgrade" to 1480.0, "Dinamo Zagreb" to 1480.0,
            "Slavia Prague" to 1490.0, "Sparta Prague" to 1470.0, "Viktoria Plzen" to 1460.0,
            "F.C. København" to 1480.0, "FC Midtjylland" to 1470.0, "Young Boys" to 1470.0,
            "FC Basel" to 1470.0, "Bodo/Glimt" to 1490.0, "Ferencvaros" to 1460.0,
            "FK Qarabag" to 1460.0,
        )

        fun build(domestic: List<Match>, euro: List<Match>): EloRatings {
            val played = (domestic + euro).filter { it.played }.sortedBy { it.date }
            // takımın son oynadığı lig ve o ligde ilk görüldüğü sezon
            val league = HashMap<String, Competition>()
            val firstSeason = HashMap<String, String>()
            val earliest = domestic.minOfOrNull { it.season }
            for (m in domestic.sortedBy { it.date }) for (t in listOf(m.home, m.away)) {
                league[t] = m.comp
                firstSeason.putIfAbsent(t, m.season)
            }
            val r = HashMap<String, Double>()
            fun start(t: String): Double {
                EURO_START[t]?.let { return it }
                val c = league[t] ?: return DEFAULT
                val base = LEAGUE_START[c] ?: DEFAULT
                // ilk sezonda olmayan takımlar büyük ihtimalle alt ligden çıkmıştır
                return if (firstSeason[t] != earliest) base - 80.0 else base
            }
            for (m in played) {
                val rh = r.getOrPut(m.home) { start(m.home) }
                val ra = r.getOrPut(m.away) { start(m.away) }
                val dr = rh + HOME_ADV - ra
                val we = 1.0 / (10.0.pow(-dr / 400.0) + 1.0)
                val hg = m.homeGoals!!; val ag = m.awayGoals!!
                val res = when { hg > ag -> 1.0; hg == ag -> 0.5; else -> 0.0 }
                val gd = abs(hg - ag)
                val mult = when {
                    gd <= 1 -> 1.0
                    gd == 2 -> 1.5
                    else -> 1.75 + (gd - 3) / 8.0
                }
                val kf = if (m.comp.domestic) K_LEAGUE else K_EURO
                val delta = kf * mult * (res - we)
                r[m.home] = rh + delta
                r[m.away] = ra - delta
            }
            return EloRatings(r)
        }
    }
}
