package com.mactahmin.app.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * Maç öncesi piyasa oranlarından "piyasanın beklenen golleri".
 * Oranlardaki kâr payı çıkarılır ([devig], power yöntemi); sonra motorun kendi skor dağılımı
 * ([Prediction]: Poisson + Dixon-Coles) bu olasılıklara oturtulur: 1 / X / 2, varsa 2,5 Alt / Üst ve KG Var / Yok.
 * Korner ve kartta piyasanın toplam çizgisi modelin dağılımını ölçekler ([countScale]).
 * Sonuç, modelin gol beklentileriyle harmanlanır ([Blend.MARKET_GOALS]); böylece skorlar, simülasyon ve
 * öneriler aynı dağılımdan gelir.
 */
object MarketFit {
    /** Kâr payı çıkarılmış (ev, beraberlik, deplasman) olasılıkları; oranlar bozuksa null */
    fun outcome(o: Odds): DoubleArray? {
        if (!ok(o.home) || !ok(o.draw) || !ok(o.away)) return null
        val q = doubleArrayOf(1 / o.home, 1 / o.draw, 1 / o.away)
        val s = q.sum()
        // toplam 0,95'ten küçük ya da 1,25'ten büyükse oranlar güvenilmez (hatalı kayıt)
        if (s < 0.95 || s > 1.25) return null
        return devig(q)
    }

    /**
     * Kâr payı çıkarma, "power" yöntemi: p_i = q_i^k (Σ p_i = 1). Orantılı ölçekleme (q_i / Σq) favorileri düşük,
     * sürprizleri yüksek gösteriyordu (favori-sürpriz yanlılığı); 9.800 maçta maç sonucu log-loss her sezon daha iyi,
     * olasılık sapması (ECE) yarı yarıya (ev 0,018 → 0,011).
     */
    fun devig(q: DoubleArray): DoubleArray {
        val s = q.sum()
        if (!(s > 0) || q.any { !(it > 0 && it < 1) }) return DoubleArray(q.size) { q[it] / s }
        var k = 1.0
        repeat(50) {
            var f = -1.0; var g = 0.0
            for (x in q) { val p = Math.pow(x, k); f += p; g += p * ln(x) }
            if (g == 0.0) return@repeat
            val next = k - f / g
            if (!next.isFinite() || next <= 0) return DoubleArray(q.size) { q[it] / s }
            if (abs(next - k) < 1e-12) { k = next; return DoubleArray(q.size) { Math.pow(q[it], k) } }
            k = next
        }
        val p = DoubleArray(q.size) { Math.pow(q[it], k) }
        val t = p.sum()
        return if (t.isFinite() && t > 0) DoubleArray(q.size) { p[it] / t } else DoubleArray(q.size) { q[it] / s }
    }

    /** Kâr payı çıkarılmış 2,5 Üst olasılığı */
    fun over25(o: Odds): Double? {
        val ov = o.over25 ?: return null
        val un = o.under25 ?: return null
        if (!ok(ov) || !ok(un)) return null
        val s = 1 / ov + 1 / un
        if (s < 0.95 || s > 1.25) return null
        return devig(doubleArrayOf(1 / ov, 1 / un))[0]
    }

    /** Kâr payı çıkarılmış KG Var olasılığı */
    fun btts(o: Odds): Double? = twoWay(o.book["BY"], o.book["BN"])

    /**
     * Korner ([prefix] "C") ya da kart ("K") için ana çizgi: iki tarafın da oranı olan, Üst olasılığı %50'ye en yakın
     * çizgi -> (çizgi, Üst oranı, Alt oranı).
     */
    fun mainLine(o: Odds, prefix: String): Triple<Double, Double, Double>? {
        var best: Triple<Double, Double, Double>? = null
        var bestGap = Double.MAX_VALUE
        for ((k, ov) in o.book) {
            if (!k.startsWith(prefix + "O")) continue
            val line = k.substring(prefix.length + 1).toDoubleOrNull() ?: continue
            val un = o.book[prefix + "U" + k.substring(prefix.length + 1)] ?: continue
            val p = twoWay(ov, un) ?: continue
            val gap = abs(p - 0.5)
            if (gap < bestGap) { bestGap = gap; best = Triple(line, ov, un) }
        }
        return best
    }

