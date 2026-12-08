package com.mactahmin.tools

import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.DataAssembler
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.ISTANBUL
import com.mactahmin.app.core.Media
import com.mactahmin.app.core.Names
import java.io.File
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZonedDateTime

/**
 * Bülten üreticisi: uygulamanın tahmin motorunu veri deposunun yerel kopyası üzerinde çalıştırır ve
 * her günün bültenini (maçlar, Türkçe adlar, tur bilgisi, tahminler, öneriler, canlı veri takım kimlikleri) JSON'a yazar.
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
    // 1) maç öncesi motoru: tahmin kayıtları (data/frozen) güncellenir; hata bülteni durdurmaz, kayıtta görünür
    try {
        val raw = DataAssembler.build(plan, { p -> File(dataDir, p).takeIf { it.isFile }?.readText() }, offline = false)
        println(Prematch.run(raw, dataDir, plan.cur, today))
    } catch (e: Exception) {
        System.err.println("UYARI tahmin kayıtları yazılamadı: $e")
        e.printStackTrace()
    }
    // 2) bülten: uygulamayla aynı yoldan (maç öncesi tahmin kayıttan)
    val data = DataAssembler.build(plan, { p -> File(dataDir, p).takeIf { it.isFile }?.readText() }, offline = false)
    val engine = Engine(data, today)

    // takım logoları (bülten ve puan durumu): lisanslı veri kaynağının görselleri, takım kütüphanesindeki
    // (data/teams.csv) kaynak kimliğinden
    val logos = teamLogos(data.teamInfo, dataDir)
    // maç bilgisi (stadyum, şehir, hakem): veri güncellemesinin maç ek bilgileri dosyası (−3..+7 gün)
    val venues = venueInfo(File(dataDir, "matchinfo/${plan.cur}.json"))
    val days = (-2L..7L).map { today.plusDays(it) }
    val index = ArrayList<Map<String, Any?>>()
    for (day in days) {
        val list = engine.calendar[day].orEmpty()
        val file = File(outDir, "$day.json")
        if (list.isEmpty()) { file.delete(); continue }
        val analyses = engine.dayAnalyses(day)
        val matches = analyses.sortedWith(compareBy({ it.comp.ordinal }, { it.match?.kickoff })).map { a ->
            matchJson(engine, a, logos, venues)
        }
        file.writeText(Json.write(mapOf("date" to day.toString(), "generated" to OffsetDateTime.now(ISTANBUL).toString(), "matches" to matches)))
        index += mapOf("date" to day.toString(), "count" to matches.size)
    }
    // tahmin türlerinin bugüne kadarki isabeti (kullanıcıyla açıkça paylaşılır): uygulama ve site aynı dosyayı okur
    var kindDays: List<Map<String, Any?>>? = null
    try {
        val rec = TrackRecordExport.run(data, engine, dataDir, today)
        kindDays = rec.days
        File(outDir, "record.json").writeText(Json.write(rec.summary))
        // türlerin öneri geçmişi (karnede açılır; ayrı dosya: sayaç küçük kalsın)
        File(outDir, "record_list.json").writeText(Json.write(rec.history))
        println("İsabet sayacı: ${rec.summary}")
    } catch (e: Exception) {
        System.err.println("UYARI isabet sayacı yazılamadı: $e")
    }
    // puan durumları ve kupa eşleşmeleri (sitede lig başlığına dokununca açılan sayfa)
    File(outDir, "tables.json").writeText(Json.write(tablesJson(engine, logos)))
    // tahmin karnesi (son 14 günün oynanmış maçları, gün gün; RecordPage.kt recordOf ile aynı sayım): sitede motor yok
    try {
        File(outDir, "karne.json").writeText(Json.write(karneJson(engine, TrackRecordExport.KARNE_DAYS.toInt(), kindDays)))
    } catch (e: Exception) {
        System.err.println("UYARI karne yazılamadı: $e")
    }
    // takım reytingleri (takım sayfasındaki REYTİNG kutucukları: Lig / Avrupa / Kupa; TeamPage.kt ile aynı değerler)
    try {
        val teams = (Competition.entries.filter { it.domestic }.flatMap { engine.teams(it) } +
            Competition.entries.filter { !it.domestic }.flatMap { c ->
                engine.cups[c]?.let { cup -> cup.table.map { it.team } + cup.groups.flatMap { g -> g.second.map { it.team } } }.orEmpty()
            } +
            engine.nationalTeams()).toSortedSet()
        val ratings = teams.associateWith { t ->
            listOfNotNull(
                engine.leagueRating(t)?.let { "l" to Math.round(it).toInt() },
                if (engine.euroElo.has(t)) "e" to Math.round(engine.euroElo[t]).toInt() else null,
                if (engine.cupElo.has(t)) "c" to Math.round(engine.cupElo[t]).toInt() else null,
                if (engine.nationalElo.has(t)) "n" to Math.round(engine.nationalElo[t]).toInt() else null,
            ).toMap()
        }.filterValues { it.isNotEmpty() }
        File(outDir, "ratings.json").writeText(Json.write(ratings))
    } catch (e: Exception) {
        System.err.println("UYARI reytingler yazılamadı: $e")
    }
    // hakem profilleri: bu sezon yönettikleri maçlar (bitmiş maç dosyalarından) ve atandıkları yaklaşan maçlar; ek istek yok
    try {
        File(outDir, "referees.json").writeText(Json.write(refereesJson(data.teamInfo, dataDir, plan.cur, today) { d, h, a ->
            listOf(d, d.plusDays(1)).firstOrNull { x -> engine.calendar[x].orEmpty().any { it.home == h && it.away == a } }
        }))
    } catch (e: Exception) {
        System.err.println("UYARI hakemler yazılamadı: $e")
    }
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

/** Takım adı (verideki ad) -> logo adresi: takım kütüphanesindeki kaynak kimliğinden (uygulamanın LogoService'iyle aynı). */
/** Takım adı -> logo: veri deposunun logo önbelleğinde varsa oradan, yoksa veri kaynağının görsel sunucusundan */
internal fun teamLogos(library: Map<String, com.mactahmin.app.core.TeamInfo>, dataDir: File? = null): Map<String, String> {
    val mirror = dataDir?.absoluteFile?.parentFile?.let { File(it, "logos/t") }
    return library.entries.mapNotNull { (name, t) ->
        t.apiId?.let { id -> name to if (mirror != null && File(mirror, "$id.png").isFile) Media.teamMirror(id) else Media.team(id) }
    }.toMap()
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
                    "zone" to engine.zone(c, i + 1)?.code,
                )
            }
            if (rows.isNotEmpty()) comps[c.code] = linkedMapOf(
                "title" to c.title, "country" to c.country, "kind" to "league", "rows" to rows,
                "zones" to engine.zoneLegend(c).map {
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
            // grup aşaması (Türkiye Kupası, milli turnuvalar): grup adı + puan tablosu
            val groups = if (c.localCup || c.national) cup.groups.map { (name, rows) ->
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
                "title" to c.title, "kind" to "cup", "local" to c.localCup, "national" to c.national.takeIf { it }, "country" to c.country,
                "table" to table, "ties" to ties, "groups" to groups,
            )
        }
    }
    return mapOf("generated" to OffsetDateTime.now(ISTANBUL).toString(), "comps" to comps)
}

