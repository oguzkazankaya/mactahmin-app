package com.mactahmin.app.data

/**
 * Forumda paylaşılan maç tahmini (sunucu supabase/forum_v59.sql `forum_pick_ok` / `forum_pick_eval`, site
 * docs/assets/m/pick.js ile aynı kodlar ve adlar; kullanıcı isteği: "1521 yasal bahis varken bizde 14 seçenek").
 * İddaa'nın maç pazarları sekmelere ayrılır ([CATEGORIES]); üye dilediği tahmini paylaşır (kullanıcı kuralı): seçenekleri ve
 * oyuncu tahminlerini dilediği gibi birleştirir, her gruptan bir tane, en çok [MAX_PARTS] parça, birlikte gerçekleşebilecek
 * olanlar ([toggle], [possible]). Yalnızca maç başlamadan, yalnızca ana yorumda, maç başına bir kez. Birleşik kod "&" ile:
 * "1&BY", "IM.21&CO9.5&G306:M. Salah".
 * Sonucu sunucu canlı skor tablosundan yazar (`pick_hit`); v54 seçeneklerinde (MS, ÇŞ, 1,5-3,5 Alt-Üst, KG) sunucu
 * yazmadıysa istemci 90 dakika skorundan hesaplar ([judge]).
 */
object ForumPick {
    /**
     * [label]: yorum başlığında ("İY/MS 1/2"), [chip]: seçicideki düğme ("1/2"); "%E" / "%D" ev sahibi / deplasman adı.
     * [test]: yalnızca 90 dakika skoruyla belli olan seçenekte (istemci yedeği); [need]: skorla belli olmayanda 90 dakika skorunun
     * sağlaması gereken (birleşimde olamayacak seçim kalmasın: "MS 2 & İY/MS 2/1" olmaz).
     */
    class Option(
        val code: String, val label: String, val chip: String = label,
        val test: ((Int, Int) -> Boolean)? = null, val need: ((Int, Int) -> Boolean)? = null,
    )
    class Group(val title: String, val options: List<Option>)
    class Category(val title: String, val groups: List<Group>)

    private fun line(x: Double) = x.toString().replace('.', ',')
    /** [from],5 .. [to],5 çizgileri */
    private fun lines(from: Int, to: Int) = (from..to).map { it + 0.5 }
    private val SUM: (Int, Int) -> Int = { h, a -> h + a }
    private val HOME: (Int, Int) -> Int = { h, _ -> h }
    private val AWAY: (Int, Int) -> Int = { _, a -> a }
    private fun yes(f: (Int, Int) -> Int): (Int, Int) -> Boolean = { h, a -> f(h, a) > 0 }