    /** İki yönlü pazarın (Üst / Alt) kâr payı çıkarılmış ilk seçenek olasılığı; oran yoksa ya da bozuksa null */
    fun twoWay(a: Double?, b: Double?): Double? {
        if (a == null || b == null || !ok(a) || !ok(b)) return null
        val s = 1 / a + 1 / b
        if (s < 0.95 || s > 1.25) return null
        return devig(doubleArrayOf(1 / a, 1 / b))[0]
    }

    private fun ok(x: Double) = x.isFinite() && x > 1.01 && x < 200

    /**
     * Korner / kart: piyasanın toplam beklentisine göre modelin sayılarını ölçekleyen çarpan.
     * Modelin ev / deplasman payı ve dağılım genişliği korunur; yalnızca toplam, piyasanın çizgideki
     * Üst olasılığını verecek biçimde büyütülür ya da küçültülür (ikiye bölme ile). Oran yoksa null.
     */
    fun countScale(model: CountPrediction, o: Odds, prefix: String): Double? {
        val (line, over, under) = mainLine(o, prefix) ?: return null
        return countScale(model, line, over, under)
    }

    /**
     * Bütün Alt/Üst çizgilerine (ör. kart 2,5 .. 6,5) en iyi uyan toplam ölçeği (en küçük kareler); dağılım
     * genişliği modelden kalır (kâr payı uç çizgilerde olasılığı şişirdiği için piyasanın genişliği ölçümde kötüydü).
     * Tek çizgi varsa [countScale] ile aynı.
     */
    fun countFit(model: CountPrediction, o: Odds, prefix: String): Double? {
        if (!(model.home + model.away > 0)) return null
        val lines = ArrayList<Pair<Double, Double>>()
        for ((k, ov) in o.book) {
            if (!k.startsWith(prefix + "O")) continue
            val line = k.substring(prefix.length + 1).toDoubleOrNull() ?: continue
            if (line < 0.5 || line > 40) continue
            val p = twoWay(ov, o.book[prefix + "U" + k.substring(prefix.length + 1)]) ?: continue
            lines += line to p
        }
        if (lines.isEmpty()) return null
        if (lines.size == 1) return countScale(model, lines[0].first, null, null, lines[0].second)
        fun err(x: Double): Double {
            val c = CountPrediction(model.home * exp(x), model.away * exp(x), model.dispersion)
            return lines.sumOf { (l, p) -> (c.over(l) - p).let { it * it } }
        }
        // altın oran araması: ln(ölçek) üzerinde, 0,3..3
        var a = ln(0.3); var b = ln(3.0)
        val g = (kotlin.math.sqrt(5.0) - 1) / 2
        var x1 = b - g * (b - a); var x2 = a + g * (b - a)
        var f1 = err(x1); var f2 = err(x2)
        repeat(30) {
            if (f1 < f2) { b = x2; x2 = x1; f2 = f1; x1 = b - g * (b - a); f1 = err(x1) }
            else { a = x1; x1 = x2; f1 = f2; x2 = a + g * (b - a); f2 = err(x2) }
        }
        return exp((a + b) / 2).takeIf { it.isFinite() }
    }

    /**
     * "Daha çok korner" payı: piyasanın C1 / C2 oranlarına göre ev / deplasman payı (toplam aynı kalır). Piyasa
     * beraberliği (eşit korner) yazmadığı için yalnızca iki tarafın oranı eşlenir: P(ev çok) / (P(ev çok) + P(dep. çok)).
     * Oran yoksa ya da bozuksa null (modelin payı kalır).
     */
    fun shareFit(model: CountPrediction, o: Odds, prefix: String): CountPrediction? {
        val a = o.book[prefix + "1"] ?: return null
        val b = o.book[prefix + "2"] ?: return null
        if (!ok(a) || !ok(b)) return null
        val target = (1 / a) / (1 / a + 1 / b)
        val total = model.home + model.away
        if (!(total > 0) || !target.isFinite()) return null
        fun ratio(s: Double): Double {
            val c = CountPrediction(total * s, total * (1 - s), model.dispersion)
            return c.homeMore / (c.homeMore + c.awayMore)
        }
        var lo = 0.15; var hi = 0.85
        if (!ratio(lo).isFinite() || !ratio(hi).isFinite() || ratio(lo) > target || ratio(hi) < target) return null
        repeat(30) {
            val mid = (lo + hi) / 2
            if (ratio(mid) < target) lo = mid else hi = mid
        }
        val s = (lo + hi) / 2
        return CountPrediction(total * s, total * (1 - s), model.dispersion)
    }

