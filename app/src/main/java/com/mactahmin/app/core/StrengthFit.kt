package com.mactahmin.app.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/** Bir maçın ev ve deplasman tarafı için sayılan değer (gol, korner, kart ...). */
class Obs(val home: String, val away: String, val date: LocalDate, val vh: Double, val va: Double)

class StrengthResult(
    val homeBase: Double,
    val awayBase: Double,
    val ratings: Map<String, TeamRating>,
    /** Hiç verisi olmayan yeni takım için ölçeklenmiş varsayılan */
    val newcomer: TeamRating,
    /** Ağırlıklı gözlemler ve tahmin edilen ortalamalar (dağılım tahmini için) */
    val fitted: List<Triple<Double, Double, Double>>,
)

/**
 * Çarpımsal güç modeli: ev değeri = evTabanı * hücum(ev) * savunma(deplasman),
 * deplasman değeri = depTabanı * hücum(dep) * savunma(ev).
 * Yakın tarihli maçlar daha ağırlıklıdır; her takıma [priorMatches] kadar "ortalama maç" eklenir.
 */
object StrengthFit {
    fun fit(
        obs: List<Obs>,
        today: LocalDate,
        halfLifeDays: Double,
        priorMatches: Double,
        /** Bu takımlar için ön kabul (ör. ligi yeni çıkan takım: daha zayıf hücum) */
        priorAttack: (String) -> Double = { 1.0 },
        priorDefence: (String) -> Double = { 1.0 },
        /** Ortalaması 1.0'a ölçeklenecek takımlar (boşsa hepsi) */
        normTeams: Set<String> = emptySet(),
        newcomerAttack: Double = 1.0,
        newcomerDefence: Double = 1.0,
        iterations: Int = 60,
    ): StrengthResult? {
        if (obs.isEmpty()) return null
        val teams = obs.flatMap { listOf(it.home, it.away) }.distinct()
        val idx = HashMap<String, Int>().apply { teams.forEachIndexed { i, t -> put(t, i) } }
        val n = teams.size
        val priorA = DoubleArray(n) { priorAttack(teams[it]) }
        val priorD = DoubleArray(n) { priorDefence(teams[it]) }

        val k = obs.size
        val hi = IntArray(k); val ai = IntArray(k)
        val w = DoubleArray(k); val gh = DoubleArray(k); val ga = DoubleArray(k)
        obs.forEachIndexed { j, o ->
            hi[j] = idx.getValue(o.home)
            ai[j] = idx.getValue(o.away)
            val days = ChronoUnit.DAYS.between(o.date, today).coerceAtLeast(0).toDouble()
            w[j] = 0.5.pow(days / halfLifeDays)
            gh[j] = o.vh
            ga[j] = o.va
        }

        val att = DoubleArray(n) { 1.0 }
        val def = DoubleArray(n) { 1.0 }
        var sw = 0.0; var sh = 0.0; var sa = 0.0
        for (j in 0 until k) { sw += w[j]; sh += w[j] * gh[j]; sa += w[j] * ga[j] }
        if (sh <= 0 || sa <= 0) return null
        var hBase = sh / sw
        var aBase = sa / sw
        val norm = (0 until n).filter { teams[it] in normTeams }.ifEmpty { (0 until n).toList() }

        repeat(iterations) {
            val e = (hBase + aBase) / 2 * priorMatches
            val num = DoubleArray(n); val den = DoubleArray(n)
            for (j in 0 until k) {
                num[hi[j]] += w[j] * gh[j]; den[hi[j]] += w[j] * hBase * def[ai[j]]
                num[ai[j]] += w[j] * ga[j]; den[ai[j]] += w[j] * aBase * def[hi[j]]
            }
            for (i in 0 until n) att[i] = (num[i] + e * priorA[i]) / (den[i] + e)
            val num2 = DoubleArray(n); val den2 = DoubleArray(n)
            for (j in 0 until k) {
                num2[ai[j]] += w[j] * gh[j]; den2[ai[j]] += w[j] * hBase * att[hi[j]]
                num2[hi[j]] += w[j] * ga[j]; den2[hi[j]] += w[j] * aBase * att[ai[j]]
            }
            for (i in 0 until n) def[i] = (num2[i] + e * priorD[i]) / (den2[i] + e)
            val ga0 = exp(norm.sumOf { ln(att[it]) } / norm.size)
            val gd0 = exp(norm.sumOf { ln(def[it]) } / norm.size)
            for (i in 0 until n) { att[i] /= ga0; def[i] /= gd0 }
            var eh = 0.0; var ea = 0.0
            for (j in 0 until k) {
                eh += w[j] * att[hi[j]] * def[ai[j]]
                ea += w[j] * att[ai[j]] * def[hi[j]]
            }
            hBase = sh / eh
            aBase = sa / ea
        }

        val tw = DoubleArray(n)
        for (j in 0 until k) { tw[hi[j]] += w[j]; tw[ai[j]] += w[j] }
        val ratings = HashMap<String, TeamRating>()
        for (i in 0 until n) ratings[teams[i]] = TeamRating(att[i], def[i], tw[i])
        val ga0 = exp(norm.sumOf { ln(att[it]) } / norm.size)
        val gd0 = exp(norm.sumOf { ln(def[it]) } / norm.size)
        val fitted = ArrayList<Triple<Double, Double, Double>>(2 * k)
        for (j in 0 until k) {
            fitted += Triple(w[j], gh[j], hBase * att[hi[j]] * def[ai[j]])
            fitted += Triple(w[j], ga[j], aBase * att[ai[j]] * def[hi[j]])
        }
        return StrengthResult(
            hBase, aBase, ratings,
            TeamRating(newcomerAttack / ga0, newcomerDefence / gd0, 0.0),
            fitted,
        )
    }
}
