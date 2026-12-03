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
    val from = args.getOrNull(2) ?: "2425"
    val today = LocalDate.now(ZoneId.of("Europe/Istanbul"))
    val plan = DataAssembler.plan(today)
    val texts = DataAssembler.files(plan).associate { (p, _) -> p to File(dataDir, p).takeIf { it.isFile }?.readText() }
    val data = DataAssembler.build(plan, { texts[it] }, offline = false)
    val engine = Engine(data, today)
    val ms = data.league.values.flatten().filter { it.played && it.season >= from }.sortedBy { it.date }
    fun f(x: Double?) = x?.let { "%.5f".format(Locale.ROOT, it) } ?: ""
    File(args[1]).bufferedWriter().use { out ->
        out.write("comp,season,date,home,away,hg,ag,pH,pD,pA,pO25,lh,la,oH,oD,oA,oO,oU\n")
        ms.forEachIndexed { i, m ->
            val p = engine.analyze(m).prediction
            val o = m.odds
            out.write(listOf(m.comp.code, m.season, m.date, m.home.replace(",", " "), m.away.replace(",", " "), m.homeGoals, m.awayGoals,
                f(p.home), f(p.draw), f(p.away), f(p.over(2.5)), f(p.lambdaHome), f(p.lambdaAway),
                f(o?.home), f(o?.draw), f(o?.away), f(o?.over25), f(o?.under25)).joinToString(",") + "\n")
            if ((i + 1) % 1000 == 0) System.err.println("${i + 1} / ${ms.size}")
        }
    }
}
