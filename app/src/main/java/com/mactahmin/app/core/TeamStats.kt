package com.mactahmin.app.core

/**
 * Takım sayfasının "İstatistik" sekmesi (uygulama `ui/TeamPage.kt` TeamStatsSection, site `team.js` statsHtml):
 * seçili sezonun oynanmış maçlarından (resmi skor ve maç istatistiği), olasılık yok. [games] maç ve 90 dakika skoru
 * ya da canlı skorun bitmiş sonucu; istatistiği olmayan maç ortalamalara girmez.
 */
object TeamStats {
    /** Toplam / iç saha / deplasman satırı */
    class Record(val games: Int, val won: Int, val drawn: Int, val lost: Int, val gf: Int, val ga: Int)

    /** Maç başına ortalama: takımın ([own]) ve rakiplerinin ([opp]); [n] istatistikli maç sayısı */
    class Avg(val key: String, val label: String, val own: Double, val opp: Double, val n: Int)

    /** Öne çıkan maç (en farklı galibiyet / yenilgi): rakip ve skor takımın gözünden */
    class Notable(val label: String, val match: Match, val gf: Int, val ga: Int)

    class Result(
        val all: Record,
        val home: Record,
        val away: Record,
        val averages: List<Avg>,
        /** sayılar: gol yemeden biten, gol atamadan biten, iki takımın da gol attığı, 3+ gollü */
        val cleanSheets: Int,
        val failedToScore: Int,
        val bothScored: Int,
        val threePlus: Int,
        /** süren seriler (en son maçtan geriye) ve sezonun en uzun galibiyet serisi */
        val unbeaten: Int,
        val winRun: Int,
        val longestWin: Int,
        val notable: List<Notable>,
    )

    private fun record(list: List<Triple<Match, Int, Int>>): Record {
        var w = 0; var d = 0; var l = 0; var gf = 0; var ga = 0
        for ((_, f, a) in list) {
            gf += f; ga += a
            when { f > a -> w++; f == a -> d++; else -> l++ }
        }
        return Record(list.size, w, d, l, gf, ga)
    }

    /** [games]: takımın oynanmış maçları ve skorları (ev, deplasman), tarih sırasıyla; hiç yoksa null */
    fun compute(team: String, games: List<Pair<Match, Pair<Int, Int>>>): Result? {
        val ms = games.filter { it.first.home == team || it.first.away == team }.sortedBy { it.first.kickoff }
        if (ms.isEmpty()) return null
        // takımın gözünden: (maç, attığı, yediği)
        val own = ms.map { (m, sc) -> if (m.home == team) Triple(m, sc.first, sc.second) else Triple(m, sc.second, sc.first) }
        val home = own.filter { it.first.home == team && !it.first.neutral }
        val away = own.filter { it.first.away == team && !it.first.neutral }

        // maç başına ortalamalar: takım ve rakipleri (yalnızca o sayısı olan maçlardan)
        val avgs = ArrayList<Avg>()
        val n = own.size.toDouble()
        avgs += Avg("g", "Gol", own.sumOf { it.second } / n, own.sumOf { it.third } / n, own.size)
        fun avg(key: String, label: String, home: (MatchStats) -> Int?, away: (MatchStats) -> Int?) {
            var c = 0; var a = 0; var b = 0
            for ((m, _, _) in own) {
                val st = m.stats ?: continue
                val h = home(st) ?: continue
                val w = away(st) ?: continue
                c++
                if (m.home == team) { a += h; b += w } else { a += w; b += h }
            }
            if (c > 0) avgs += Avg(key, label, a.toDouble() / c, b.toDouble() / c, c)
        }
        avg("sh", "Şut", { it.homeShots }, { it.awayShots })
        avg("st", "İsabetli şut", { it.homeOnTarget }, { it.awayOnTarget })
        avg("co", "Korner", { it.homeCorners }, { it.awayCorners })
        avg("ye", "Sarı kart", { it.homeYellow }, { it.awayYellow })

        val res = own.map { (_, f, a) -> if (f > a) 'G' else if (f == a) 'B' else 'M' }
        var longest = 0; var cur = 0
        for (c in res) { cur = if (c == 'G') cur + 1 else 0; if (cur > longest) longest = cur }

        val notable = ArrayList<Notable>()
        own.filter { it.second > it.third }
            .maxWithOrNull(compareBy<Triple<Match, Int, Int>> { it.second - it.third }.thenBy { it.second }.thenBy { it.first.kickoff })
            ?.let { notable += Notable("En farklı galibiyet", it.first, it.second, it.third) }
        own.filter { it.second < it.third }
            .maxWithOrNull(compareBy<Triple<Match, Int, Int>> { it.third - it.second }.thenBy { it.third }.thenBy { it.first.kickoff })
            ?.let { notable += Notable("En farklı yenilgi", it.first, it.second, it.third) }

        return Result(
            all = record(own),
            home = record(home),
            away = record(away),
            averages = avgs,
            cleanSheets = own.count { it.third == 0 },
            failedToScore = own.count { it.second == 0 },
            bothScored = own.count { it.second > 0 && it.third > 0 },
            threePlus = own.count { it.second + it.third >= 3 },
            unbeaten = res.asReversed().takeWhile { it != 'M' }.size,
            winRun = res.asReversed().takeWhile { it == 'G' }.size,
            longestWin = longest,
            notable = notable,
        )
    }
}
