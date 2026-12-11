package com.mactahmin.app.core

import java.util.Random
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.pow

/** Elo ile istatistik modelinin harmanlanması (geçmiş maçlarda ayarlandı). */
object Blend {
    /** Lig maçlarında istatistik modelinin payı (kalanı Elo) */
    const val LEAGUE_STATS_WEIGHT = 0.5
    /** Lig Elo farkının gole etkisi: f = exp(BETA * fark / 200) */
    const val LEAGUE_ELO_BETA = 0.4
    /** Avrupa maçlarında istatistik modelinin payı (kalanı Avrupa Elo'su) */
    const val EURO_STATS_WEIGHT = 0.4

    fun mix(stat: Double, elo: Double, wStat: Double): Double {
        // geçersiz girdi (0, negatif, NaN) logaritmada NaN / -sonsuz üretmesin: geçerli olan taraf kullanılır
        val okS = stat.isFinite() && stat > 0
        val okE = elo.isFinite() && elo > 0
        return when {
            wStat <= 0.0 || (!okS && okE) -> if (okE) elo else MIN_LAMBDA
            wStat >= 1.0 || (okS && !okE) -> if (okS) stat else MIN_LAMBDA
            !okS -> MIN_LAMBDA
            else -> exp(wStat * ln(stat) + (1 - wStat) * ln(elo))
        }
    }

    /** Gol beklentisinin alt sınırı (geçersiz girdide) */
    const val MIN_LAMBDA = 0.05

    /**
     * Maç öncesi: piyasa beklentisinin payı (kalanı bizim model). Goller: maçın kendi 1/X/2, Alt/Üst ve KG oranlarına
     * oturtulan skor dağılımı ile bizim beklentimizin geometrik ortalaması. 2024-25 .. 2026-27'de modele verilen her pay
     * (0,1 bile) maç sonucu log-loss'unu üç sezonda da kötüleştirdi (model piyasadan ayrıldığında piyasa haklı çıkıyor):
     * olasılıklar tamamen piyasadan. Bizim model ikinci görüş olarak kalır ([Confidence]) ve canlı motorun girdisidir.
     */
    const val MARKET_GOALS = 1.0
    /**
     * Korner toplamında piyasanın payı: toplam bütün Korner Alt/Üst çizgilerine oturtulur ([MarketFit.countFit]); ev /
     * deplasman payı "daha çok korner" (C1 / C2) oranlarına ([MarketFit.shareFit]), dağılım genişliği bizim modelden.
     * 0,7 ve modelin payıyla "daha çok korner" seçilen kartlarda beklenenin çok altında tutuyordu (backtest: sürpriz %40,
     * beklenen %50; joker %9, beklenen %29); piyasa payıyla log-loss 0,618 → 0,613 (2025-26 + 2026-27, 198 maç).
     */
    const val MARKET_COUNTS = 1.0

    /**
     * Kart toplamında piyasanın payı: toplam bütün Kart Alt/Üst çizgilerine oturtulur ([MarketFit.countFit]); bizim
     * modelden yalnızca ev / deplasman payı ve dağılım genişliği kalır. 0,7 iken model kartı az bekliyordu (Alt
     * önerileri şişkin: beklenen %65, tutan %54); tam piyasa ile kart Üst log-loss 0,453 → 0,449 (2026-27, 303 çizgi).
     */
    const val MARKET_CARDS = 1.0

    fun scaleCounts(model: CountPrediction?, marketScale: Double?, weight: Double = MARKET_COUNTS): CountPrediction? {
        if (model == null || marketScale == null) return model
        if (!marketScale.isFinite() || marketScale <= 0) return model
        val f = marketScale.pow(weight)
        return CountPrediction(model.home * f, model.away * f, model.dispersion)
    }

    fun marketNote(corners: Boolean, cards: Boolean): String {
        val extra = listOfNotNull(
            "korner toplamı %${(MARKET_COUNTS * 100).toInt()}".takeIf { corners },
            "kart toplamı %${(MARKET_CARDS * 100).toInt()}".takeIf { cards },
        )
        return "; maç öncesi piyasa beklentisiyle harmanlandı (goller %${(MARKET_GOALS * 100).toInt()} piyasa" +
            extra.joinToString("") { ", $it piyasa" } + ")"
    }
}