    /** alt / üst: [total] 90 dakika skorundan değer (skorla belli olanda), [over] üst için 90 dakika skorunda en az o kadar olmalı */
    private fun ou(prefix: String, labelPrefix: String, lines: List<Double>, total: ((Int, Int) -> Int)?, over: ((Int, Int) -> Int)? = null) =
        lines.flatMap { l ->
            val n = line(l)
            listOf(
                Option("${prefix}U$l", "$labelPrefix$n ALT", "$n ALT", total?.let { t -> { h: Int, a: Int -> t(h, a) < l } }),
                Option(
                    "${prefix}O$l", "$labelPrefix$n ÜST", "$n ÜST", total?.let { t -> { h: Int, a: Int -> t(h, a) > l } },
                    over?.let { t -> { h: Int, a: Int -> t(h, a) > l } },
                ),
            )
        }
    private val R3 = listOf("1", "X", "2")
    private val DC = listOf("1X" to "1-X", "12" to "1-2", "X2" to "X-2")
    private fun res(r: String, h: Int, a: Int) = when (r) { "1" -> h > a; "X" -> h == a; else -> h < a }
    /** handikaplı sonuç: [p] kod öneki, [lp] başlık öneki, [tt] grup başlığı; [score] yalnızca maç skoru handikabında */
    private fun hc(p: String, lp: String, tt: String, x: Int, y: Int, score: Boolean) = Group(
        "$tt ($x:$y)",
        R3.map { r -> Option("$p$x$y.$r", "$lp ($x:$y) $r", r, if (score) { h, a -> res(r, h + x, a + y) } else null) },
    )
    private fun hcs(p: String, lp: String, tt: String, lines: List<Pair<Int, Int>>, score: Boolean = false) =
        lines.map { (x, y) -> hc(p, lp, tt, x, y, score) }
    /** skorlar 0-0 .. [max]-[max], önce küçük skorlar */
    private fun scores(max: Int): List<Pair<Int, Int>> =
        (0..max).flatMap { h -> (0..max).map { a -> h to a } }
            .sortedWith(compareBy({ maxOf(it.first, it.second) }, { minOf(it.first, it.second) }, { -it.first }))
    private fun score(p: Pair<Int, Int>) = p.let { (x, y) -> Option("S$x-$y", "Skor $x-$y", "$x-$y", { h, a -> h == x && a == y }) }
    private fun halfScore(pre: String, lp: String, p: Pair<Int, Int>) =
        p.let { (x, y) -> Option("$pre$x-$y", "$lp skor $x-$y", "$x-$y", need = { h, a -> h >= x && a >= y }) }
    /** tam sayı (0..[max]): [total] skorla belli olanda değer, [need] değilse 90 dakika skorundaki en az değer */
    private fun exact(p: String, lp: String, max: Int, total: ((Int, Int) -> Int)? = null, need: ((Int, Int) -> Int)? = null) =
        (0..max).map { n ->
            Option("$p$n", "$lp$n", "$n", total?.let { t -> { h: Int, a: Int -> t(h, a) == n } }, need?.let { t -> { h: Int, a: Int -> t(h, a) >= n } })
        }
    private fun oddEven(p: String, lp: String, total: ((Int, Int) -> Int)?) = listOf(
        Option("${p}TEK", "${lp}tek", "Tek", total?.let { t -> { h: Int, a: Int -> t(h, a) % 2 == 1 } }),
        Option("${p}CIFT", "${lp}çift", "Çift", total?.let { t -> { h: Int, a: Int -> t(h, a) % 2 == 0 } }),
    )
    private fun yesNo(p: String, yes: String, no: String, needYes: ((Int, Int) -> Boolean)? = null) =
        listOf(Option("${p}1", yes, "Evet", need = needYes), Option("${p}0", no, "Hayır"))
    private fun minute(n: Int) = Group(
        "İLK $n DAKİKA SONUCU",
        R3.map { r -> Option("D$n.$r", "İlk $n dk $r", r, need = when (r) { "1" -> yes(HOME); "2" -> yes(AWAY); else -> null }) },
    )
    private fun teams3(p: String, l1: String, lx: String, l2: String) =
        listOf(Option("$p.1", l1, "%E"), Option("$p.X", lx, "Eşit"), Option("$p.2", l2, "%D"))
    private fun halfMost(p: String, who: String) = listOf(
        Option("$p.1", "$who en çok golü 1. yarıda atar", "1. yarı"),
        Option("$p.X", "$who yarılarda eşit gol atar", "Eşit"),
        Option("$p.2", "$who en çok golü 2. yarıda atar", "2. yarı"),
    )
    /** maç istatistiği pazarları: toplam alt / üst, takımların alt / üstü, daha çok olan takım */
    private fun stat(p: String, lp: String, lo: String, gt: String, total: List<Double>, team: List<Double>) = listOf(
        Group("TOPLAM $gt ALT / ÜST", ou(p, "$lp ", total, null)),
        Group("%E $gt ALT / ÜST", ou("E$p", "Ev $lo ", team, null)),
        Group("%D $gt ALT / ÜST", ou("D$p", "Dep $lo ", team, null)),
        Group("DAHA ÇOK $gt HANGİ TAKIMDA", teams3("${p}R", "Daha çok $lo ev sahibinin", "$lp sayıları eşit", "Daha çok $lo deplasmanın")),
    )
    private fun G(title: String, options: List<Option>) = Group(title, options)
    private fun O(code: String, label: String, chip: String = label, test: ((Int, Int) -> Boolean)? = null, need: ((Int, Int) -> Boolean)? = null) =
        Option(code, label, chip, test, need)

