package com.mactahmin.app.core

/**
 * Kilitli (dondurulmuş) maç öncesi tahminler: data/frozen/<sezon>/<KOD>.csv.
 *
 * Veri güncellemesi (bülten üreticisi, tools/bulletin/Export.kt) her çalıştığında başlamamış maçların tahminini yazar;
 * maç başladıktan sonra kayıt bir daha değişmez. Uygulama ve site oynanmış maçın tahminini yeniden hesaplamaz,
 * bu kaydı gösterir: maçtan önce gösterilen tahmin, motor ya da veri sonradan değişse de hiç değişmez.
 * (Canlı simülasyon bundan bağımsızdır.)
 */
class FrozenPrediction(
    val lambdaHome: Double,
    val lambdaAway: Double,
    /** korner / kart: (ev, deplasman, dağılım) */
    val corners: Triple<Double, Double, Double>?,
    val cards: Triple<Double, Double, Double>?,
    val method: String,
    val runs: Int,
    val goalHome: Double,
    val goalAway: Double,
    val outcomes: Outcomes?,
    val recs: List<FrozenRec>,
    val homeRating: TeamRating?,
    val awayRating: TeamRating?,
    val limited: Boolean,
    val market: MarketView?,
    /** Canlı motorun girdisi: yalnızca bizim modelimizin beklentileri (piyasa katılmamış) */
    val model: ModelView? = null,
    /** İlk 11'e göre güncellendiyse kadro gücü (ev, deplasman) */
    val lineupXi: Pair<Double, Double>? = null,
    /** Sürpriz tahmin ([Surprise]); 6 Aralık 2026'dan önceki kayıtlarda yok */
    val surprise: FrozenRec? = null,
    /** Joker ([Surprise]); 6 Aralık 2026'dan önceki kayıtlarda yok */
    val joker: FrozenRec? = null,
    /** Kayıt altın / sürpriz / joker alanlarıyla mı yazıldı (Joker sütunlu dosya): isabet sayacı bunu kullanır */
    val tracked: Boolean = false,
    /** İdeal tahmin ([Ideal]); 6 Aralık 2026'dan önceki kayıtlarda yok */
    val ideal: FrozenRec? = null,
    /** Kayıt ideal tahmin alanıyla yazıldı (Tracked "2"): ideal tahminin isabeti de kilitli kayıttan sayılır */
    val idealTracked: Boolean = false,
)

/** Kilitli öneri: [key] seçeneğin kodu ([Simulator.testFor]); tutup tutmadığı maç sonucundan hesaplanır */
class FrozenRec(
    val family: String, val label: String, val prob: Double, val kind: String, val key: String, val odds: Double?,
    /** Emin tahmin ([Confidence]); eski kayıtlarda alan yok (false) */
    val sure: Boolean = false,
)

object Frozen {
    /** Kilitli tahminlerin başladığı sezon (öncesi yeniden hesaplanır) */
    const val FROM_SEASON = "2627"

    /** Maç başlayana kadar güncellenen (henüz kilitlenmemiş) tahminler: data/frozen/<sezon>/open.csv */
    const val OPEN = "open"

    const val VERSION = 1
    private val HEADER = listOf(
        "Key", "V", "LH", "LA", "Corners", "Cards", "Method", "Runs", "GH", "GA", "Outcomes", "Recs",
        "HomeRating", "AwayRating", "Limited", "Market", "Model", "Lineup", "Surprise", "Joker", "Tracked", "Ideal",
    )

    fun of(a: Analysis): FrozenPrediction = FrozenPrediction(
        tracked = true, idealTracked = true,
        ideal = a.sim.ideal?.let { FrozenRec(it.family, it.label, it.prob, it.kind, it.key ?: "", it.odds) },
        lambdaHome = a.prediction.lambdaHome, lambdaAway = a.prediction.lambdaAway,
        corners = a.corners?.let { Triple(it.home, it.away, it.dispersion) },
        cards = a.cards?.let { Triple(it.home, it.away, it.dispersion) },
        method = a.method, runs = a.sim.runs, goalHome = a.sim.goalHome, goalAway = a.sim.goalAway,
        outcomes = a.sim.outcomes,
        recs = a.sim.recs.map { FrozenRec(it.family, it.label, it.prob, it.kind, it.key ?: "", it.odds, it.sure) },
        homeRating = a.homeRating, awayRating = a.awayRating, limited = a.limited, market = a.market,
        model = a.model, lineupXi = a.lineupXi,
        surprise = a.sim.surprise?.let { FrozenRec(it.family, it.label, it.prob, it.kind, it.key ?: "", it.odds) },
        joker = a.sim.joker?.let { FrozenRec(it.family, it.label, it.prob, it.kind, it.key ?: "", it.odds) },
    )

