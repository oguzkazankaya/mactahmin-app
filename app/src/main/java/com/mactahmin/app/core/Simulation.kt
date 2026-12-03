package com.mactahmin.app.core

import java.util.Random
import kotlin.math.ln
import kotlin.math.exp

/** Elo ile istatistik modelinin harmanlanması (geçmiş maçlarda ayarlandı). */
object Blend {
    /** Lig maçlarında istatistik modelinin payı (kalanı Elo) */
    const val LEAGUE_STATS_WEIGHT = 0.5
    /** Lig Elo farkının gole etkisi: f = exp(BETA * fark / 200) */
    const val LEAGUE_ELO_BETA = 0.4
    /** Avrupa maçlarında istatistik modelinin payı (kalanı Avrupa Elo'su) */
    const val EURO_STATS_WEIGHT = 0.4

    fun mix(stat: Double, elo: Double, wStat: Double): Double = exp(wStat * ln(stat) + (1 - wStat) * ln(elo))
}

/** Simülasyondan çıkan bir öneri. */
data class Rec(
    val family: String,
    val label: String,
    /** Simülasyonda gerçekleşme oranı */
    val prob: Double,
    /** Bahis oranı: gerçek ortalama oran ya da marjlı tahmini oran */
    val odds: Double,
    val realOdds: Boolean,
    /** Oynanmış maçta tuttu mu (veri yoksa null) */
    val hit: Boolean?,
    /** "GOALS", "CORNERS" ya da "CARDS" */
    val kind: String = "GOALS",
    /** (ev, deplasman) sayısına göre tutup tutmadığı */
    val test: (Int, Int) -> Boolean = { _, _ -> false },
) {
    /** Sonuç bilgisiyle değerlendir (ilgili sayı yoksa null) */
    fun evaluate(goals: Pair<Int, Int>?, corners: Pair<Int, Int>?, cards: Pair<Int, Int>?): Boolean? {
        val v = when (kind) {
            "CORNERS" -> corners
            "CARDS" -> cards
            else -> goals
        } ?: return null
        return test(v.first, v.second)
    }
}

/** Simülasyonda gol sonuçlarının oranları (maç kartı da bunları gösterir: ekrandaki her sayı simülasyondan) */
class Outcomes(
    val home: Double, val draw: Double, val away: Double,
    val over15: Double, val over25: Double, val over35: Double, val btts: Double,
)

class SimResult(
    val runs: Int,
    /** Önerilecek durumlar: her türden en olası olan (oranı en az [Simulator.MIN_ODDS]), olasılığa göre sıralı */
    val recs: List<Rec>,
    val goalHome: Double,
    val goalAway: Double,
    /** simülasyonun maç sonucu / gol oranları (simülasyon yapılmadıysa null) */
    val outcomes: Outcomes? = null,
) {
    val best: Rec? get() = recs.firstOrNull()
}

/**
 * Maçı [N] kez simüle eder. Goller harman (Elo + istatistik) skor dağılımından, korner ve kartlar
 * istatistik modelinin dağılımlarından çekilir. Sonra her bahis türü için en olası durum seçilir;
 * bahis sitelerinin oran bile açmayacağı kadar kesin durumlar (oran < 1,35) elenir.
 */
object Simulator {
    const val N = 10_000
    const val MIN_ODDS = 1.35
    /** Bu olasılığın altındaki durumlar öneri sayılmaz */
    const val MIN_PROB = 0.40
    /** Gösterilen en fazla öneri sayısı */
    const val MAX_RECS = 5

    private const val PG = 11 // skor dağılımı 0..10 gol
    private const val G = 16 // mevcut skor + kalan: 0..15 gol
    private const val C = 41 // 0..40 korner / kart

    private enum class Kind { GOALS, CORNERS, CARDS }

    private class Event(
        val family: String,
        val label: String,
        val kind: Kind,
        val margin: Double,
        val test: (Int, Int) -> Boolean,
        val realOdds: Double? = null,
    )

    fun formatLine(line: Double): String = line.toString().replace('.', ',')

