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

    private fun Map<String, String>.int(k: String): Int? = this[k]?.trim()?.let { it.toIntOrNull() ?: num(it)?.toInt() }
    private fun Map<String, String>.dbl(k: String): Double? = this[k]?.trim()?.let { num(it) }

    /**
     * toDoubleOrNull ile aynı sonuç, ama hızlı: Kotlin'in toDoubleOrNull'u her çağrıda düzenli ifadeyle denetim yapıyor
     * (lig dosyalarında maç başına ~20 oran/istatistik hücresi: açılıştaki veri okumanın belirgin kısmıydı).
     * Boş hücre (en yaygın durum) hemen null; geçersiz metinde Java'nın ayrıştırıcısı hata verir -> null.
     */
    private fun num(s: String): Double? {
        if (s.isEmpty()) return null
        // Java ayrıştırıcısı "1d", "1f" son eklerini kabul ediyor, toDoubleOrNull etmiyor: aynı davranış için elenir
        val last = s[s.length - 1]
        if (last == 'd' || last == 'D' || last == 'f' || last == 'F') return null
        // "NaN", "Infinity" gibi değerler sayı sayılmaz (oranlarda sıfıra bölme / NaN üretmesin)
        return try { java.lang.Double.parseDouble(s).takeIf { it.isFinite() } } catch (e: NumberFormatException) { null }
    }

    private fun odds(r: Map<String, String>): Odds? {
        val book = MarketBook.parse(r["Mk"])
        val h = r.dbl("AvgH") ?: r.dbl("B365H") ?: book["1"] ?: return null
        val d = r.dbl("AvgD") ?: r.dbl("B365D") ?: book["X"] ?: return null
        val a = r.dbl("AvgA") ?: r.dbl("B365A") ?: book["2"] ?: return null
        if (h <= 1.0 || d <= 1.0 || a <= 1.0) return null
        return Odds(
            h, d, a,
            (r.dbl("Avg>2.5") ?: r.dbl("B365>2.5") ?: book["O2.5"])?.takeIf { it > 1.0 },
            (r.dbl("Avg<2.5") ?: r.dbl("B365<2.5") ?: book["U2.5"])?.takeIf { it > 1.0 },
            r.dbl("AHh"),
            (r.dbl("AvgAHH") ?: r.dbl("B365AHH"))?.takeIf { it > 1.0 },
            (r.dbl("AvgAHA") ?: r.dbl("B365AHA"))?.takeIf { it > 1.0 },
            book,
        )
    }

    /** "Pk" sütunu: maçta oranı açılmış forum tahmini seçenekleri (boşlukla); boşsa bilinmiyor */
    private fun picks(r: Map<String, String>): Set<String>? =
        r["Pk"]?.trim()?.takeIf { it.isNotEmpty() }?.split(' ')?.filter { it.isNotEmpty() }?.toSet()

    /** İlk yarı skoru: oynanmış maçta iki sütun da doluysa */
    private fun half(r: Map<String, String>, played: Boolean): Pair<Int, Int>? {
        if (!played) return null
        val h = r.int("HTHG") ?: return null
        val a = r.int("HTAG") ?: return null
        return h to a
    }

    private fun stats(r: Map<String, String>): MatchStats? {
        val s = MatchStats(
            r.int("HS"), r.int("AS"), r.int("HST"), r.int("AST"),
            r.int("HC"), r.int("AC"), r.int("HY"), r.int("AY"), r.int("HR"), r.int("AR"),
        )
        return if (s.homeShots == null && s.homeCorners == null && s.homeYellow == null) null else s
    }

    /** lig / fikstür dosyasında kullanılan sütunlar (dosyada 130'dan fazla sütun var) */
    private val LEAGUE_COLS = setOf(
        "Div", "Date", "Time", "HomeTeam", "AwayTeam", "FTHG", "FTAG", "HTHG", "HTAG", "HxG", "AxG",
        "HS", "AS", "HST", "AST", "HC", "AC", "HY", "AY", "HR", "AR",
        "AvgH", "B365H", "AvgD", "B365D", "AvgA", "B365A", "Avg>2.5", "B365>2.5", "Avg<2.5", "B365<2.5",
        "AHh", "AvgAHH", "B365AHH", "AvgAHA", "B365AHA",
        "Mk", "Pk",
    )

    /** football-data.co.uk biçimindeki lig ya da fikstür dosyası. */
    fun league(text: String, season: String): List<Match> =
        Csv.parse(text, LEAGUE_COLS).mapNotNull { r ->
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
                halfHome = half(r, hg != null && ag != null)?.first, halfAway = half(r, hg != null && ag != null)?.second,
                stats = stats(r), odds = odds(r), picks = picks(r),
            )
        }

    /** Avrupa / yerel kupa dosyası. Takım adları lig adlarına eşlenir. */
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
                // milli takım adları veri hattında Türkçe ve tekil (kulüp adına eşlenmez)
                home = if (comp.national) home else Names.canonical(home, knownDomestic),
                away = if (comp.national) away else Names.canonical(away, knownDomestic),
                homeGoals = if (played) hg else null,
                awayGoals = if (played) ag else null,
                regHomeGoals = if (played && r.int("RegAG") != null) r.int("RegHG") else null,
                regAwayGoals = if (played && r.int("RegHG") != null) r.int("RegAG") else null,
                halfHome = half(r, played)?.first, halfAway = half(r, played)?.second,
                stats = if (played) stats(r) else null,
                neutral = r["Neutral"]?.trim() == "1" || stage == "final",
                cup = cup,
                odds = if (r["Mk"].isNullOrBlank()) null else odds(r),
                picks = picks(r),
            )
        }

    /** Milli turnuvanın resmi grup tabloları (national/<sezon>/<KOD>_groups.csv): grup kodu -> sıralı satırlar */
    fun nationalGroups(text: String): Map<String, List<EuroTableRow>> =
        Csv.parse(text).mapNotNull { r ->
            val g = r["Group"]?.trim()?.takeIf { it.startsWith("group-") } ?: return@mapNotNull null
            val team = r["Team"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            g to EuroTableRow(
                rank = r.int("Rank") ?: return@mapNotNull null,
                team = team,
                played = r.int("P") ?: 0, won = r.int("W") ?: 0, drawn = r.int("D") ?: 0, lost = r.int("L") ?: 0,
                goalsFor = r.int("GF") ?: 0, goalsAgainst = r.int("GA") ?: 0, points = r.int("Pts") ?: 0,
                note = r["Note"].orEmpty(),
            )
        }.groupBy({ it.first }, { it.second }).mapValues { (_, v) -> v.sortedBy { it.rank } }

    /** Lig aşaması resmi puan tablosu. */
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

    fun corrections(text: String): List<Correction> =
        Csv.parse(text).mapNotNull { r ->
            Correction(
                div = r["Div"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                date = r["Date"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                home = r["HomeTeam"].orEmpty(),
                away = r["AwayTeam"].orEmpty(),
                homeGoals = r.int("FTHG"),
                awayGoals = r.int("FTAG"),
                newDate = date(r["NewDate"]),
                newTime = r["NewTime"]?.takeIf { it.isNotBlank() },
                note = r["Note"].orEmpty(),
            )
        }

    /** Düzeltmeleri maçlara uygular (lig, tarih ve takımlara göre). */
    fun applyCorrections(matches: List<Match>, corrections: List<Correction>): List<Match> {
        if (corrections.isEmpty()) return matches
        val byKey = corrections.associateBy { "${it.div}|${it.date}|${it.home}|${it.away}" }
        return matches.map { m ->
            val d = String.format(java.util.Locale.ROOT, "%02d/%02d/%04d", m.date.dayOfMonth, m.date.monthValue, m.date.year)
            val c = byKey["${m.comp.code}|$d|${m.home}|${m.away}"] ?: return@map m
            var x = m
            // skor düzeltilince dosyadaki ilk yarı skoru artık güvenilmez: bırakılır
            if (c.homeGoals != null && c.awayGoals != null) x = x.copy(homeGoals = c.homeGoals, awayGoals = c.awayGoals, halfHome = null, halfAway = null)
            if (c.newDate != null) x = x.copy(date = c.newDate)
            if (c.newTime != null) x = x.copy(time = c.newTime)
            x.copy(note = c.note.ifBlank { null })
        }
    }

    /** Resmi puan tablosundan puan silme cezaları: takım -> ceza puanı */
    fun deductions(text: String, knownDomestic: Set<String>): Map<String, Int> =
        Csv.parse(text).mapNotNull { r ->
            val team = r["Team"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val d = r.int("Deductions") ?: 0
            if (d == 0) null else Names.canonical(team, knownDomestic) to d
        }.toMap()

    /** Sezon fikstürü (data/schedule/<sezon>/<KOD>.csv): yalnızca oynanmamış maçlar */
    fun schedule(text: String, comp: Competition, season: String, knownDomestic: Set<String>): List<Match> =
        Csv.parse(text).mapNotNull { r ->
            val status = r["Status"].orEmpty()
            if (status == "post") return@mapNotNull null
            val date = date(r["Date"]) ?: return@mapNotNull null
            val home = r["HomeTeam"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val away = r["AwayTeam"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Match(
                comp = comp, season = season, date = date, time = r["Time"].orEmpty(),
                // milli takım adları veri hattında Türkçe ve tekil (kulüp adına eşlenmez)
                home = if (comp.national) home else Names.canonical(home, knownDomestic),
                away = if (comp.national) away else Names.canonical(away, knownDomestic),
                homeGoals = null, awayGoals = null,
                note = if (status == "postponed") "Ertelendi" else null,
                timeTbd = r["TimeValid"]?.trim() == "0",
            )
        }

    /** Takım kütüphanesi (data/teams.csv): veri adı -> bilgiler */
    fun teams(text: String): Map<String, TeamInfo> =
        Csv.parse(text).mapNotNull { r ->
            val name = r["Name"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val espn = r["Espn"]?.takeIf { it.isNotBlank() } ?: name
            name to TeamInfo(
                espn = espn,
                id = r["Id"]?.takeIf { it.isNotBlank() },
                short = r["Short"]?.takeIf { it.isNotBlank() },
                logo = r["Logo"]?.takeIf { it.startsWith("https://") },
                comps = r["Comps"].orEmpty().split('|').filter { it.isNotBlank() },
                apiId = r["ApiId"]?.trim()?.toIntOrNull(),
            )
        }.toMap()

    /** Resmi puan tablosundaki sıra: takım -> sıra (1'den) */
    /** Sıranın anlamı (Avrupa kupası, yükselme, küme düşme): "Zone" sütunu, API-Football açıklamasından; sıra → bölge */
    fun zones(text: String): Map<Int, Zone> =
        Csv.parse(text).mapIndexedNotNull { i, r -> Zone.of(r["Zone"])?.let { i + 1 to it } }.toMap()

    fun officialRanks(text: String, knownDomestic: Set<String>): Map<String, Int> =
        Csv.parse(text).mapIndexedNotNull { i, r ->
            r["Team"]?.takeIf { it.isNotBlank() }?.let { Names.canonical(it, knownDomestic) to i + 1 }
        }.toMap()
}
