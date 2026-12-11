package com.mactahmin.app.core

/**
 * Altın (emin) tahmin: motor yalnızca iki bağımsız görüş aynı şeyi söylediğinde "emin" der.
 *
 *  1. Piyasa: seçeneğin kâr payı çıkarılmış (power) olasılığı en az [MIN_MARKET] ve oranı en az
 *     [MarketBook.MIN_ODDS] (yani oran yaklaşık 1,50-1,62 arası).
 *  2. Bizim modelimiz (reyting + istatistik + Elo, piyasaya hiç bakmadan; varsa ilk 11'e göre güncellenmiş) aynı
 *     seçeneğe en az piyasa kadar olasılık veriyor.
 *  3. Seçenek MS 1, MS 2 ya da bir "Üst" seçeneği: toplam gol, ev / deplasman golü (korner / kart toplamı yalnızca
 *     [Iddaa.COUNTS] açıkken).
 *     Birden çoğu sağlarsa piyasanın en olası gördüğü (maç başına en fazla bir). Beraberlik bu olasılığa hiç ulaşmaz;
 *     "Alt" seçeneklerinde model onayı tutmayı artırmıyor (gol Alt'ında model "Alt" dediğinde eğitim sezonlarında
 *     %49,8 tuttu; korner Alt'ında onaylılar %54, kart Alt'ında %61), dışarıda. KG, kombine, "daha çok korner" yok.
 *
 * Ölçüm (maç sonucu + 2,5 Üst, oranı ≥1,50; kural 2024-25 ve 2025-26'da seçildi, 2026-27'de sınandı):
 * piyasa ≥%60 seçeneklerin hepsi ~%62 tutarken bu koşulu sağlayanlar 2024-25 %67 (186), 2025-26 %64 (124),
 * 2026-27 %74 (50). Korner / kart / takım golü (tam oran defteri 26 Kasım ve 1 Aralık 2026'dan, ~250 maç; 11 Aralık
 * 2026 ölçümü): piyasa ≥%60 Üst seçeneklerinin hepsi korner %72,5 (40), kart %63,8 (80), takım golü ~%65 (54);
 * model onaylılar korner %86,7 (15), kart %71,0 (31), ev golü %77,8 (9), deplasman golü %76,9 (13); toplam 68'de
 * %76,5, piyasanın beklediği ~%62. Örnek küçük: oran kaydı birikince yeniden ölçülecek.
 */
object Confidence {
    const val MIN_MARKET = 0.60
    /** Ana çizgi dışındaki "Üst" seçenekleri: önek (toplam gol, ev golü, deplasman golü, korner, kart) -> Alt öneki */
    private val OVER = listOf("O" to "U", "HO" to "HU", "AO" to "AU") +
        (if (Iddaa.COUNTS) listOf("CO" to "CU", "KO" to "KU") else emptyList())

    /**
     * Koşulu sağlayan seçenek kodu (en fazla bir). [model]: yalnızca bizim modelimizin gol beklentileri (piyasa
     * katılmamış); [corners] / [cards]: bizim modelimizin korner / kart beklentisi (piyasa katılmamış, yoksa o pazar
     * yok); [price]: seçeneğin öneride kullanılan piyasa oranı.
     */
    fun keys(
        model: Prediction, odds: Odds?, corners: CountPrediction? = null, cards: CountPrediction? = null,
        price: (String) -> Double?,
    ): Set<String> {
        if (odds == null) return emptySet()
        val out = HashMap<String, Double>(8)
        val res = MarketFit.outcome(odds)
        if (res != null) {
            check(out, "1", res[0], model.home, price)
            check(out, "2", res[2], model.away, price)
        }
        // eski oran satırlarında (pazar defteri yok) yalnızca 2,5 Üst / Alt sütunları
        if ("O2.5" !in odds.book) MarketFit.over25(odds)?.let { check(out, "O2.5", it, model.over(2.5), price) }
        for ((k, ov) in odds.book) {
            val (pre, under) = OVER.firstOrNull { (p, _) -> k.startsWith(p) && k.length > p.length && k[p.length].isDigit() } ?: continue
            val line = k.substring(pre.length).toDoubleOrNull() ?: continue
            // yalnızca simülasyonun hesapladığı çizgiler: yoksa seçilen altının kartı çıkmaz, maçın geçerli altını da kaybolurdu
            val lines = when (pre) {
                "O" -> Simulator.GOAL_LINES
                "HO", "AO" -> Simulator.TEAM_LINES
                "CO" -> Simulator.CORNER_LINES
                else -> Simulator.CARD_LINES
            }
            if (line !in lines) continue
            val market = MarketFit.twoWay(ov, odds.book[under + k.substring(pre.length)]) ?: continue
            val mine = when (pre) {
                "O" -> model.over(line)
                "HO" -> model.side(line, home = true)
                "AO" -> model.side(line, home = false)
                "CO" -> corners?.over(line)
                else -> cards?.over(line)
            } ?: continue
            if (mine.isFinite()) check(out, k, market, mine, price)
        }
        // maç başına en fazla bir altın tahmin: piyasanın en olası gördüğü
        return out.maxByOrNull { it.value }?.let { setOf(it.key) } ?: emptySet()
    }

    private fun check(out: MutableMap<String, Double>, key: String, market: Double, model: Double, price: (String) -> Double?) {
        val o = price(key) ?: return
        if (o >= MarketBook.MIN_ODDS && market >= MIN_MARKET && model >= market) out[key] = market
    }
}

/**
 * Önerilere (altın, ideal, sürpriz, joker) giren pazarlar (kullanıcı kararı 12 Aralık 2026): yalnızca Türkiye'deki yasal
 * bahiste (İddaa) her maçta açılan gol pazarları: maç sonucu, toplam gol, takım golleri, karşılıklı gol ve bunların
 * kombineleri. Korner ve kart pazarları İddaa'da her maçta açılmıyor; hangi maçta açıldığını bildiren resmi bir kaynak
 * yok (API-Football'daki 33 bahis şirketinin hiçbiri Türk değil), bu yüzden öneri olmazlar. Korner / kart olasılıkları
 * motorda kalır (piyasa harmanı, backtest); [COUNTS] true yapılırsa öneriler yeniden açılır.
 */
object Iddaa {
    const val COUNTS = false
}

/**
 * Sürpriz tahmin ve joker: piyasa oranı en az [MIN_ODDS] olan seçenekler (kombine, takım golleri; korner / kart yalnızca [Iddaa.COUNTS] açıkken)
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
        /** record.json: {"since":"2026-12-01","gold":{"n":57,"hit":38},"surprise":{...},"joker":{...}} */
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
 * Sayaç (data/bulletin/record.json) henüz gelmediyse kartlardaki isabet: motor kuşağı 2026-12-11 ([Engine.GENERATION]) ile
 * 1 Aralık 2026 - 10 Aralık 2026 arası biten maçlar yeniden tahmin edildiğindeki ilk sayım: altın 56 tahminde %73,
 * sürpriz 224'te %38, joker 226'da %29, ideal 233'te %69.
 */
object TrackRecord {
    const val GOLD = 0.73
    const val SURPRISE = 0.38
    const val JOKER = 0.29
    const val IDEAL = 0.69
}