    val CATEGORIES: List<Category> = listOf(
        Category(
            "Genel",
            listOf(
                G("MAÇ SONUCU", R3.map { r -> O(r, "MS $r", test = { h, a -> res(r, h, a) }) }),
                G("ÇİFTE ŞANS", listOf(O("1X", "ÇŞ 1-X", test = { h, a -> h >= a }), O("12", "ÇŞ 1-2", test = { h, a -> h != a }), O("X2", "ÇŞ X-2", test = { h, a -> h <= a }))),
                G("TOPLAM GOL ALT / ÜST", ou("", "", lines(0, 9), SUM)),
                G("KARŞILIKLI GOL", listOf(O("BY", "KG VAR", test = { h, a -> h > 0 && a > 0 }), O("BN", "KG YOK", test = { h, a -> h == 0 || a == 0 }))),
                G("BERABERLİKTE İADE", listOf(O("DNB.1", "MS 1 (beraberlikte iade)", "%E", need = { h, a -> h > a }), O("DNB.2", "MS 2 (beraberlikte iade)", "%D", need = { h, a -> a > h }))),
                G("GOLLÜ BERABERLİK", listOf(O("SD.1", "Gollü beraberlik", "Var", { h, a -> h == a && h > 0 }), O("SD.0", "Gollü beraberlik olmaz", "Yok", { h, a -> !(h == a && h > 0) }))),
            ),
        ),
        Category(
            "Yarılar",
            listOf(
                G("İLK YARI SONUCU", R3.map { r -> O("IY.$r", "İY $r", need = when (r) { "1" -> yes(HOME); "2" -> yes(AWAY); else -> null }) }),
                G("İLK YARI ÇİFTE ŞANS", DC.map { (c, t) -> O("IYC.$c", "İY ÇŞ $t", t) }),
                G("İLK YARI / MAÇ SONUCU", R3.flatMap { a -> R3.map { b -> O("IM.$a$b", "İY/MS $a/$b", "$a/$b", need = { h, x -> res(b, h, x) }) } }),
                G("İKİNCİ YARI SONUCU", R3.map { r -> O("2Y.$r", "2Y $r") }),
                G("İLK YARI ALT / ÜST", ou("I", "İY ", lines(0, 5), null, SUM)),
                G("İLK YARI KARŞILIKLI GOL", listOf(O("IKG.1", "İY KG VAR", "Var", need = { h, a -> h > 0 && a > 0 }), O("IKG.0", "İY KG YOK", "Yok"))),
                G("İLK YARI SKORU", scores(5).map { halfScore("IS", "İY", it) }),
                G("İKİNCİ YARI ALT / ÜST", ou("2", "2Y ", lines(0, 5), null, SUM)),
                G("EN ÇOK GOL OLACAK YARI", listOf(O("CY.1", "En çok gol 1. yarıda", "1. yarı"), O("CY.X", "Yarılarda eşit gol", "Eşit"), O("CY.2", "En çok gol 2. yarıda", "2. yarı"))),
                G("%E YARI KAZANIR", listOf(O("YK.E1", "Ev sahibi yarı kazanır", "Evet"), O("YK.E0", "Ev sahibi yarı kazanamaz", "Hayır"))),
                G("%D YARI KAZANIR", listOf(O("YK.D1", "Deplasman yarı kazanır", "Evet"), O("YK.D0", "Deplasman yarı kazanamaz", "Hayır"))),
                G("%E HER İKİ YARIYI KAZANIR", listOf(O("HY.E1", "Ev sahibi iki yarıyı da kazanır", "Evet", need = { h, a -> h > a && h >= 2 }), O("HY.E0", "Ev sahibi iki yarıyı da kazanamaz", "Hayır"))),
                G("%D HER İKİ YARIYI KAZANIR", listOf(O("HY.D1", "Deplasman iki yarıyı da kazanır", "Evet", need = { h, a -> a > h && a >= 2 }), O("HY.D0", "Deplasman iki yarıyı da kazanamaz", "Hayır"))),
                G("İLK YARI BERABERLİKTE İADE", listOf(O("IDNB.1", "İY 1 (beraberlikte iade)", "%E", need = yes(HOME)), O("IDNB.2", "İY 2 (beraberlikte iade)", "%D", need = yes(AWAY)))),
                G("İLK YARI TEK / ÇİFT", oddEven("I", "İY gol ", null)),
                G("İLK YARI GOL SAYISI", exact("ITG", "İY toplam gol ", 4, need = SUM)),
                G("İLK YARIDA İLK GOLÜ ATAN", listOf(O("IIG.1", "İY ilk gol ev sahibinin", "%E", need = yes(HOME)), O("IIG.0", "İY gol olmaz", "Gol yok"), O("IIG.2", "İY ilk gol deplasmanın", "%D", need = yes(AWAY)))),
                G("%E İLK YARI ALT / ÜST", ou("IE", "Ev İY ", lines(0, 4), null, HOME)),
                G("%D İLK YARI ALT / ÜST", ou("ID", "Dep İY ", lines(0, 4), null, AWAY)),
                G("İKİNCİ YARI ÇİFTE ŞANS", DC.map { (c, t) -> O("2YC.$c", "2Y ÇŞ $t", t) }),
                G("İKİNCİ YARI BERABERLİKTE İADE", listOf(O("2DNB.1", "2Y 1 (beraberlikte iade)", "%E", need = yes(HOME)), O("2DNB.2", "2Y 2 (beraberlikte iade)", "%D", need = yes(AWAY)))),
                G("İKİNCİ YARI KARŞILIKLI GOL", listOf(O("2KG.1", "2Y KG VAR", "Var", need = { h, a -> h > 0 && a > 0 }), O("2KG.0", "2Y KG YOK", "Yok"))),
                G("İKİNCİ YARI TEK / ÇİFT", oddEven("2", "2Y gol ", null)),
                G("İKİNCİ YARI GOL SAYISI", exact("2TG", "2Y toplam gol ", 4, need = SUM)),
                G("İKİNCİ YARI SKORU", scores(5).map { halfScore("2S", "2Y", it) }),
                G("%E İKİNCİ YARI ALT / ÜST", ou("2E", "Ev 2Y ", lines(0, 4), null, HOME)),
                G("%D İKİNCİ YARI ALT / ÜST", ou("2D", "Dep 2Y ", lines(0, 4), null, AWAY)),
                G("%E EN ÇOK GOLÜ HANGİ YARIDA ATAR", halfMost("ECY", "Ev sahibi")),
                G("%D EN ÇOK GOLÜ HANGİ YARIDA ATAR", halfMost("DCY", "Deplasman")),
                G("İKİ YARIDA DA GOL OLUR", yesNo("IYG.", "İki yarıda da gol olur", "İki yarıda da gol olmaz") { h, a -> h + a >= 2 }),
                G("%E İKİ YARIDA DA GOL ATAR", yesNo("TYG.E", "Ev sahibi iki yarıda da gol atar", "Ev sahibi iki yarıda da gol atamaz") { h, _ -> h >= 2 }),
                G("%D İKİ YARIDA DA GOL ATAR", yesNo("TYG.D", "Deplasman iki yarıda da gol atar", "Deplasman iki yarıda da gol atamaz") { _, a -> a >= 2 }),
                G("İKİ YARIDA DA KARŞILIKLI GOL", yesNo("KGY.", "İki yarıda da KG var", "İki yarıda da KG yok") { h, a -> h >= 2 && a >= 2 }),
            ),
        ),
        Category(
            "Goller",
            listOf(
                G("%E ALT / ÜST", ou("E", "Ev ", lines(0, 6), HOME)),
                G("%D ALT / ÜST", ou("D", "Dep ", lines(0, 6), AWAY)),
                G("%E GOL YEMEDEN KAZANIR", listOf(O("GY.E1", "Ev sahibi gol yemeden kazanır", "Evet", { h, a -> h > a && a == 0 }), O("GY.E0", "Ev sahibi gol yemeden kazanamaz", "Hayır", { h, a -> !(h > a && a == 0) }))),
                G("%D GOL YEMEDEN KAZANIR", listOf(O("GY.D1", "Deplasman gol yemeden kazanır", "Evet", { h, a -> a > h && h == 0 }), O("GY.D0", "Deplasman gol yemeden kazanamaz", "Hayır", { h, a -> !(a > h && h == 0) }))),
                G("%E KALESİNİ GOLE KAPATIR", listOf(O("KS.E1", "Ev sahibi gol yemez", "Evet", { _, a -> a == 0 }), O("KS.E0", "Ev sahibi gol yer", "Hayır", { _, a -> a > 0 }))),
                G("%D KALESİNİ GOLE KAPATIR", listOf(O("KS.D1", "Deplasman gol yemez", "Evet", { h, _ -> h == 0 }), O("KS.D0", "Deplasman gol yer", "Hayır", { h, _ -> h > 0 }))),
                G(
                    "TOPLAM GOL ARALIĞI",
                    listOf(
                        O("TA01", "Gol 0-1", "0-1", { h, a -> h + a <= 1 }), O("TA23", "Gol 2-3", "2-3", { h, a -> h + a in 2..3 }),
                        O("TA45", "Gol 4-5", "4-5", { h, a -> h + a in 4..5 }), O("TA6", "Gol 6+", "6+", { h, a -> h + a >= 6 }),
                        O("TA4", "Gol 4+", "4+", { h, a -> h + a >= 4 }),
                    ),
                ),
                G("TOPLAM GOL SAYISI", exact("TG", "Toplam gol ", 6, SUM)),
                G("TOPLAM GOL TEK / ÇİFT", listOf(O("TEK", "Gol tek", "Tek", { h, a -> (h + a) % 2 == 1 }), O("CIFT", "Gol çift", "Çift", { h, a -> (h + a) % 2 == 0 }))),
                G("%E GOL SAYISI", exact("ETG", "Ev gol ", 3, HOME)),
                G("%D GOL SAYISI", exact("DTG", "Dep gol ", 3, AWAY)),
                G("%E GOL TEK / ÇİFT", oddEven("E", "Ev gol ", HOME)),
                G("%D GOL TEK / ÇİFT", oddEven("D", "Dep gol ", AWAY)),
                G("İLK GOLÜ ATAN TAKIM", listOf(O("IG.1", "İlk gol ev sahibinin", "%E", need = yes(HOME)), O("IG.0", "Gol olmaz", "Gol yok", { h, a -> h + a == 0 }), O("IG.2", "İlk gol deplasmanın", "%D", need = yes(AWAY)))),
                G("SON GOLÜ ATAN TAKIM", listOf(O("SG.1", "Son gol ev sahibinin", "%E", need = yes(HOME)), O("SG.0", "Son gol: gol olmaz", "Gol yok", { h, a -> h + a == 0 }), O("SG.2", "Son gol deplasmanın", "%D", need = yes(AWAY)))),
                G(
                    "HANGİ TAKIM KAÇ FARKLA KAZANIR",
                    listOf(
                        O("FK.E3", "Ev 3+ farkla", "Ev 3+", { h, a -> h - a >= 3 }), O("FK.E2", "Ev 2 farkla", "Ev 2", { h, a -> h - a == 2 }),
                        O("FK.E1", "Ev 1 farkla", "Ev 1", { h, a -> h - a == 1 }), O("FK.0", "Beraberlik", "Berabere", { h, a -> h == a }),
                        O("FK.D1", "Dep 1 farkla", "Dep 1", { h, a -> a - h == 1 }), O("FK.D2", "Dep 2 farkla", "Dep 2", { h, a -> a - h == 2 }),
                        O("FK.D3", "Dep 3+ farkla", "Dep 3+", { h, a -> a - h >= 3 }),
                    ),
                ),
                G(
                    "FARK (3 / 4+)",
                    listOf(
                        O("FM.E4", "Ev 4+ farkla", "Ev 4+", { h, a -> h - a >= 4 }), O("FM.E3", "Ev tam 3 farkla", "Ev 3", { h, a -> h - a == 3 }),
                        O("FM.D3", "Dep tam 3 farkla", "Dep 3", { h, a -> a - h == 3 }), O("FM.D4", "Dep 4+ farkla", "Dep 4+", { h, a -> a - h >= 4 }),
                    ),
                ),
                G("GERİDEN GELİP KAZANAN", listOf(O("GB.E", "Ev sahibi geriden gelip kazanır", "%E", need = { h, a -> h > a && a > 0 }), O("GB.D", "Deplasman geriden gelip kazanır", "%D", need = { h, a -> a > h && h > 0 }))),
                G("KENDİ KALESİNE GOL", listOf(O("OG.1", "Kendi kalesine gol olur", "Var", need = yes(SUM)), O("OG.0", "Kendi kalesine gol olmaz", "Yok"))),
                G("PENALTI", listOf(O("PN.1", "Penaltı olur", "Var"), O("PN.0", "Penaltı olmaz", "Yok"))),
                G("%E PENALTIDAN GOL ATAR", listOf(O("PNG.E", "Ev sahibi penaltıdan gol atar", "Evet", need = yes(HOME)))),
                G("%D PENALTIDAN GOL ATAR", listOf(O("PNG.D", "Deplasman penaltıdan gol atar", "Evet", need = yes(AWAY)))),
                G("%E PENALTI KAÇIRIR", listOf(O("PNK.E", "Ev sahibi penaltı kaçırır", "Evet"))),
                G("%D PENALTI KAÇIRIR", listOf(O("PNK.D", "Deplasman penaltı kaçırır", "Evet"))),
            ),
        ),
        Category("Dakika", listOf(minute(10), minute(15), minute(30), minute(60), minute(75))),
        Category(
            "Handikap",
            hcs("HC", "Handikap", "HANDİKAPLI MAÇ SONUCU", listOf(0 to 1, 0 to 2, 0 to 3, 0 to 4, 1 to 0, 2 to 0, 3 to 0, 4 to 0), score = true) +
                hcs("IHC", "İY handikap", "İLK YARI HANDİKAPLI SONUÇ", listOf(0 to 1, 0 to 2, 0 to 3, 1 to 0, 2 to 0, 3 to 0)) +
                hcs("2HC", "2Y handikap", "İKİNCİ YARI HANDİKAPLI SONUÇ", listOf(0 to 1, 0 to 2, 1 to 0, 2 to 0)),
        ),
        Category(
            "Skor",
            listOf(
                G("%E KAZANIR", scores(9).filter { (h, a) -> h > a }.map(::score)),
                G("BERABERLİK", scores(9).filter { (h, a) -> h == a }.map(::score)),
                G("%D KAZANIR", scores(9).filter { (h, a) -> h < a }.map(::score)),
            ),
        ),
        Category(
            "Korner",
            listOf(
                G("TOPLAM KORNER ALT / ÜST", ou("C", "Korner ", lines(3, 19), null)),
                G("EN ÇOK KORNER KULLANAN TAKIM", teams3("CR", "Daha çok korner ev sahibinin", "Kornerler eşit", "Daha çok korner deplasmanın")),
                G("KORNER ÇİFTE ŞANS", DC.map { (c, t) -> O("CRC.$c", "Korner ÇŞ $t", t) }),
                G("%E KORNER ALT / ÜST", ou("EC", "Ev korner ", lines(0, 12), null)),
                G("%D KORNER ALT / ÜST", ou("DC", "Dep korner ", lines(0, 12), null)),
                G(
                    "KORNER ARALIĞI",
                    listOf(O("CA05", "Korner 0-5", "0-5"), O("CA68", "Korner 6-8", "6-8"), O("CA911", "Korner 9-11", "9-11"), O("CA1214", "Korner 12-14", "12-14"), O("CA15", "Korner 15+", "15+")),
                ),
                G("TOPLAM KORNER SAYISI", exact("CE", "Korner sayısı ", 20)),
                G("KORNER TEK / ÇİFT", oddEven("C", "Korner ", null)),
            ) + hcs("CHC", "Korner handikap", "KORNER HANDİKAPLI SONUÇ", listOf(0 to 1, 0 to 2, 0 to 3, 1 to 0, 2 to 0, 3 to 0)),
        ),
        Category(
            "Kart",
            listOf(
                G("TOPLAM KART ALT / ÜST", ou("K", "Kart ", lines(0, 9), null)),
                G("%E KART ALT / ÜST", ou("EK", "Ev kart ", lines(0, 6), null)),
                G("%D KART ALT / ÜST", ou("DK", "Dep kart ", lines(0, 6), null)),
                G("%E SARI KART ALT / ÜST", ou("ESK", "Ev sarı kart ", lines(0, 5), null)),
                G("%D SARI KART ALT / ÜST", ou("DSK", "Dep sarı kart ", lines(0, 5), null)),
                G("EN ÇOK SARI KART GÖREN TAKIM", teams3("SKR", "Daha çok sarı kart ev sahibine", "Sarı kartlar eşit", "Daha çok sarı kart deplasmana")),
                G("İKİ TAKIM DA KART GÖRÜR", yesNo("KKG.", "İki takım da kart görür", "İki takım da kart görmez")),
                G("İKİ TAKIM DA 2+ KART GÖRÜR", yesNo("KK2.", "İki takım da 2+ kart görür", "İki takım da 2+ kart görmez")),
                G("İLK KARTI GÖREN TAKIM", listOf(O("IK.1", "İlk kart ev sahibine", "%E"), O("IK.0", "Kart çıkmaz", "Kart yok"), O("IK.2", "İlk kart deplasmana", "%D"))),
                G("KIRMIZI KART", listOf(O("KK.1", "Kırmızı kart çıkar", "Var"), O("KK.0", "Kırmızı kart çıkmaz", "Yok"))),
            ) + hcs("KHC", "Kart handikap", "KART HANDİKAPLI SONUÇ", listOf(0 to 1, 0 to 2, 1 to 0, 2 to 0)),
        ),
        Category(
            "İstatistik",
            stat("ST", "Şut", "şut", "ŞUT", lines(10, 40), lines(2, 25)) +
                stat("SO", "İsabetli şut", "isabetli şut", "İSABETLİ ŞUT", lines(1, 15), lines(0, 10)) +
                stat("FL", "Faul", "faul", "FAUL", lines(10, 35), lines(4, 20)) +
                stat("OF", "Ofsayt", "ofsayt", "OFSAYT", lines(0, 9), lines(0, 6)) +
                stat("SV", "Kurtarış", "kurtarış", "KURTARIŞ", lines(0, 12), lines(0, 8)),
        ),
    )