/**
 * Tahmin karnesi: son [span] günün (bugün dahil) oynanmış maçlarında maç öncesi tahminlerin isabeti, gün gün.
 * Sayım uygulamanın karnesiyle (ui/RecordPage.kt recordOf) aynı: altın / ideal / sürpriz / joker, en güçlü tahmin
 * (liglere göre de), en olası maç sonucu, 2,5 gol. Her değer [tutan, değerlendirilen]; olasılık yazılmaz.
 * Türlerin sayımı [kindDays] varsa ondan (isabet sayacıyla ve öneri geçmişiyle aynı kayıt: kilitli kayıtta tür işareti
 * olmayan maçlar yeniden değerlendirilmiş hâliyle); yoksa motorun kaydından.
 */
internal fun karneJson(engine: Engine, span: Int, kindDays: List<Map<String, Any?>>? = null): Map<String, Any?> {
    val kinds = kindDays?.associateBy { it["date"] as String }
    val kindKeys = TrackRecordExport.KINDS
    val days = ArrayList<Map<String, Any?>>()
    var d = engine.today
    val from = engine.today.minusDays(span.toLong() - 1)
    while (!d.isBefore(from)) {
        val kd = kinds?.get(d.toString())
        if (kd != null || engine.calendar[d].orEmpty().any { it.played }) {
            val t = HashMap<String, IntArray>()
            val comps = LinkedHashMap<String, IntArray>()
            fun add(k: String, h: Boolean?, into: MutableMap<String, IntArray> = t) {
                if (h == null) return
                val c = into.getOrPut(k) { IntArray(2) }
                c[1]++; if (h) c[0]++
            }
            for (a in engine.dayAnalyses(d)) {
                val m = a.match ?: continue
                if (!m.played || a.limited) continue
                val hg = m.regHomeGoals ?: m.homeGoals ?: continue
                val ag = m.regAwayGoals ?: m.awayGoals ?: continue
                a.sim.recs.forEach { if (it.sure) add("gold", it.hit) }
                a.sim.surprise?.let { add("surprise", it.hit) }
                a.sim.joker?.let { add("joker", it.hit) }
                a.sim.ideal?.let { add("ideal", it.hit) }
                val best = a.sim.best?.hit
                add("best", best)
                if (best != null) add(a.comp.code, best, comps)
                val p = a.prediction
                val o = a.sim.outcomes
                val ph = o?.home ?: p.home; val pd = o?.draw ?: p.draw; val pa = o?.away ?: p.away
                val pick = when { ph >= pd && ph >= pa -> 1; pa > pd -> 2; else -> 0 }
                val actual = when { hg > ag -> 1; hg < ag -> 2; else -> 0 }
                add("result", pick == actual)
                add("goals", ((o?.over25 ?: p.over(2.5)) >= 0.5) == (hg + ag >= 3))
            }
            if (kinds != null) {
                kindKeys.forEach { t.remove(it) }
                kd?.forEach { (k, v) -> if (k in kindKeys) (v as List<*>).let { t[k] = intArrayOf(it[0] as Int, it[1] as Int) } }
            }
            if (t.values.any { it[1] > 0 }) {
                days += mapOf("date" to d.toString()) + t.mapValues { listOf(it.value[0], it.value[1]) } +
                    mapOf("byComp" to comps.mapValues { listOf(it.value[0], it.value[1]) })
            }
        }
        d = d.minusDays(1)
    }
    return mapOf("today" to engine.today.toString(), "span" to span, "days" to days)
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

/** Maç ek bilgileri dosyasından stadyum / şehir / hakem: anahtar "evApi|depApi", değer (tarih, [stadyum, şehir, hakem]) */
/**
 * Hakem adı karşılaştırma anahtarı (uygulamadaki Referees.key, site referee.js key ile aynı): ülke eki atılır, adın baş
 * harfi + soyadı ("Daniele Chiffi" ve "D. Chiffi" aynı kişi).
 */
internal fun refereeKey(raw: String): String {
    val name = raw.substringBefore(',')
    val folded = java.text.Normalizer.normalize(name.trim().lowercase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace('ı', 'i')
    val parts = folded.split(Regex("[\\s.]+")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return ""
    if (parts.size == 1) return parts[0]
    return parts.first().take(1) + " " + parts.last()
}

/**
 * Hakemler: anahtar -> {n: ad (en uzun yazım), c: ülke, m: bitmiş maçlar, u: yaklaşan maçlar}.
 * Bitmiş maç satırı: [Londra tarihi, yarışma, ev, deplasman, ev golü, dep golü, ev sarı, dep sarı, ev kırmızı, dep kırmızı, penaltı, faul,
 *   VAR [toplam, gol iptali, penaltı kararı, kart kararı] (VAR kullanılmayan turnuvada null)]
 * (takım adları motorun adı; sayı bilinmiyorsa null). Yaklaşan maç satırı: [tarih, ev, deplasman].
 */
internal fun refereesJson(
    library: Map<String, com.mactahmin.app.core.TeamInfo>, dataDir: File, season: String, today: LocalDate,
    /** Londra tarihi + takımlar → Türkiye tarihi (motorun takvimi; gece yarısından sonraki maçlar ertesi güne geçer) */
    trDate: (LocalDate, String, String) -> LocalDate? = { _, _, _ -> null },
): Map<String, Any?> {
    val byApi = library.entries.mapNotNull { (n, t) -> t.apiId?.let { it.toLong() to n } }.toMap()
    class Ref(var name: String, var country: String?) {
        val games = ArrayList<List<Any?>>()
        val upcoming = ArrayList<List<Any?>>()
    }
    val refs = HashMap<String, Ref>()
    val varComps = HashSet<String>()
    fun ref(raw: String): Ref? {
        val k = refereeKey(raw).takeIf { it.isNotBlank() } ?: return null
        val n = raw.substringBefore(',').trim()
        val c = raw.substringAfter(',', "").trim().takeIf { it.isNotEmpty() }
        val r = refs.getOrPut(k) { Ref(n, c) }
        if (n.length > r.name.length) r.name = n
        if (r.country == null && c != null) r.country = c
        return r
    }
    fun num(x: Any?) = (x as? Number)?.toInt()
    val files = File(dataDir, "match/$season").listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }
    for (f in files) {
        val o = runCatching { Json.parse(f.readText()) as? Map<*, *> }.getOrNull() ?: continue
        val raw = (o["ref"] as? String)?.takeIf { it.isNotBlank() } ?: continue
        val r = ref(raw) ?: continue
        val h = (o["h"] as? List<*>) ?: continue
        val a = (o["a"] as? List<*>) ?: continue
        val hId = (h.getOrNull(0) as? Number)?.toLong() ?: continue
        val aId = (a.getOrNull(0) as? Number)?.toLong() ?: continue
        val home = byApi[hId] ?: (h.getOrNull(1) as? String) ?: continue
        val away = byApi[aId] ?: (a.getOrNull(1) as? String) ?: continue
        val g = o["g"] as? List<*>
        val st = o["s"] as? Map<*, *>
        fun stat(id: Long, k: String) = num((st?.get(id.toString()) as? Map<*, *>)?.get(k))
        val ev = (o["ev"] as? List<*>).orEmpty().mapNotNull { it as? List<*> }
        fun cards(id: Long, detail: String) = ev.count { (it.getOrNull(2) as? Number)?.toLong() == id && it.getOrNull(3) == "Card" && it.getOrNull(4) == detail }
        // penaltılar (atılan + kaçan); seri penaltılar sayılmaz (120. dakikada üçten fazla penaltı)
        val pens = ev.filter { it.getOrNull(3) == "Goal" && (it.getOrNull(4) == "Penalty" || it.getOrNull(4) == "Missed Penalty") }
        val shootout = pens.count { num(it.getOrNull(0)) == 120 && it.getOrNull(1) == null } > 2
        val penCount = pens.count { !(shootout && num(it.getOrNull(0)) == 120 && it.getOrNull(1) == null) }
        val fouls = listOfNotNull(stat(hId, "fo"), stat(aId, "fo")).takeIf { it.size == 2 }?.sum()
        // VAR kararları (olay türü "Var"): [toplam, gol iptali, penaltı kararı, kart kararı]; VAR'sız turnuvada null (sonra)
        val vars = ev.filter { it.getOrNull(3) == "Var" }.map { (it.getOrNull(4) as? String).orEmpty() }
        if (vars.isNotEmpty()) (o["c"] as? String)?.let { varComps += it }
        val varRow = listOf(
            vars.size,
            vars.count { it == "Goal cancelled" },
            vars.count { it.startsWith("Penalty") },
            vars.count { it.startsWith("Card") || it == "Red card cancelled" || it == "Original decision changed" },
        )
        val day = f.name.take(10)
        r.games += listOf(
            runCatching { trDate(LocalDate.parse(day), home, away)?.toString() }.getOrNull() ?: day, o["c"], home, away, num(g?.getOrNull(0)), num(g?.getOrNull(1)),
            stat(hId, "yc") ?: cards(hId, "Yellow Card"), stat(aId, "yc") ?: cards(aId, "Yellow Card"),
            stat(hId, "rc") ?: cards(hId, "Red Card"), stat(aId, "rc") ?: cards(aId, "Red Card"),
            penCount, fouls, varRow,
        )
    }
    // VAR'ın hiç görünmediği turnuvalarda (VAR kullanılmıyor) VAR sütunu boş: ortalamaya katılmaz
    for (r in refs.values) for (i in r.games.indices) {
        val g = r.games[i]
        if (g[1] !in varComps) r.games[i] = g.toMutableList().also { it[12] = null }
    }
    // atandıkları yaklaşan maçlar (maç ek bilgileri: −3..+7 gün)
    val info = File(dataDir, "matchinfo/$season.json")
    if (info.isFile) {
        val fx = (runCatching { Json.parse(info.readText()) }.getOrNull() as? Map<*, *>)?.get("fx") as? Map<*, *>
        fx?.values?.forEach { v ->
            val o = v as? Map<*, *> ?: return@forEach
            val raw = (o["ref"] as? String)?.takeIf { it.isNotBlank() } ?: return@forEach
            val d = runCatching { LocalDate.parse(o["d"].toString()) }.getOrNull() ?: return@forEach
            if (d.isBefore(today)) return@forEach
            val home = byApi[(o["h"] as? Number)?.toLong()] ?: return@forEach
            val away = byApi[(o["a"] as? Number)?.toLong()] ?: return@forEach
            val r = ref(raw) ?: return@forEach
            val tr = (runCatching { trDate(d, home, away) }.getOrNull() ?: d).toString()
            if (r.games.none { it[0] == tr && it[2] == home }) r.upcoming += listOf(tr, home, away)
        }
    }
    return mapOf(
        "season" to season,
        "refs" to refs.toSortedMap().mapValues { (_, r) ->
            mapOf("n" to r.name, "c" to r.country, "m" to r.games, "u" to r.upcoming.sortedBy { it[0].toString() })
        },
    )
}

private fun venueInfo(f: File): Map<String, List<Pair<LocalDate, List<String?>>>> {
    if (!f.isFile) return emptyMap()
    val fx = (runCatching { Json.parse(f.readText()) }.getOrNull() as? Map<*, *>)?.get("fx") as? Map<*, *> ?: return emptyMap()
    val out = HashMap<String, MutableList<Pair<LocalDate, List<String?>>>>()
    for (v in fx.values) {
        val o = v as? Map<*, *> ?: continue
        val d = runCatching { LocalDate.parse(o["d"].toString()) }.getOrNull() ?: continue
        fun str(k: String) = (o[k] as? String)?.takeIf { it.isNotBlank() }
        val h = (o["h"] as? Number)?.toLong() ?: continue
        val a = (o["a"] as? Number)?.toLong() ?: continue
        val key = "$h|$a"
        out.getOrPut(key) { ArrayList() } += d to listOf(str("ven"), str("city"), str("ref"))
    }
    return out
}

private fun matchJson(engine: Engine, a: Analysis, logos: Map<String, String>, venues: Map<String, List<Pair<LocalDate, List<String?>>>> = emptyMap()): Map<String, Any?> {
    val m = a.match
    val p = a.prediction
    val ls = p.likelyScore
    // dosyadaki tarih Londra günü: gece maçında Türkiye günüyle bir gün kayabilir
    val ven = m?.let { mm ->
        val h = engine.data.teamInfo[a.home]?.apiId ?: return@let null
        val aw = engine.data.teamInfo[a.away]?.apiId ?: return@let null
        venues["$h|$aw"]?.firstOrNull { kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(it.first, mm.date)) <= 1 }?.second
    }
    return linkedMapOf(
        "key" to a.key,
        "comp" to a.comp.code,
        "compTitle" to a.comp.title,
        "domestic" to a.comp.domestic,
        // Avrupa kupasında Türk takımı: maç listesinde "Türk takımları" bölümünde
        "tr" to engine.turkishEuro(a),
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
        // maç bilgisi (uygulamada Tahminler sekmesinin başındaki kart): stadyum, şehir, hakem, Türkiye yayıncısı
        "venue" to ven?.get(0),
        "city" to ven?.get(1),
        "referee" to ven?.get(2),
        "played" to (m?.played == true),
        "hg" to m?.homeGoals?.takeIf { m.played },
        "ag" to m?.awayGoals?.takeIf { m.played },
        // uzatmaya giden kupa maçında 90 dakikanın skoru (forumda paylaşılan tahminler buna göre değerlendirilir)
        "rhg" to m?.regHomeGoals?.takeIf { m.played },
        "rag" to m?.regAwayGoals?.takeIf { m.played },
        // canlı veri kaynağındaki takım kimlikleri: site canlı skoru bunlarla eşleştirir
        "ha" to engine.data.teamInfo[a.home]?.apiId,
        "aa" to engine.data.teamInfo[a.away]?.apiId,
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
                "family" to r.family, "label" to r.label, "p" to pct(r.prob), "hit" to r.hit,
                // sitede sonuç sonradan (canlı veriden) değerlendirilebilsin: tür ve (ev, dep) sayılarına göre tutma tablosu
                "kind" to r.kind, "t" to testTable(r),
                // emin tahmin (Confidence): sitede ayrı kart
                "sure" to r.sure,
            )
        },
        // sürpriz tahmin (Surprise): oranı yüksek seçeneklerin en olasısı; sitede kendi kartında (oran gösterilmez)
        "surprise" to a.sim.surprise?.let { r ->
            linkedMapOf("family" to r.family, "label" to r.label, "p" to pct(r.prob), "hit" to r.hit, "kind" to r.kind, "t" to testTable(r))
        },
        // joker: oranı yüksek, olasılığı %20-30 seçeneklerin en olasısı (sürprizin altında kendi kartında)
        "joker" to a.sim.joker?.let { r ->
            linkedMapOf("family" to r.family, "label" to r.label, "p" to pct(r.prob), "hit" to r.hit, "kind" to r.kind, "t" to testTable(r))
        },
        // ideal tahmin (Ideal): oranı ≥1,40 seçeneklerin tutması en olası olanı (altının altında kendi kartında)
        "ideal" to a.sim.ideal?.let { r ->
            linkedMapOf("family" to r.family, "label" to r.label, "p" to pct(r.prob), "hit" to r.hit, "kind" to r.kind, "t" to testTable(r))
        },
    )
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

