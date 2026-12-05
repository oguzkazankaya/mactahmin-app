package com.mactahmin.app.core

/**
 * Emin tahmin: motor yalnızca iki bağımsız görüş aynı şeyi söylediğinde "emin" der.
 *
 *  1. Piyasa: seçeneğin kâr payı çıkarılmış (power) olasılığı en az [MIN_MARKET] ve oranı en az
 *     [MarketBook.MIN_ODDS] (yani oran yaklaşık 1,50-1,62 arası).
 *  2. Bizim modelimiz (reyting + istatistik + Elo, piyasaya hiç bakmadan; varsa ilk 11'e göre güncellenmiş) aynı
 *     seçeneğe en az piyasa kadar olasılık veriyor.
 *  3. Seçenek MS 1, MS 2 ya da 2,5 Üst ([KEYS]). Birden çoğu sağlarsa piyasanın en olası gördüğü (maç başına en fazla bir).
 *     Beraberlik bu olasılığa hiç ulaşmaz; 2,5 Alt'ta model sistemli
 *     yanılıyor (eğitim sezonlarında model "Alt" dediğinde %49,8 tuttu), dışarıda.
 *
 * Ölçüm (maç sonucu + 2,5 Üst, oranı ≥1,50; kural 2024-25 ve 2025-26'da seçildi, 2026-27'de sınandı):
 * piyasa ≥%60 seçeneklerin hepsi ~%62 tutarken bu koşulu sağlayanlar 2024-25 %67 (186), 2025-26 %64 (124),
 * 2026-27 %74 (50). Diğer pazarlar (korner, kart, KG, kombine) için geçmiş oran kaydı olmadığından sınanmadı,
 * emin tahmin olamaz.
 */
object Confidence {
    const val MIN_MARKET = 0.60
    val KEYS = setOf("1", "2", "O2.5")

    /**
     * Koşulu sağlayan seçenek kodları. [model]: yalnızca bizim modelimizin beklentileri (piyasa katılmamış);
     * [price]: seçeneğin öneride kullanılan piyasa oranı.
     */
    fun keys(model: Prediction, odds: Odds?, price: (String) -> Double?): Set<String> {
        if (odds == null) return emptySet()
        val out = HashMap<String, Double>(4)
        val res = MarketFit.outcome(odds)
        if (res != null) {
            check(out, "1", res[0], model.home, price)
            check(out, "2", res[2], model.away, price)
        }
        MarketFit.over25(odds)?.let { check(out, "O2.5", it, model.over(2.5), price) }
        // maç başına en fazla bir emin tahmin: piyasanın en olası gördüğü
        return out.maxByOrNull { it.value }?.let { setOf(it.key) } ?: emptySet()
    }

    private fun check(out: MutableMap<String, Double>, key: String, market: Double, model: Double, price: (String) -> Double?) {
        val o = price(key) ?: return
        if (o >= MarketBook.MIN_ODDS && market >= MIN_MARKET && model >= market) out[key] = market
    }
}

/**
 * Sürpriz tahmin: piyasa oranı en az [MIN_ODDS] olan seçenekler (kombine, takım golleri, korner, kart dahil) içinde
 * gerçekleşme olasılığı en yüksek olanı; maç başına en fazla bir tane. Ölçüm (2024-25 .. 2026-27, oran 2,20-3,00
 * aralığındaki en olası seçenek): her sezon ~%40 tuttu (piyasanın beklentisi ~%39), ortalama oran ~2,4. "Modelimiz de
 * aynı fikirde" şartı burada tutmayı düşürdüğü için yok.
 */
object Surprise {
    const val MIN_ODDS = 2.20
    /**
     * bu olasılık ve üstü sürpriz; altı (en az [FLOOR]) ayrı bir aday, joker (maçta ikisi birden olabilir). Ölçüm (backtest 2024-25'ten):
     * ≥%30 n=2104 %39,0 (beklenen %38,8); %25-30 n=966 %28,5; %20-25 n=572 %22,7; %15-20 n=82 %15,9 (seyrek, dışarıda)
     */
    const val MIN_PROB = 0.30
    /** bundan uzak ihtimaller hiç önerilmez */
    const val FLOOR = 0.20
}
