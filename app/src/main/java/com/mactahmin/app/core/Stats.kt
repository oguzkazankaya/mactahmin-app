package com.mactahmin.app.core

class StandingRow(val team: String) {
    var played = 0; var won = 0; var drawn = 0; var lost = 0
    var goalsFor = 0; var goalsAgainst = 0
    /** Puan silme cezası */
    var deduction = 0
    val goalDiff get() = goalsFor - goalsAgainst
    val points get() = won * 3 + drawn - deduction
    val form = ArrayList<Char>() // en yeni en sonda
}

/** G = galibiyet, B = beraberlik, M = mağlubiyet */
data class FormItem(val match: Match, val result: Char, val atHome: Boolean) {
    val opponent get() = if (atHome) match.away else match.home
}

object Stats {
    fun standings(seasonMatches: List<Match>, deductions: Map<String, Int> = emptyMap()): List<StandingRow> {
        val rows = HashMap<String, StandingRow>()
        for (m in seasonMatches.sortedBy { it.date }) {
            val h = rows.getOrPut(m.home) { StandingRow(m.home) }
            val a = rows.getOrPut(m.away) { StandingRow(m.away) }
            if (!m.played) continue
            val hg = m.homeGoals!!; val ag = m.awayGoals!!
            h.played++; a.played++
            h.goalsFor += hg; h.goalsAgainst += ag
            a.goalsFor += ag; a.goalsAgainst += hg
            when {
                hg > ag -> { h.won++; a.lost++; h.form += 'G'; a.form += 'M' }
                hg < ag -> { a.won++; h.lost++; h.form += 'M'; a.form += 'G' }
                else -> { h.drawn++; a.drawn++; h.form += 'B'; a.form += 'B' }
            }
        }
        for ((t, d) in deductions) rows[t]?.deduction = d
        return rows.values.sortedWith(
            compareByDescending<StandingRow> { it.points }
                .thenByDescending { it.goalDiff }
                .thenByDescending { it.goalsFor }
                .thenBy { Names.display(it.team) }
        )
    }

    /** [playedDesc]: oynanmış maçlar, en yeniden eskiye sıralı. */
    /** [since]: bundan eski maçlar sayılmaz (verisi olmayan lige düşen takımın yıllar önceki kupa maçları "son maç" görünmesin). */
    fun form(team: String, playedDesc: List<Match>, n: Int = 5, before: java.time.LocalDateTime? = null, since: java.time.LocalDateTime? = null): List<FormItem> =
        playedDesc.asSequence()
            .filter { before == null || it.kickoff < before }
            .takeWhile { since == null || it.kickoff >= since }
            .filter { it.involves(team) }.take(n).map { m ->
            val home = m.home == team
            val gf = if (home) m.homeGoals!! else m.awayGoals!!
            val ga = if (home) m.awayGoals!! else m.homeGoals!!
            FormItem(m, if (gf > ga) 'G' else if (gf == ga) 'B' else 'M', home)
        }.toList()

    fun headToHead(a: String, b: String, playedDesc: List<Match>, n: Int = 6, before: java.time.LocalDateTime? = null): List<Match> =
        playedDesc.asSequence()
            .filter { before == null || it.kickoff < before }
            .filter { (it.home == a && it.away == b) || (it.home == b && it.away == a) }
            .take(n).toList()
}
