package com.mactahmin.tools

import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.DataAssembler
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.EspnEvent
import com.mactahmin.app.core.ISTANBUL
import com.mactahmin.app.core.LiveMatcher
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Names
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZonedDateTime

/**
 * Bülten üreticisi: uygulamanın tahmin motorunu veri deposunun yerel kopyası üzerinde çalıştırır ve
 * her günün bültenini (maçlar, Türkçe adlar, tur bilgisi, tahminler, öneriler, ESPN maç kimliği) JSON'a yazar.
 * Site bu dosyaları okur; uygulama aynı veriyle aynı motoru çalıştırdığı için ikisi birebir aynı bilgiyi gösterir.
 *
 * Kullanım: java -jar bulletin.jar <data klasörü> <çıktı klasörü>
 */
fun main(args: Array<String>) {
    require(args.size >= 2) { "Kullanım: <data klasörü> <çıktı klasörü>" }
    val dataDir = File(args[0])
    val outDir = File(args[1]).apply { mkdirs() }
    val today = LocalDate.now(ISTANBUL)
    val plan = DataAssembler.plan(today)
    val data = DataAssembler.build(plan, { p -> File(dataDir, p).takeIf { it.isFile }?.readText() }, offline = false)
    val engine = Engine(data, today)

    // takım logoları (bülten ve puan durumu): ESPN takım listeleri, alınamazsa önceki puan durumundaki logolar
    val logos = teamLogos(engine.knownTeams, { slug -> Espn.get("https://site.api.espn.com/apis/site/v2/sports/soccer/$slug/teams") }, File(dataDir, "bulletin/tables.json"))
        .toMutableMap().apply {
            // takım kütüphanesi (data/teams.csv) en güvenilir kaynak: ESPN kimliğiyle eşlenmiş, kupa takımları dahil
            for ((name, t) in data.teamInfo) t.logo?.let { put(name, it) }
        }
    val days = (-2L..7L).map { today.plusDays(it) }
    val index = ArrayList<Map<String, Any?>>()
    for (day in days) {
        val list = engine.calendar[day].orEmpty()
        val file = File(outDir, "$day.json")
        if (list.isEmpty()) { file.delete(); continue }
        val analyses = engine.dayAnalyses(day)
        // ESPN maç kimlikleri: site canlı skoru bu kimlikle eşleştirir (yalnızca yakın günler)
        val espn: Map<String, LiveScore> = if (day >= today.minusDays(2) && day <= today.plusDays(2)) {
            val comps = list.map { it.comp }.toSet()
            val events = comps.flatMap { c -> runCatching { Espn.scoreboard(c, day) }.getOrElse { System.err.println("ESPN $c $day: ${it.message}"); emptyList() } }
            LiveMatcher.match(events, list, engine.knownTeams)
        } else emptyMap()
        // ESPN o an yanıt vermezse önceki bültenin kimlikleri korunur (yoksa sitede canlı skor bir sonraki tura kadar kaybolur)
        val oldIds = previousIds(File(dataDir, "bulletin/$day.json"))
        val matches = analyses.sortedWith(compareBy({ it.comp.ordinal }, { it.match?.kickoff })).map { a ->
            matchJson(engine, a, espn[a.key]?.espnId ?: oldIds[a.key], logos)
        }
        file.writeText(Json.write(mapOf("date" to day.toString(), "generated" to OffsetDateTime.now(ISTANBUL).toString(), "matches" to matches)))
        index += mapOf("date" to day.toString(), "count" to matches.size)
    }
    // puan durumları ve kupa eşleşmeleri (sitede lig başlığına dokununca açılan sayfa)
    File(outDir, "tables.json").writeText(Json.write(tablesJson(engine, logos)))
    // takım logoları tek kaynak: uygulama ve site aynı dosyayı okur (motorun takım adı -> logo adresi)
    File(outDir, "logos.json").writeText(Json.write(logos.toSortedMap()))
    // denetim: bültendeki ya da puan durumundaki bir takımın logosu yoksa veri güncellemesinin kaydında görünsün
    val shown = days.flatMap { engine.calendar[it].orEmpty() }.flatMap { listOf(it.home, it.away) }.toSet() +
        Competition.entries.flatMap { c -> if (c.domestic) engine.liveTable(c, emptyMap()).map { it.team } else engine.cups[c]?.table.orEmpty().map { it.team } }
    val missing = shown.filter { it !in logos }.sorted()
    if (missing.isNotEmpty()) System.err.println("UYARI logosu olmayan takımlar (${missing.size}): ${missing.joinToString()}")
    File(outDir, "index.json").writeText(
        Json.write(mapOf("generated" to OffsetDateTime.now(ISTANBUL).toString(), "updated" to data.updated, "days" to index)),
    )
    println("Bülten yazıldı: ${index.joinToString { "${it["date"]}(${it["count"]})" }}")
}