/**
 * Maç öncesi motoru: tahmin kayıtları (data/frozen/<sezon>/, bkz. core/Frozen.kt).
 *  - Başlamamış maç (önümüzdeki [AHEAD_DAYS] gün): her çalışmada yeniden hesaplanır ve bekleyenlere (open.csv) yazılır.
 *    15 dakikalık maç öncesi görevinin (veri deposunda prematch.py) son oranları ve açıklanan ilk 11'ler kullanılır.
 *  - Maç başladı: son bekleyen kayıt hiç değiştirilmeden kilitlenir (<KOD>.csv); bir daha hesaplanmaz.
 *    Bekleyen kaydı olmayan başlamış maç (ör. ilk çalışma) maç öncesi tahminiyle bir kez kilitlenir.
 */
internal object Prematch {
    const val AHEAD_DAYS = 8L

    private class Info(val comp: String, val kickoff: java.time.LocalDateTime, val home: String, val away: String,
                       val book: Map<String, Double>, val homeXi: List<String>, val awayXi: List<String>)

    fun run(data: com.mactahmin.app.core.DataSet, dataDir: File, cur: String, today: LocalDate,
            now: java.time.LocalDateTime = java.time.LocalDateTime.now(ISTANBUL)): String {
        val F = com.mactahmin.app.core.Frozen
        val engine = Engine(data, today, useRecords = false)
        val dir = File(dataDir, "frozen/$cur")
        val locked = HashMap<Competition, java.util.TreeMap<String, com.mactahmin.app.core.FrozenPrediction>>()
        for (c in Competition.entries) File(dir, "${c.code}.csv").takeIf { it.isFile }?.let { f ->
            locked[c] = java.util.TreeMap(F.parse(f.readText()))
        }
        val prevOpen = File(dir, "${F.OPEN}.csv").takeIf { it.isFile }?.let { F.parse(it.readText()) }.orEmpty()
        val infos = readInfos(File(dataDir, "prematch/$cur.csv"))
        val matches = (data.league.values.flatten() + data.fixtures + data.euro + data.cup).filter { it.season == cur }
            .groupBy { it.key }.values.map { same -> same.firstOrNull { it.played } ?: same.first() }
        val horizon = now.plusDays(AHEAD_DAYS)
        val open = java.util.TreeMap<String, com.mactahmin.app.core.FrozenPrediction>()
        var kept = 0; var lockedNow = 0; var updated = 0; var withXi = 0; var withLate = 0
        for (m in matches) {
            if (!engine.predictable(m)) continue
            val started = m.played || !m.kickoff.isAfter(now)
            val map = locked.getOrPut(m.comp) { java.util.TreeMap() }
            if (started) {
                if (m.key in map) { kept++; continue }
                map[m.key] = prevOpen[m.key] ?: com.mactahmin.app.core.Frozen.of(engine.analyze(m))
                lockedNow++
            } else if (m.kickoff.isBefore(horizon)) {
                val info = infoFor(data, infos, m)
                var x = m
                info?.book?.takeIf { it.isNotEmpty() }?.let { b -> com.mactahmin.app.core.MarketBook.odds(b)?.let { x = m.copy(odds = it); withLate++ } }
                var a = engine.analyze(x)
                if (info != null && info.homeXi.size >= 10 && info.awayXi.size >= 10) {
                    val xh = xi(dataDir, cur, data.teamInfo[m.home]?.id, info.homeXi, m.date)
                    val xa = xi(dataDir, cur, data.teamInfo[m.away]?.id, info.awayXi, m.date)
                    if (xh != null && xa != null) { a = engine.withLineups(a, xh, xa); withXi++ }
                }
                open[m.key] = com.mactahmin.app.core.Frozen.of(a)
                updated++
            }
        }
        dir.mkdirs()
        for ((c, map) in locked) if (map.isNotEmpty()) writeIfChanged(File(dir, "${c.code}.csv"), F.write(map))
        writeIfChanged(File(dir, "${F.OPEN}.csv"), F.write(open))
        return "Maç öncesi motoru: $kept kilitli, $lockedNow yeni kilitlendi, $updated yaklaşan maç " +
            "($withLate son oranla, $withXi ilk 11 ile)"
    }