    fun run(
        prediction: Prediction,
        corners: CountPrediction?,
        cards: CountPrediction?,
        odds: Odds?,
        homeName: String,
        awayName: String,
        match: Match?,
        seed: Long,
        /** Canlı maçta şu anki skor / korner / kart; simülasyon kalan süreyi bunun üstüne ekler */
        goalBase: Pair<Int, Int> = 0 to 0,
        cornerBase: Pair<Int, Int> = 0 to 0,
        cardBase: Pair<Int, Int> = 0 to 0,
    ): SimResult {
        val rnd = Random(seed)
        // --- örnekleme: histogramlar (kalan + mevcut)
        val goalCdf = DoubleArray(PG * PG)
        var acc = 0.0
        for (i in 0 until PG) for (j in 0 until PG) { acc += prediction.prob(i, j); goalCdf[i * PG + j] = acc }
        val goalHist = IntArray(G * G)
        val cornerHist = if (corners != null) IntArray(C * C) else null
        val cardHist = if (cards != null) IntArray(C * C) else null
        val cH = corners?.let { cdf(it.homePmf) }; val cA = corners?.let { cdf(it.awayPmf) }
        val kH = cards?.let { cdf(it.homePmf) }; val kA = cards?.let { cdf(it.awayPmf) }
        var sumH = 0L; var sumA = 0L
        repeat(N) {
            val g = draw(goalCdf, rnd.nextDouble() * acc)
            val gh = (g / PG + goalBase.first).coerceAtMost(G - 1)
            val ga = (g % PG + goalBase.second).coerceAtMost(G - 1)
            goalHist[gh * G + ga]++
            sumH += gh; sumA += ga
            if (cornerHist != null) {
                val x = (draw(cH!!, rnd.nextDouble()) + cornerBase.first).coerceAtMost(C - 1)
                val y = (draw(cA!!, rnd.nextDouble()) + cornerBase.second).coerceAtMost(C - 1)
                cornerHist[x * C + y]++
            }
            if (cardHist != null) {
                val x = (draw(kH!!, rnd.nextDouble()) + cardBase.first).coerceAtMost(C - 1)
                val y = (draw(kA!!, rnd.nextDouble()) + cardBase.second).coerceAtMost(C - 1)
                cardHist[x * C + y]++
            }
        }

        // --- olaylar
        val h = Names.display(homeName)
        val a = Names.display(awayName)
        val ev = ArrayList<Event>()
        val gk = Kind.GOALS
        ev += Event("Maç sonucu", "MS 1 · $h kazanır", gk, 0.05, { x, y -> x > y }, odds?.home)
        ev += Event("Maç sonucu", "MS X · Beraberlik", gk, 0.05, { x, y -> x == y }, odds?.draw)
        ev += Event("Maç sonucu", "MS 2 · $a kazanır", gk, 0.05, { x, y -> x < y }, odds?.away)
        for (l in listOf(0.5, 1.5, 2.5, 3.5, 4.5)) {
            ev += Event("Toplam gol", "Gol ${formatLine(l)} Üst", gk, 0.06, { x, y -> x + y > l }, if (l == 2.5) odds?.over25 else null)
            ev += Event("Toplam gol", "Gol ${formatLine(l)} Alt", gk, 0.06, { x, y -> x + y < l }, if (l == 2.5) odds?.under25 else null)
        }
        for (l in listOf(0.5, 1.5, 2.5)) {
            ev += Event("Ev sahibi golü", "$h ${formatLine(l)} Üst gol", gk, 0.08, { x, _ -> x > l })
            ev += Event("Ev sahibi golü", "$h ${formatLine(l)} Alt gol", gk, 0.08, { x, _ -> x < l })
            ev += Event("Deplasman golü", "$a ${formatLine(l)} Üst gol", gk, 0.08, { _, y -> y > l })
            ev += Event("Deplasman golü", "$a ${formatLine(l)} Alt gol", gk, 0.08, { _, y -> y < l })
        }
        ev += Event("Karşılıklı gol", "KG Var", gk, 0.06, { x, y -> x > 0 && y > 0 })
        ev += Event("Karşılıklı gol", "KG Yok", gk, 0.06, { x, y -> x == 0 || y == 0 })
        ev += Event("MS & KG", "MS 1 & KG Var", gk, 0.10, { x, y -> x > y && y > 0 })
        ev += Event("MS & KG", "MS 1 & KG Yok", gk, 0.10, { x, y -> x > y && y == 0 })
        ev += Event("MS & KG", "MS X & KG Var", gk, 0.10, { x, y -> x == y && x > 0 })
        ev += Event("MS & KG", "MS X & KG Yok", gk, 0.10, { x, y -> x == 0 && y == 0 })
        ev += Event("MS & KG", "MS 2 & KG Var", gk, 0.10, { x, y -> x < y && x > 0 })
        ev += Event("MS & KG", "MS 2 & KG Yok", gk, 0.10, { x, y -> x < y && x == 0 })
        // Kombine: bahis sitelerinde bulunan "Maç sonucu & Alt/Üst" ve "KG & 2,5 Alt/Üst" seçenekleri
        for (l in listOf(1.5, 2.5)) {
            val lt = formatLine(l)
            ev += Event("Kombine", "MS 1 & $lt Üst", gk, 0.10, { x, y -> x > y && x + y > l })
            ev += Event("Kombine", "MS 1 & $lt Alt", gk, 0.10, { x, y -> x > y && x + y < l })
            ev += Event("Kombine", "MS X & $lt Üst", gk, 0.10, { x, y -> x == y && x + y > l })
            ev += Event("Kombine", "MS X & $lt Alt", gk, 0.10, { x, y -> x == y && x + y < l })
            ev += Event("Kombine", "MS 2 & $lt Üst", gk, 0.10, { x, y -> x < y && x + y > l })
            ev += Event("Kombine", "MS 2 & $lt Alt", gk, 0.10, { x, y -> x < y && x + y < l })
        }
        ev += Event("Kombine", "KG Var & 2,5 Üst", gk, 0.10, { x, y -> x > 0 && y > 0 && x + y > 2.5 })
        ev += Event("Kombine", "KG Var & 2,5 Alt", gk, 0.10, { x, y -> x > 0 && y > 0 && x + y < 2.5 })
        ev += Event("Kombine", "KG Yok & 2,5 Üst", gk, 0.10, { x, y -> (x == 0 || y == 0) && x + y > 2.5 })
        ev += Event("Kombine", "KG Yok & 2,5 Alt", gk, 0.10, { x, y -> (x == 0 || y == 0) && x + y < 2.5 })
        if (corners != null) {
            for (i in 0..8) {
                val l = 5.5 + i
                ev += Event("Korner", "Korner ${formatLine(l)} Üst", Kind.CORNERS, 0.09, { x, y -> x + y > l })
                ev += Event("Korner", "Korner ${formatLine(l)} Alt", Kind.CORNERS, 0.09, { x, y -> x + y < l })
            }
            ev += Event("Korner üstünlüğü", "$h daha çok korner", Kind.CORNERS, 0.09, { x, y -> x > y })
            ev += Event("Korner üstünlüğü", "$a daha çok korner", Kind.CORNERS, 0.09, { x, y -> x < y })
        }
        if (cards != null) {
            for (i in 0..6) {
                val l = 1.5 + i
                ev += Event("Kart", "Kart ${formatLine(l)} Üst", Kind.CARDS, 0.09, { x, y -> x + y > l })
                ev += Event("Kart", "Kart ${formatLine(l)} Alt", Kind.CARDS, 0.09, { x, y -> x + y < l })
            }
            ev += Event("Kart üstünlüğü", "$h daha çok kart görür", Kind.CARDS, 0.09, { x, y -> x > y })
            ev += Event("Kart üstünlüğü", "$a daha çok kart görür", Kind.CARDS, 0.09, { x, y -> x < y })
        }

        // --- gerçekleşen değerler (oynanmış maç)
        val played = match?.takeIf { it.played }
        // tahminler 90 dakikaya göredir: uzatmaya giden kupa maçında 90 dakikanın skoru
        val actualGoals = played?.let { (it.regHomeGoals ?: it.homeGoals!!) to (it.regAwayGoals ?: it.awayGoals!!) }
        val actualCorners = played?.let { RateModel.corners(it) }
        val actualCards = played?.let { RateModel.cards(it) }

        val best = LinkedHashMap<String, Rec>()
        for (e in ev) {
            val (hist, size) = when (e.kind) {
                Kind.GOALS -> goalHist to G
                Kind.CORNERS -> cornerHist!! to C
                Kind.CARDS -> cardHist!! to C
            }
            var cnt = 0
            for (i in 0 until size) for (j in 0 until size) {
                val c = hist[i * size + j]
                if (c != 0 && e.test(i, j)) cnt += c
            }
            val p = cnt.toDouble() / N
            if (p < MIN_PROB) continue
            val real = e.realOdds?.takeIf { it > 1.0 }
            val o = real ?: (1.0 / (p * (1 + e.margin)))
            if (o < MIN_ODDS) continue
            val actual = when (e.kind) {
                Kind.GOALS -> actualGoals
                Kind.CORNERS -> actualCorners
                Kind.CARDS -> actualCards
            }
            val rec = Rec(
                e.family, e.label, p, o, real != null, actual?.let { e.test(it.first, it.second) },
                kind = e.kind.name, test = e.test,
            )
            val cur = best[e.family]
            if (cur == null || rec.prob > cur.prob) best[e.family] = rec
        }
        // maç kartındaki oranlar da aynı simülasyondan (kart ile tahmin listesi birebir aynı sayıyı gösterir)
        var oh = 0; var od = 0; var oa = 0; var o15 = 0; var o25 = 0; var o35 = 0; var bt = 0
        for (i in 0 until G) for (j in 0 until G) {
            val c = goalHist[i * G + j]
            if (c == 0) continue
            when { i > j -> oh += c; i == j -> od += c; else -> oa += c }
            val t = i + j
            if (t >= 2) o15 += c
            if (t >= 3) o25 += c
            if (t >= 4) o35 += c
            if (i > 0 && j > 0) bt += c
        }
        val n = N.toDouble()
        return SimResult(
            N,
            best.values.sortedWith(compareByDescending<Rec> { it.prob }.thenByDescending { it.odds }).take(MAX_RECS),
            sumH.toDouble() / N,
            sumA.toDouble() / N,
            Outcomes(oh / n, od / n, oa / n, o15 / n, o25 / n, o35 / n, bt / n),
        )
    }

    private fun cdf(p: DoubleArray): DoubleArray {
        val out = DoubleArray(C)
        var s = 0.0
        for (i in 0 until C) { s += if (i < p.size) p[i] else 0.0; out[i] = s }
        for (i in 0 until C) out[i] /= s
        return out
    }

    /** İkili arama ile kümülatif dağılımdan indeks */
    private fun draw(cdf: DoubleArray, u: Double): Int {
        var lo = 0
        var hi = cdf.size - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (cdf[mid] < u) lo = mid + 1 else hi = mid
        }
        return lo
    }
}