    // --- yazma / okuma (CSV; alt alanlar ';', öneriler '|', öneri alanları '~' ile ayrılır)
    private fun d(x: Double): String = x.toString()
    private fun dd(s: String): Double? = s.toDoubleOrNull()?.takeIf { it.isFinite() }
    private fun triple(t: Triple<Double, Double, Double>?) = t?.let { "${d(it.first)};${d(it.second)};${d(it.third)}" } ?: ""
    private fun rating(r: TeamRating?) = r?.let { "${d(it.attack)};${d(it.defence)};${d(it.weight)}" } ?: ""
    private fun quote(s: String): String = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    private fun clean(s: String) = s.replace('|', '/').replace('~', '-').replace('\n', ' ')

    fun line(key: String, p: FrozenPrediction): String = listOf(
        key, VERSION.toString(), d(p.lambdaHome), d(p.lambdaAway), triple(p.corners), triple(p.cards), p.method,
        p.runs.toString(), d(p.goalHome), d(p.goalAway),
        p.outcomes?.let { o -> listOf(o.home, o.draw, o.away, o.over15, o.over25, o.over35, o.btts).joinToString(";") { d(it) } } ?: "",
        p.recs.joinToString("|") { recField(it) },
        rating(p.homeRating), rating(p.awayRating), if (p.limited) "1" else "",
        p.market?.let { m -> listOf(m.lambdaHome, m.lambdaAway, m.corners, m.cards).joinToString(";") { it?.let(::d) ?: "" } } ?: "",
        p.model?.let { m -> "${d(m.lambdaHome)};${d(m.lambdaAway)};${triple(m.corners?.let { Triple(it.home, it.away, it.dispersion) }).replace(';', ':')};${triple(m.cards?.let { Triple(it.home, it.away, it.dispersion) }).replace(';', ':')}" } ?: "",
        p.lineupXi?.let { "${d(it.first)};${d(it.second)}" } ?: "",
        p.surprise?.let { recField(it) } ?: "",
        p.joker?.let { recField(it) } ?: "",
        if (p.idealTracked) "2" else if (p.tracked) "1" else "",
        p.ideal?.let { recField(it) } ?: "",
    ).joinToString(",") { quote(it) }

    private fun recField(r: FrozenRec): String =
        listOf(clean(r.family), clean(r.label), d(r.prob), r.kind, r.key, r.odds?.let { d(it) } ?: "")
            .plus(if (r.sure) listOf("1") else emptyList()).joinToString("~")

    private fun parseRec(e: String): FrozenRec? {
        val f = e.split('~')
        // 7. alan: emin tahmin (sonradan eklendi; eski satırlarda 6 alan)
        if (f.size != 6 && f.size != 7) return null
        return FrozenRec(f[0], f[1], dd(f[2]) ?: return null, f[3], f[4], dd(f[5]), f.getOrNull(6) == "1")
    }

    fun write(rows: Map<String, FrozenPrediction>): String = buildString {
        append(HEADER.joinToString(",")).append('\n')
        for ((k, p) in rows.toSortedMap()) append(line(k, p)).append('\n')
    }

    private fun parseTriple(s: String?): Triple<Double, Double, Double>? {
        val p = s?.split(';')?.takeIf { it.size == 3 } ?: return null
        return Triple(dd(p[0]) ?: return null, dd(p[1]) ?: return null, dd(p[2]) ?: return null)
    }

    private fun parseRating(s: String?): TeamRating? = parseTriple(s)?.let { TeamRating(it.first, it.second, it.third) }

