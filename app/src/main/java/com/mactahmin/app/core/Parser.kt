package com.mactahmin.app.core

import java.time.LocalDate

/** Veri deposundaki CSV dosyalarını [Match] listesine çevirir. */
object Parser {
    fun date(s: String?): LocalDate? {
        val p = s?.trim()?.split('/') ?: return null
        if (p.size != 3) return null
        val d = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        var y = p[2].toIntOrNull() ?: return null
        if (y < 100) y += 2000
        return runCatching { LocalDate.of(y, m, d) }.getOrNull()
    }

    private fun Map<String, String>.int(k: String): Int? = this[k]?.trim()?.let { it.toIntOrNull() ?: it.toDoubleOrNull()?.toInt() }
    private fun Map<String, String>.dbl(k: String): Double? = this[k]?.trim()?.toDoubleOrNull()

    private fun odds(r: Map<String, String>): Odds? {
        val h = r.dbl("AvgH") ?: r.dbl("B365H") ?: return null
        val d = r.dbl("AvgD") ?: r.dbl("B365D") ?: return null
        val a = r.dbl("AvgA") ?: r.dbl("B365A") ?: return null
        if (h <= 1.0 || d <= 1.0 || a <= 1.0) return null
        return Odds(
            h, d, a,
            (r.dbl("Avg>2.5") ?: r.dbl("B365>2.5"))?.takeIf { it > 1.0 },
            (r.dbl("Avg<2.5") ?: r.dbl("B365<2.5"))?.takeIf { it > 1.0 },
        )
    }

    private fun stats(r: Map<String, String>): MatchStats? {
        val s = MatchStats(
            r.int("HS"), r.int("AS"), r.int("HST"), r.int("AST"),
            r.int("HC"), r.int("AC"), r.int("HY"), r.int("AY"), r.int("HR"), r.int("AR"),
        )
        return if (s.homeShots == null && s.homeCorners == null && s.homeYellow == null) null else s
    }

    /** football-data.co.uk biçimindeki lig ya da fikstür dosyası. */
    fun league(text: String, season: String): List<Match> =
        Csv.parse(text).mapNotNull { r ->
            val comp = Competition.of(r["Div"])?.takeIf { it.domestic } ?: return@mapNotNull null
            val date = date(r["Date"]) ?: return@mapNotNull null
            val home = r["HomeTeam"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val away = r["AwayTeam"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val hg = r.int("FTHG")
            val ag = r.int("FTAG")
            Match(
                comp = comp, season = season, date = date, time = r["Time"].orEmpty(),
                home = home, away = away,
                homeGoals = if (hg != null && ag != null) hg else null,
                awayGoals = if (hg != null && ag != null) ag else null,
                homeXg = r.dbl("HxG"), awayXg = r.dbl("AxG"),
                stats = stats(r), odds = odds(r),
            )
        }

    /** Avrupa kupası dosyası (ESPN'den üretilen). Takım adları lig adlarına eşlenir. */
    fun euro(text: String, season: String, knownDomestic: Set<String>): List<Match> =
        Csv.parse(text).mapNotNull { r ->
            val comp = Competition.of(r["Div"])?.takeIf { !it.domestic } ?: return@mapNotNull null
            val date = date(r["Date"]) ?: return@mapNotNull null
            val home = r["HomeTeam"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val away = r["AwayTeam"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val done = r["Status"]?.trim() == "post"
            val hg = r.int("FTHG")
            val ag = r.int("FTAG")
            val played = done && hg != null && ag != null
            val stage = r["Stage"].orEmpty().trim()
            val cup = CupInfo(
                stage = stage,
                leg = r.int("Leg"),
                aggHome = r.int("AggHome"),
                aggAway = r.int("AggAway"),
                advance = r["Advance"]?.trim()?.firstOrNull()?.takeIf { it == 'H' || it == 'A' },
                note = r["Note"].orEmpty().trim(),
            )
            Match(
                comp = comp, season = season, date = date, time = r["Time"].orEmpty(),
                home = Names.canonical(home, knownDomestic), away = Names.canonical(away, knownDomestic),
                homeGoals = if (played) hg else null,
                awayGoals = if (played) ag else null,
                stats = if (played) stats(r) else null,
                neutral = r["Neutral"]?.trim() == "1" || stage == "final",
                cup = cup,
            )
        }

    /** Lig aşaması resmi puan tablosu (ESPN). */
    fun euroTable(text: String, knownDomestic: Set<String>): List<EuroTableRow> =
        Csv.parse(text).mapNotNull { r ->
            val team = r["Team"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            EuroTableRow(
                rank = r.int("Rank") ?: return@mapNotNull null,
                team = Names.canonical(team, knownDomestic),
                played = r.int("P") ?: 0, won = r.int("W") ?: 0, drawn = r.int("D") ?: 0, lost = r.int("L") ?: 0,
                goalsFor = r.int("GF") ?: 0, goalsAgainst = r.int("GA") ?: 0, points = r.int("Pts") ?: 0,
                note = r["Note"].orEmpty(),
            )
        }.sortedBy { it.rank }
}
