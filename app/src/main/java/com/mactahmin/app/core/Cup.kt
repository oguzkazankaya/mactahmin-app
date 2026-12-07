package com.mactahmin.app.core

import java.time.temporal.IsoFields
import java.util.Random
import kotlin.math.exp

/** Lig aşaması tablosundaki bir takım + kalan maçların simülasyonu. */
data class CupTableRow(
    val rank: Int,
    val team: String,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val points: Int,
    /** Simülasyona göre ilk 8 (doğrudan Son 16) olasılığı; kalan maç yoksa null. */
    val probTop8: Double?,
    /** Simülasyona göre ilk 24 (en az play-off) olasılığı. */
    val probTop24: Double?,
) {
    val goalDiff get() = goalsFor - goalsAgainst
}

/** İki ayaklı (ya da tek maçlık final) eleme eşleşmesi. */
class Tie(
    val stage: String,
    /** İlk maçın ev sahibi */
    val teamA: String,
    val teamB: String,
    /** Tarihe göre sıralı maçlar */
    val legs: List<Match>,
    /** Tur atlayan takım (belliyse) */
    val winner: String?,
    /** teamA'nın tur atlama olasılığı (tur bitmediyse) */
    val probA: Double?,
) {
    val goalsA: Int = legs.filter { it.played }.sumOf { if (it.home == teamA) it.homeGoals!! else it.awayGoals!! }
    val goalsB: Int = legs.filter { it.played }.sumOf { if (it.home == teamB) it.homeGoals!! else it.awayGoals!! }
    val anyPlayed: Boolean get() = legs.any { it.played }
}

/**
 * Avrupa kupaları görünümü: resmi lig aşaması tablosu, kalan maçlar, eleme turu eşleşmeleri
 * ve Avrupa Elo'suna dayalı simülasyonlar.
 */