    fun countScale(model: CountPrediction, line: Double?, over: Double?, under: Double?, prob: Double? = null): Double? {
        if (line == null || line < 0.5 || line > 40) return null
        val pOver = prob ?: twoWay(over, under) ?: return null
        var lo = 0.3; var hi = 3.0
        fun pOf(s: Double) = CountPrediction(model.home * s, model.away * s, model.dispersion).over(line)
        if (!(model.home + model.away > 0)) return null
        if (pOf(lo) > pOver || pOf(hi) < pOver) return null
        repeat(40) {
            val mid = kotlin.math.sqrt(lo * hi)
            if (pOf(mid) < pOver) lo = mid else hi = mid
        }
        return kotlin.math.sqrt(lo * hi)
    }

    /**
     * Oranlara en iyi uyan (ev, deplasman) gol beklentisi; oranlar yoksa ya da bozuksa null.
     * [start]: başlangıç noktası (modelin kendi beklentisi).
     */
    fun lambdas(o: Odds, start: Pair<Double, Double> = 1.4 to 1.1): Pair<Double, Double>? {
        val p = outcome(o) ?: return null
        val pO = over25(o)
        val pB = btts(o)
        // değişkenler: x = ln(ev), y = ln(deplasman)
        var x = ln((if (start.first.isNaN()) 1.4 else start.first).coerceIn(0.2, 4.0))
        var y = ln((if (start.second.isNaN()) 1.1 else start.second).coerceIn(0.2, 4.0))
        fun resid(x: Double, y: Double): DoubleArray {
            val pr = Prediction.of(exp(x), exp(y))
            val r = ArrayList<Double>(4)
            r += pr.home - p[0]; r += pr.away - p[2]
            if (pO != null) r += (pr.over(2.5) - pO) * O25_WEIGHT
            if (pB != null) r += (pr.btts - pB) * BTTS_WEIGHT
            return r.toDoubleArray()
        }
        var r = resid(x, y)
        var err = r.sumOf { it * it }
        val h = 1e-4
        for (it in 0 until 30) {
            if (err < 1e-12) break
            // Gauss-Newton: sayısal Jacobian (2 sütun), normal denklemler
            val rx = resid(x + h, y); val ry = resid(x, y + h)
            var a11 = 0.0; var a12 = 0.0; var a22 = 0.0; var b1 = 0.0; var b2 = 0.0
            for (i in r.indices) {
                val jx = (rx[i] - r[i]) / h; val jy = (ry[i] - r[i]) / h
                a11 += jx * jx; a12 += jx * jy; a22 += jy * jy
                b1 += jx * r[i]; b2 += jy * r[i]
            }
            val det = a11 * a22 - a12 * a12
            if (abs(det) < 1e-14) break
            var dx = -(a22 * b1 - a12 * b2) / det
            var dy = -(a11 * b2 - a12 * b1) / det
            // adımı sınırla, hata azalmazsa yarıya indir
            val m = maxOf(abs(dx), abs(dy))
            if (m > 0.5) { dx *= 0.5 / m; dy *= 0.5 / m }
            var step = 1.0
            var accepted = false
            while (step > 1e-3) {
                val nx = (x + step * dx).coerceIn(ln(0.1), ln(6.0))
                val ny = (y + step * dy).coerceIn(ln(0.1), ln(6.0))
                val nr = resid(nx, ny)
                val ne = nr.sumOf { v -> v * v }
                if (ne < err) { x = nx; y = ny; r = nr; err = ne; accepted = true; break }
                step *= 0.5
            }
            if (!accepted || step * maxOf(abs(dx), abs(dy)) < 1e-7) break
        }
        val lh = exp(x); val la = exp(y)
        return if (lh.isFinite() && la.isFinite()) lh to la else null
    }