    private fun writeIfChanged(file: File, text: String) {
        if (file.isFile && file.readText() == text) return
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    private fun readInfos(file: File): List<Info> {
        if (!file.isFile) return emptyList()
        return com.mactahmin.app.core.Csv.parse(file.readText()).mapNotNull { r ->
            val ko = runCatching { java.time.OffsetDateTime.parse(r["Kickoff"]).atZoneSameInstant(ISTANBUL).toLocalDateTime() }.getOrNull()
                ?: return@mapNotNull null
            Info(r["Comp"].orEmpty(), ko, r["HomeApi"].orEmpty(), r["AwayApi"].orEmpty(),
                com.mactahmin.app.core.MarketBook.parse(r["Mk"]),
                r["HomeXI"].orEmpty().split(';').filter { it.isNotBlank() },
                r["AwayXI"].orEmpty().split(';').filter { it.isNotBlank() })
        }
    }

    /** Maçın maç öncesi bilgisi: aynı yarışma, aynı takımlar (veri kaynağı kimliği), başlama saati 1 gün içinde */
    private fun infoFor(data: com.mactahmin.app.core.DataSet, infos: List<Info>, m: com.mactahmin.app.core.Match): Info? {
        val h = data.teamInfo[m.home]?.apiId?.toString() ?: return null
        val a = data.teamInfo[m.away]?.apiId?.toString() ?: return null
        return infos.firstOrNull {
            it.comp == m.comp.code && it.home == h && it.away == a &&
                kotlin.math.abs(java.time.Duration.between(it.kickoff, m.kickoff).toHours()) < 24
        }
    }

    /** Kadro gücü: uygulamadaki hesapla aynı (data/players/<sezon>/team/<id>.json "log" satırları, LineupEffect.xi) */
    fun xi(dataDir: File, season: String, teamId: String?, starters: List<String>, before: LocalDate): Double? {
        val f = teamId?.let { File(dataDir, "players/$season/team/$it.json") }?.takeIf { it.isFile } ?: return null
        val js = Json.parse(f.readText()) as? Map<*, *> ?: return null
        val byEvent = HashMap<String, Pair<LocalDate, HashMap<String, Int>>>()
        for (p in js["players"] as? List<*> ?: emptyList<Any>()) {
            val pm = p as? Map<*, *> ?: continue
            val id = pm["id"]?.toString()?.takeIf { it.isNotBlank() } ?: continue
            for (g in pm["log"] as? List<*> ?: emptyList<Any>()) {
                val row = g as? List<*> ?: continue
                if (row.size < 18) continue
                val date = runCatching { LocalDate.parse(row[1].toString()) }.getOrNull() ?: continue
                if (row[3]?.toString() != teamId || !date.isBefore(before)) continue
                val min = (row[9] as? Number)?.toInt()?.takeIf { it in 1..130 } ?: 0
                byEvent.getOrPut(row[0].toString()) { date to HashMap() }.second[id] = min
            }
        }
        val recent = byEvent.entries.sortedWith(compareBy({ it.value.first }, { it.key })).map { it.value.second }
        return com.mactahmin.app.core.LineupEffect.xi(starters, recent)
    }
}

/**
 * Bugüne kadarki isabet: tahminlerin başladığı tarihten ([Engine.PREDICTIONS_SINCE]) bu yana biten bütün maçlarda
 * altın / sürpriz / joker tahminlerin kaçı tuttu. Kayıt bu alanlarla kilitlenmişse (FrozenPrediction.tracked) kilitli
 * kayıt, değilse (alanlar eklenmeden önceki maçlar) motor aynı maçı yalnızca maç öncesi verilerle yeniden
 * değerlendirir; bu sonuçlar bir kez hesaplanıp data/frozen/record_base.csv'de saklanır (her çalışmada yeniden değil).
 */
internal object TrackRecordExport {
    /** Türler (record.json ve record_list.json anahtarları), sayaç satırındaki sırasıyla */
    val KINDS = listOf("gold", "surprise", "joker", "ideal")

