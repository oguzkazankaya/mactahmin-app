package com.mactahmin.app.core

import java.time.LocalDate

/**
 * attack: 1.0 lig ortalaması, büyük = daha golcü.
 * defence: 1.0 lig ortalaması, küçük = daha az gol yiyor.
 * weight: modelin bu takım için kullandığı (zamana göre ağırlıklı) maç sayısı.
 */
data class TeamRating(val attack: Double, val defence: Double, val weight: Double)

/**
 * Lig bazlı Poisson gol modeli (Maher / Dixon-Coles tarzı).
 * Ev sahibi beklenen gol = evOrtalaması * hücum(ev) * savunma(deplasman)
 * Yakın tarihli maçlar daha ağırlıklıdır; xG verisi varsa gollerle karıştırılır.
 */
class LeagueModel(
    val comp: Competition,
    val homeBase: Double,
    val awayBase: Double,
    val ratings: Map<String, TeamRating>,
    private val newcomer: TeamRating,
    /** Bu sezon üst ligden düşen takımlar: henüz maçı yoksa yeni çıkan değil, güçlü düşen takım önseliyle */
    private val relegated: Set<String> = emptySet(),
) {
    // yeni çıkan önseli ile aynı ölçek (lig ortalamasına göre normalleştirilmiş)
    private val relegatedPrior = TeamRating(
        RELEGATED_ATTACK * newcomer.attack / NEWCOMER_ATTACK, RELEGATED_DEFENCE * newcomer.defence / NEWCOMER_DEFENCE, 0.0,
    )

    fun rating(team: String): TeamRating = ratings[team] ?: if (team in relegated) relegatedPrior else newcomer

    /** [neutral]: tarafsız sahada (ör. final) ev sahibi avantajı yok, iki taraf da ortalama tabanla. */
    fun lambdas(home: String, away: String, neutral: Boolean = false): Pair<Double, Double> {
        val h = rating(home)
        val a = rating(away)
        val hb = if (neutral) (homeBase + awayBase) / 2 else homeBase
        val ab = if (neutral) (homeBase + awayBase) / 2 else awayBase
        return hb * h.attack * a.defence to ab * a.attack * h.defence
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
        /** İkinci ligde, üst ligden düşüp gelen takımın ön kabulü (ligin ortalamasından güçlü) */
        const val RELEGATED_ATTACK = 1.15
        const val RELEGATED_DEFENCE = 0.88

        /** [today] dahil o güne kadar oynanmış maçlarla modeli kurar. */
        fun fit(
            comp: Competition,
            matches: List<Match>,
            today: LocalDate,
            currentSeason: String,
            previousSeason: String,
            halfLifeDays: Double = HALF_LIFE_DAYS,
            /** Bu sezon üst ligden düşüp gelen takımlar (ikinci liglerde) */
            relegated: Set<String> = emptySet(),
            /** Bu sezonun takımları (fikstürden; sezon başında henüz maçı olmayanlar da) */
            members: Set<String> = emptySet(),
        ): LeagueModel {
            val played = matches.filter { it.played && !it.date.isAfter(today) }
            val cur = matches.filter { it.season == currentSeason }.flatMap { listOf(it.home, it.away) }.toSet() + members
            val prev = matches.filter { it.season == previousSeason }.flatMap { listOf(it.home, it.away) }.toSet()
            fun isNew(t: String) = t in cur && prev.isNotEmpty() && t !in prev
            val res = StrengthFit.fit(
                obs = played.map {
                    Obs(it.home, it.away, it.date, goalValue(it.homeGoals!!, it.homeXg), goalValue(it.awayGoals!!, it.awayXg))
                },
                today = today,
                halfLifeDays = halfLifeDays,
                priorMatches = PRIOR_MATCHES,
                priorAttack = { if (!isNew(it)) 1.0 else if (it in relegated) RELEGATED_ATTACK else NEWCOMER_ATTACK },
                priorDefence = { if (!isNew(it)) 1.0 else if (it in relegated) RELEGATED_DEFENCE else NEWCOMER_DEFENCE },
                normTeams = cur,
                newcomerAttack = NEWCOMER_ATTACK,
                newcomerDefence = NEWCOMER_DEFENCE,
            ) ?: return LeagueModel(comp, 1.45, 1.15, emptyMap(), TeamRating(NEWCOMER_ATTACK, NEWCOMER_DEFENCE, 0.0), relegated)
            return LeagueModel(comp, res.homeBase, res.awayBase, res.ratings, res.newcomer, relegated)
        }

        private fun goalValue(goals: Int, xg: Double?): Double =
            if (xg != null && xg >= 0) XG_SHARE * xg + (1 - XG_SHARE) * goals else goals.toDouble()
    }
}