/** Önceki bülten dosyasındaki maç anahtarı -> ESPN kimliği (dosya yoksa / bozuksa boş) */
private fun previousIds(f: File): Map<String, String> = runCatching {
    if (!f.isFile) return emptyMap()
    val root = Json.parse(f.readText()) as? Map<*, *> ?: return emptyMap()
    (root["matches"] as? List<*>).orEmpty().mapNotNull { m ->
        m as? Map<*, *> ?: return@mapNotNull null
        val k = m["key"] as? String ?: return@mapNotNull null
        val id = m["espnId"] as? String ?: return@mapNotNull null
        k to id
    }.toMap()
}.getOrElse { System.err.println("eski bülten okunamadı ${f.name}: ${it.message}"); emptyMap() }

internal val LOGO_SLUGS = Competition.entries.filter { !it.localCup && it.espn }.map { it.slug }

/**
 * Takım adı (verideki ad) -> ESPN logo adresi. Uygulamanın LogoService'iyle aynı kaynak ve eşleştirme.
 * Bir lig alınamazsa önceki tables.json'daki logolar kullanılır.
 */
internal fun teamLogos(known: Set<String>, get: (String) -> String?, previous: File?): Map<String, String> {
    val out = HashMap<String, String>()
    for (slug in LOGO_SLUGS) {
        val text = runCatching { get(slug) }.getOrNull() ?: continue
        val root = runCatching { Json.parse(text) }.getOrNull() as? Map<*, *> ?: continue
        val teams = (((root["sports"] as? List<*>)?.firstOrNull() as? Map<*, *>)?.get("leagues") as? List<*>)
            ?.firstOrNull()?.let { (it as? Map<*, *>)?.get("teams") as? List<*> }.orEmpty()
        for (t in teams) {
            val team = (t as? Map<*, *>)?.get("team") as? Map<*, *> ?: continue
            val name = (team["displayName"] as? String)?.takeIf { it.isNotBlank() } ?: continue
            val logo = ((team["logos"] as? List<*>)?.firstOrNull() as? Map<*, *>)?.get("href") as? String ?: continue
            if (logo.startsWith("https://")) out.putIfAbsent(Names.canonical(name, known), logo)
        }
    }
    // alınamayan takımlar önceki dosyadan
    runCatching {
        val root = previous?.takeIf { it.isFile }?.let { Json.parse(it.readText()) } as? Map<*, *>
        for (c in ((root?.get("comps") as? Map<*, *>)?.values).orEmpty()) {
            val m = c as? Map<*, *> ?: continue
            for (r in ((m["rows"] ?: m["table"]) as? List<*>).orEmpty()) {
                val row = r as? Map<*, *> ?: continue
                val raw = row["raw"] as? String ?: continue
                val logo = row["logo"] as? String ?: continue
                out.putIfAbsent(raw, logo)
            }
        }
    }
    return out
}

