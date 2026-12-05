package com.mactahmin.app.core

import java.util.Locale

/** Maç sonu manşeti: başlık ve en fazla birkaç kısa satır (kendi verimizden; ek istek yok). */
data class Headline(val title: String, val lines: List<String>)

/**
 * Biten maçın manşetini skordan, olaylardan, istatistiklerden ve oyuncu puanlarından kurar.
 *
 * Her durumun birkaç kalıbı var; hangisinin kullanılacağı maçtan türetilen sabit bir sayıyla ([build] `seed`) seçilir:
 * aynı maç her açılışta aynı manşeti gösterir, farklı maçlar farklı kalıplarla yazılır (manşetler birbirini tekrar etmez).
 *
 * Takım adlarına ek getirilmez ("karşısında", "deplasmanında", "ile" kalıpları). Oyuncu adlarına ilgi / ayrılma eki son
 * ünlüye ve son harfe göre ([genitive], [ablative]); oyuncunun doğru yazımı oyuncu dizininden (`names`). Sayılara gelen
 * ekler okunuşa göre ([locative], [numAblative], [numLik]).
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
        /** puanlı maç (lig ya da Avrupa kupalarının lig aşaması): "3 puanı ... kurtardı" */
        points: Boolean = false,
        /** oyuncu kimliği -> adın doğru yazımı (oyuncu dizini; olaylardaki adlar çoğu zaman Türkçe karaktersiz) */
        names: Map<String, String> = emptyMap(),
        /** kalıp seçimi; verilmezse takımlardan ve skordan türetilir (aynı maç hep aynı manşet) */
        seed: Int = "$home|$away|$homeGoals|$awayGoals".hashCode(),
    ): Headline {
        val h = Names.display(home)
        val a = Names.display(away)
        /** [salt] her kalıp grubunda farklı: aynı maçta bütün gruplar aynı sıradaki kalıbı seçmesin */
        fun pick(salt: Int, vararg options: String): String = options[Math.floorMod(seed * 31 + salt * 7919, options.size)]

        val goals = events.filter { it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY || it.kind == EventKind.OWN_GOAL }
            .sortedBy { it.seconds }
        // olaylar skorla tutmuyorsa (eksik veri) olaylara dayalı ayrıntı kullanılmaz
        val consistent = goals.count { it.home } == homeGoals && goals.count { !it.home } == awayGoals
        val lines = ArrayList<String>()
        val pens = cup?.advance != null && homeGoals == awayGoals &&
            (cup.aggHome == null || cup.aggAway == null || cup.aggHome == cup.aggAway)
        val diff = homeGoals - awayGoals

        val byId = lineups?.let { (it.home.players + it.away.players).filter { p -> p.id.isNotEmpty() }.associateBy { p -> p.id } }.orEmpty()
        fun nameOf(e: MatchEvent): String? = pretty(
            e.playerId?.let { id -> names[id] ?: byId[id]?.name },
            e.player,
        )

        /**
         * Golün kimden ve ne zaman geldiği, cümlenin içinde ("İsmail Yüksek'in 87. dakikadaki golüyle",
         * "87. dakikada İsmail Yüksek'ten gelen golle" ...). Kendi kalesine golde ya da ad bilinmeyince null.
         */
        fun goalBy(e: MatchEvent, salt: Int): String? {
            if (e.kind == EventKind.OWN_GOAL) return null
            val n = nameOf(e) ?: return null
            val mt = minuteText(e.minute)
            return if (e.kind == EventKind.PENALTY) pick(
                salt,
                "${genitive(n)} $mt. dakikadaki penaltı golüyle",
                "${genitive(n)} $mt. dakikada penaltıdan attığı golle",
                "$mt. dakikada ${ablative(n)} gelen penaltı golüyle",
            ) else pick(
                salt,
                "${genitive(n)} $mt. dakikadaki golüyle",
                "$mt. dakikada ${ablative(n)} gelen golle",
                "${genitive(n)} $mt. dakikada attığı golle",
                "${genitive(n)} $mt. dakikada gelen golüyle",
            )
        }

        // golcüler: birden çok gol atan (kendi kalesine gol sayılmaz)
        val scorers = if (consistent) goals.filter { it.kind != EventKind.OWN_GOAL && nameOf(it) != null }
            .groupBy { nameOf(it)!! to it.home }.mapValues { it.value.size } else emptyMap()
        val hatTrick = scorers.entries.filter { it.value >= 3 }.maxByOrNull { it.value }
        var hatTrickInTitle = false
        var winnerInTitle = false

        val title: String
        if (diff == 0) {
            val score = "$homeGoals-$awayGoals"
            val last = goals.lastOrNull()
            // son gol beraberliği getirdi (berabere biten maçta son golü atan taraf o ana kadar gerideydi)
            val lateLeveller = consistent && last != null && homeGoals > 0 && isLate(last.minute, extraTime)
            title = when {
                pens -> {
                    val homeAdv = cup!!.advance == 'H'
                    val w = if (homeAdv) h else a
                    val l = if (homeAdv) a else h
                    val where = if (homeAdv || neutral) "$l karşısında" else "$l deplasmanında"
                    if (cup.stage == "final") pick(
                        1,
                        "$w, $where penaltılarla kupayı kazandı",
                        "$w, penaltı atışlarında güldü ve kupayı kaldırdı",
                    ) else pick(
                        1,
                        "$w, $where penaltılarla tur atladı",
                        "$w, penaltı atışlarında güldü: $l elendi",
                        "Tur penaltılarda belirlendi: $w kazandı, $l elendi",
                    )
                }
                homeGoals == 0 -> pick(
                    2,
                    "$h ile $a golsüz berabere kaldı",
                    "$h ile $a arasında gol sesi çıkmadı: 0-0",
                    "$h ile $a yenişemedi: 0-0",
                    "$h ile $a puanları golsüz paylaştı",
                )
                lateLeveller -> {
                    val who = if (last!!.home) h else a
                    val other = if (last.home) a else h
                    val where = if (last.home || neutral) "$other karşısında" else "$other deplasmanında"
                    val by = goalBy(last, 3)
                    val mt = minuteText(last.minute)
                    when {
                        by != null && points -> pick(
                            4,
                            "$who 1 puanı $by kurtardı",
                            "$who, $where $by 1 puana uzandı: $score",
                            "$who, $where $by beraberliği yakaladı: $score",
                            "$who, $where $by yenilgiden kurtuldu: $score",
                        )
                        by != null -> pick(
                            4,
                            "$who, $where $by beraberliği yakaladı: $score",
                            "$who, $where $by yenilgiden kurtuldu: $score",
                        )
                        else -> pick(
                            4,
                            "$who, $where $mt${locative(mt)} beraberliği yakaladı: $score",
                            "$who, $where son dakikalarda eşitliği buldu: $score",
                        )
                    }
                }
                homeGoals >= 3 -> pick(
                    5,
                    "$h ile $a arasında gol düellosu: $score",
                    "$h ile $a $score berabere kaldı",
                    "Gollü maçta kazanan çıkmadı: $h $score $a",
                )
                else -> pick(
                    5,
                    "$h ile $a $score berabere kaldı",
                    "$h ile $a puanları paylaştı: $score",
                    "$h ile $a yenişemedi: $score",
                    "$h ile $a arasında kazanan çıkmadı: $score",
                )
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
            // kazananın maç içindeki en kötü durumu (geriden gelme): fark ve o anki skor (kazanan önce)
            var worst = 0
            var worstScore = "0-0"
            var run = 0
            var wRun = 0
            var lRun = 0
            for (g in goals) {
                if (g.home == homeWon) wRun++ else lRun++
                run = wRun - lRun
                if (run < worst) { worst = run; worstScore = "$wRun-$lRun" }
            }
            val last = goals.lastOrNull()
            val lateWinner = consistent && last != null && last.home == homeWon && wg - lg == 1 && isLate(last.minute, extraTime)
            val et = if (extraTime) "uzatmalarda " else ""
            val lastBy = last?.takeIf { lateWinner }?.let { goalBy(it, 10) }
            // tek gollü galibiyetin golü (son dakika değilse)
            val onlyGoal = goals.singleOrNull()?.takeIf { consistent && wg == 1 && lg == 0 }
            val onlyBy = onlyGoal?.let { goalBy(it, 11) }
            val onlyName = onlyGoal?.let { nameOf(it) }
            // bu maçla tur atlayan (eleme turunun tek maçı ya da rövanşı)
            val advanced = cup?.advance != null && (cup.advance == 'H') == homeWon && cup.leg != 1
            val final = cup?.stage == "final"
            val advText = if (final) "kupayı kazandı" else "tur atladı"
            val awayWin = !homeWon && !neutral
            title = when {
                consistent && hatTrick != null && hatTrick.key.second == homeWon -> {
                    hatTrickInTitle = true
                    val n = hatTrick.key.first
                    if (hatTrick.value == 3) pick(
                        12,
                        "$n hat-trick yaptı: $w, $where $et$score kazandı",
                        "$w, $where ${genitive(n)} hat-trick'iyle $et$score kazandı",
                        "$n sahneye çıktı, hat-trick yaptı: $w $score kazandı",
                    ) else pick(
                        12,
                        "$n ${hatTrick.value} gol attı: $w, $where $et$score kazandı",
                        "$w, $where ${genitive(n)} ${hatTrick.value} golüyle $et$score kazandı",
                    )
                }
                lastBy != null -> {
                    winnerInTitle = true
                    when {
                        points -> pick(
                            13,
                            "$w 3 puanı $lastBy kurtardı",
                            "$w, $where $lastBy 3 puanı aldı: $score",
                            "$w, $where $lastBy son nefeste kazandı: $score",
                            "$w, $where $lastBy güldü: $score",
                        )
                        advanced -> pick(
                            13,
                            "$w, $where $lastBy $advText",
                            "$w, $lastBy $advText: $score",
                        )
                        else -> pick(
                            13,
                            "$w, $where $lastBy $score kazandı",
                            "$w, $where $lastBy son nefeste kazandı: $score",
                        )
                    }
                }
                lateWinner -> {
                    val mt = minuteText(last!!.minute)
                    pick(
                        14,
                        "$w, $where $mt${locative(mt)} gelen golle $score kazandı",
                        "$w, $where son dakikalarda güldü: $score",
                    )
                }
                consistent && worst <= -2 -> pick(
                    15,
                    "$w, $where ${-worst} gol geriden gelip $et$score kazandı",
                    "$w, $where $worstScore${numAblative(worstScore)} döndü: $score",
                    "$w, $where müthiş bir geri dönüşle $et$score kazandı",
                )
                consistent && worst < 0 -> pick(
                    15,
                    "$w, $where geriden gelip $et$score kazandı",
                    "$w, $where $worstScore${numAblative(worstScore)} döndü: $score",
                    "$w, $where geri dönüşe imza attı: $score",
                )
                wg - lg >= 3 -> pick(
                    16,
                    "$w, $where farka koştu: $score",
                    "$w, $where rahat kazandı: $score",
                    if (wg >= 4) "$w, $where gol yağdırdı: $score" else "$w, $where fark attı: $score",
                    "$w, $where $score${numLik(score)} farklı galibiyet aldı",
                )
                onlyBy != null && points -> pick(
                    17,
                    "$w 3 puanı $onlyBy aldı",
                    "$w, $where $onlyBy 1-0 kazandı",
                    "$w, $where tek golle kazandı: golü $onlyName attı",
                    if (awayWin) "$w, $l deplasmanından $onlyBy 3 puanla döndü" else "$w, $where $onlyBy 3 puanı aldı",
                )
                onlyBy != null && advanced -> "$w, $where $onlyBy $advText"
                onlyBy != null -> pick(
                    17,
                    "$w, $where $onlyBy 1-0 kazandı",
                    "$w, $where tek golle kazandı: golü $onlyName attı",
                )
                advanced -> pick(
                    18,
                    "$w, $where $et$score kazanıp $advText",
                    "$w, $where $et$score kazandı ve $advText",
                )
                points && awayWin -> pick(
                    18,
                    "$w, $where $score kazandı",
                    "$w, $l deplasmanından 3 puanla döndü: $score",
                    "$w, $where $score galip geldi",
                    "$w, $where $score${numLik(score)} galibiyet aldı",
                )
                points -> pick(
                    18,
                    "$w, $where $score kazandı",
                    "$w, sahasında $l karşısında 3 puanı aldı: $score",
                    "$w, $where $score galip geldi",
                    "$w, $where $score${numLik(score)} galibiyet aldı",
                )
                else -> pick(
                    18,
                    "$w, $where $et$score kazandı",
                    "$w, $where $et$score galip geldi",
                )
            }.replace("  ", " ")
            if (lateWinner && !winnerInTitle) last?.let { nameOf(it) }?.let {
                lines += "Galibiyet golü: $it (${minuteText(last!!.minute)}')"
            }
        }

        // kupa: tur atlayan / kupayı kazanan (başlıkta yazılmadıysa)
        if (cup?.advance != null && !pens && !title.contains("tur atladı") && !title.contains("kupayı kazandı")) {
            val w = if (cup.advance == 'H') h else a
            val agg = if (cup.aggHome != null && cup.aggAway != null && cup.leg == 2) " (toplam ${cup.aggHome}-${cup.aggAway})" else ""
            lines += if (cup.stage == "final") "$w kupayı kazandı$agg" else pick(20, "$w tur atladı$agg", "Turu geçen $w$agg")
        }
        // iki gol atan oyuncu (hat-trick başlıkta değilse)
        if (consistent) {
            val inTitle = hatTrick?.key?.takeIf { hatTrickInTitle }
            scorers.entries.filter { it.value >= 2 && it.key != inTitle }.sortedByDescending { it.value }.take(1).forEach {
                val n = it.key.first
                lines += when {
                    it.value == 3 -> pick(21, "$n hat-trick yaptı", "$n üç golle hat-trick yaptı")
                    it.value > 3 -> "$n ${it.value} gol attı"
                    else -> pick(21, "$n 2 gol attı", "$n iki golle öne çıktı", "$n maçı iki golle tamamladı")
                }
            }
        }
        // kırmızı kart: kaç kişi kaldı, hangi dakikada
        for (side in listOf(true, false)) {
            val reds = events.filter { it.kind == EventKind.RED && it.home == side }.sortedBy { it.seconds }
            if (reds.isEmpty()) continue
            val team = if (side) h else a
            val mt = minuteText(reds.first().minute)
            val left = (11 - reds.size).coerceAtLeast(7)
            lines += if (reds.size == 1) pick(
                22 + if (side) 0 else 1,
                "$team $mt. dakikada 10 kişi kaldı",
                "$team $mt. dakikada gördüğü kırmızı kartla 10 kişi kaldı",
                "$team $mt. dakikadan itibaren eksik oynadı",
            ) else "$team $mt. dakikadan sonra ${reds.size} kırmızı kart gördü, $left kişi kaldı"
        }
        // maçın oyuncusu: en yüksek puan (oyuncu dizinindeki ya da kadrodaki adıyla)
        if (ratings.isNotEmpty() && byId.isNotEmpty()) {
            ratings.entries.filter { it.key in byId && it.value in 1.0..10.0 }.maxByOrNull { it.value }?.let { (id, r) ->
                val n = pretty(names[id], byId[id]?.name) ?: return@let
                if (r >= 7.0) lines += "Maçın oyuncusu: $n (${String.format(Locale.US, "%.1f", r).replace('.', ',')})"
            }
        }
        statLine(stats, homeGoals, awayGoals, h, a) { salt, options -> pick(salt, *options) }?.let { lines += it }
        return Headline(title, lines.distinct().take(4))
    }

    /** İstatistikten tek dikkat çekici satır: şut üstünlüğüne rağmen kazanamama, gol beklentisi ya da topa sahip olma */
    private fun statLine(
        stats: List<Triple<String, String, String>>, hg: Int, ag: Int, h: String, a: String,
        pick: (Int, Array<out String>) -> String,
    ): String? {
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
            for ((team, mine, other, lost, drew) in listOf(
                Quint(h, hs, aws, hg < ag, hg == ag),
                Quint(a, aws, hs, ag < hg, ag == hg),
            )) {
                if ((lost || drew) && mine >= 15 && mine >= 2 * other) {
                    val n = mine.toInt()
                    return if (lost) pick(30, arrayOf("$team $n şuta rağmen kaybetti", "$team $n şut çekti ama kaybetti", "$team $n şutla bastırdı, sonuç alamadı"))
                    else pick(30, arrayOf("$team $n şuta rağmen kazanamadı", "$team $n şut çekti ama kazanamadı", "$team $n şutla bastırdı, galibiyeti bulamadı"))
                }
            }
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
            for ((team, p) in listOf(h to hp, a to ap)) if (p >= 65) {
                val n = p.toInt()
                return pick(31, arrayOf("$team topa %$n sahip oldu", "$team topu %$n oranında elinde tuttu", "Topa sahip olmada $team baskındı: %$n"))
            }
        }
        return null
    }

    /**
     * Oyuncu adı: oyuncu dizinindeki doğru yazım ([full]); dizindeki uzun yabancı adlar ("Carlos Espí Escrihuela",
     * "Lucas Torreira di Pascua") yerine maçtaki kısa ad ([short]). Türkçe harfli tam ad ("Barış Alper Yılmaz") kalır.
     */
    private fun pretty(full: String?, short: String?): String? {
        val f = full?.trim()?.takeIf { it.isNotEmpty() }
        val s = short?.trim()?.takeIf { it.isNotEmpty() }
        return if (f != null && s != null && f.split(' ').size > 2 && f.none { it in "ğışçöüİĞŞÇÖÜ" }) s else f ?: s
    }

    private data class Quint(val team: String, val mine: Double, val other: Double, val lost: Boolean, val drew: Boolean)

    private fun dec(x: Double) = String.format(Locale.US, "%.2f", x).replace('.', ',')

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

    // ---- Türkçe ekler ----

    private const val VOWELS = "aeıioöuü"
    private const val VOICELESS = "fstkçşhp"

    /** Bir sözcüğün ek için gereken bilgisi: son ünlü, ünlüyle bitiyor mu, sert ünsüzle bitiyor mu */
    private class Sound(val lastVowel: Char, val endsVowel: Boolean, val hard: Boolean) {
        val back get() = lastVowel in "aıou"
        /** iki yönlü ünlü: a / e */
        val a2 get() = if (back) 'a' else 'e'
        /** dört yönlü ünlü: ı / i / u / ü */
        val i4 get() = when (lastVowel) { 'a', 'ı' -> 'ı'; 'e', 'i' -> 'i'; 'o', 'u' -> 'u'; else -> 'ü' }
    }

    /** Sayının okunuşunun son sözcüğü: "87" -> "yedi", "90" -> "doksan", "100" -> "yüz", "0" -> "sıfır" */
    private fun numberWord(n: Int): String {
        val units = arrayOf("sıfır", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz")
        val tens = arrayOf("", "on", "yirmi", "otuz", "kırk", "elli", "altmış", "yetmiş", "seksen", "doksan")
        return when {
            n % 10 != 0 -> units[n % 10]
            n == 0 -> units[0]
            (n / 10) % 10 != 0 -> tens[(n / 10) % 10]
            n % 1000 != 0 -> "yüz"
            else -> "bin"
        }
    }

    private fun soundOf(word: String): Sound? {
        val w = word.lowercase(Locale.forLanguageTag("tr")).map { foldVowel(it) }.filter { it.isLetter() }
        if (w.isEmpty()) return null
        // ünsüz + y ya da "ey" ile biten yabancı adlar "i" gibi okunur ("Kelly", "Rooney"); "Aksoy" Türkçe kuralla
        val foreignY = w.size >= 2 && w.last() == 'y' && (w[w.size - 2] !in VOWELS || w[w.size - 2] == 'e')
        if (foreignY) return Sound('i', endsVowel = true, hard = false)
        val v = w.lastOrNull { it in VOWELS } ?: return null
        return Sound(v, w.last() in VOWELS, w.last() in VOICELESS)
    }

    /** Sayılı metnin ("2-1", "90+3") son sayısının okunuşu */
    private fun numberSound(text: String): Sound {
        val n = Regex("\\d+").findAll(text).lastOrNull()?.value?.toIntOrNull() ?: 0
        return soundOf(numberWord(n))!!
    }

    /** Sayıya bulunma eki ("90+2" -> "'de", "63" -> "'te", "90" -> "'da", "40" -> "'ta") */
    fun locative(text: String): String {
        val s = numberSound(text)
        return "'" + (if (s.hard) "t" else "d") + s.a2
    }

    /** Sayıya ayrılma eki ("0-2" -> "'den", "1-3" -> "'ten", "0-1" -> "'den", "0-6" -> "'dan") */
    fun numAblative(text: String): String {
        val s = numberSound(text)
        return "'" + (if (s.hard) "t" else "d") + s.a2 + "n"
    }

    /** Sayıya -lik eki ("2-1" -> "'lik", "3-0" -> "'lık", "4-1" -> "'lik", "5-3" -> "'lük") */
    fun numLik(text: String): String = "'l" + numberSound(text).i4 + "k"

    /**
     * Ada ilgi eki: son ünlüye göre ın / in / un / ün, ünlüyle bitende araya n ("Icardi'nin", "İsmail Yüksek'in",
     * "Osimhen'in", "Sara'nın"). Yabancı harfler okunuşuna yakın ünlüye çevrilir (é -> e, ä -> e, ø -> ö).
     */
    fun genitive(name: String): String {
        val w = name.trim()
        val s = soundOf(w.substringAfterLast(' ')) ?: return "$w'in"
        return "$w'" + (if (s.endsVowel) "n" else "") + s.i4 + "n"
    }

    /** Ada ayrılma eki: "Yüksek'ten", "Osimhen'den", "Icardi'den", "Sara'dan" */
    fun ablative(name: String): String {
        val w = name.trim()
        val s = soundOf(w.substringAfterLast(' ')) ?: return "$w'den"
        return "$w'" + (if (s.hard) "t" else "d") + s.a2 + "n"
    }

    private fun foldVowel(c: Char): Char = when (c) {
        'á', 'à', 'â', 'ã', 'å', 'ā' -> 'a'
        'é', 'è', 'ê', 'ë', 'ä', 'ę', 'ė', 'ē', 'æ' -> 'e'
        'í', 'ì', 'î', 'ï', 'ī' -> 'i'
        'ó', 'ò', 'ô', 'õ', 'ō' -> 'o'
        'ø', 'œ' -> 'ö'
        'ú', 'ù', 'û', 'ū' -> 'u'
        'ć', 'č' -> 'ç'
        'š', 'ś' -> 'ş'
        else -> c
    }
}
