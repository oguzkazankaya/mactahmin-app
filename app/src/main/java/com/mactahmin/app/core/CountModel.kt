package com.mactahmin.app.core

import java.time.LocalDate
import kotlin.math.pow

/**
 * Korner ve kart gibi sayılar için dağılım. Her takımın sayısı negatif binom dağılımıyla modellenir
 * (Poisson'dan daha dalgalı olduğu için); toplam, iki dağılımın toplamıdır.
 */
class CountPrediction(val home: Double, val away: Double, val dispersion: Double) {
    val homePmf: DoubleArray = nb(home, dispersion)
    val awayPmf: DoubleArray = nb(away, dispersion)
    private val ph get() = homePmf
    private val pa get() = awayPmf
    private val total: DoubleArray = DoubleArray(2 * MAX + 1).also { t ->
        for (i in 0..MAX) for (j in 0..MAX) t[i + j] += ph[i] * pa[j]
    }

    val expected: Double get() = home + away

    /** Toplam > line olasılığı */
    fun over(line: Double): Double {
        var s = 0.0
        for (t in total.indices) if (t > line) s += total[t]
        return s
    }

    val homeMore: Double
    val awayMore: Double
    val equal: Double

    init {
        var h = 0.0; var a = 0.0; var e = 0.0
        for (i in 0..MAX) for (j in 0..MAX) {
            val p = ph[i] * pa[j]
            when {
                i > j -> h += p
                i < j -> a += p
                else -> e += p
            }
        }
        homeMore = h; awayMore = a; equal = e
    }


    companion object {
        private const val MAX = 40

        private fun nb(mean: Double, k: Double): DoubleArray {
            val mu = (if (mean.isNaN()) 0.01 else mean).coerceIn(0.01, 30.0)
            val p = DoubleArray(MAX + 1)
            // geçersiz dağılım parametresi (0, negatif, NaN): Poisson
            if (k > 1e5 || !(k > 0)) {
                p[0] = kotlin.math.exp(-mu)
                for (y in 1..MAX) p[y] = p[y - 1] * mu / y
            } else {
                p[0] = (k / (k + mu)).pow(k)
                for (y in 0 until MAX) p[y + 1] = p[y] * (y + k) / (y + 1) * mu / (k + mu)
            }
            val s = p.sum()
            if (!(s > 0) || !s.isFinite()) return if (k > 1e5 || !(k > 0)) p else nb(mu, Double.POSITIVE_INFINITY)
            for (i in p.indices) p[i] /= s
            return p
        }
    }
}

/** Korner / kart sayıları için takım güç modeli (gol modelinin aynısı, farklı sayılarla). */
class RateModel(
    private val homeBase: Double,
    private val awayBase: Double,
    private val ratings: Map<String, TeamRating>,
    private val newcomer: TeamRating,
    val dispersion: Double,
) {
    fun rating(team: String): TeamRating = ratings[team] ?: newcomer

    /** [neutral]: tarafsız sahada (ör. final) iki takım da ev/deplasman ortalamasının ortası ile. */
    fun predict(home: String, away: String, neutral: Boolean = false): CountPrediction {
        val h = rating(home)
        val a = rating(away)
        val hb = if (neutral) (homeBase + awayBase) / 2 else homeBase
        val ab = if (neutral) (homeBase + awayBase) / 2 else awayBase
        return CountPrediction(hb * h.attack * a.defence, ab * a.attack * h.defence, dispersion)
    }

    companion object {
        const val HALF_LIFE_DAYS = 365.0
        const val PRIOR_MATCHES = 6.0
        /** Kartta takım etkisi zayıf (hakem etkisi büyük): daha güçlü ortalamaya çekme */
        const val CARD_PRIOR_MATCHES = 50.0

        /** [value]: maçtan (ev, deplasman) sayısı; veri yoksa null. */
        fun fit(
            matches: List<Match>,
            today: LocalDate,
            normTeams: Set<String>,
            value: (Match) -> Pair<Int, Int>?,
            priorMatches: Double = PRIOR_MATCHES,
        ): RateModel? {
            val obs = matches.asSequence()
                .filter { it.played && !it.date.isAfter(today) }
                .mapNotNull { m -> value(m)?.let { (h, a) -> Obs(m.home, m.away, m.date, h.toDouble(), a.toDouble()) } }
                .toList()
            if (obs.size < 60) return null
            val res = StrengthFit.fit(obs, today, HALF_LIFE_DAYS, priorMatches, normTeams = normTeams) ?: return null
            // negatif binom dağılım parametresi (moment yöntemi): Var = mu + mu^2 / k
            var num = 0.0; var den = 0.0
            for ((w, y, mu) in res.fitted) {
                num += w * ((y - mu) * (y - mu) - mu)
                den += w * mu * mu
            }
            val inv = if (den > 0) num / den else 0.0
            val k = if (inv <= 0.002) 1e6 else 1 / inv
            return RateModel(res.homeBase, res.awayBase, res.ratings, res.newcomer, k)
        }

        fun corners(m: Match): Pair<Int, Int>? {
            val s = m.stats ?: return null
            return if (s.homeCorners != null && s.awayCorners != null) s.homeCorners to s.awayCorners else null
        }

        /** Kart = sarı + kırmızı */
        fun cards(m: Match): Pair<Int, Int>? {
            val s = m.stats ?: return null
            if (s.homeYellow == null || s.awayYellow == null) return null
            return (s.homeYellow + (s.homeRed ?: 0)) to (s.awayYellow + (s.awayRed ?: 0))
        }
    }
}