    /** 2,5 Alt / Üst piyasasının uydurmadaki ağırlığı (1X2'ye göre) */
    private const val O25_WEIGHT = 1.0
    /** KG Var / Yok piyasasının uydurmadaki ağırlığı */
    private const val BTTS_WEIGHT = 0.5
}

/**
 * Pazar kodları (veri hattındaki "Mk" sütunu, fetch_apif.market_book ile aynı):
 *   1 X 2 | O2.5 U2.5 (toplam gol) | HO1.5 HU1.5 / AO.. AU.. (ev / deplasman golü) | BY BN (KG Var / Yok)
 *   1Y 1N XY XN 2Y 2N (MS & KG) | 1O2.5 1U2.5 XO.. 2U.. (MS & Alt/Üst) | YO2.5 YU2.5 NO2.5 NU2.5 (KG & Alt/Üst)
 *   CO9.5 CU9.5 (toplam korner) | C1 C2 (daha çok korner) | KO4.5 KU4.5 (toplam kart)
 * Veri hattı 1,30 ve altındaki oranları saklamaz (piyasa uydurmasındaki ana pazarlar hariç).
 */
object MarketBook {
    /** Öneri olabilmesi için piyasa oranının en az bu olması gerekir (1,50 ve üstü önerilir, altına hiç bakılmaz; kullanıcı kuralı) */
    const val MIN_ODDS = 1.50

    fun parse(text: String?): Map<String, Double> {
        if (text.isNullOrBlank()) return emptyMap()
        val out = HashMap<String, Double>()
        for (part in text.trim().split(' ')) {
            val i = part.indexOf('=')
            if (i <= 0) continue
            val v = part.substring(i + 1).toDoubleOrNull() ?: continue
            if (v.isFinite() && v > 1.0) out[part.substring(0, i)] = v
        }
        return out
    }

    /** Seçeneğin ortalama piyasa oranı; oranı yoksa null (eski sezonlarda 1/X/2 ve 2,5 Alt/Üst sütunlardan). */
    fun price(o: Odds?, key: String?): Double? {
        if (o == null || key == null) return null
        o.book[key]?.let { return it }
        return when (key) {
            "1" -> o.home
            "X" -> o.draw
            "2" -> o.away
            "O2.5" -> o.over25
            "U2.5" -> o.under25
            else -> null
        }
    }

    fun line(l: Double): String = l.toString()

    /**
     * Forumda paylaşılabilen seçenekler (kullanıcı kuralı: oranı açılmamış seçenek gösterilmez): veri hattının "Pk" listesi
     * ([Match.picks]); o yoksa (eski kayıt) oran defterinden ("Mk") bilinenler; ikisi de yoksa hiçbiri.
     * Site aynı kümeyi bültenin "pk" alanından okur (tools/bulletin/Export.kt).
     */
    fun forumPicks(picks: Set<String>?, book: Map<String, Double>?): Set<String> {
        if (picks != null) return picks
        val out = HashSet<String>()
        for (k in book.orEmpty().keys) {
            when {
                k == "1" || k == "X" || k == "2" || k == "BY" || k == "BN" -> out += k
                k == "C1" -> out += "CR.1"
                k == "C2" -> out += "CR.2"
                k == "RY" -> out += "KK.1"
                k == "RN" -> out += "KK.0"
                k.length > 2 && (k[0] == 'O' || k[0] == 'U') && k[1].isDigit() -> out += k
                k.length > 3 && k[0] in "HACK" && (k[1] == 'O' || k[1] == 'U') && k[2].isDigit() ->
                    out += when (k[0]) { 'H' -> "E"; 'A' -> "D"; else -> k[0].toString() } + k.substring(1)
            }
        }
        return out
    }

    /** Yalnızca pazar kodlarından oranlar (maç öncesi motorun son oranları); 1/X/2 yoksa null */
    fun odds(book: Map<String, Double>): Odds? {
        val h = book["1"] ?: return null
        val d = book["X"] ?: return null
        val a = book["2"] ?: return null
        return Odds(h, d, a, book["O2.5"], book["U2.5"], book = book)
    }
}