/** Maç öncesi öneri süzgeci: seçeneğin piyasa oranı (kod -> ortalama oran; oranı yoksa null). */
fun interface MarketFilter {
    fun price(key: String?): Double?
}

/** Simülasyondan çıkan bir öneri. */
data class Rec(
    val family: String,
    val label: String,
    /** Simülasyonda gerçekleşme oranı */
    val prob: Double,
    /** Oynanmış maçta tuttu mu (veri yoksa null) */
    val hit: Boolean?,
    /** "GOALS", "CORNERS" ya da "CARDS" */
    val kind: String = "GOALS",
    /** (ev, deplasman) sayısına göre tutup tutmadığı */
    val test: (Int, Int) -> Boolean = { _, _ -> false },
    /** Maç öncesi önerilerde seçeneğin ortalama piyasa oranı (canlı önerilerde null) */
    val odds: Double? = null,
    /** Seçeneğin kodu ([MarketBook], [Simulator.testFor]) */
    val key: String? = null,
    /** Emin tahmin: piyasa ve bizim model aynı fikirde ([Confidence]); maç öncesine özgü */
    val sure: Boolean = false,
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
    /** Önerilecek durumlar: her türden en olası olan ([Simulator.MIN_PROB]..[Simulator.MAX_PROB] arası), olasılığa göre sıralı */
    val recs: List<Rec>,
    val goalHome: Double,
    val goalAway: Double,
    /** simülasyonun maç sonucu / gol oranları (simülasyon yapılmadıysa null) */
    val outcomes: Outcomes? = null,
    /** Sürpriz tahmin ([Surprise]): oranı en az [Surprise.MIN_ODDS] olanlar içinde en olası seçenek; maç öncesine özgü */
    val surprise: Rec? = null,
    /** Joker ([Surprise]): oranı yüksek, olasılığı %20-30 seçeneklerin en olasısı (sürprizden ayrı) */
    val joker: Rec? = null,
    /** İdeal tahmin ([Ideal]): oranı en az [Ideal.MIN_ODDS] olanlar içinde tutması en olası seçenek; maç öncesine özgü */
    val ideal: Rec? = null,
) {
    val best: Rec? get() = recs.firstOrNull()
}

/**
 * Maçı [N] kez simüle eder. Goller harman (Elo + istatistik) skor dağılımından, korner ve kartlar
 * istatistik modelinin dağılımlarından çekilir. Sonra her tür (maç sonucu, toplam gol, korner ...) için yalnızca
 * simülasyon olasılığına göre en olası durum seçilir. Neredeyse kesin durumlar ([MAX_PROB] üstü, ör. "Kart 7,5 Alt %95")
 * herkesin bildiği şeyler olduğu için öneri sayılmaz. Geçmiş maçlarda olasılıklar gerçekleşenle birebir tutuyor
 * (ör. %75-80 denilenlerin %78'i gerçekleşti), bu yüzden seçim oranlara değil yalnızca olasılığa dayanır.
 */
object Simulator {
    /** Simülasyonun hesapladığı Alt / Üst çizgileri (altın tahmin yalnızca bunlardan seçilir: [Confidence]) */
    val GOAL_LINES = listOf(0.5, 1.5, 2.5, 3.5, 4.5)
    val TEAM_LINES = listOf(0.5, 1.5, 2.5)
    val CORNER_LINES = (0..8).map { 5.5 + it }
    val CARD_LINES = (0..6).map { 1.5 + it }
    const val N = 10_000
    /** Bu olasılığın altındaki durumlar öneri sayılmaz */
    const val MIN_PROB = 0.40
    /** Bunun üstündeki (neredeyse kesin) durumlar öneri sayılmaz */
    const val MAX_PROB = 0.80
    /**
     * Canlı oranı gelmeyen maç (oran yok): 1,50 oran eşiği ([MarketBook.MIN_ODDS]) olasılığa çevrilir. Adil oranı 1,50'in altında
     * kalan (olasılığı 1 / 1,50 ≈ %67'dan yüksek) seçenekler canlıda da önerilmez.
     */
    val LIVE_MAX_PROB = minOf(MAX_PROB, 1.0 / MarketBook.MIN_ODDS)
    /** Gösterilen en fazla öneri sayısı */
    const val MAX_RECS = 5

