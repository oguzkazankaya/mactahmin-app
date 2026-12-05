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
 * Sürpriz tahmin ve joker: piyasa oranı en az [MIN_ODDS] olan seçenekler (kombine, takım golleri, korner, kart dahil)
 * içinde kendi olasılık bandının en olası olanı; maç başına en fazla birer tane. Altın tahminle (ve joker sürprizle)
 * çelişemez ([MIN_FIT]); uygun aday yoksa kart çıkmaz: maçta hiç, bir, iki ya da üç kart olabilir, motorun seçimi.
 * "Modelimiz de aynı fikirde" ve "oran adil fiyatın üstünde" şartları ölçümde tutmayı artırmadı, yok.
 */
object Surprise {
    const val MIN_ODDS = 2.20
    /**
     * bu olasılık ve üstü sürpriz, [FLOOR]..bu joker. Ölçüm (backtest 2025-26 + 2026-27, 4713 maç, çelişki kuralıyla):
     * sürpriz n=2073 (maçların %44'ü) %39,0 tuttu (beklenen %38,8); joker n=1298 (%27,5) %29,0 (beklenen %27,3).
     * %20-25 bandı beklenenin altında kaldı (%21,3, beklenen %23,1), dışarıda. Kart sayısı: 0 %34, 1 %58, 2 %8.
     */
    const val MIN_PROB = 0.30
    /** bundan uzak ihtimaller hiç önerilmez */
    const val FLOOR = 0.25
    /** çelişki ölçüsü: iki tahminin birlikte gerçekleşme olasılığı, bağımsız olsalarınkinin en az bu katı olmalı */
    const val MIN_FIT = 0.5
}

/**
 * İdeal tahmin: piyasa oranı en az [MIN_ODDS] olan seçenekler (bütün pazarlar) içinde simülasyonun tutması en olası
 * gördüğü; altın, sürpriz ve jokerden farklı ve onlarla çelişmeyen ([Surprise.MIN_FIT]). Öteki önerilerin 1,50 oran
 * kuralının tek istisnası (kullanıcı kararı). Ölçüm: [TrackRecord.IDEAL].
 */
object Ideal {
    const val MIN_ODDS = 1.40
}

/** Bir tahmin türünün sonuçlanan tahmin sayısı ve tutanlar */
data class TrackTally(val n: Int, val hit: Int) {
    val rate: Double? get() = if (n > 0) hit.toDouble() / n else null
}

/**
 * Tahmin türlerinin bugüne kadarki isabeti (kullanıcıyla açıkça paylaşılır; maçın kendi olasılığı motorda kalır).
 * Veri güncellemesi (tools/bulletin/Export.kt TrackRecordExport) [since]'den bu yana biten bütün maçlardan sayar ve
 * data/bulletin/record.json'a yazar; uygulama ve site bu dosyayı okur.
 */
data class TrackStats(
    val since: java.time.LocalDate, val gold: TrackTally, val surprise: TrackTally, val joker: TrackTally,
    /** ideal tahmin; eski sayaç dosyasında yok */
    val ideal: TrackTally? = null,
) {
    companion object {
        /** record.json: {"since":"2026-01-01","gold":{"n":57,"hit":38},"surprise":{...},"joker":{...}} */
        fun parse(text: String): TrackStats? = runCatching {
            fun num(obj: String, key: String): Int {
                val o = Regex("\"$obj\"\\s*:\\s*\\{([^}]*)\\}").find(text)!!.groupValues[1]
                return Regex("\"$key\"\\s*:\\s*(\\d+)").find(o)!!.groupValues[1].toInt()
            }
            fun tally(obj: String) = TrackTally(num(obj, "n"), num(obj, "hit"))
            val since = Regex("\"since\"\\s*:\\s*\"([0-9-]{10})\"").find(text)!!.groupValues[1]
            TrackStats(
                java.time.LocalDate.parse(since), tally("gold"), tally("surprise"), tally("joker"),
                runCatching { tally("ideal") }.getOrNull(),
            )
        }.getOrNull()
    }
}

/**
 * Sayaç (data/bulletin/record.json) henüz gelmediyse kartlardaki isabet: 1 Ocak 2026 - 5 Aralık 2026 arası biten
 * maçlarda (TrackRecordExport ilk çalışması) altın 101 tahminde %69,3, sürpriz 2073'te %39,0, joker 1298'de %29,0.
 */
object TrackRecord {
    const val GOLD = 0.69
    const val SURPRISE = 0.39
    const val JOKER = 0.29
    /** İdeal tahmin: backtest (2025-26 + 2026-27) 3476 maçta %53,7 (beklenen %52,7) */
    const val IDEAL = 0.54
}
