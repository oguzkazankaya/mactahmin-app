package com.mactahmin.app.core

import java.util.Locale

/**
 * Lig sayfasının istatistikleri (uygulama `ui/Table.kt` LeagueStatsCard, site `table.js` statsCard; bülten
 * `tables.json` `home` / `away` / `stats` alanları): yalnızca bu sezonun oynanmış lig maçlarından (resmi skor ve maç
 * istatistiği), olasılık yok.
 */
object LeagueStats {
    private val TR = Locale.forLanguageTag("tr")

    /** İç saha ([home] = true) ya da deplasman tablosu: takımın yalnızca o taraftaki maçları; puan, averaj, atılan gol, ad sırası */
    fun split(played: List<Match>, home: Boolean): List<StandingRow> {
        val rows = HashMap<String, StandingRow>()
        for (m in played.sortedBy { it.kickoff }) {
            if (!m.played) continue
            val team = if (home) m.home else m.away
            val r = rows.getOrPut(team) { StandingRow(team) }
            val gf = if (home) m.homeGoals!! else m.awayGoals!!
            val ga = if (home) m.awayGoals!! else m.homeGoals!!
            r.played++; r.goalsFor += gf; r.goalsAgainst += ga
            when {
                gf > ga -> { r.won++; r.form += 'G' }
                gf < ga -> { r.lost++; r.form += 'M' }
                else -> { r.drawn++; r.form += 'B' }
            }
        }
        return rows.values.sortedWith(
            compareByDescending<StandingRow> { it.points }
                .thenByDescending { it.goalDiff }
                .thenByDescending { it.goalsFor }
                .thenBy { Names.display(it.team) }
        )
    }

    /** Takımlar arasında bir ölçüde önde olan: [label] başlık, [team] veri adı, [value] gösterilecek değer */
    class Leader(val key: String, val label: String, val team: String, val value: String)

    class Summary(
        val games: Int,
        val goals: Int,
        val homeWins: Int,
        val draws: Int,
        val awayWins: Int,
        /** 3 ve üzeri gollü maç */
        val threePlus: Int,
        /** iki takımın da gol attığı maç */
        val bothScored: Int,
        /** golsüz biten maç */
        val goalless: Int,
        /** korner / kart istatistiği olan maç sayısı ve toplamları (yoksa 0: kutucuk çizilmez) */
        val cornerGames: Int,
        val corners: Int,
        val cardGames: Int,
        val yellows: Int,
        val reds: Int,
        val leaders: List<Leader>,
    ) {
        val goalsPerGame: Double get() = if (games == 0) 0.0 else goals.toDouble() / games
        val cornersPerGame: Double? get() = if (cornerGames == 0) null else corners.toDouble() / cornerGames
        val yellowsPerGame: Double? get() = if (cardGames == 0) null else yellows.toDouble() / cardGames
    }

    private class Acc(val team: String) {
        var games = 0; var gf = 0; var ga = 0; var clean = 0
        var cornerGames = 0; var corners = 0
        var cardGames = 0; var cards = 0
        val results = ArrayList<Char>() // en eski başta
    }

    fun dec(x: Double): String = String.format(TR, "%.1f", x)

