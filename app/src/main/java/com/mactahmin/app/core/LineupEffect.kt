package com.mactahmin.app.core

import kotlin.math.exp

/**
 * Açıklanan ilk 11'in tahmine etkisi.
 *
 * "Kadro gücü" (xi): sahaya çıkan 11 oyuncunun, takımın son [RECENT] maçında (bütün turnuvalar) oynadığı dakikaların
 * payı; takımın en çok oynayan 11 oyuncusunun payına bölünür. 1 = takımın alışılmış ilk 11'i; rotasyon / eksik oyuncu
 * oldukça düşer (ortalama maçta ~0,86).
 *
 * Gol beklentisi çarpanı: exp(OWN · (kendi xi − TYPICAL) + OPP · (rakip xi − TYPICAL)).
 * Katsayılar 2024-25 üst lig maçlarında (maç öncesi tahminin gol beklentisi üstüne, Poisson) uyduruldu; 2025-26 ve
 * 2026-27'de denendi: log-loss 1,0205 -> 1,0196, RPS 0,2104 -> 0,2101 (tools/check, lineup araştırması).
 * Bir önceki maçın kadrosuyla tahmin etmek iyileştirmedi: etki yalnızca kadrolar açıklanınca uygulanır.
 */
object LineupEffect {
    const val RECENT = 8
    const val TYPICAL = 0.863
    const val OWN = 0.22
    const val OPP = -0.30
    private const val CAP = 0.2

    /**
     * [starters]: ilk 11'in oyuncu kimlikleri; [recent]: takımın bu maçtan önceki maçlarında oyuncu -> dakika
     * (eskiden yeniye). Veri yetersizse null.
     */
    fun xi(starters: Collection<String>, recent: List<Map<String, Int>>): Double? {
        val prev = recent.takeLast(RECENT)
        if (prev.size < 3 || starters.size < 10) return null
        val mins = HashMap<String, Int>()
        for (g in prev) for ((p, m) in g) mins[p] = (mins[p] ?: 0) + m
        val tot = 90.0 * prev.size
        val base = mins.values.sortedDescending().take(11).sum() / tot
        if (base <= 0.0) return null
        val v = starters.sumOf { mins[it] ?: 0 } / tot / base
        return if (v.isFinite()) v.coerceIn(0.0, 1.2) else null
    }

    /** (ev sahibi, deplasman) gol beklentisi çarpanları */
    fun factors(xiHome: Double, xiAway: Double): Pair<Double, Double> {
        fun f(own: Double, opp: Double) = exp((OWN * (own - TYPICAL) + OPP * (opp - TYPICAL)).coerceIn(-CAP, CAP))
        return f(xiHome, xiAway) to f(xiAway, xiHome)
    }
}