    /** forum_v54.sql'in seçenekleri: sunucu bunları biliyor (v58 uygulanmadıysa seçici yalnızca bunları, tek tek gösterir) */
    val BASIC: Set<String> = setOf("1", "X", "2", "1X", "12", "X2", "U1.5", "O1.5", "U2.5", "O2.5", "U3.5", "O3.5", "BY", "BN")

    private val byCode: Map<String, Option> = CATEGORIES.flatMap { c -> c.groups.flatMap { it.options } }.associateBy { it.code }
    /** seçeneğin grubu (her gruptan bir seçenek) ve katalogdaki sırası (birleşik kod bu sırayla yazılır) */
    private val groupOf: Map<String, Int> = CATEGORIES.flatMap { it.groups }.flatMapIndexed { i, g -> g.options.map { it.code to i } }.toMap()
    private val rank: Map<String, Int> = byCode.keys.withIndex().associate { (i, c) -> c to i }

    /** Bir tahminde en çok bu kadar parça (yorum başlığı okunur kalsın; sunucu forum_v59.sql de aynı) */
    const val MAX_PARTS = 8

    fun option(code: String): Option? = byCode[code]

    /** Grup başlığı / düğme yazısındaki takım adları */
    fun named(text: String, home: String, away: String): String = text.replace("%E", home).replace("%D", away)

