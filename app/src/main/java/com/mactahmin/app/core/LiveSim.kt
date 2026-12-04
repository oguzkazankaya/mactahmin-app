package com.mactahmin.app.core

import kotlin.math.pow

/**
 * Devam eden maç için canlı öneriler: kalan süre modelimiz (Elo + istatistik) ile kilitli maç öncesi tahminin
 * harmanıyla simüle edilir ([PREMATCH_WEIGHT]),
 * mevcut skorun / kornerin / kartın üstüne eklenir. Kırmızı kartlar ve isabetli şut dengesi kalan
 * süredeki gol beklentisini ayarlar. Her canlı skor yenilemesinde yeniden hesaplanır.
 */
object LiveSim {
    /** Ortalama maç süresi (uzatmalar dahil), dakika */
    private const val MATCH_MINUTES = 95.0
    private val MINUTE = Regex("""(\d+)'?(?:\s*\+\s*(\d+))?""")

    /** "67'" -> 67, "45'+2'" -> 47, "İY" -> 45, "MS" -> 95 */
    fun minuteOf(clock: String): Double? {
        val c = clock.trim()
        if (c == "İY") return 45.0
        if (c == "MS") return MATCH_MINUTES
        val m = MINUTE.find(c) ?: return null
        val base = m.groupValues[1].toDoubleOrNull() ?: return null
        val add = m.groupValues.getOrNull(2)?.toDoubleOrNull() ?: 0.0
        return base + add
    }

    private fun statPair(live: LiveScore, label: String): Pair<Double, Double>? =
        live.stats.firstOrNull { it.first == label }?.let { (_, h, a) ->
            val hv = h.replace(',', '.').toDoubleOrNull() ?: return null
            val av = a.replace(',', '.').toDoubleOrNull() ?: return null
            hv to av
        }

    /**
     * Kilitli maç öncesi tahminin (piyasa harmanlı son tahmin) canlı başlangıç beklentisindeki payı: kalan sürenin
     * gol / korner / kart beklentisi model ile maç öncesi tahminin geometrik harmanıdır. Maçın gidişatı (skor, kırmızı
     * kart, isabetli şut) bunun üstüne eklenir.
     * Ölçüm (2026'dan beri 3.661 maç, başlama ve devre arası durumundan maç sonu): pay arttıkça maç sonucu ve
     * 2,5 gol isabeti düzenli iyileşiyor (devre arasında 1X2 log-loss 0,832 -> 0,824); 0,75 modelin kendi
     * katkısını korurken kazancın çoğunu alıyor.
     */
    const val PREMATCH_WEIGHT = 0.75

    private fun mix(model: Double, pre: Double?, w: Double): Double =
        if (pre == null || !(pre > 0) || !pre.isFinite() || !(model > 0)) model else model.pow(1 - w) * pre.pow(w)

    private fun mixCount(model: CountPrediction?, pre: CountPrediction?, w: Double): CountPrediction? = when {
        model == null -> pre
        pre == null -> model
        else -> CountPrediction(mix(model.home, pre.home, w), mix(model.away, pre.away, w), model.dispersion)
    }

    fun run(a: Analysis, live: LiveScore, prematchWeight: Double = PREMATCH_WEIGHT): SimResult? {
        if (live.state != "in") return null
        // tahmin için yeterli veri olmayan maç (kupada alt lig takımı): canlı öneri de yok
        if (a.limited) return null
        val hs = live.home ?: return null
        val aws = live.away ?: return null
        val minute = minuteOf(live.clock) ?: return null
        val remain = ((MATCH_MINUTES - minute).coerceAtLeast(2.0)) / MATCH_MINUTES

        // başlangıç: modelimiz + kilitli maç öncesi tahmin (son oranlar ve ilk 11 dahil)
        val w = prematchWeight.coerceIn(0.0, 1.0)
        var lh = mix(a.model.lambdaHome, a.prediction.lambdaHome, w) * remain
        var la = mix(a.model.lambdaAway, a.prediction.lambdaAway, w) * remain
        // kırmızı kartlar
        val redH = live.events.count { it.home && it.kind == EventKind.RED }
        val redA = live.events.count { !it.home && it.kind == EventKind.RED }
        lh *= 0.72.pow(redH) * 1.25.pow(redA)
        la *= 0.72.pow(redA) * 1.25.pow(redH)
        // maçın gidişatı: isabetli şut dengesi (15. dakikadan sonra, sınırlı etki)
        if (minute >= 15) {
            statPair(live, "İsabetli şut")?.let { (h, aw) ->
                val f = ((h + 1.5) / (aw + 1.5)).pow(0.2).coerceIn(0.8, 1.25)
                lh *= f
                la /= f
            }
        }
        val goals = Prediction.of(lh.coerceAtLeast(0.01), la.coerceAtLeast(0.01))

        // korner: mevcut korner biliniyorsa kalan süre eklenir
        val cornersNow = statPair(live, "Korner")?.let { it.first.toInt() to it.second.toInt() }
        val baseCorners = mixCount(a.model.corners, a.corners, w)
        val baseCards = mixCount(a.model.cards, a.cards, w)
        val corners = if (cornersNow != null) baseCorners?.let { CountPrediction(it.home * remain, it.away * remain, it.dispersion) } else null
        // kart: olaylardan (sarı + kırmızı)
        val cardsNow = cardCount(live.events, true) to cardCount(live.events, false)
        val cards = baseCards?.let { CountPrediction(it.home * remain, it.away * remain, it.dispersion) }

        return Simulator.run(
            prediction = goals,
            corners = corners,
            cards = cards,
            homeName = a.home,
            awayName = a.away,
            match = null,
            seed = (a.key + live.clock + hs + aws).hashCode().toLong(),
            goalBase = hs to aws,
            cornerBase = cornersNow ?: (0 to 0),
            cardBase = cardsNow,
        )
    }

    /** Biten maçta (veri henüz güncellenmemişken) maç öncesi önerileri canlı sonuca göre değerlendirir. */
    fun judge(recs: List<Rec>, live: LiveScore): List<Rec> {
        if (live.state != "post") return recs
        // tahminler 90 dakikaya göredir: uzatmaya giden maçta skor ve kartlar 90. dakikaya kadarki olaylardan sayılır
        // (uzatma golleri 90'dan büyük saatle gelir; 90+ eklemeleri 90' değerinde kalır)
        val et = live.extraTime
        val ev = if (et) live.events.filter { it.seconds <= 5400 } else live.events
        val isGoal = { e: MatchEvent -> e.kind == EventKind.GOAL || e.kind == EventKind.PENALTY || e.kind == EventKind.OWN_GOAL }
        val goals = when {
            et -> if (live.events.isEmpty() && (live.home ?: 0) + (live.away ?: 0) > 0) null
                  else ev.count { it.home && isGoal(it) } to ev.count { !it.home && isGoal(it) }
            live.home != null && live.away != null -> live.home to live.away
            else -> null
        }
        // korner istatistiği uzatmaları da kapsar: uzatmalı maçta değerlendirilmez
        val corners = if (et) null else statPair(live, "Korner")?.let { it.first.toInt() to it.second.toInt() }
        // olay listesi boşsa kart verisi yok demektir (0-0 sayılmaz)
        val cards = if (live.events.isNotEmpty()) {
            cardCount(ev, true) to cardCount(ev, false)
        } else null
        return recs.map { r -> r.copy(hit = r.hit ?: r.evaluate(goals, corners, cards)) }
    }
}
