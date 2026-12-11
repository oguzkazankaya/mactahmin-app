package com.mactahmin.tools

import com.mactahmin.app.core.DataAssembler
import com.mactahmin.app.core.Engine
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * Tahmin isabet ölçümü için geçmiş lig maçlarının maç öncesi tahminleri + bahis piyasası oranları (CSV).
 * Motor oynanmış maçı kendi "maç öncesi" yoluyla değerlendirir (model maçtan önceki güne kadar kurulur,
 * Elo maç öncesi puanı kullanılır), yani sonuç sızmaz. Ölçümler: tools/check/backtest.py
 *   java -cp check.jar com.mactahmin.tools.BacktestKt <veri klasörü> <çıktı.csv> [ilk sezon, ör. 2425]
 */
fun main(args: Array<String>) {
    val dataDir = File(args[0])
    val from = args.getOrNull(2) ?: "2627"
    val today = LocalDate.now(ZoneId.of("Europe/Istanbul"))
    val plan = DataAssembler.plan(today)
    val texts = DataAssembler.files(plan).associate { (p, _) -> p to File(dataDir, p).takeIf { it.isFile }?.readText() }
    val data = DataAssembler.build(plan, { texts[it] }, offline = false)
    // kayıtsız: kilitli kayıtlar ölçümü etkilemesin, her maç yeniden hesaplanır
    val engine = Engine(data, today, useRecords = false)
    var ms = (data.league.values.flatten() + data.euro + data.cup).filter { it.played && it.season >= from && it.season >= engine.previousSeason }.sortedBy { it.date }
    // isteğe bağlı 4. argüman: maç öncesi tam oran defteri (Comp,HomeApi,AwayApi,Kickoff,Mk; prematch.csv biçimi).
    // Verilince yalnızca defteri olan maçlar, bütün pazarlarla değerlendirilir.
    args.getOrNull(3)?.let { path ->
        val rows = com.mactahmin.app.core.Csv.parse(File(path).readText())
        fun row(m: com.mactahmin.app.core.Match): Map<String, String>? {
            val h = data.teamInfo[m.home]?.apiId?.toString() ?: return null
            val a = data.teamInfo[m.away]?.apiId?.toString() ?: return null
            return rows.firstOrNull { r ->
                r["Comp"] == m.comp.code && r["HomeApi"] == h && r["AwayApi"] == a &&
                    runCatching { java.time.OffsetDateTime.parse(r["Kickoff"]).atZoneSameInstant(ZoneId.of("Europe/Istanbul")).toLocalDateTime() }
                        .getOrNull()?.let { kotlin.math.abs(java.time.Duration.between(it, m.kickoff).toHours()) < 24 } == true
            }
        }
        ms = ms.mapNotNull { m ->
            val book = row(m)?.get("Mk")?.let { com.mactahmin.app.core.MarketBook.parse(it) } ?: return@mapNotNull null
            com.mactahmin.app.core.MarketBook.odds(book)?.let { m.copy(odds = it) }
        }
        System.err.println("oran defteri olan maç: ${ms.size}")
    }
    // kullanıcı kararı (11 Aralık 2026): ölçüm son zamanlar üzerinden, yalnızca korner / kart oranları da olan (tam oran
    // defterli) maçlarla; eski maçlarda bu pazarlar yok, kartların seçimini ölçmüyor. BT_ALL=1: bütün sezon.
    if (System.getenv("BT_ALL") == null) {
        ms = ms.filter { m -> m.odds?.book?.keys?.any { it.startsWith("CO") || it.startsWith("KO") } == true }
        System.err.println("tam oran defterli maç: ${ms.size} (bütün sezon için BT_ALL=1)")
    }
    fun f(x: Double?) = x?.let { "%.5f".format(Locale.ROOT, it) } ?: ""
    File(args[1]).bufferedWriter().use { out ->
        out.write("comp,season,date,home,away,hg,ag,pH,pD,pA,pO25,lh,la,oH,oD,oA,oO,oU\n")
        val recOut = File(args[1].removeSuffix(".csv") + "_recs.csv").bufferedWriter()
        recOut.write("comp,season,date,home,away,rank,family,label,prob,odds,hit,sure\n")
        // BT_TRACE=1: her maçın bütün aday seçenekleri (simülasyon, piyasasız model olasılığı, oran, sonuç) <çıktı>_cand.csv
        val trace = System.getenv("BT_TRACE") != null
        val candOut = if (trace) File(args[1].removeSuffix(".csv") + "_cand.csv").bufferedWriter().also {
            it.write("mid,comp,date,family,key,kind,prob,model,odds,hit,pick\n")
        } else null
        class Cand(val family: String, val key: String?, val kind: String, val prob: Double, val price: Double?, val test: (Int, Int) -> Boolean, val hit: Boolean?)
        val buf = ArrayList<Cand>()
        if (trace) com.mactahmin.app.core.Simulator.trace = { fa, k, kd, p, pr, t, h -> buf += Cand(fa, k, kd, p, pr, t, h) }
        ms.forEachIndexed { i, m ->
            buf.clear()
            val a = engine.analyze(m)
            if (candOut != null && !a.limited) {
                val mp = com.mactahmin.app.core.Prediction.of(a.model.lambdaHome, a.model.lambdaAway)
                fun count(c: com.mactahmin.app.core.CountPrediction?, t: (Int, Int) -> Boolean): Double? {
                    c ?: return null
                    var s = 0.0
                    for (x in c.homePmf.indices) for (y in c.awayPmf.indices) if (t(x, y)) s += c.homePmf[x] * c.awayPmf[y]
                    return s
                }
                val picks = mapOf(a.sim.surprise?.key to "S", a.sim.joker?.key to "J", a.sim.ideal?.key to "I") +
                    (a.sim.recs.firstOrNull { it.sure }?.key to "A")
                for (c in buf) {
                    if (c.hit == null || c.price == null) continue
                    val model = when (c.kind) {
                        "GOALS" -> { var s = 0.0; for (x in 0..10) for (y in 0..10) if (c.test(x, y)) s += mp.prob(x, y); s }
                        "CORNERS" -> count(a.model.corners, c.test)
                        else -> count(a.model.cards, c.test)
                    }
                    candOut.write(listOf(i, m.comp.code, m.date, c.family.replace(",", " "), c.key, c.kind, f(c.prob), f(model), f(c.price),
                        if (c.hit) 1 else 0, picks[c.key] ?: "").joinToString(",") + "\n")
                }
            }
            // verisi yetersiz maç (kupada alt lig takımı): tahmin yapılmaz, ölçüme girmez
            if (a.limited) return@forEachIndexed
            val p = a.prediction
            a.sim.recs.forEachIndexed { k, r ->
                if (r.hit != null) recOut.write(listOf(m.comp.code, m.season, m.date, m.home.replace(",", " "), m.away.replace(",", " "),
                    k + 1, r.family, r.label.replace(",", "."), f(r.prob), f(r.odds), if (r.hit == true) 1 else 0, if (r.sure) 1 else 0).joinToString(",") + "\n")
            }
            // sürpriz tahmin / joker: sıra "S", ideal tahmin: sıra "I"
            listOfNotNull(a.sim.surprise?.let { "S" to it }, a.sim.joker?.let { "S" to it }, a.sim.ideal?.let { "I" to it }).forEach { (tag, r) ->
                if (r.hit != null) recOut.write(listOf(m.comp.code, m.season, m.date, m.home.replace(",", " "), m.away.replace(",", " "),
                    tag, r.family, r.label.replace(",", "."), f(r.prob), f(r.odds), if (r.hit == true) 1 else 0, 0).joinToString(",") + "\n")
            }
            val o = m.odds
            out.write(listOf(m.comp.code, m.season, m.date, m.home.replace(",", " "), m.away.replace(",", " "), m.homeGoals, m.awayGoals,
                f(p.home), f(p.draw), f(p.away), f(p.over(2.5)), f(p.lambdaHome), f(p.lambdaAway),
                f(o?.home), f(o?.draw), f(o?.away), f(o?.over25), f(o?.under25)).joinToString(",") + "\n")
            if ((i + 1) % 1000 == 0) System.err.println("${i + 1} / ${ms.size}")
        }
        recOut.close()
        candOut?.close()
    }
}
