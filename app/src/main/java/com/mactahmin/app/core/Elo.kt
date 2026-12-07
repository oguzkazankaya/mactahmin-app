package com.mactahmin.app.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * Elo güç puanı. Ayrı sistemler vardır ve birbirine hiç karışmaz:
 *  - [league]: yalnızca lig maçlarından hesaplanır (aynı ligdeki takımları karşılaştırmak için); üst ligler ve
 *    ikinci ligler ayrı ayrı hesaplanır.
 *  - [euro]: yalnızca Avrupa kupası maçlarından hesaplanır.
 *  - [cup]: yalnızca yerel kupa maçlarından hesaplanır (kupa reytingi; başlangıç puanı takımın lig basamağına göre).
 *  - [national]: yalnızca milli takım maçlarından hesaplanır.
 */
open class EloRatings(
    private val ratings: Map<String, Double>,
    private val default: Double,
    /** Her oynanmış maçın maç öncesi (ev, deplasman) puanları; anahtar = Match.key */
    private val preMatch: Map<String, Pair<Double, Double>> = emptyMap(),
    /** Beklenen gollerde ev sahibi avantajı (Elo puanı) */
    private val homeAdv: Double = EURO_HOME_ADV,
) {

    open operator fun get(team: String): Double = ratings[team] ?: default

    fun has(team: String) = team in ratings

    /** Avrupa Elo farkından beklenen goller. */
    fun lambdas(home: String, away: String, baseGoals: Double, neutral: Boolean = false): Pair<Double, Double> {
        val dr = this[home] + (if (neutral) 0.0 else homeAdv) - this[away]
        val f = exp(EURO_GOAL_BETA * dr / 100.0)
        return baseGoals * f to baseGoals / f
    }

    /** Oynanmış bir maç için maç öncesi puanlarla beklenen goller. */
    fun lambdasBefore(m: Match, baseGoals: Double): Pair<Double, Double>? {
        val (rh, ra) = preMatch[m.key] ?: return null
        val dr = rh + (if (m.neutral) 0.0 else homeAdv) - ra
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

        /** Kupa reytinginde başlangıç puanı: üst lig / ikinci lig / verisi olmayan alt lig takımı */
        const val CUP_START_TOP = 1560.0
        const val CUP_START_SECOND = 1460.0
        const val CUP_START_LOWER = 1360.0
        const val CUP_K = 36.0

        /**
         * Yalnızca yerel kupa maçlarından Elo (lig ve Avrupa Elo'sundan bağımsız).
         * [tierOf]: takımın o sezon oynadığı lig basamağı (1, 2; bilinmiyorsa null) — yalnızca başlangıç puanı için.
         */
        fun cupStart(tier: Int?): Double = when (tier) {
            1 -> CUP_START_TOP
            2 -> CUP_START_SECOND
            else -> CUP_START_LOWER
        }

        fun cup(cup: List<Match>, season: String, tierOf: (team: String, season: String) -> Int?): EloRatings {
            val pre = HashMap<String, Pair<Double, Double>>()
            val r = run(
                cup.filter { it.played }.sortedBy { it.date },
                start = { t, m -> cupStart(tierOf(t, m.season)) },
                k = CUP_K,
                homeAdv = { m -> if (m.neutral) 0.0 else EURO_HOME_ADV },
                pre = pre,
            )
            return CupEloRatings(r, pre, tierOf, season)
        }

        /** Üst ligden düşüp ikinci lige gelen takımın başlangıç farkı (ikinci lig reytinginde). */
        const val RELEGATED_OFFSET = 80.0

        /**
         * Yalnızca lig maçlarından Elo. İlk sezonda olmayan takım alt ligden çıkmış sayılır ([PROMOTED_OFFSET]);
         * [relegated] (takım, sezon) true ise üst ligden düşmüştür ([RELEGATED_OFFSET]).
         */
        fun league(
            domestic: List<Match>,
            relegated: (team: String, season: String) -> Boolean = { _, _ -> false },
            /** Henüz hiç maçı olmayan takımın puanı (verilmezse yeni çıkan takım başlangıcı) */
            unseen: ((team: String) -> Double)? = null,
        ): EloRatings {
            val firstSeason = HashMap<String, String>()
            val earliest = domestic.minOfOrNull { it.season }
            for (m in domestic.sortedBy { it.date }) {
                firstSeason.putIfAbsent(m.home, m.season)
                firstSeason.putIfAbsent(m.away, m.season)
            }
            val pre = HashMap<String, Pair<Double, Double>>()
            val r = run(
                domestic.filter { it.played }.sortedBy { it.date },
                start = { t, m ->
                    when {
                        firstSeason[t] == earliest -> BASE
                        relegated(t, m.season) -> BASE + RELEGATED_OFFSET
                        else -> BASE + PROMOTED_OFFSET
                    }
                },
                k = LEAGUE_K,
                homeAdv = { LEAGUE_HOME_ADV },
                pre = pre,
            )
            if (unseen != null) {
                return object : EloRatings(r, BASE + PROMOTED_OFFSET, pre) {
                    override operator fun get(team: String): Double = r[team] ?: unseen(team)
                }
            }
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

        /** Milli takım reytinginde ev sahibi avantajı (milli maçlarda kulüp maçlarından büyük) */
        const val NATIONAL_HOME_ADV = 100.0

        /** Maçın önemine göre K: turnuva > resmi maç (Uluslar Ligi, elemeler) > hazırlık maçı */
        private fun nationalK(c: Competition): Double = when (c) {
            Competition.WC, Competition.EC -> 50.0
            Competition.FRI -> 25.0
            else -> 40.0
        }

        /** Yalnızca milli takım maçlarından Elo (kulüp reytinglerinden tamamen bağımsız; herkes aynı puanla başlar). */
        fun national(matches: List<Match>): EloRatings {
            val pre = HashMap<String, Pair<Double, Double>>()
            val played = matches.filter { it.played }.sortedBy { it.kickoff }
            val r = HashMap<String, Double>()
            // maç önemine göre K farklı: run() tek K aldığı için maç maç ilerlenir
            for (m in played) {
                val one = run(listOf(m), start = { t, _ -> r[t] ?: BASE }, k = nationalK(m.comp),
                    homeAdv = { x -> if (x.neutral) 0.0 else NATIONAL_HOME_ADV }, pre = pre)
                r.putAll(one)
            }
            return EloRatings(r, BASE, pre, NATIONAL_HOME_ADV)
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

/**
 * Kupa reytingi: kupada hiç maçı olmayan takımın puanı, [season] sezonundaki lig basamağına göre
 * başlangıç puanıdır (lig verisinde yoksa alt lig takımı sayılır).
 */
class CupEloRatings(
    private val known: Map<String, Double>,
    preMatch: Map<String, Pair<Double, Double>>,
    private val tierOf: (team: String, season: String) -> Int?,
    private val season: String,
) : EloRatings(known, EloRatings.CUP_START_LOWER, preMatch) {
    override operator fun get(team: String): Double = known[team] ?: EloRatings.cupStart(tierOf(team, season))
}