    /** Tahminin bir parçası: katalogdaki seçenek ya da oyuncu tahmini ([test] yalnızca skorla belli olanda, [need] olabilirlik koşulu) */
    class Part(val code: String, val label: String, val test: ((Int, Int) -> Boolean)?, val need: ((Int, Int) -> Boolean)?, val group: String)

    private fun part(x: String): Part? =
        byCode[x]?.let { Part(it.code, it.label, it.test, it.test ?: it.need, "g" + groupOf[x]) }
            ?: player(x)?.let { Part(it.code, it.label, null, null, "p" + it.type + it.id) }

    /** Kodun parçaları (geçersiz, her gruptan birden çok, [MAX_PARTS]'tan fazla ya da birlikte gerçekleşemeyecekse null) */
    fun parts(code: String?): List<Part>? {
        if (code.isNullOrEmpty()) return null
        val p = code.split('&').map { part(it) ?: return null }
        if (p.isEmpty() || p.size > MAX_PARTS || p.map { it.group }.distinct().size != p.size || !possible(p)) return null
        return p
    }

    /** Ekranda görünen başlık: "MS 1 & KG VAR", "M. Salah gol atar" (geçersiz kodda null) */
    fun label(code: String?): String? = parts(code)?.joinToString(" & ") { it.label }