    private const val PG = 11 // skor dağılımı 0..10 gol
    private const val G = 16 // mevcut skor + kalan: 0..15 gol
    private const val C = 41 // 0..40 korner / kart

    private enum class Kind { GOALS, CORNERS, CARDS }

    /**
     * Yalnızca ölçüm araçları için (tools/check/Backtest.kt): maç öncesi her aday seçenek (aile, kod, tür, simülasyon
     * olasılığı, oran, sınama, tuttu mu). Uygulamada hep null.
     */
    @Volatile var trace: ((family: String, key: String?, kind: String, prob: Double, price: Double?, test: (Int, Int) -> Boolean, hit: Boolean?) -> Unit)? = null

    private class Event(
        val family: String,
        val label: String,
        val kind: Kind,
        val test: (Int, Int) -> Boolean,
        /** Pazar kodu ([MarketBook]); piyasada karşılığı yoksa null */
        val key: String? = null,
    )

    fun formatLine(line: Double): String = line.toString().replace('.', ',')

    private val OU = Regex("""([HACK]?)([OU])(\d+\.5)""")
    private val RES_BTTS = Regex("""([12X])([YN])""")
    private val RES_OU = Regex("""([12X])([OU])(\d+\.5)""")
    private val BTTS_OU = Regex("""([YN])([OU])(\d+\.5)""")

    /**
     * Seçenek kodundan (tür, tutma kuralı): kilitli önerilerin ([Frozen]) sonuca göre değerlendirilmesi için.
     * Kurallar [run] içindeki olaylarla birebir aynıdır (bilinmeyen kod: null).
     */
    fun testFor(key: String): Pair<String, (Int, Int) -> Boolean>? {
        fun res(c: Char): (Int, Int) -> Boolean = when (c) {
            '1' -> { x, y -> x > y }
            '2' -> { x, y -> x < y }
            else -> { x, y -> x == y }
        }
        when (key) {
            "1", "2", "X" -> return "GOALS" to res(key[0])
            "BY" -> return "GOALS" to { x, y -> x > 0 && y > 0 }
            "BN" -> return "GOALS" to { x, y -> x == 0 || y == 0 }
            "C1" -> return "CORNERS" to { x, y -> x > y }
            "C2" -> return "CORNERS" to { x, y -> x < y }
            "K1" -> return "CARDS" to { x, y -> x > y }
            "K2" -> return "CARDS" to { x, y -> x < y }
        }
        OU.matchEntire(key)?.let { m ->
            val l = m.groupValues[3].toDouble()
            val over = m.groupValues[2] == "O"
            val (kind, v: (Int, Int) -> Int) = when (m.groupValues[1]) {
                "H" -> "GOALS" to { x: Int, _: Int -> x }
                "A" -> "GOALS" to { _: Int, y: Int -> y }
                "C" -> "CORNERS" to { x: Int, y: Int -> x + y }
                "K" -> "CARDS" to { x: Int, y: Int -> x + y }
                else -> "GOALS" to { x: Int, y: Int -> x + y }
            }
            return kind to { x, y -> if (over) v(x, y) > l else v(x, y) < l }
        }
        RES_BTTS.matchEntire(key)?.let { m ->
            val r = res(m.groupValues[1][0]); val yes = m.groupValues[2] == "Y"
            return "GOALS" to { x, y -> r(x, y) && (if (yes) x > 0 && y > 0 else x == 0 || y == 0) }
        }
        RES_OU.matchEntire(key)?.let { m ->
            val r = res(m.groupValues[1][0]); val over = m.groupValues[2] == "O"; val l = m.groupValues[3].toDouble()
            return "GOALS" to { x, y -> r(x, y) && (if (over) x + y > l else x + y < l) }
        }
        BTTS_OU.matchEntire(key)?.let { m ->
            val yes = m.groupValues[1] == "Y"; val over = m.groupValues[2] == "O"; val l = m.groupValues[3].toDouble()
            return "GOALS" to { x, y -> (if (yes) x > 0 && y > 0 else x == 0 || y == 0) && (if (over) x + y > l else x + y < l) }
        }
        return null
    }