    /** Oynanmış maçlardan lig özeti; hiç maç yoksa null */
    fun summary(played: List<Match>): Summary? {
        val ms = played.filter { it.played }.sortedBy { it.kickoff }
        if (ms.isEmpty()) return null
        var goals = 0; var hw = 0; var dr = 0; var aw = 0; var three = 0; var both = 0; var nil = 0
        var cg = 0; var cs = 0; var kg = 0; var ys = 0; var rs = 0
        val acc = HashMap<String, Acc>()
        for (m in ms) {
            val hg = m.homeGoals!!; val ag = m.awayGoals!!
            goals += hg + ag
            when { hg > ag -> hw++; hg < ag -> aw++; else -> dr++ }
            if (hg + ag >= 3) three++
            if (hg > 0 && ag > 0) both++
            if (hg + ag == 0) nil++
            val st = m.stats
            val hc = st?.homeCorners; val ac = st?.awayCorners
            val hy = st?.homeYellow; val ay = st?.awayYellow
            if (hc != null && ac != null) { cg++; cs += hc + ac }
            if (st != null && hy != null && ay != null) { kg++; ys += hy + ay; rs += (st.homeRed ?: 0) + (st.awayRed ?: 0) }
            for (home in listOf(true, false)) {
                val a = acc.getOrPut(if (home) m.home else m.away) { Acc(if (home) m.home else m.away) }
                val f = if (home) hg else ag; val g = if (home) ag else hg
                a.games++; a.gf += f; a.ga += g
                if (g == 0) a.clean++
                a.results += if (f > g) 'G' else if (f == g) 'B' else 'M'
                if (hc != null && ac != null) { a.cornerGames++; a.corners += if (home) hc else ac }
                if (st != null && hy != null && ay != null) {
                    a.cardGames++
                    a.cards += (if (home) hy else ay) + (if (home) st.homeRed ?: 0 else st.awayRed ?: 0)
                }
            }
        }
        val teams = acc.values.toList()
        val name = { a: Acc -> Names.display(a.team) }
        val leaders = ArrayList<Leader>()
        teams.sortedWith(compareByDescending<Acc> { it.gf }.thenByDescending { it.gf - it.ga }.thenBy(name)).firstOrNull()
            ?.takeIf { it.gf > 0 }?.let { leaders += Leader("gf", "En çok gol atan", it.team, "${it.gf} gol") }
        teams.sortedWith(compareBy<Acc> { it.ga }.thenByDescending { it.games }.thenBy(name)).firstOrNull()
            ?.let { leaders += Leader("ga", "En az gol yiyen", it.team, "${it.ga} gol") }
        teams.sortedWith(compareByDescending<Acc> { it.clean }.thenBy { it.games }.thenBy(name)).firstOrNull()
            ?.takeIf { it.clean > 0 }?.let { leaders += Leader("cs", "Gol yemeden biten", it.team, "${it.clean} maç") }
        // süren seri: en son maçtan geriye
        fun run(a: Acc, ok: (Char) -> Boolean) = a.results.asReversed().takeWhile(ok).size
        val unb = teams.map { it to run(it) { c -> c != 'M' } }.sortedWith(compareByDescending<Pair<Acc, Int>> { it.second }.thenBy { name(it.first) })
            .firstOrNull()?.takeIf { it.second >= 2 }
        val win = teams.map { it to run(it) { c -> c == 'G' } }.sortedWith(compareByDescending<Pair<Acc, Int>> { it.second }.thenBy { name(it.first) })
            .firstOrNull()?.takeIf { it.second >= 2 }
        // aynı takımın aynı uzunluktaki yenilmezlik serisi galibiyet serisinin tekrarı: yalnızca galibiyet serisi
        if (unb != null && !(win != null && win.first === unb.first && win.second == unb.second)) {
            leaders += Leader("unb", "Süren yenilmezlik serisi", unb.first.team, "${unb.second} maç")
        }
        if (win != null) leaders += Leader("win", "Süren galibiyet serisi", win.first.team, "${win.second} maç")
        // maç başına ortalamalar: en az 3 maçı istatistikli olanlar arasında
        teams.filter { it.cornerGames >= 3 }.sortedWith(compareByDescending<Acc> { it.corners.toDouble() / it.cornerGames }.thenBy(name)).firstOrNull()
            ?.let { leaders += Leader("cor", "En çok korner (maç başı)", it.team, dec(it.corners.toDouble() / it.cornerGames)) }
        teams.filter { it.cardGames >= 3 }.sortedWith(compareByDescending<Acc> { it.cards.toDouble() / it.cardGames }.thenBy(name)).firstOrNull()
            ?.let { leaders += Leader("card", "En çok kart (maç başı)", it.team, dec(it.cards.toDouble() / it.cardGames)) }
        return Summary(ms.size, goals, hw, dr, aw, three, both, nil, cg, cs, kg, ys, rs, leaders)
    }
}
