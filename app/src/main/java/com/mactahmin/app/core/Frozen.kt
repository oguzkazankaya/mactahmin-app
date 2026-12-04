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
)

/** Kilitli öneri: [key] seçeneğin kodu ([Simulator.testFor]); tutup tutmadığı maç sonucundan hesaplanır */
class FrozenRec(val family: String, val label: String, val prob: Double, val kind: String, val key: String, val odds: Double?)

object Frozen {
    /** Kilitli tahminlerin başladığı sezon (öncesi yeniden hesaplanır) */
    const val FROM_SEASON = "2627"

    /** Maç başlayana kadar güncellenen (henüz kilitlenmemiş) tahminler: data/frozen/<sezon>/open.csv */
    const val OPEN = "open"

    const val VERSION = 1
    private val HEADER = listOf(
        "Key", "V", "LH", "LA", "Corners", "Cards", "Method", "Runs", "GH", "GA", "Outcomes", "Recs",
        "HomeRating", "AwayRating", "Limited", "Market", "Model", "Lineup",
    )

    fun of(a: Analysis): FrozenPrediction = FrozenPrediction(
        lambdaHome = a.prediction.lambdaHome, lambdaAway = a.prediction.lambdaAway,
        corners = a.corners?.let { Triple(it.home, it.away, it.dispersion) },
        cards = a.cards?.let { Triple(it.home, it.away, it.dispersion) },
        method = a.method, runs = a.sim.runs, goalHome = a.sim.goalHome, goalAway = a.sim.goalAway,
        outcomes = a.sim.outcomes,
        recs = a.sim.recs.map { FrozenRec(it.family, it.label, it.prob, it.kind, it.key ?: "", it.odds) },
        homeRating = a.homeRating, awayRating = a.awayRating, limited = a.limited, market = a.market,
        model = a.model, lineupXi = a.lineupXi,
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
        p.recs.joinToString("|") { r -> listOf(clean(r.family), clean(r.label), d(r.prob), r.kind, r.key, r.odds?.let { d(it) } ?: "").joinToString("~") },
        rating(p.homeRating), rating(p.awayRating), if (p.limited) "1" else "",
        p.market?.let { m -> listOf(m.lambdaHome, m.lambdaAway, m.corners, m.cards).joinToString(";") { it?.let(::d) ?: "" } } ?: "",
        p.model?.let { m -> "${d(m.lambdaHome)};${d(m.lambdaAway)};${triple(m.corners?.let { Triple(it.home, it.away, it.dispersion) }).replace(';', ':')};${triple(m.cards?.let { Triple(it.home, it.away, it.dispersion) }).replace(';', ':')}" } ?: "",
        p.lineupXi?.let { "${d(it.first)};${d(it.second)}" } ?: "",
    ).joinToString(",") { quote(it) }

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
            val recs = r["Recs"].orEmpty().split('|').filter { it.isNotBlank() }.mapNotNull { e ->
                val f = e.split('~')
                if (f.size != 6) return@mapNotNull null
                FrozenRec(f[0], f[1], dd(f[2]) ?: return@mapNotNull null, f[3], f[4], dd(f[5]))
            }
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
            )
        }
        return out
    }
}