    /** Geçerli bir tahmin kodu mu */
    fun valid(code: String?): Boolean = parts(code) != null

    /** Kod yalnızca forum_v54.sql'in bildiği seçeneklerden mi (sunucu v58'siz de kabul eder) */
    fun basic(code: String?): Boolean = parts(code)?.all { it.code in BASIC } == true

    /** Parçalar birlikte gerçekleşebilir mi: 90 dakika skorunun sağlaması gerekenlerle ("1,5 ALT & KG VAR", "MS 2 & İY/MS 2/1" olamaz) */
    fun possible(parts: List<Part>): Boolean {
        val t = parts.mapNotNull { it.need }
        return t.isEmpty() || (0..10).any { h -> (0..10).any { a -> t.all { it(h, a) } } }
    }

    /**
     * Seçime dokunulunca yeni seçim (kullanıcı kuralı: dilediği tahmin): seçili olan kalkar; yoksa eklenir, aynı gruptaki
     * önceki seçim ve onunla birlikte gerçekleşemeyen seçimler bırakılır, [MAX_PARTS]'ı aşınca en eskisi düşer.
     * Kod katalog sırasıyla (oyuncular sonda).
     */
    fun toggle(current: List<String>, code: String): List<String> {
        if (code in current) return current - code
        val p = part(code) ?: return current
        var kept = listOf(p)
        for (c in current.asReversed()) {
            if (kept.size >= MAX_PARTS) break
            val q = part(c) ?: continue
            if (kept.any { it.group == q.group }) continue
            if (possible(kept + q)) kept = kept + q
        }
        return kept.sortedWith(compareBy({ rank[it.code] ?: Int.MAX_VALUE }, { it.code })).map { it.code }
    }