/** Lig: puan durumu (son 5 maç formuyla). Kupa: lig aşaması tablosu + eleme turu eşleşmeleri. */
internal fun tablesJson(engine: Engine, logos: Map<String, String> = emptyMap()): Map<String, Any?> {
    val comps = LinkedHashMap<String, Any?>()
    for (c in Competition.entries) {
        if (c.domestic) {
            val form = engine.standings(c).associate { it.team to it.form.takeLast(5).joinToString("") }
            val all = engine.liveTable(c, emptyMap())
            val rows = all.mapIndexed { i, r ->
                linkedMapOf(
                    "rank" to i + 1, "team" to Names.display(r.team), "raw" to r.team, "logo" to logos[r.team],
                    "p" to r.played, "w" to r.won, "d" to r.drawn, "l" to r.lost,
                    "gf" to r.goalsFor, "ga" to r.goalsAgainst, "pts" to r.points,
                    "ded" to r.deduction.takeIf { it != 0 }, "form" to form[r.team],
                    "zone" to com.mactahmin.app.core.Zones.of(c, i + 1, all.size)?.code,
                )
            }
            if (rows.isNotEmpty()) comps[c.code] = linkedMapOf(
                "title" to c.title, "country" to c.country, "kind" to "league", "rows" to rows,
                "zones" to com.mactahmin.app.core.Zones.legend(c).map {
                    linkedMapOf("code" to it.code, "label" to it.label, "color" to "#%06X".format(it.color and 0xFFFFFF))
                },
                "zoneNote" to com.mactahmin.app.core.Zones.note(c),
            )
        } else {
            val cup = engine.cups[c] ?: continue
            val table = cup.table.map { r ->
                linkedMapOf(
                    "rank" to r.rank, "team" to Names.display(r.team), "raw" to r.team, "logo" to logos[r.team],
                    "p" to r.played, "w" to r.won, "d" to r.drawn, "l" to r.lost,
                    "gf" to r.goalsFor, "ga" to r.goalsAgainst, "pts" to r.points,
                    "top8" to r.probTop8?.let { pct(it) }, "top24" to r.probTop24?.let { pct(it) },
                )
            }
            val ties = cup.ties.map { t ->
                linkedMapOf(
                    "stage" to t.stage, "stageLabel" to com.mactahmin.app.core.Stages.label(t.stage),
                    "a" to Names.display(t.teamA), "b" to Names.display(t.teamB), "logoA" to logos[t.teamA], "logoB" to logos[t.teamB], "rawA" to t.teamA, "rawB" to t.teamB,
                    "ga" to t.goalsA.takeIf { t.anyPlayed }, "gb" to t.goalsB.takeIf { t.anyPlayed },
                    "winner" to t.winner?.let { if (it == t.teamA) "a" else "b" },
                    "probA" to t.probA?.let { pct(it) },
                    "legs" to t.legs.map { m ->
                        linkedMapOf(
                            "kickoff" to ZonedDateTime.of(m.kickoff, ISTANBUL).toOffsetDateTime().toString(),
                            "home" to Names.display(m.home), "away" to Names.display(m.away),
                            "hg" to m.homeGoals.takeIf { m.played }, "ag" to m.awayGoals.takeIf { m.played },
                        )
                    },
                )
            }
            // grup aşaması (ör. Türkiye Kupası): grup adı + puan tablosu
            val groups = if (c.localCup) cup.groups.map { (name, rows) ->
                linkedMapOf(
                    "name" to name,
                    "rows" to rows.map { r ->
                        linkedMapOf(
                            "rank" to r.rank, "team" to Names.display(r.team), "raw" to r.team, "logo" to logos[r.team],
                            "p" to r.played, "w" to r.won, "d" to r.drawn, "l" to r.lost,
                            "gf" to r.goalsFor, "ga" to r.goalsAgainst, "pts" to r.points,
                        )
                    },
                )
            } else emptyList()
            if (table.isNotEmpty() || ties.isNotEmpty() || groups.isNotEmpty()) comps[c.code] = linkedMapOf(
                "title" to c.title, "kind" to "cup", "local" to c.localCup, "country" to c.country,
                "table" to table, "ties" to ties, "groups" to groups,
            )
        }
    }
    return mapOf("generated" to OffsetDateTime.now(ISTANBUL).toString(), "comps" to comps)
}

private fun pct(x: Double) = Math.round(x * 1000) / 10.0
private fun r2(x: Double) = Math.round(x * 100) / 100.0

private val SHORT_DAY = java.time.format.DateTimeFormatter.ofPattern("d.MM.yy")

private fun formJson(f: List<com.mactahmin.app.core.FormItem>) = f.map { r ->
    val x = r.match
    val gf = if (r.atHome) x.homeGoals else x.awayGoals
    val ga = if (r.atHome) x.awayGoals else x.homeGoals
    listOf(r.result.toString(), x.kickoff.format(SHORT_DAY), Names.short(r.opponent), "$gf-$ga", if (r.atHome) 1 else 0)
}