    /** Öneri geçmişinin kapsadığı gün sayısı (bugün dahil) */
    const val HISTORY_DAYS = 7L

    /** Sıradaki tahminlerin kapsadığı gün sayısı (bugünden sonra; bültenle aynı) */
    const val UPCOMING_DAYS = 7L

    /** Satırın 7. alanı: başlama zamanı (Türkiye saati, "2026-12-07T20:00"); sıralama ve saat için */
    private val KICK = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    /** Karnenin gün gün tür sayımının kapsadığı gün sayısı (bugün dahil; karnede "Son 14 gün") */
    const val KARNE_DAYS = 14L

    /** Bir maçın sayaç kaydı: türlere göre (tuttu mu, öneri) */
    private class Row(val marks: List<String>, val labels: List<String>) {
        /** record_base.csv değeri: "1,0,,1|altın|sürpriz|joker|ideal" */
        fun encode() = marks.joinToString(",") + "|" + labels.joinToString("|") { it.replace('|', '/') }

        companion object {
            /** eski biçimdeki satır (ideal ve öneri adları yok) null: yeniden değerlendirilir */
            fun decode(v: String): Row? {
                val parts = v.split('|')
                if (parts.size != 5) return null
                val m = parts[0].split(',')
                return if (m.size == 4) Row(m, parts.drop(1)) else null
            }

            fun of(a: Analysis): Row {
                val recs = listOf(a.sim.recs.firstOrNull { it.sure }, a.sim.surprise, a.sim.joker, a.sim.ideal)
                return Row(recs.map { r -> when (r?.hit) { true -> "1"; false -> "0"; null -> "" } }, recs.map { it?.label.orEmpty() })
            }

            val EMPTY = Row(listOf("", "", "", ""), listOf("", "", "", ""))
        }
    }