    /**
     * Oyuncu tahmininin türü (supabase/forum_v55.sql G / K, forum_v59.sql P…): [code] kod öneki, [chip] seçicideki ad,
     * [verb] başlıktaki eki ("M. Salah gol atar"), [threshold] eşikli mi ("2+ şut çeker").
     */
    class PlayerType(val code: String, val chip: String, val verb: String, val threshold: Boolean = false)

    val PLAYER_TYPES: List<PlayerType> = listOf(
        PlayerType("G", "Gol atar", "gol atar"), PlayerType("PF", "İlk golü atar", "ilk golü atar"),
        PlayerType("PL", "Son golü atar", "son golü atar"), PlayerType("PA", "Asist yapar", "asist yapar"),
        PlayerType("PB", "Gol veya asist", "gol veya asist yapar"), PlayerType("K", "Kart görür", "kart görür"),
        PlayerType("PS", "Şut", "şut çeker", true), PlayerType("PT", "İsabetli şut", "isabetli şut çeker", true),
        PlayerType("PU", "Faul", "faul yapar", true), PlayerType("PV", "Kurtarış", "kurtarış yapar", true),
    )
    private val playerType = PLAYER_TYPES.associateBy { it.code }

    /**
     * Maça özel oyuncu tahmini: "G<kimlik>:<kısa ad>" gol atar, "K<kimlik>:<kısa ad>" kart görür (v55), "PF.<kimlik>:<ad>"
     * ilk golü atar, "PS2.<kimlik>:<ad>" 2+ şut çeker (v59) … Öteki seçeneklerle birleşebilir, yalnızca maçta o oyuncunun o
     * pazarı açıksa; sonucu sunucu canlı skor tablosundan yazar (`pick_hit`; oynamazsa iade).
     */
    class Player(val type: String, val n: Int, val id: String, val name: String) {
        constructor(goal: Boolean, id: String, name: String) : this(if (goal) "G" else "K", 0, id, name)
        val goal: Boolean get() = type == "G"
        val token: String get() = token(type, n)
        val code: String get() = (if (type == "G" || type == "K") type else "$type${if (n > 0) n else ""}.") + id + ":" + name
        val label: String get() = "$name ${if (n > 0) "$n+ " else ""}${playerType[type]?.verb.orEmpty()}"
    }

    /** Seçicideki pazar belirteci: tür + eşik ("G", "PF", "PS2") */
    fun token(type: String, n: Int): String = if (n > 0) "$type$n" else type
    fun tokenType(token: String): String = token.trimEnd { it.isDigit() }
    fun tokenLevel(token: String): Int = token.drop(tokenType(token).length).toIntOrNull() ?: 0
    /** Belirteçten ("PS2") oyuncu tahmini */
    fun fromToken(token: String, id: String, name: String): Player? =
        playerType[tokenType(token)]?.let { t -> Player(t.code, if (t.threshold) tokenLevel(token) else 0, id, name) }
            ?.takeIf { player(it.code) != null }

    /**
     * Seçicideki oyuncu: kimlik, görünen kısa ad, ev sahibinden mi; [markets] oranı açık pazarları ("G", "K", "PF", "PS2" …;
     * yalnızca açık olanlar gösterilir)
     */
    class PickPlayer(val id: String, val name: String, val home: Boolean, val markets: Set<String>) {
        constructor(id: String, name: String, home: Boolean, goal: Boolean = true, card: Boolean = false) :
            this(id, name, home, setOfNotNull("G".takeIf { goal }, "K".takeIf { card }))
        val goal: Boolean get() = "G" in markets
        val card: Boolean get() = "K" in markets
    }

    private val PLAYER = Regex("^([GK])([0-9]{1,10}):([^:&]{2,32})$")
    private val PLAYER_P = Regex("^(P[FLABSTUV])([1-9]?)\\.([0-9]{1,10}):([^:&]{2,32})$")
    private val TOKEN = Regex("^([GK])([0-9]{1,10})$")
    private val TOKEN_P = Regex("^(P[FLABSTUV])([1-9]?)\\.([0-9]{1,10})$")