private fun matchJson(engine: Engine, a: Analysis, espnId: String?, logos: Map<String, String>): Map<String, Any?> {
    val m = a.match
    val p = a.prediction
    val ls = p.likelyScore
    return linkedMapOf(
        "key" to a.key,
        "comp" to a.comp.code,
        "compTitle" to a.comp.title,
        "domestic" to a.comp.domestic,
        "home" to Names.display(a.home),
        "away" to Names.display(a.away),
        "homeRaw" to a.home,
        "awayRaw" to a.away,
        "homeLogo" to logos[a.home],
        "awayLogo" to logos[a.away],
        "kickoff" to m?.let { ZonedDateTime.of(it.kickoff, ISTANBUL).toOffsetDateTime().toString() },
        "timeTbd" to (m?.timeTbd == true),
        "stage" to a.stageLabel,
        "cupNote" to a.cupNote,
        "played" to (m?.played == true),
        "hg" to m?.homeGoals?.takeIf { m.played },
        "ag" to m?.awayGoals?.takeIf { m.played },
        "espnId" to espnId,
        "homeRank" to a.homeRank,
        "awayRank" to a.awayRank,
        "homeElo" to Math.round(a.homeElo),
        "awayElo" to Math.round(a.awayElo),
        "eloLabel" to a.eloLabel,
        "predictable" to (m == null || engine.predictable(m)),
        // yerel kupada lig verisi olmayan takım: olasılıklar gösterilmez ("yeterli veri yok")
        "limited" to a.limited,
        // oranlar tahmin listesiyle aynı simülasyondan (uygulamadaki maç kartı gibi)
        "pred" to (a.sim.outcomes.let { o -> mapOf(
            "h" to pct(o?.home ?: p.home), "d" to pct(o?.draw ?: p.draw), "a" to pct(o?.away ?: p.away),
            "score" to "${ls.home}-${ls.away}",
            "xgH" to r2(p.lambdaHome), "xgA" to r2(p.lambdaAway),
            "over15" to pct(o?.over15 ?: p.over(1.5)), "over25" to pct(o?.over25 ?: p.over(2.5)),
            "over35" to pct(o?.over35 ?: p.over(3.5)), "btts" to pct(o?.btts ?: p.btts),
        ) }),
        // karşılaştırma (uygulamadaki gibi): son 5 maç [sonuç, tarih, rakip, skor (takımın golü önce), evinde mi]
        // ve aralarındaki son maçlar [tarih, ev sahibi, skor, deplasman]; maçtan önceki maçlar
        "form" to mapOf("h" to formJson(a.homeForm), "a" to formJson(a.awayForm)),
        "h2h" to a.h2h.map { x -> listOf(x.kickoff.format(SHORT_DAY), Names.short(x.home), "${x.homeGoals}-${x.awayGoals}", Names.short(x.away)) },
        "recs" to a.sim.recs.map { r ->
            linkedMapOf(
                "family" to r.family, "label" to r.label, "p" to pct(r.prob), "odds" to r2(r.odds), "realOdds" to r.realOdds, "hit" to r.hit,
                // sitede sonuç sonradan (canlı veriden) değerlendirilebilsin: tür ve (ev, dep) sayılarına göre tutma tablosu
                "kind" to r.kind, "t" to testTable(r),
            )
        },
    )
}

/** ESPN skor tablosu (yalnızca maç kimliği eşleştirmesi için gereken alanlar) */
internal object Espn {
    private val SLUGS = Competition.entries.filter { it.espn }.associateWith { it.slug }

    /** GET; 200 dışı yanıtta istisna */
    fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 santralive-bulletin")
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }

    fun scoreboard(comp: Competition, day: LocalDate): List<EspnEvent> {
        val slug = SLUGS[comp] ?: return emptyList()
        // hata boş liste değil istisna: çağıran tarafta loglanır, önceki kimlikler korunur
        val text = get("https://site.api.espn.com/apis/site/v2/sports/soccer/$slug/scoreboard?dates=${day.toString().replace("-", "")}")
        val root = Json.parse(text) as? Map<*, *> ?: return emptyList()
        val out = ArrayList<EspnEvent>()
        for (ev in root["events"] as? List<*> ?: emptyList<Any>()) {
            ev as? Map<*, *> ?: continue
            val id = ev["id"] as? String ?: continue
            val date = (ev["date"] as? String)?.let { d -> runCatching { Instant.parse(d) }.getOrNull() ?: runCatching { Instant.parse(d.replace("Z", ":00Z")) }.getOrNull() } ?: continue
            val comp0 = (ev["competitions"] as? List<*>)?.firstOrNull() as? Map<*, *> ?: continue
            var home: String? = null
            var away: String? = null
            for (t in comp0["competitors"] as? List<*> ?: emptyList<Any>()) {
                t as? Map<*, *> ?: continue
                val name = (t["team"] as? Map<*, *>)?.get("displayName") as? String ?: continue
                if (t["homeAway"] == "home") home = name else away = name
            }
            if (home == null || away == null) continue
            out += EspnEvent(comp, home, away, date, LiveScore(state = "pre", home = null, away = null, clock = "", espnId = id))
        }
        return out
    }
}

