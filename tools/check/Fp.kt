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
    val lines = StringBuilder()
    for (d in listOf(today.plusDays(3), today.plusDays(6), today.minusDays(4))) for (a in e.dayAnalyses(d)) lines.append(describe(a))
    sb.append(lines)
    // FP_DUMP=dosya: maç başına satırlar yazılır (iki çalıştırmayı satır satır karşılaştırmak için)
    System.getenv("FP_DUMP")?.let { File(it).writeText(lines.toString()) }
    println("build ${bt} ms, matches ${data.league.values.sumOf { it.size }}, hash ${sb.toString().hashCode()} len ${sb.length}")
}

/** Analizin bütün sayısal çıktısı (Analysis düz sınıf olduğu için toString içeriği göstermez). */
fun describe(a: Analysis): String {
    val p = a.prediction
    fun f(x: Double) = "%.6f".format(java.util.Locale.ROOT, x)
    return buildString {
        append(a.key).append('|').append(a.method).append('|').append(f(p.lambdaHome)).append(',').append(f(p.lambdaAway))
        append('|').append(f(p.home)).append(',').append(f(p.draw)).append(',').append(f(p.away)).append(',').append(f(p.over(2.5)))
        append('|').append(a.homeRank).append(',').append(a.awayRank).append(',').append(f(a.homeElo)).append(',').append(f(a.awayElo))
        append('|').append(a.stageLabel).append('|').append(a.cupNote).append('|').append(a.homeRating).append(a.awayRating)
        append('|').append(a.corners?.let { "${f(it.home)},${f(it.away)}" }).append('|').append(a.cards?.let { "${f(it.home)},${f(it.away)}" })
        append('|').append(a.homeForm).append(a.awayForm).append(a.h2h).append(a.markets)
        append('|').append(a.sim.recs.joinToString { "${it.family}:${it.label}:${f(it.prob)}" })
        if (a.limited) append("|limited")
        append('\n')
    }
}