    fun parse(text: String): Map<String, FrozenPrediction> {
        val out = HashMap<String, FrozenPrediction>()
        for (r in Csv.parse(text)) {
            val key = r["Key"]?.takeIf { it.isNotBlank() } ?: continue
            if (r["V"]?.toIntOrNull() != VERSION) continue
            val lh = dd(r["LH"].orEmpty()) ?: continue
            val la = dd(r["LA"].orEmpty()) ?: continue
            val o = r["Outcomes"]?.split(';')?.mapNotNull { dd(it) }?.takeIf { it.size == 7 }
            val recs = r["Recs"].orEmpty().split('|').filter { it.isNotBlank() }.mapNotNull { parseRec(it) }
            val mk = r["Market"]?.split(';')?.takeIf { it.size == 4 }
            out[key] = FrozenPrediction(
                lambdaHome = lh, lambdaAway = la,
                corners = parseTriple(r["Corners"]), cards = parseTriple(r["Cards"]),
                method = r["Method"].orEmpty(), runs = r["Runs"]?.toIntOrNull() ?: 0,
                goalHome = dd(r["GH"].orEmpty()) ?: lh, goalAway = dd(r["GA"].orEmpty()) ?: la,
                outcomes = o?.let { Outcomes(it[0], it[1], it[2], it[3], it[4], it[5], it[6]) },
                recs = recs,
                homeRating = parseRating(r["HomeRating"]), awayRating = parseRating(r["AwayRating"]),
                limited = r["Limited"]?.trim() == "1",
                market = mk?.let { m ->
                    val h = dd(m[0]); val a = dd(m[1])
                    if (h != null && a != null) MarketView(h, a, dd(m[2]), dd(m[3])) else null
                },
                model = r["Model"]?.split(';')?.takeIf { it.size == 4 }?.let { m ->
                    val h = dd(m[0]); val a = dd(m[1])
                    fun count(s: String) = parseTriple(s.replace(':', ';'))?.let { CountPrediction(it.first, it.second, it.third) }
                    if (h != null && a != null) ModelView(h, a, count(m[2]), count(m[3])) else null
                },
                lineupXi = r["Lineup"]?.split(';')?.takeIf { it.size == 2 }?.let { x ->
                    val h = dd(x[0]); val a = dd(x[1])
                    if (h != null && a != null) h to a else null
                },
                // eski kayıtlarda sürpriz sütununda %30 altı aday olabilir: joker sayılır
                surprise = r["Surprise"]?.takeIf { it.isNotBlank() }?.let { parseRec(it) }?.takeIf { it.prob >= Surprise.MIN_PROB },
                joker = r["Joker"]?.takeIf { it.isNotBlank() }?.let { parseRec(it) }
                    ?: r["Surprise"]?.takeIf { it.isNotBlank() }?.let { parseRec(it) }?.takeIf { it.prob < Surprise.MIN_PROB && it.prob >= Surprise.FLOOR },
                tracked = r["Tracked"]?.trim().let { it == "1" || it == "2" },
                idealTracked = r["Tracked"]?.trim() == "2",
                ideal = r["Ideal"]?.takeIf { it.isNotBlank() }?.let { parseRec(it) },
            )
        }
        return out
    }
}

/**
 * Kayıt deposu: açılışta yalnızca anahtarlar dizinlenir (satırın dosyadaki yeri), bir maçın kaydı ilk istendiğinde
 * okunur ve saklanır. Sezon sonunda binlerce kilitli kayıt olur; hepsini açılışta okumak telefonda saniyeler ve
 * onlarca MB bellek demekti, kullanıcı ise yalnızca açtığı maçların kaydını görür.
 * Sonra eklenen dosya öncekini geçersiz kılar (bekleyenler önce, kilitliler sonra eklenir).
 */
class FrozenStore {
    private class Src(val text: String, val header: String)
    private class Loc(val src: Src, val start: Int, val end: Int)

    private val index = HashMap<String, Loc>()
    private val cache = HashMap<String, FrozenPrediction?>()

    val size: Int get() = index.size

    fun add(text: String) {
        val t = text.removePrefix("﻿")
        val nl = t.indexOf('\n').takeIf { it > 0 } ?: return
        val src = Src(t, t.substring(0, nl).trimEnd('\r'))
        var i = nl + 1
        while (i < t.length) {
            // kaydın sonu: tırnak dışındaki ilk satır sonu
            val start = i
            var q = false
            while (i < t.length) {
                val c = t[i]
                if (c == '"') q = !q else if (c == '\n' && !q) break
                i++
            }
            val end = i
            i++
            if (end <= start) continue
            val key = keyOf(t, start, end) ?: continue
            index[key] = Loc(src, start, end)
        }
        synchronized(cache) { cache.clear() }
    }

    private fun keyOf(t: String, start: Int, end: Int): String? {
        if (t[start] != '"') {
            val c = t.indexOf(',', start).let { if (it < 0 || it > end) end else it }
            return t.substring(start, c).trim().takeIf { it.isNotEmpty() }
        }
        val sb = StringBuilder()
        var i = start + 1
        while (i < end) {
            val c = t[i]
            if (c == '"') {
                if (i + 1 < end && t[i + 1] == '"') { sb.append('"'); i += 2; continue }
                break
            }
            sb.append(c); i++
        }
        return sb.toString().trim().takeIf { it.isNotEmpty() }
    }

    operator fun get(key: String): FrozenPrediction? {
        val loc = index[key] ?: return null
        synchronized(cache) { if (cache.containsKey(key)) return cache[key] }
        val p = runCatching {
            Frozen.parse(loc.src.header + "\n" + loc.src.text.substring(loc.start, loc.end))[key]
        }.getOrNull()
        synchronized(cache) { cache[key] = p }
        return p
    }

    operator fun contains(key: String): Boolean = key in index
}