    fun run(
        prediction: Prediction,
        corners: CountPrediction?,
        cards: CountPrediction?,
        homeName: String,
        awayName: String,
        match: Match?,
        seed: Long,
        /** Canlı maçta şu anki skor / korner / kart; simülasyon kalan süreyi bunun üstüne ekler */
        goalBase: Pair<Int, Int> = 0 to 0,
        cornerBase: Pair<Int, Int> = 0 to 0,
        cardBase: Pair<Int, Int> = 0 to 0,
        /**
         * Yalnızca piyasa oranı en az [MarketBook.MIN_ODDS] olan seçenekler hesaplanır ve önerilir (oranı olmayan
         * seçenek hiç hesaplanmaz). Maç öncesinde maçın oran defteri, canlıda canlı oranlar; null: oran yok (canlı
         * oranı gelmeyen maç), eşik olasılığa çevrilir ([LIVE_MAX_PROB]).
         */
        market: MarketFilter? = null,
        /** Emin tahmin koşulunu sağlayan seçenek kodları ([Confidence.keys]); türünde öne geçer, listede en üstte */
        sure: Set<String> = emptySet(),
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
        ev += Event("Maç sonucu", "MS 1 · $h kazanır", gk, { x, y -> x > y }, "1")
        ev += Event("Maç sonucu", "MS X · Beraberlik", gk, { x, y -> x == y }, "X")
        ev += Event("Maç sonucu", "MS 2 · $a kazanır", gk, { x, y -> x < y }, "2")
        for (l in GOAL_LINES) {
            ev += Event("Toplam gol", "Gol ${formatLine(l)} Üst", gk, { x, y -> x + y > l }, "O${MarketBook.line(l)}")
            ev += Event("Toplam gol", "Gol ${formatLine(l)} Alt", gk, { x, y -> x + y < l }, "U${MarketBook.line(l)}")
        }
        for (l in TEAM_LINES) {
            ev += Event("Ev sahibi golü", "$h ${formatLine(l)} Üst gol", gk, { x, _ -> x > l }, "HO${MarketBook.line(l)}")
            ev += Event("Ev sahibi golü", "$h ${formatLine(l)} Alt gol", gk, { x, _ -> x < l }, "HU${MarketBook.line(l)}")
            ev += Event("Deplasman golü", "$a ${formatLine(l)} Üst gol", gk, { _, y -> y > l }, "AO${MarketBook.line(l)}")
            ev += Event("Deplasman golü", "$a ${formatLine(l)} Alt gol", gk, { _, y -> y < l }, "AU${MarketBook.line(l)}")
        }
        ev += Event("Karşılıklı gol", "KG Var", gk, { x, y -> x > 0 && y > 0 }, "BY")
        ev += Event("Karşılıklı gol", "KG Yok", gk, { x, y -> x == 0 || y == 0 }, "BN")
        ev += Event("MS & KG", "MS 1 & KG Var", gk, { x, y -> x > y && y > 0 }, "1Y")
        ev += Event("MS & KG", "MS 1 & KG Yok", gk, { x, y -> x > y && y == 0 }, "1N")
        ev += Event("MS & KG", "MS X & KG Var", gk, { x, y -> x == y && x > 0 }, "XY")
        ev += Event("MS & KG", "MS X & KG Yok", gk, { x, y -> x == 0 && y == 0 }, "XN")
        ev += Event("MS & KG", "MS 2 & KG Var", gk, { x, y -> x < y && x > 0 }, "2Y")
        ev += Event("MS & KG", "MS 2 & KG Yok", gk, { x, y -> x < y && x == 0 }, "2N")
        // Kombine: bahis sitelerinde bulunan "Maç sonucu & Alt/Üst" ve "KG & 2,5 Alt/Üst" seçenekleri
        for (l in listOf(1.5, 2.5)) {
            val lt = formatLine(l)
            ev += Event("Kombine", "MS 1 & $lt Üst", gk, { x, y -> x > y && x + y > l }, "1O${MarketBook.line(l)}")
            ev += Event("Kombine", "MS 1 & $lt Alt", gk, { x, y -> x > y && x + y < l }, "1U${MarketBook.line(l)}")
            ev += Event("Kombine", "MS X & $lt Üst", gk, { x, y -> x == y && x + y > l }, "XO${MarketBook.line(l)}")
            ev += Event("Kombine", "MS X & $lt Alt", gk, { x, y -> x == y && x + y < l }, "XU${MarketBook.line(l)}")
            ev += Event("Kombine", "MS 2 & $lt Üst", gk, { x, y -> x < y && x + y > l }, "2O${MarketBook.line(l)}")
            ev += Event("Kombine", "MS 2 & $lt Alt", gk, { x, y -> x < y && x + y < l }, "2U${MarketBook.line(l)}")
        }
        ev += Event("Kombine", "KG Var & 2,5 Üst", gk, { x, y -> x > 0 && y > 0 && x + y > 2.5 }, "YO2.5")
        ev += Event("Kombine", "KG Var & 2,5 Alt", gk, { x, y -> x > 0 && y > 0 && x + y < 2.5 }, "YU2.5")
        ev += Event("Kombine", "KG Yok & 2,5 Üst", gk, { x, y -> (x == 0 || y == 0) && x + y > 2.5 }, "NO2.5")
        ev += Event("Kombine", "KG Yok & 2,5 Alt", gk, { x, y -> (x == 0 || y == 0) && x + y < 2.5 }, "NU2.5")
        if (corners != null && Iddaa.COUNTS) {
            for (l in CORNER_LINES) {
                ev += Event("Korner", "Korner ${formatLine(l)} Üst", Kind.CORNERS, { x, y -> x + y > l }, "CO${MarketBook.line(l)}")
                ev += Event("Korner", "Korner ${formatLine(l)} Alt", Kind.CORNERS, { x, y -> x + y < l }, "CU${MarketBook.line(l)}")
            }
            ev += Event("Korner üstünlüğü", "$h daha çok korner", Kind.CORNERS, { x, y -> x > y }, "C1")
            ev += Event("Korner üstünlüğü", "$a daha çok korner", Kind.CORNERS, { x, y -> x < y }, "C2")
        }
        if (cards != null && Iddaa.COUNTS) {
            for (l in CARD_LINES) {
                ev += Event("Kart", "Kart ${formatLine(l)} Üst", Kind.CARDS, { x, y -> x + y > l }, "KO${MarketBook.line(l)}")
                ev += Event("Kart", "Kart ${formatLine(l)} Alt", Kind.CARDS, { x, y -> x + y < l }, "KU${MarketBook.line(l)}")
            }
            ev += Event("Kart üstünlüğü", "$h daha çok kart görür", Kind.CARDS, { x, y -> x > y }, "K1")
            ev += Event("Kart üstünlüğü", "$a daha çok kart görür", Kind.CARDS, { x, y -> x < y }, "K2")
        }

        // --- gerçekleşen değerler (oynanmış maç)
        val played = match?.takeIf { it.played }
        // tahminler 90 dakikaya göredir: uzatmaya giden kupa maçında 90 dakikanın skoru
        val actualGoals = played?.let { (it.regHomeGoals ?: it.homeGoals!!) to (it.regAwayGoals ?: it.awayGoals!!) }
        val actualCorners = played?.let { RateModel.corners(it) }
        val actualCards = played?.let { RateModel.cards(it) }

        val best = LinkedHashMap<String, Rec>()
        val longshots = ArrayList<Triple<Event, Double, Double>>()
        val idealPool = ArrayList<Triple<Event, Double, Double>>()
        val chosen = ArrayList<Pair<Event, Double>>() // altın, sonra seçilen sürpriz: sonrakiler bunlarla çelişemez
        for (e in ev) {
            // maç öncesi: piyasa oranı eşiğin altında kalan (ya da oranı olmayan) seçenek hiç hesaplanmaz
            // ideal tahmin ayrıca 1,40-1,50 oranlı seçeneklere de bakar ([Ideal.MIN_ODDS]); öteki öneriler 1,50 altına bakmaz
            val anyPrice = if (market != null) market.price(e.key)?.takeIf { it >= Ideal.MIN_ODDS } ?: continue else null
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
            if (p.isNaN()) continue
            trace?.let { t ->
                val act = when (e.kind) { Kind.GOALS -> actualGoals; Kind.CORNERS -> actualCorners; Kind.CARDS -> actualCards }
                t(e.family, e.key, e.kind.name, p, anyPrice, e.test, act?.let { e.test(it.first, it.second) })
            }
            // altın dışındaki kartların seçiminde seçenek, oranının söylediğinden (kâr payı dahil 1 / oran) olası sayılmaz:
            // simülasyon piyasadan iyimser kaldığında ölçümde piyasa haklı çıkıyor (seçilen kartlar beklenenin altında tutuyordu)
            val q = if (anyPrice != null) minOf(p, 1.0 / anyPrice) else p
            if (anyPrice != null && q <= MAX_PROB) idealPool += Triple(e, q, anyPrice)
            if (anyPrice != null && anyPrice < MarketBook.MIN_ODDS) continue
            val price = anyPrice
            val actual = when (e.kind) {
                Kind.GOALS -> actualGoals
                Kind.CORNERS -> actualCorners
                Kind.CARDS -> actualCards
            }
            // sürpriz / joker adayı: oranı yüksek seçenekler (olasılık alt sınırından bağımsız); seçim döngüden sonra
            if (price != null && price >= Surprise.MIN_ODDS && q >= Surprise.FLOOR) longshots += Triple(e, q, price)
            // üst sınır: oran varsa eşik zaten uygulandı; oran yoksa (canlı oranı gelmeyen maç) olasılıktan çevrilen eşik
            if (p < MIN_PROB || p > (if (market == null) LIVE_MAX_PROB else MAX_PROB)) continue
            val rec = Rec(
                e.family, e.label, p, actual?.let { e.test(it.first, it.second) },
                kind = e.kind.name, test = e.test, odds = price, key = e.key, sure = e.key in sure,
            )
            val cur = best[e.family]
            if (cur == null || (rec.sure && !cur.sure) || (rec.sure == cur.sure && rec.prob > cur.prob)) best[e.family] = rec
            if (rec.sure) chosen += e to p
        }
        // sürpriz, sonra joker: kendi bandında en olası, altın (ve sürpriz) tahminle çelişmeyen seçenek; uygunu yoksa çıkmaz
        fun hist(k: Kind) = when (k) { Kind.GOALS -> goalHist to G; Kind.CORNERS -> cornerHist!! to C; Kind.CARDS -> cardHist!! to C }
        fun fits(e: Event, p: Double) = chosen.all { (o, q) ->
            if (o.kind != e.kind) return@all true // farklı sayımlar ayrı çekiliyor: bağımsız
            val (hs, size) = hist(e.kind)
            var both = 0
            for (i in 0 until size) for (j in 0 until size) {
                val c = hs[i * size + j]
                if (c != 0 && e.test(i, j) && o.test(i, j)) both += c
            }
            both.toDouble() / N >= Surprise.MIN_FIT * p * q
        }
        fun pick(lo: Double, hi: Double): Rec? {
            val (e, p, price) = longshots.filter { it.second >= lo && it.second < hi && fits(it.first, it.second) }
                .maxByOrNull { it.second } ?: return null
            chosen += e to p
            val actual = when (e.kind) { Kind.GOALS -> actualGoals; Kind.CORNERS -> actualCorners; Kind.CARDS -> actualCards }
            return Rec(e.family, e.label, p, actual?.let { e.test(it.first, it.second) }, kind = e.kind.name, test = e.test, odds = price, key = e.key)
        }
        val surprise = pick(Surprise.MIN_PROB, 2.0)
        val joker = pick(Surprise.FLOOR, Surprise.MIN_PROB)
        // ideal: en son seçilir (altın / sürpriz / joker ondan etkilenmez); onlardan farklı ve onlarla çelişmeyen en olası seçenek
        val ideal = idealPool.filter { (e, p, _) -> chosen.none { it.first.key == e.key } && fits(e, p) }
            .maxByOrNull { it.second }?.let { (e, p, price) ->
                val actual = when (e.kind) { Kind.GOALS -> actualGoals; Kind.CORNERS -> actualCorners; Kind.CARDS -> actualCards }
                Rec(e.family, e.label, p, actual?.let { e.test(it.first, it.second) }, kind = e.kind.name, test = e.test, odds = price, key = e.key)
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
            best.values.sortedWith(compareByDescending<Rec> { it.sure }.thenByDescending { it.prob }).take(MAX_RECS),
            sumH.toDouble() / N,
            sumA.toDouble() / N,
            Outcomes(oh / n, od / n, oa / n, o15 / n, o25 / n, o35 / n, bt / n),
            surprise = surprise,
            joker = joker,
            ideal = ideal,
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