    fun player(code: String?): Player? {
        PLAYER.matchEntire(code ?: return null)?.let { return Player(it.groupValues[1], 0, it.groupValues[2], it.groupValues[3]) }
        val m = PLAYER_P.matchEntire(code) ?: return null
        val t = playerType[m.groupValues[1]] ?: return null
        if (t.threshold != m.groupValues[2].isNotEmpty()) return null
        return Player(t.code, m.groupValues[2].toIntOrNull() ?: 0, m.groupValues[3], m.groupValues[4])
    }

    /** Açık seçenek listesindeki ("Pk") oyuncu belirteci: "G123", "K123", "PF.123", "PS2.123" -> (kimlik, "PS2") */
    fun playerToken(t: String): Pair<String, String>? {
        TOKEN.matchEntire(t)?.let { return it.groupValues[2] to it.groupValues[1] }
        val m = TOKEN_P.matchEntire(t) ?: return null
        val type = playerType[m.groupValues[1]] ?: return null
        if (type.threshold != m.groupValues[2].isNotEmpty()) return null
        return m.groupValues[3] to token(type.code, m.groupValues[2].toIntOrNull() ?: 0)
    }

    /** Oyuncuların açık pazarları: açık seçenek listesinden ([picks]) ve pazar kaydındaki gol atar oranlarından ([goals]) */
    fun playerMarkets(picks: Set<String>?, goals: Collection<String>): Map<String, Set<String>> {
        val out = LinkedHashMap<String, MutableSet<String>>()
        goals.forEach { out.getOrPut(it) { linkedSetOf() } += "G" }
        picks.orEmpty().sorted().forEach { t -> playerToken(t)?.let { (id, k) -> out.getOrPut(id) { linkedSetOf() } += k } }
        return out
    }

    /** Kod forum_v58.sql'in bildiği seçeneklerden mi (sunucu v59'suz yalnızca bunları kabul eder) */
    fun known58(code: String): Boolean = code in V58 || V58_RE.matches(code) || PLAYER.matches(code)
    private val V58 = setOf(
        "1", "X", "2", "1X", "12", "X2", "BY", "BN", "TEK", "CIFT", "TA01", "TA23", "TA45", "TA6",
        "CY.1", "CY.X", "CY.2", "IG.1", "IG.0", "IG.2", "KK.1", "KK.0", "PN.1", "PN.0",
        "YK.E1", "YK.E0", "YK.D1", "YK.D0", "HY.E1", "HY.E0", "HY.D1", "HY.D0",
        "FK.E3", "FK.E2", "FK.E1", "FK.0", "FK.D1", "FK.D2", "FK.D3", "IKG.1", "IKG.0",
        "GY.E1", "GY.E0", "GY.D1", "GY.D0", "KS.E1", "KS.E0", "KS.D1", "KS.D0", "CR.1", "CR.X", "CR.2",
    )
    private val V58_RE = Regex(
        "^([OU][0-6]\\.5|I[OU][0-2]\\.5|2[OU][0-2]\\.5|[ED][OU][0-3]\\.5|IS(0-0|1-0|0-1|1-1|2-0|0-2|2-1|1-2|2-2)|(IY|2Y)\\.[1X2]|" +
            "IYC\\.(1X|12|X2)|IM\\.[1X2][1X2]|HC(01|02|03|10|20|30)\\.[1X2]|S[0-4]-[0-4]|C[OU]([7-9]|1[01])\\.5|K[OU][2-5]\\.5)$",
    )

    /** Sunucunun kabul ettiği ada çevirir (forum_v55.sql forum_pick_player_ok: rakam ve işaret yok, en çok 32 harf); olmazsa null */
    fun cleanName(raw: String?): String? {
        val t = raw.orEmpty().replace(Regex("[0-9<>\"\\\\/@#_=+*!?%$;{}\\[\\]|~^`:&\\p{Cntrl}]"), "")
            .replace(Regex("\\s+"), " ").trim().take(32).trim()
        return t.takeIf { it.length >= 2 }
    }

    /** Pazar kaydındaki oyuncu gol atar oranlarından ("G<kimlik>" kodları) oyuncu kimlikleri, en olasıdan başlayarak */
    fun marketPlayers(book: Map<String, Double>?): List<String> =
        book.orEmpty().entries.filter { it.key.length > 1 && it.key[0] == 'G' && it.key.drop(1).all(Char::isDigit) }
            .sortedBy { it.value }.map { it.key.drop(1) }

    /** 90 dakika skoruna göre tuttu mu: yalnızca bütün parçaları skorla belli olan tahminde (ötekilerin sonucunu sunucu yazar), yoksa null */
    fun judge(code: String?, home: Int, away: Int): Boolean? {
        val t = parts(code)?.map { it.test ?: return null } ?: return null
        return t.all { it(home, away) }
    }
}