/** Küçük JSON okuyucu / yazıcı (ek kütüphane gerektirmesin diye) */
internal object Json {
    fun parse(s: String): Any? = Reader(s).run { val v = value(); v }

    private class Reader(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            ws()
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> { i += 4; true }
                'f' -> { i += 5; false }
                'n' -> { i += 4; null }
                else -> num()
            }
        }
        fun obj(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>(); i++; ws()
            if (s[i] == '}') { i++; return m }
            while (true) {
                ws(); val k = str(); ws(); i++ // ':'
                m[k] = value(); ws()
                if (s[i] == ',') { i++; continue }
                i++; return m
            }
        }
        fun arr(): List<Any?> {
            val l = ArrayList<Any?>(); i++; ws()
            if (s[i] == ']') { i++; return l }
            while (true) {
                l += value(); ws()
                if (s[i] == ',') { i++; continue }
                i++; return l
            }
        }
        fun str(): String {
            val b = StringBuilder(); i++
            while (s[i] != '"') {
                if (s[i] == '\\') {
                    i++
                    when (s[i]) {
                        'n' -> b.append('\n'); 't' -> b.append('\t'); 'r' -> b.append('\r'); 'b' -> b.append('\b'); 'f' -> b.append('\u000c')
                        'u' -> { b.append(s.substring(i + 1, i + 5).toInt(16).toChar()); i += 4 }
                        else -> b.append(s[i])
                    }
                } else b.append(s[i])
                i++
            }
            i++; return b.toString()
        }
        fun num(): Double {
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            return s.substring(st, i).toDouble()
        }
    }

    fun write(v: Any?): String = StringBuilder().also { w(it, v) }.toString()

    private fun w(b: StringBuilder, v: Any?) {
        when (v) {
            null -> b.append("null")
            is String -> { b.append('"'); for (c in v) when {
                c == '"' -> b.append("\\\""); c == '\\' -> b.append("\\\\"); c == '\n' -> b.append("\\n"); c == '\r' -> b.append("\\r"); c == '\t' -> b.append("\\t")
                c < ' ' -> b.append(String.format("\\u%04x", c.code)); else -> b.append(c) }; b.append('"') }
            is Boolean, is Int, is Long -> b.append(v.toString())
            is Double -> b.append(if (v.isNaN() || v.isInfinite()) "null" else if (v == Math.floor(v) && Math.abs(v) < 1e15) v.toLong().toString() else v.toString())
            is Map<*, *> -> { b.append('{'); var first = true; for ((k, x) in v) { if (!first) b.append(','); first = false; w(b, k.toString()); b.append(':'); w(b, x) }; b.append('}') }
            is Iterable<*> -> { b.append('['); var first = true; for (x in v) { if (!first) b.append(','); first = false; w(b, x) }; b.append(']') }
            else -> w(b, v.toString())
        }
    }
}

/** Önerinin (ev, deplasman) sayılarına göre tutup tutmadığı: n x n bit tablosu, onaltılık (gol n=10, korner/kart n=30) */
fun testTable(r: com.mactahmin.app.core.Rec): String {
    val n = if (r.kind == "GOALS") 10 else 30
    val sb = StringBuilder()
    var acc = 0
    var bits = 0
    for (i in 0 until n) for (j in 0 until n) {
        acc = (acc shl 1) or (if (r.test(i, j)) 1 else 0)
        bits++
        if (bits == 4) { sb.append("0123456789abcdef"[acc]); acc = 0; bits = 0 }
    }
    if (bits > 0) sb.append("0123456789abcdef"[acc shl (4 - bits)])
    return sb.toString()
}
