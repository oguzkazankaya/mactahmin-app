package com.mactahmin.app.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/**
 * attack: 1.0 lig ortalaması, büyük = daha golcü.
 * defence: 1.0 lig ortalaması, küçük = daha az gol yiyor.
 * weight: modelin bu takım için kullandığı (zamana göre ağırlıklı) maç sayısı.
 */
data class TeamRating(val attack: Double, val defence: Double, val weight: Double)

/**
 * Lig bazlı Poisson modeli (Maher / Dixon-Coles tarzı).
 * Ev sahibi beklenen gol = evOrtalaması * hücum(ev) * savunma(deplasman)
 * Yakın tarihli maçlar daha ağırlıklıdır; xG verisi varsa gollerle karıştırılır.
 */
class LeagueModel(
    val comp: Competition,
    val homeBase: Double,
    val awayBase: Double,
    val ratings: Map<String, TeamRating>,
    private val newcomer: TeamRating,
) {
    fun rating(team: String): TeamRating = ratings[team] ?: newcomer

    fun lambdas(home: String, away: String): Pair<Double, Double> {
        val h = rating(home)
        val a = rating(away)
        return homeBase * h.attack * a.defence to awayBase * a.attack * h.defence
    }

    fun predict(home: String, away: String): Prediction {
        val (lh, la) = lambdas(home, away)
        return Prediction.of(lh, la)
    }

    companion object {
        /** Bu kadar gün önceki maç yarı ağırlıkta sayılır. */
        const val HALF_LIFE_DAYS = 240.0
        /** Her takıma eklenen "ortalama maç" sayısı (az veriyle aşırı uç değerleri önler). */
        const val PRIOR_MATCHES = 4.0
        /** xG varken gol yerine kullanılan karışım: değer = xG_PAY*xG + (1-xG_PAY)*gol */
        const val XG_SHARE = 0.5
        const val NEWCOMER_ATTACK = 0.82
        const val NEWCOMER_DEFENCE = 1.18

        fun fit(
            comp: Competition,
            matches: List<Match>,
            today: LocalDate,
            currentSeason: String,
            previousSeason: String,
            halfLifeDays: Double = HALF_LIFE_DAYS,
        ): LeagueModel {
            val played = matches.filter { it.played && !it.date.isAfter(today) }
            val newcomer = TeamRating(NEWCOMER_ATTACK, NEWCOMER_DEFENCE, 0.0)
            if (played.isEmpty()) return LeagueModel(comp, 1.45, 1.15, emptyMap(), newcomer)

            val teams = played.flatMap { listOf(it.home, it.away) }.distinct()
            val idx = HashMap<String, Int>().apply { teams.forEachIndexed { i, t -> put(t, i) } }
            val n = teams.size
            val cur = matches.filter { it.season == currentSeason }.flatMap { listOf(it.home, it.away) }.toSet()
            val prev = matches.filter { it.season == previousSeason }.flatMap { listOf(it.home, it.away) }.toSet()
            val isNew = BooleanArray(n) { teams[it] in cur && prev.isNotEmpty() && teams[it] !in prev }
            val priorA = DoubleArray(n) { if (isNew[it]) NEWCOMER_ATTACK else 1.0 }
            val priorD = DoubleArray(n) { if (isNew[it]) NEWCOMER_DEFENCE else 1.0 }

            val k = played.size
            val hi = IntArray(k); val ai = IntArray(k)
            val w = DoubleArray(k); val gh = DoubleArray(k); val ga = DoubleArray(k)
            played.forEachIndexed { j, m ->
                hi[j] = idx.getValue(m.home)
                ai[j] = idx.getValue(m.away)
                val days = ChronoUnit.DAYS.between(m.date, today).coerceAtLeast(0).toDouble()
                w[j] = 0.5.pow(days / halfLifeDays)
                gh[j] = goalValue(m.homeGoals!!, m.homeXg)
                ga[j] = goalValue(m.awayGoals!!, m.awayXg)
            }

            val att = DoubleArray(n) { 1.0 }
            val def = DoubleArray(n) { 1.0 }
            var sw = 0.0; var sh = 0.0; var sa = 0.0
            for (j in 0 until k) { sw += w[j]; sh += w[j] * gh[j]; sa += w[j] * ga[j] }
            var hBase = sh / sw
            var aBase = sa / sw
            val normTeams = (0 until n).filter { teams[it] in cur }.ifEmpty { (0 until n).toList() }

            repeat(60) {
                val e = (hBase + aBase) / 2 * PRIOR_MATCHES
                // hücum
                val num = DoubleArray(n); val den = DoubleArray(n)
                for (j in 0 until k) {
                    num[hi[j]] += w[j] * gh[j]; den[hi[j]] += w[j] * hBase * def[ai[j]]
                    num[ai[j]] += w[j] * ga[j]; den[ai[j]] += w[j] * aBase * def[hi[j]]
                }
                for (i in 0 until n) att[i] = (num[i] + e * priorA[i]) / (den[i] + e)
                // savunma
                val num2 = DoubleArray(n); val den2 = DoubleArray(n)
                for (j in 0 until k) {
                    num2[ai[j]] += w[j] * gh[j]; den2[ai[j]] += w[j] * hBase * att[hi[j]]
                    num2[hi[j]] += w[j] * ga[j]; den2[hi[j]] += w[j] * aBase * att[ai[j]]
                }
                for (i in 0 until n) def[i] = (num2[i] + e * priorD[i]) / (den2[i] + e)
                // ortalama takım = 1.0 olacak şekilde ölçekle
                val ga0 = exp(normTeams.sumOf { ln(att[it]) } / normTeams.size)
                val gd0 = exp(normTeams.sumOf { ln(def[it]) } / normTeams.size)
                for (i in 0 until n) { att[i] /= ga0; def[i] /= gd0 }
                // taban gol ortalamaları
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
            // Henüz hiç maçı olmayan yeni takımlar için ölçeklenmiş varsayılan
            val ga0 = exp(normTeams.sumOf { ln(att[it]) } / normTeams.size)
            val gd0 = exp(normTeams.sumOf { ln(def[it]) } / normTeams.size)
            return LeagueModel(
                comp, hBase, aBase, ratings,
                TeamRating(NEWCOMER_ATTACK / ga0, NEWCOMER_DEFENCE / gd0, 0.0),
            )
        }

        private fun goalValue(goals: Int, xg: Double?): Double =
            if (xg != null && xg >= 0) XG_SHARE * xg + (1 - XG_SHARE) * goals else goals.toDouble()
    }
}
