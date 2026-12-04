package com.mactahmin.app.core

import kotlin.math.exp
import kotlin.math.max

data class ScoreProb(val home: Int, val away: Int, val p: Double)

/**
 * İki takımın beklenen gol sayılarından (lambda) Poisson skor dağılımı.
 * Düşük skorlu sonuçlar için Dixon-Coles düzeltmesi uygulanır.
 */
class Prediction private constructor(
    val lambdaHome: Double,
    val lambdaAway: Double,
    private val m: Array<DoubleArray>,
) {
    val home: Double
    val draw: Double
    val away: Double
    val btts: Double

    init {
        var h = 0.0; var d = 0.0; var a = 0.0; var b = 0.0
        for (i in 0..MAX) for (j in 0..MAX) {
            val p = m[i][j]
            when {
                i > j -> h += p
                i == j -> d += p
                else -> a += p
            }
            if (i > 0 && j > 0) b += p
        }
        home = h; draw = d; away = a; btts = b
    }

    fun prob(homeGoals: Int, awayGoals: Int): Double =
        if (homeGoals in 0..MAX && awayGoals in 0..MAX) m[homeGoals][awayGoals] else 0.0

    /** Toplam gol > line olasılığı (ör. 2.5). */
    fun over(line: Double): Double {
        var s = 0.0
        for (i in 0..MAX) for (j in 0..MAX) if (i + j > line) s += m[i][j]
        return s
    }

    fun topScores(n: Int = 6): List<ScoreProb> {
        val all = ArrayList<ScoreProb>()
        for (i in 0..MAX) for (j in 0..MAX) all.add(ScoreProb(i, j, m[i][j]))
        return all.sortedByDescending { it.p }.take(n)
    }

    val mostLikely: ScoreProb get() = topScores(1).first()

    /**
     * Kartta gösterilen olası skor: önce en olası sonuç (1, X, 2) seçilir,
     * sonra o sonucu veren skorlar içinden en olası olanı alınır.
     * (Tek başına en olası skor çoğu maçta 1-1 çıktığı için favoriyi yansıtmaz.)
     */
    val likelyScore: ScoreProb by lazy {
        val outcome = when {
            home >= draw && home >= away -> 1
            away >= draw && away > home -> 2
            else -> 0
        }
        var best = ScoreProb(0, 0, -1.0)
        for (i in 0..MAX) for (j in 0..MAX) {
            val ok = when (outcome) {
                1 -> i > j
                2 -> i < j
                else -> i == j
            }
            if (ok && m[i][j] > best.p) best = ScoreProb(i, j, m[i][j])
        }
        best
    }

    companion object {
        const val MAX = 10
        const val RHO = -0.06

        private fun poisson(lambda: Double): DoubleArray {
            val p = DoubleArray(MAX + 1)
            p[0] = exp(-lambda)
            for (k in 1..MAX) p[k] = p[k - 1] * lambda / k
            return p
        }

        /** İki skor dağılımının karışımı: (1 - w)·a + w·b (canlı tahmin: kendi simülasyonu + maç öncesi son tahmin) */
        fun mixed(a: Prediction, b: Prediction, w: Double): Prediction {
            val v = if (w.isNaN()) 0.0 else w.coerceIn(0.0, 1.0)
            val m = Array(MAX + 1) { i -> DoubleArray(MAX + 1) { j -> (1 - v) * a.m[i][j] + v * b.m[i][j] } }
            return Prediction((1 - v) * a.lambdaHome + v * b.lambdaHome, (1 - v) * a.lambdaAway + v * b.lambdaAway, m)
        }

        fun of(lambdaHome: Double, lambdaAway: Double, rho: Double = RHO): Prediction {
            // NaN (bozuk girdi) karşılaştırmalarda yakalanmaz: ortalama bir maç beklentisi kullanılır
            val lh = (if (lambdaHome.isNaN()) 1.35 else lambdaHome).coerceIn(0.05, 8.0)
            val la = (if (lambdaAway.isNaN()) 1.1 else lambdaAway).coerceIn(0.05, 8.0)
            val ph = poisson(lh)
            val pa = poisson(la)
            val m = Array(MAX + 1) { i -> DoubleArray(MAX + 1) { j -> ph[i] * pa[j] } }
            m[0][0] *= max(0.0, 1 - lh * la * rho)
            m[0][1] *= max(0.0, 1 + lh * rho)
            m[1][0] *= max(0.0, 1 + la * rho)
            m[1][1] *= max(0.0, 1 - rho)
            var total = 0.0
            for (row in m) for (v in row) total += v
            for (row in m) for (j in row.indices) row[j] /= total
            return Prediction(lh, la, m)
        }
    }
}