class CupView(
    private val comp: Competition,
    /** Bu sezonun bu kupadaki bütün maçları */
    private val matches: List<Match>,
    private val officialTable: List<EuroTableRow>,
    /** Milli turnuvanın resmi grup tabloları (grup kodu -> sıralı satırlar); yoksa maçlardan hesaplanır */
    private val officialGroups: Map<String, List<EuroTableRow>> = emptyMap(),
    private val elo: EloRatings,
    private val baseGoals: Double,
    /** Eşleşme için tur atlama olasılığı verilebilir mi (yerel kupada lig verisi olmayan takım: verilmez) */
    private val predictable: (String, String) -> Boolean = { _, _ -> true },
) {
    private val leaguePhase = matches.filter { it.cup?.stage == Stages.LEAGUE_PHASE }

    /** Lig aşaması hafta numaraları (her hafta = farklı takvim haftası). */
    private val matchdayOfWeek: Map<Int, Int> = leaguePhase
        .map { weekKey(it) }.distinct().sorted()
        .withIndex().associate { it.value to it.index + 1 }

    private fun weekKey(m: Match): Int =
        m.date.get(IsoFields.WEEK_BASED_YEAR) * 100 + m.date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)

    fun matchday(m: Match): Int? =
        if (m.cup?.stage == Stages.LEAGUE_PHASE) matchdayOfWeek[weekKey(m)] else null

    /** Maçın tur etiketi: "Lig Aşaması · 6. hafta", "Son 16 · Rövanş" ... */
    fun stageLabel(m: Match): String? {
        val c = m.cup ?: return comp.title
        // hazırlık maçının turu yok (yarışma adı zaten "Hazırlık Maçları")
        if (c.stage == Stages.FRIENDLY) return null
        val base = Stages.label(c.stage)
        matchday(m)?.let { return "$base · $it. hafta" }
        return when (c.leg) {
            1 -> "$base · İlk maç"
            2 -> "$base · Rövanş"
            else -> base
        }
    }

    // ------------------------------------------------------------ lig aşaması tablosu

    private class Acc(val team: String) {
        var p = 0; var w = 0; var d = 0; var l = 0; var gf = 0; var ga = 0
        val pts get() = 3 * w + d
    }

    private fun computedTable(): List<Acc> {
        val acc = LinkedHashMap<String, Acc>()
        for (m in leaguePhase) {
            val h = acc.getOrPut(m.home) { Acc(m.home) }
            val a = acc.getOrPut(m.away) { Acc(m.away) }
            if (!m.played) continue
            add(h, a, m.homeGoals!!, m.awayGoals!!)
        }
        return acc.values.toList()
    }

    private fun add(h: Acc, a: Acc, hg: Int, ag: Int) {
        h.p++; a.p++
        h.gf += hg; h.ga += ag; a.gf += ag; a.ga += hg
        when {
            hg > ag -> { h.w++; a.l++ }
            hg < ag -> { a.w++; h.l++ }
            else -> { h.d++; a.d++ }
        }
    }

    val table: List<CupTableRow> by lazy {
        val sim = simulateLeaguePhase()
        if (officialTable.isNotEmpty()) {
            officialTable.map {
                CupTableRow(
                    it.rank, it.team, it.played, it.won, it.drawn, it.lost, it.goalsFor, it.goalsAgainst, it.points,
                    sim?.get(it.team)?.get(0), sim?.get(it.team)?.get(1),
                )
            }
        } else {
            computedTable()
                .sortedWith(compareByDescending<Acc> { it.pts }.thenByDescending { it.gf - it.ga }.thenByDescending { it.gf })
                .mapIndexed { i, a ->
                    CupTableRow(
                        i + 1, a.team, a.p, a.w, a.d, a.l, a.gf, a.ga, a.pts,
                        sim?.get(a.team)?.get(0), sim?.get(a.team)?.get(1),
                    )
                }
        }
    }

    private fun lambdas(m: Match): Pair<Double, Double> = elo.lambdas(m.home, m.away, baseGoals, m.neutral)

    /** Kalan lig aşaması maçlarını [n] kez oynatır; takım -> [ilk 8 olasılığı, ilk 24 olasılığı]. */
    private fun simulateLeaguePhase(n: Int = 4000): Map<String, DoubleArray>? {
        val rest = leaguePhase.filter { !it.played }
        if (rest.isEmpty()) return null
        val base = computedTable()
        val teams = base.map { it.team }
        if (teams.size < 24) return null
        val idx = teams.withIndex().associate { it.value to it.index }
        val rnd = Random(42)
        // maç başına sabitler (her turda yeniden hesaplanmaz): takım sırası ve exp(-λ)
        val hIdx = IntArray(rest.size) { idx[rest[it].home] ?: -1 }
        val aIdx = IntArray(rest.size) { idx[rest[it].away] ?: -1 }
        val expH = DoubleArray(rest.size); val expA = DoubleArray(rest.size)
        for ((j, m) in rest.withIndex()) {
            if (hIdx[j] < 0 || aIdx[j] < 0) continue
            val l = lambdas(m)
            expH[j] = exp(-l.first); expA[j] = exp(-l.second)
        }
        val top8 = IntArray(teams.size)
        val top24 = IntArray(teams.size)
        val pts = IntArray(teams.size); val gd = IntArray(teams.size); val gf = IntArray(teams.size); val w = IntArray(teams.size)
        val tie = DoubleArray(teams.size)
        val order = Array(teams.size) { it }
        // puan, averaj, atılan gol, galibiyet (büyükten küçüğe), sonra kura
        val cmp = Comparator<Int> { x, y ->
            var c = Integer.compare(pts[y], pts[x])
            if (c == 0) c = Integer.compare(gd[y], gd[x])
            if (c == 0) c = Integer.compare(gf[y], gf[x])
            if (c == 0) c = Integer.compare(w[y], w[x])
            if (c == 0) c = tie[x].compareTo(tie[y])
            c
        }
        repeat(n) {
            for (i in teams.indices) {
                val b = base[i]
                pts[i] = b.pts; gd[i] = b.gf - b.ga; gf[i] = b.gf; w[i] = b.w; tie[i] = rnd.nextDouble()
            }
            for (j in rest.indices) {
                val h = hIdx[j]; val a = aIdx[j]
                if (h < 0 || a < 0) continue
                val hg = poissonExp(rnd, expH[j])
                val ag = poissonExp(rnd, expA[j])
                gd[h] += hg - ag; gd[a] += ag - hg; gf[h] += hg; gf[a] += ag
                when {
                    hg > ag -> { pts[h] += 3; w[h]++ }
                    hg < ag -> { pts[a] += 3; w[a]++ }
                    else -> { pts[h]++; pts[a]++ }
                }
            }
            for (i in order.indices) order[i] = i
            java.util.Arrays.sort(order, cmp)
            for ((rank, t) in order.withIndex()) {
                if (rank < 8) top8[t]++
                if (rank < 24) top24[t]++
            }
        }
        return teams.indices.associate { teams[it] to doubleArrayOf(top8[it].toDouble() / n, top24[it].toDouble() / n) }
    }

    // ------------------------------------------------------------ grup aşaması (ör. Türkiye Kupası)

    /** Grup adı ("A Grubu") -> puan tablosu (oynanmış maçlardan; puan, averaj, atılan gol) */
    val groups: List<Pair<String, List<CupTableRow>>> by lazy {
        matches.filter { Stages.isGroup(it.cup?.stage.orEmpty()) }
            .groupBy { it.cup!!.stage }
            .toSortedMap()
            .map { (stage, ms) ->
                // resmi tablo (ikili averaj gibi kurallar yarışmadan yarışmaya değişir; sıra ve puanlar API'nin)
                officialGroups[stage]?.takeIf { it.isNotEmpty() }?.let { rows ->
                    return@map Stages.label(stage) to rows.map {
                        CupTableRow(it.rank, it.team, it.played, it.won, it.drawn, it.lost, it.goalsFor, it.goalsAgainst, it.points, null, null)
                    }
                }
                val acc = LinkedHashMap<String, Acc>()
                for (m in ms.sortedBy { it.kickoff }) {
                    val h = acc.getOrPut(m.home) { Acc(m.home) }
                    val a = acc.getOrPut(m.away) { Acc(m.away) }
                    if (m.played) add(h, a, m.homeGoals!!, m.awayGoals!!)
                }
                Stages.label(stage) to acc.values
                    .sortedWith(compareByDescending<Acc> { it.pts }.thenByDescending { it.gf - it.ga }.thenByDescending { it.gf }.thenBy { it.team })
                    .mapIndexed { i, x -> CupTableRow(i + 1, x.team, x.p, x.w, x.d, x.l, x.gf, x.ga, x.pts, null, null) }
            }
    }

    // ------------------------------------------------------------ eleme turları

    val ties: List<Tie> by lazy {
        matches.filter { Stages.isKnockout(it.cup?.stage.orEmpty()) }
            .groupBy { it.cup!!.stage + "|" + listOf(it.home, it.away).sorted().joinToString("|") }
            .values
            .map { legs -> buildTie(legs.sortedBy { it.kickoff }) }
            .sortedWith(compareBy<Tie> { Stages.order(it.stage) }.thenBy { it.legs.first().kickoff })
    }

    private fun buildTie(legs: List<Match>): Tie {
        val first = legs.first()
        val a = first.home
        val b = first.away
        var winner: String? = null
        for (m in legs) {
            when (m.cup?.advance) {
                'H' -> winner = m.home
                'A' -> winner = m.away
            }
        }
        val prob = if (winner == null && predictable(a, b)) tieProbability(a, legs) else null
        return Tie(first.cup!!.stage, a, b, legs, winner, prob)
    }

    /** a takımının turu geçme olasılığı (oynanmış maçlar sabit, kalanlar simüle). */
    private fun tieProbability(a: String, legs: List<Match>, n: Int = 4000): Double {
        val rnd = Random(7)
        var wins = 0.0
        val lam = legs.map { if (it.played) null else lambdas(it) }
        repeat(n) {
            var ga = 0; var gb = 0
            var lastLeg: Match? = null
            var lastLam: Pair<Double, Double>? = null
            for ((i, m) in legs.withIndex()) {
                val (hg, ag) = if (m.played) m.homeGoals!! to m.awayGoals!! else {
                    val l = lam[i]!!
                    poisson(rnd, l.first) to poisson(rnd, l.second)
                }
                if (m.home == a) { ga += hg; gb += ag } else { ga += ag; gb += hg }
                lastLeg = m
                lastLam = lam[i]
            }
            if (ga == gb && lastLeg != null) {
                // uzatma (30 dk) sadece son maç oynanmamışsa; sonra penaltılar.
                // Uzatmasız kupalarda (Lig Kupası, İtalya ve Fransa kupaları; final hariç) doğrudan penaltı
                val l = lastLam
                if (l != null && !(comp.noExtraTime && lastLeg.cup?.stage != "final")) {
                    val eh = poisson(rnd, l.first / 3)
                    val ea = poisson(rnd, l.second / 3)
                    if (lastLeg.home == a) { ga += eh; gb += ea } else { ga += ea; gb += eh }
                }
            }
            wins += when {
                ga > gb -> 1.0
                ga < gb -> 0.0
                else -> 0.5
            }
        }
        return wins / n
    }

    companion object {
        fun poisson(rnd: Random, lambda: Double): Int = poissonExp(rnd, exp(-lambda))

        /** [poisson] ile aynı çekiliş; exp(-λ) önceden hesaplanmış olarak verilir. */
        fun poissonExp(rnd: Random, l: Double): Int {
            var k = 0
            var p = 1.0
            do {
                k++
                p *= rnd.nextDouble()
            } while (p > l)
            return k - 1
        }
    }
}
