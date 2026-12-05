package com.mactahmin.app.core

import java.util.Locale

/** Maç sonu manşeti: başlık ve en fazla birkaç kısa satır (kendi verimizden; ek istek yok). */
data class Headline(val title: String, val lines: List<String>)

/**
 * Biten maçın manşetini skordan, olaylardan, istatistiklerden ve oyuncu puanlarından kurar.
 * Takım ve oyuncu adlarına ek getirilmez (yanlış ünlü uyumu olmasın diye "karşısında", "deplasmanında", "ile" kalıpları);
 * yalnızca dakikalara bulunma eki gelir ("90+2'de"), o da sayının okunuşuna göre ([locative]).
 */
object Headlines {

    fun build(
        home: String,
        away: String,
        homeGoals: Int,
        awayGoals: Int,
        events: List<MatchEvent> = emptyList(),
        stats: List<Triple<String, String, String>> = emptyList(),
        ratings: Map<String, Double> = emptyMap(),
        lineups: Lineups? = null,
        cup: CupInfo? = null,
        extraTime: Boolean = false,
        neutral: Boolean = false,
    ): Headline {
        val h = Names.display(home)
        val a = Names.display(away)
        val goals = events.filter { it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY || it.kind == EventKind.OWN_GOAL }
            .sortedBy { it.seconds }
        // olaylar skorla tutmuyorsa (eksik veri) olaylara dayalı ayrıntı kullanılmaz
        val consistent = goals.count { it.home } == homeGoals && goals.count { !it.home } == awayGoals
        val lines = ArrayList<String>()
        val pens = cup?.advance != null && homeGoals == awayGoals &&
            (cup.aggHome == null || cup.aggAway == null || cup.aggHome == cup.aggAway)
        val diff = homeGoals - awayGoals
        val title: String

        // golcüler: birden çok gol atan (kendi kalesine gol sayılmaz)
        val scorers = if (consistent) goals.filter { it.kind != EventKind.OWN_GOAL && !it.player.isNullOrBlank() }
            .groupBy { it.player!!.trim() to it.home }.mapValues { it.value.size } else emptyMap()
        val hatTrick = scorers.entries.filter { it.value >= 3 }.maxByOrNull { it.value }

        if (diff == 0) {
            val score = "$homeGoals-$awayGoals"
            val last = goals.lastOrNull()
            val lateLeveller = consistent && last != null && isLate(last.minute, extraTime) &&
                // son gol beraberliği getirdi (öncesinde gol atan taraf gerideydi)
                homeGoals > 0
            title = when {
                pens -> {
                    val homeAdv = cup!!.advance == 'H'
                    val w = if (homeAdv) h else a
                    val l = if (homeAdv) a else h
                    val where = if (homeAdv || neutral) "$l karşısında" else "$l deplasmanında"
                    if (cup.stage == "final") "$w, $where penaltılarla kupayı kazandı" else "$w, $where penaltılarla tur atladı"
                }
                homeGoals == 0 -> "$h ile $a golsüz berabere kaldı"
                lateLeveller -> {
                    val who = if (last!!.home) h else a
                    val other = if (last.home) a else h
                    val where = if (last.home || neutral) "$other karşısında" else "$other deplasmanında"
                    "$who, $where ${minuteText(last.minute)}${locative(minuteText(last.minute))} beraberliği yakaladı: $score"
                }
                else -> "$h ile $a $score berabere kaldı"
            }
            if (pens) lines += (if (extraTime) "Maç uzatmalarla birlikte $score bitti" else "Maç $score bitti")
        } else {
            val homeWon = diff > 0
            val w = if (homeWon) h else a
            val l = if (homeWon) a else h
            val wg = maxOf(homeGoals, awayGoals)
            val lg = minOf(homeGoals, awayGoals)
            val score = "$wg-$lg"
            val where = if (homeWon || neutral) "$l karşısında" else "$l deplasmanında"
            // kazananın maç içindeki en kötü durumu (geriden gelme) ve son golün durumu
            var worst = 0
            var run = 0
            for (g in goals) {
                run += if (g.home == homeWon) 1 else -1
                worst = minOf(worst, run)
            }
            val last = goals.lastOrNull()
            val lateWinner = consistent && last != null && last.home == homeWon && wg - lg == 1 && isLate(last.minute, extraTime)
            val et = if (extraTime) "uzatmalarda " else ""
            title = when {
                consistent && hatTrick != null && hatTrick.key.second == homeWon ->
                    "${hatTrick.key.first} ${trickWord(hatTrick.value)}: $w, $where $et$score kazandı"
                lateWinner -> {
                    val mt = minuteText(last!!.minute)
                    "$w, $where $mt${locative(mt)} gelen golle $score kazandı"
                }
                consistent && worst <= -2 -> "$w, $where ${-worst} gol geriden gelip $et$score kazandı"
                consistent && worst < 0 -> "$w, $where geriden gelip $et$score kazandı"
                wg - lg >= 3 -> "$w, $where farka koştu: $score"
                else -> "$w, $where $et$score kazandı".replace("  ", " ")
            }
            if (lateWinner && !last!!.player.isNullOrBlank()) lines += "Galibiyet golü: ${last.player!!.trim()} (${minuteText(last.minute)}')"
        }

        // kupa: tur atlayan / kupayı kazanan (penaltı başlıkta yazılmadıysa)
        if (cup?.advance != null && !pens) {
            val w = if (cup.advance == 'H') h else a
            val agg = if (cup.aggHome != null && cup.aggAway != null && cup.leg == 2) " (toplam ${cup.aggHome}-${cup.aggAway})" else ""
            lines += if (cup.stage == "final") "$w kupayı kazandı$agg" else "$w tur atladı$agg"
        }
        // iki gol atan oyuncu (hat-trick başlıkta değilse)
        if (consistent) {
            val inTitle = hatTrick?.takeIf { diff != 0 && it.key.second == (diff > 0) }?.key
            scorers.entries.filter { it.value >= 2 && it.key != inTitle }.sortedByDescending { it.value }.take(1).forEach {
                lines += "${it.key.first} ${if (it.value >= 3) trickWord(it.value) else "${it.value} gol attı"}"
            }
        }
        // kırmızı kart: kaç kişi kaldı, hangi dakikadan
        for (side in listOf(true, false)) {
            val reds = events.filter { it.kind == EventKind.RED && it.home == side }.sortedBy { it.seconds }
            if (reds.isEmpty()) continue
            val team = if (side) h else a
            val left = (11 - reds.size).coerceAtLeast(7)
            lines += if (reds.size == 1) "$team ${minuteText(reds.first().minute)}. dakikada 10 kişi kaldı"
            else "$team ${minuteText(reds.first().minute)}. dakikadan sonra ${reds.size} kırmızı kart gördü, $left kişi kaldı"
        }
        // maçın oyuncusu: en yüksek puan (kadrodaki adıyla)
        if (ratings.isNotEmpty() && lineups != null) {
            val byId = (lineups.home.players + lineups.away.players).filter { it.id.isNotEmpty() }.associateBy { it.id }
            ratings.entries.filter { it.key in byId && it.value in 1.0..10.0 }.maxByOrNull { it.value }?.let { (id, r) ->
                if (r >= 7.0) lines += "Maçın oyuncusu: ${byId[id]!!.name} (${String.format(Locale.US, "%.1f", r).replace('.', ',')})"
            }
        }
        statLine(stats, homeGoals, awayGoals, h, a)?.let { lines += it }
        return Headline(title, lines.distinct().take(4))
    }

