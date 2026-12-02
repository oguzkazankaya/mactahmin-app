package com.mactahmin.app.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * Elo güç puanı. İki ayrı sistem vardır ve birbirine hiç karışmaz:
 *  - [league]: yalnızca lig maçlarından hesaplanır (aynı ligdeki takımları karşılaştırmak için).
 *  - [euro]: yalnızca Avrupa kupası maçlarından hesaplanır.
 */
class EloRatings(
    private val ratings: Map<String, Double>,
    private val default: Double,
    /** Her oynanmış maçın maç öncesi (ev, deplasman) puanları; anahtar = Match.key */
    private val preMatch: Map<String, Pair<Double, Double>> = emptyMap(),
) {

    operator fun get(team: String): Double = ratings[team] ?: default

    fun has(team: String) = team in ratings

    /** Avrupa Elo farkından beklenen goller. */
    fun lambdas(home: String, away: String, baseGoals: Double, neutral: Boolean = false): Pair<Double, Double> {
        val dr = this[home] + (if (neutral) 0.0 else EURO_HOME_ADV) - this[away]
        val f = exp(EURO_GOAL_BETA * dr / 100.0)
        return baseGoals * f to baseGoals / f
    }

    /** Oynanmış bir maç için maç öncesi puanlarla beklenen goller. */
    fun lambdasBefore(m: Match, baseGoals: Double): Pair<Double, Double>? {
        val (rh, ra) = preMatch[m.key] ?: return null
        val dr = rh + (if (m.neutral) 0.0 else EURO_HOME_ADV) - ra
        val f = exp(EURO_GOAL_BETA * dr / 100.0)
        return baseGoals * f to baseGoals / f
    }

    fun ratingBefore(m: Match): Pair<Double, Double>? = preMatch[m.key]

    fun top(n: Int): List<Pair<String, Double>> =
        ratings.entries.sortedByDescending { it.value }.take(n).map { it.key to it.value }

    companion object {
        const val BASE = 1500.0
        const val LEAGUE_HOME_ADV = 60.0
        const val LEAGUE_K = 20.0
        /** İlk sezonda olmayan (alt ligden çıkan) takımların başlangıç farkı. */
        const val PROMOTED_OFFSET = -80.0

        const val EURO_HOME_ADV = 60.0
        const val EURO_K = 36.0
        const val EURO_GOAL_BETA = 0.23

        /** Avrupa Elo'sunda takımın girdiği ilk kupaya göre başlangıç puanı. */
        private val EURO_START = mapOf(
            Competition.UCL to 1560.0,
            Competition.UEL to 1500.0,
            Competition.UECL to 1440.0,
        )

        /** Yalnızca lig maçlarından Elo. */
        fun league(domestic: List<Match>): EloRatings {
            val firstSeason = HashMap<String, String>()
            val earliest = domestic.minOfOrNull { it.season }
            for (m in domestic.sortedBy { it.date }) {
                firstSeason.putIfAbsent(m.home, m.season)
                firstSeason.putIfAbsent(m.away, m.season)
            }
            val pre = HashMap<String, Pair<Double, Double>>()
            val r = run(
                domestic.filter { it.played }.sortedBy { it.date },
                start = { t, _ -> if (firstSeason[t] != earliest) BASE + PROMOTED_OFFSET else BASE },
                k = LEAGUE_K,
                homeAdv = { LEAGUE_HOME_ADV },
                pre = pre,
            )
            return EloRatings(r, BASE + PROMOTED_OFFSET, pre)
        }

        /** Yalnızca Avrupa kupası maçlarından Elo. */
        fun euro(euro: List<Match>): EloRatings {
            val pre = HashMap<String, Pair<Double, Double>>()
            val r = run(
                euro.filter { it.played }.sortedBy { it.date },
                start = { _, m -> EURO_START[m.comp] ?: BASE },
                k = EURO_K,
                homeAdv = { m -> if (m.neutral) 0.0 else EURO_HOME_ADV },
                pre = pre,
            )
            return EloRatings(r, EURO_START[Competition.UECL] ?: BASE, pre)
        }

        private fun run(
            played: List<Match>,
            start: (String, Match) -> Double,
            k: Double,
            homeAdv: (Match) -> Double,
            pre: MutableMap<String, Pair<Double, Double>>,
        ): Map<String, Double> {
            val r = HashMap<String, Double>()
            for (m in played) {
                val rh = r.getOrPut(m.home) { start(m.home, m) }
                val ra = r.getOrPut(m.away) { start(m.away, m) }
                pre[m.key] = rh to ra
                val dr = rh + homeAdv(m) - ra
                val we = 1.0 / (10.0.pow(-dr / 400.0) + 1.0)
                val hg = m.homeGoals!!
                val ag = m.awayGoals!!
                val res = when {
                    hg > ag -> 1.0
                    hg == ag -> 0.5
                    else -> 0.0
                }
                val gd = abs(hg - ag)
                val mult = when {
                    gd <= 1 -> 1.0
                    gd == 2 -> 1.5
                    else -> 1.75 + (gd - 3) / 8.0
                }
                val delta = k * mult * (res - we)
                r[m.home] = rh + delta
                r[m.away] = ra - delta
            }
            return r
        }
    }
}
