package com.mactahmin.tools

// Tahmin motoru parmak izi: aynı veri ve aynı "bugün" ile bütün çıktının özeti.
// Davranışı değiştirmemesi gereken bir düzenlemeden (hızlandırma, yeniden düzenleme) önce ve sonra çalıştırılır;
// hash aynı kalmalı. Kullanım: tools/check/check.sh <veri klasörü> [yyyy-aa-gg]
import com.mactahmin.app.core.*
import java.io.File
import java.time.LocalDate
fun main(args: Array<String>) {
    val dataDir = File(args[0]); val today = args.getOrNull(1)?.let { LocalDate.parse(it) } ?: LocalDate.of(2026, 12, 3)
    val plan = DataAssembler.plan(today)
    val texts = DataAssembler.files(plan).associate { (p, _) -> p to File(dataDir, p).takeIf { it.isFile }?.readText() }
    var t = System.nanoTime()
    val data = DataAssembler.build(plan, { texts[it] }, offline = false)
    val bt = (System.nanoTime() - t) / 1e6
    val e = Engine(data, today)
    val sb = StringBuilder()
    sb.append(data.league.toString()).append(data.fixtures).append(data.euro).append(data.euroTables).append(data.deductions).append(data.officialRanks)
    for (d in listOf(today.plusDays(3), today.plusDays(6), today.minusDays(4))) for (a in e.dayAnalyses(d)) sb.append(a.key).append(a.toString().replace(Regex("@[0-9a-f]+"), ""))
    println("build ${bt} ms, matches ${data.league.values.sumOf { it.size }}, hash ${sb.toString().hashCode()} len ${sb.length}")
}