    class Result(val summary: Map<String, Any?>, val history: Map<String, Any?>, val days: List<Map<String, Any?>>)

    fun run(data: com.mactahmin.app.core.DataSet, engine: Engine, dataDir: File, today: LocalDate): Result {
        val baseFile = File(dataDir, "frozen/record_base.csv")
        val base = java.util.TreeMap<String, String>()
        if (baseFile.isFile) baseFile.readLines().drop(1).forEach { l -> l.indexOf(',').takeIf { it > 0 }?.let { base[l.substring(0, it)] = l.substring(it + 1) } }
        val fresh by lazy { Engine(data, today, useRecords = false) }
        val matches = (data.league.values.flatten() + data.fixtures + data.euro + data.cup)
            .filter { it.played && engine.predictable(it) }
            .groupBy { it.key }.values.map { it.first() }
            .sortedWith(compareByDescending<com.mactahmin.app.core.Match> { it.kickoff }.thenBy { it.key })
        val n = IntArray(4); val hit = IntArray(4)
        // öneri geçmişi (karnede türe dokununca): son 7 gün + bitmemiş maçlar (dünden bültenin son gününe);
        // [tarih, yarışma, ev, deplasman, öneri, tuttu 1 / tutmadı 0 / bekliyor null, başlama "2026-12-07T20:00"]
        val history = KINDS.map { ArrayList<List<Any?>>() }
        val next = KINDS.map { ArrayList<List<Any?>>() }
        val historyFrom = today.minusDays(HISTORY_DAYS - 1)
        // karne: türlerin gün gün isabeti (sayaçla aynı kayıttan; kilitli kayıtta tür işareti olmayan günler de)
        val karneFrom = today.minusDays(KARNE_DAYS - 1)
        val perDay = java.util.TreeMap<LocalDate, Array<IntArray>>(compareByDescending { it })
        // bitmemiş maçlar: dünden (gece süren / sonucu henüz gelmemiş) bültenin son gününe kadar (karnede "Sıradaki tahminler")
        // sonucu olan maçın eski fikstür satırı bekleyen sayılmaz (aynı maç iki bölümde görünmesin)
        val playedKeys = matches.mapTo(HashSet()) { it.key }
        val pending = (data.league.values.flatten() + data.fixtures + data.euro + data.cup)
            .filter { !it.played && it.key !in playedKeys && !it.timeTbd && it.kickoff.toLocalDate() in today.minusDays(1)..today.plusDays(UPCOMING_DAYS) && engine.predictable(it) }
            .groupBy { it.key }.values.map { it.first() }
            .sortedWith(compareByDescending<com.mactahmin.app.core.Match> { it.kickoff }.thenBy { it.key })
        for (m in pending) try {
            val a = engine.analyze(m)
            if (a.limited) continue
            Row.of(a).labels.forEachIndexed { i, l ->
                // yarından sonrası ayrı alanda ("next"): eski sürümler yalnızca dünü ve bugünü görür (listeleri uzamaz)
                if (l.isNotEmpty()) (if (m.kickoff.toLocalDate().isAfter(today)) next[i] else history[i]) +=
                    listOf(m.kickoff.toLocalDate().toString(), m.comp.code, Names.display(m.home), Names.display(m.away), l, null, KICK.format(m.kickoff))
            }
        } catch (e: Exception) {
            System.err.println("öneri geçmişi: ${m.key} atlandı: $e")
        }
        var added = 0
        for (m in matches) {
            // Tek bir maçta hata olursa sayaç durmaz, o maç atlanır.
            val row: Row = try {
                val f = engine.frozenFor(m)
                // yeniden değerlendirme (kilitli kaydı olmayan maç; ideal sütunu eklenmeden önce yazılmış satır da)
                fun baseRow(): Row = base[m.key]?.let { Row.decode(it) } ?: run {
                    val a = fresh.analyze(m)
                    (if (a.limited) Row.EMPTY else Row.of(a)).also { base[m.key] = it.encode(); added++ }
                }
                if (f != null && f.tracked) {
                    val a = engine.analyze(m)
                    if (a.limited) continue
                    val locked = Row.of(a)
                    if (f.idealTracked) locked else {
                        // ideal tahmin alanı olmadan kilitlenen kayıt: ideal yeniden değerlendirmeden
                        val b = baseRow()
                        Row(locked.marks.take(3) + b.marks[3], locked.labels.take(3) + b.labels[3])
                    }
                } else baseRow()
            } catch (e: Exception) {
                System.err.println("isabet sayacı: ${m.key} atlandı: $e"); continue
            }
            row.marks.forEachIndexed { i, v ->
                if (v.isEmpty()) return@forEachIndexed
                n[i]++
                if (v == "1") hit[i]++
                val day = m.kickoff.toLocalDate()
                if (!day.isBefore(karneFrom) && !day.isAfter(today)) perDay.getOrPut(day) { Array(4) { IntArray(2) } }[i].let { c -> c[1]++; if (v == "1") c[0]++ }
                if (!m.kickoff.toLocalDate().isBefore(historyFrom))
                    history[i] += listOf(m.kickoff.toLocalDate().toString(), m.comp.code, Names.display(m.home), Names.display(m.away), row.labels[i], if (v == "1") 1 else 0, KICK.format(m.kickoff))
            }
        }
        if (added > 0) {
            baseFile.parentFile.mkdirs()
            baseFile.writeText("Key,Row\n" + base.entries.joinToString("") { "${it.key},${it.value}\n" })
        }
        val since = Engine.PREDICTIONS_SINCE.toLocalDate().toString()
        val summary = linkedMapOf<String, Any?>("since" to since)
        KINDS.forEachIndexed { i, k -> summary[k] = mapOf("n" to n[i], "hit" to hit[i]) }
        val list = linkedMapOf<String, Any?>("since" to since)
        // yeniden eskiye başlama saatine göre (eski sürümler ardışık günleri gruplar: aynı gün başlığı iki kez çıkmasın)
        history.forEach { h -> h.sortWith(compareByDescending<List<Any?>> { it[6] as String }.thenBy { it[1] as String }.thenBy { it[2] as String }) }
        next.forEach { h -> h.sortWith(compareBy<List<Any?>> { it[6] as String }.thenBy { it[1] as String }.thenBy { it[2] as String }) }
        KINDS.forEachIndexed { i, k -> list[k] = history[i] }
        // önümüzdeki günlerin (yarından bültenin son gününe) önerileri: karnede "Sıradaki tahminler"
        list["next"] = linkedMapOf<String, Any?>().also { o -> KINDS.forEachIndexed { i, k -> o[k] = next[i] } }
        // gün gün tür sayımı (karne: uygulama bu listeden, site karne.json'dan okur): [{date, gold: [tutan, sayılan], ...}]
        val days = perDay.map { (d, c) ->
            linkedMapOf<String, Any?>("date" to d.toString()).also { o -> KINDS.forEachIndexed { i, k -> if (c[i][1] > 0) o[k] = listOf(c[i][0], c[i][1]) } }
        }
        list["days"] = days
        return Result(summary, list, days)
    }
}