    /** İstatistikten tek dikkat çekici satır: şut üstünlüğüne rağmen kazanamama, gol beklentisi ya da topa sahip olma */
    private fun statLine(stats: List<Triple<String, String, String>>, hg: Int, ag: Int, h: String, a: String): String? {
        fun pair(vararg names: String): Pair<Double, Double>? {
            val r = stats.firstOrNull { it.first in names } ?: return null
            val x = r.second.replace(',', '.').trim().toDoubleOrNull() ?: return null
            val y = r.third.replace(',', '.').trim().toDoubleOrNull() ?: return null
            if (x.isNaN() || y.isNaN()) return null
            return x to y
        }
        val shots = pair("Toplam şut", "Şut")
        if (shots != null) {
            val (hs, aws) = shots
            // şutta açık üstün olup kazanamayan taraf
            if (hg <= ag && hs >= 15 && hs >= 2 * aws) return "$h ${hs.toInt()} şuta rağmen ${if (hg < ag) "kaybetti" else "kazanamadı"}"
            if (ag <= hg && aws >= 15 && aws >= 2 * hs) return "$a ${aws.toInt()} şuta rağmen ${if (ag < hg) "kaybetti" else "kazanamadı"}"
        }
        val xg = pair("Gol beklentisi (xG)")
        if (xg != null && hg != ag) {
            val (hx, ax) = xg
            val loserX = if (hg < ag) hx else ax
            val winX = if (hg < ag) ax else hx
            if (loserX - winX >= 1.0) {
                val loser = if (hg < ag) h else a
                return "Gol beklentisinde $loser öndeydi (${dec(hx)} - ${dec(ax)})"
            }
        }
        val pos = pair("Topa sahip olma %")
        if (pos != null) {
            val (hp, ap) = pos
            if (hp >= 65) return "$h topa %${hp.toInt()} sahip oldu"
            if (ap >= 65) return "$a topa %${ap.toInt()} sahip oldu"
        }
        return null
    }

    private fun dec(x: Double) = String.format(Locale.US, "%.2f", x).replace('.', ',')

    private fun trickWord(n: Int) = if (n == 3) "hat-trick yaptı" else "$n gol attı"

    /** "45'+2'" -> "45+2" */
    fun minuteText(m: String): String {
        val base = m.substringBefore('\'').substringBefore('+').trim().filter { it.isDigit() }
        val plus = m.substringAfter('+', "").filter { it.isDigit() }
        return if (plus.isEmpty()) base else "$base+$plus"
    }

    /** Son dakikalar: normal sürenin 85. dakikasından ya da uzatmaların 115. dakikasından sonra */
    private fun isLate(m: String, extraTime: Boolean): Boolean {
        val base = m.substringBefore('\'').substringBefore('+').trim().toIntOrNull() ?: return false
        return base in 85..90 || (extraTime && base >= 115)
    }

    /** Sayının okunuşuna göre bulunma eki ("90+2" -> "de", "63" -> "te", "90" -> "da", "40" -> "ta") */
    fun locative(text: String): String {
        val n = text.split('+').last().filter { it.isDigit() }.toIntOrNull() ?: return "'de"
        val unitSuffix = arrayOf("", "de", "de", "te", "te", "te", "da", "de", "de", "da")
        val tensSuffix = arrayOf("", "da", "de", "da", "ta", "de", "ta", "te", "de", "da")
        val s = when {
            n == 0 -> "da"
            n % 10 != 0 -> unitSuffix[n % 10]
            (n / 10) % 10 != 0 -> tensSuffix[(n / 10) % 10]
            else -> "de" // yüz, bin
        }
        return "'$s"
    }
}
