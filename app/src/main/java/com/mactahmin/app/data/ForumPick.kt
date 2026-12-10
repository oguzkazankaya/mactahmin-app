package com.mactahmin.app.data

/**
 * Forumda paylaşılan maç tahmini (sunucu supabase/forum_v58.sql `forum_pick_ok` / `forum_pick_part`, site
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
    /** [half]: yarı alt/üst (üst için maçta da en az o kadar gol olmalı) */
    private fun ou(prefix: String, labelPrefix: String, lines: List<Double>, total: ((Int, Int) -> Int)?, half: Boolean = false) =
        lines.flatMap { l ->
            val n = line(l)
            listOf(
                Option("${prefix}U$l", "$labelPrefix$n ALT", "$n ALT", total?.let { t -> { h: Int, a: Int -> t(h, a) < l } }),
                Option(
                    "${prefix}O$l", "$labelPrefix$n ÜST", "$n ÜST", total?.let { t -> { h: Int, a: Int -> t(h, a) > l } },
                    if (half) { h: Int, a: Int -> h + a > l } else null,
                ),
            )
        }
    private val R3 = listOf("1", "X", "2")
    private fun res(r: String, h: Int, a: Int) = when (r) { "1" -> h > a; "X" -> h == a; else -> h < a }
    private fun hc(x: Int, y: Int) = Group(
        "HANDİKAPLI MAÇ SONUCU ($x:$y)",
        R3.map { r -> Option("HC$x$y.$r", "Handikap ($x:$y) $r", r, { h, a -> res(r, h + x, a + y) }) },
    )

    val CATEGORIES: List<Category> = listOf(
        Category(
            "Genel",
            listOf(
                Group("MAÇ SONUCU", R3.map { r -> Option(r, "MS $r", test = { h, a -> res(r, h, a) }) }),
                Group(
                    "ÇİFTE ŞANS",
                    listOf(
                        Option("1X", "ÇŞ 1-X", test = { h, a -> h >= a }),
                        Option("12", "ÇŞ 1-2", test = { h, a -> h != a }),
                        Option("X2", "ÇŞ X-2", test = { h, a -> h <= a }),
                    ),
                ),
                Group("TOPLAM GOL ALT / ÜST", ou("", "", listOf(0.5, 1.5, 2.5, 3.5, 4.5, 5.5, 6.5), { h, a -> h + a })
                    .map { o -> Option(o.code, o.chip, o.chip, o.test) }),
                Group(
                    "KARŞILIKLI GOL",
                    listOf(
                        Option("BY", "KG VAR", test = { h, a -> h > 0 && a > 0 }),
                        Option("BN", "KG YOK", test = { h, a -> h == 0 || a == 0 }),
                    ),
                ),
            ),
        ),
        Category(
            "Yarılar",
            listOf(
                Group(
                    "İLK YARI SONUCU",
                    R3.map { r -> Option("IY.$r", "İY $r", need = when (r) { "1" -> { h, _ -> h > 0 }; "2" -> { _, a -> a > 0 }; else -> null }) },
                ),
                Group("İLK YARI ÇİFTE ŞANS", listOf("1X" to "1-X", "12" to "1-2", "X2" to "X-2").map { (c, t) -> Option("IYC.$c", "İY ÇŞ $t", t) }),
                Group("İLK YARI / MAÇ SONUCU", R3.flatMap { a -> R3.map { b -> Option("IM.$a$b", "İY/MS $a/$b", "$a/$b", need = { h, x -> res(b, h, x) }) } }),
                Group("İKİNCİ YARI SONUCU", R3.map { r -> Option("2Y.$r", "2Y $r") }),
                Group("İLK YARI ALT / ÜST", ou("I", "İY ", listOf(0.5, 1.5, 2.5), null, half = true)),
                Group(
                    "İLK YARI KARŞILIKLI GOL",
                    listOf(Option("IKG.1", "İY KG VAR", "Var", need = { h, a -> h > 0 && a > 0 }), Option("IKG.0", "İY KG YOK", "Yok")),
                ),
                Group("İLK YARI SKORU", HT_SCORES.map { (x, y) -> Option("IS$x-$y", "İY skor $x-$y", "$x-$y", need = { h, a -> h >= x && a >= y }) }),
                Group("İKİNCİ YARI ALT / ÜST", ou("2", "2Y ", listOf(0.5, 1.5, 2.5), null, half = true)),
                Group(
                    "EN ÇOK GOL OLACAK YARI",
                    listOf(
                        Option("CY.1", "En çok gol 1. yarıda", "1. yarı"),
                        Option("CY.X", "Yarılarda eşit gol", "Eşit"),
                        Option("CY.2", "En çok gol 2. yarıda", "2. yarı"),
                    ),
                ),
                Group("%E YARI KAZANIR", listOf(Option("YK.E1", "Ev sahibi yarı kazanır", "Evet"), Option("YK.E0", "Ev sahibi yarı kazanamaz", "Hayır"))),
                Group("%D YARI KAZANIR", listOf(Option("YK.D1", "Deplasman yarı kazanır", "Evet"), Option("YK.D0", "Deplasman yarı kazanamaz", "Hayır"))),
                Group(
                    "%E HER İKİ YARIYI KAZANIR",
                    listOf(Option("HY.E1", "Ev sahibi iki yarıyı da kazanır", "Evet", need = { h, a -> h > a && h >= 2 }), Option("HY.E0", "Ev sahibi iki yarıyı da kazanamaz", "Hayır")),
                ),
                Group(
                    "%D HER İKİ YARIYI KAZANIR",
                    listOf(Option("HY.D1", "Deplasman iki yarıyı da kazanır", "Evet", need = { h, a -> a > h && a >= 2 }), Option("HY.D0", "Deplasman iki yarıyı da kazanamaz", "Hayır")),
                ),
            ),
        ),
        Category(
            "Goller",
            listOf(
                Group("%E ALT / ÜST", ou("E", "Ev ", listOf(0.5, 1.5, 2.5, 3.5), { h, _ -> h })),
                Group("%D ALT / ÜST", ou("D", "Dep ", listOf(0.5, 1.5, 2.5, 3.5), { _, a -> a })),
                Group(
                    "%E GOL YEMEDEN KAZANIR",
                    listOf(Option("GY.E1", "Ev sahibi gol yemeden kazanır", "Evet", { h, a -> h > a && a == 0 }), Option("GY.E0", "Ev sahibi gol yemeden kazanamaz", "Hayır", { h, a -> !(h > a && a == 0) })),
                ),
                Group(
                    "%D GOL YEMEDEN KAZANIR",
                    listOf(Option("GY.D1", "Deplasman gol yemeden kazanır", "Evet", { h, a -> a > h && h == 0 }), Option("GY.D0", "Deplasman gol yemeden kazanamaz", "Hayır", { h, a -> !(a > h && h == 0) })),
                ),
                Group(
                    "%E KALESİNİ GOLE KAPATIR",
                    listOf(Option("KS.E1", "Ev sahibi gol yemez", "Evet", { _, a -> a == 0 }), Option("KS.E0", "Ev sahibi gol yer", "Hayır", { _, a -> a > 0 })),
                ),
                Group(
                    "%D KALESİNİ GOLE KAPATIR",
                    listOf(Option("KS.D1", "Deplasman gol yemez", "Evet", { h, _ -> h == 0 }), Option("KS.D0", "Deplasman gol yer", "Hayır", { h, _ -> h > 0 })),
                ),
                Group(
                    "TOPLAM GOL ARALIĞI",
                    listOf(
                        Option("TA01", "Gol 0-1", "0-1", { h, a -> h + a <= 1 }),
                        Option("TA23", "Gol 2-3", "2-3", { h, a -> h + a in 2..3 }),
                        Option("TA45", "Gol 4-5", "4-5", { h, a -> h + a in 4..5 }),
                        Option("TA6", "Gol 6+", "6+", { h, a -> h + a >= 6 }),
                    ),
                ),
                Group(
                    "TOPLAM GOL TEK / ÇİFT",
                    listOf(Option("TEK", "Gol tek", "Tek", { h, a -> (h + a) % 2 == 1 }), Option("CIFT", "Gol çift", "Çift", { h, a -> (h + a) % 2 == 0 })),
                ),
                Group(
                    "İLK GOLÜ ATAN TAKIM",
                    listOf(Option("IG.1", "İlk gol ev sahibinin", "%E", need = { h, _ -> h > 0 }), Option("IG.0", "Gol olmaz", "Gol yok", { h, a -> h + a == 0 }), Option("IG.2", "İlk gol deplasmanın", "%D", need = { _, a -> a > 0 })),
                ),
                Group(
                    "HANGİ TAKIM KAÇ FARKLA KAZANIR",
                    listOf(
                        Option("FK.E3", "Ev 3+ farkla", "Ev 3+", { h, a -> h - a >= 3 }),
                        Option("FK.E2", "Ev 2 farkla", "Ev 2", { h, a -> h - a == 2 }),
                        Option("FK.E1", "Ev 1 farkla", "Ev 1", { h, a -> h - a == 1 }),
                        Option("FK.0", "Beraberlik", "Berabere", { h, a -> h == a }),
                        Option("FK.D1", "Dep 1 farkla", "Dep 1", { h, a -> a - h == 1 }),
                        Option("FK.D2", "Dep 2 farkla", "Dep 2", { h, a -> a - h == 2 }),
                        Option("FK.D3", "Dep 3+ farkla", "Dep 3+", { h, a -> a - h >= 3 }),
                    ),
                ),
            ),
        ),
        Category("Handikap", listOf(hc(0, 1), hc(0, 2), hc(0, 3), hc(1, 0), hc(2, 0), hc(3, 0))),
        Category(
            "Skor",
            listOf(
                Group("%E KAZANIR", SCORES.filter { (h, a) -> h > a }.map(::score)),
                Group("BERABERLİK", SCORES.filter { (h, a) -> h == a }.map(::score)),
                Group("%D KAZANIR", SCORES.filter { (h, a) -> h < a }.map(::score)),
            ),
        ),
        Category(
            "Korner / Kart",
            listOf(
                Group("TOPLAM KORNER ALT / ÜST", ou("C", "Korner ", listOf(7.5, 8.5, 9.5, 10.5, 11.5), null)),
                Group(
                    "EN ÇOK KORNER KULLANAN TAKIM",
                    listOf(Option("CR.1", "Daha çok korner ev sahibinin", "%E"), Option("CR.X", "Kornerler eşit", "Eşit"), Option("CR.2", "Daha çok korner deplasmanın", "%D")),
                ),
                Group("TOPLAM KART ALT / ÜST", ou("K", "Kart ", listOf(2.5, 3.5, 4.5, 5.5), null)),
                Group("KIRMIZI KART", listOf(Option("KK.1", "Kırmızı kart çıkar", "Var"), Option("KK.0", "Kırmızı kart çıkmaz", "Yok"))),
                Group("PENALTI", listOf(Option("PN.1", "Penaltı olur", "Var"), Option("PN.0", "Penaltı olmaz", "Yok"))),
            ),
        ),
    )

    private val SCORES: List<Pair<Int, Int>>
        get() = buildList {
            for (s in 0..8) for (h in s downTo 0) { val a = s - h; if (h <= 4 && a <= 4) add(h to a) }
        }.sortedWith(compareBy({ maxOf(it.first, it.second) }, { minOf(it.first, it.second) }))
    private val HT_SCORES: List<Pair<Int, Int>>
        get() = listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1, 2 to 0, 0 to 2, 2 to 1, 1 to 2, 2 to 2)
    private fun score(p: Pair<Int, Int>) = p.let { (x, y) -> Option("S$x-$y", "Skor $x-$y", "$x-$y", { h, a -> h == x && a == y }) }

    /** forum_v54.sql'in seçenekleri: sunucu bunları biliyor (v58 uygulanmadıysa seçici yalnızca bunları, tek tek gösterir) */
    val BASIC: Set<String> = setOf("1", "X", "2", "1X", "12", "X2", "U1.5", "O1.5", "U2.5", "O2.5", "U3.5", "O3.5", "BY", "BN")

    private val byCode: Map<String, Option> = CATEGORIES.flatMap { c -> c.groups.flatMap { it.options } }.associateBy { it.code }
    /** seçeneğin grubu (her gruptan bir seçenek) ve katalogdaki sırası (birleşik kod bu sırayla yazılır) */
    private val groupOf: Map<String, Int> = CATEGORIES.flatMap { it.groups }.flatMapIndexed { i, g -> g.options.map { it.code to i } }.toMap()
    private val rank: Map<String, Int> = byCode.keys.withIndex().associate { (i, c) -> c to i }

    /** Bir tahminde en çok bu kadar parça (yorum başlığı okunur kalsın; sunucu forum_v58.sql de aynı) */
    const val MAX_PARTS = 8

    fun option(code: String): Option? = byCode[code]

    /** Grup başlığı / düğme yazısındaki takım adları */
    fun named(text: String, home: String, away: String): String = text.replace("%E", home).replace("%D", away)

    /** Tahminin bir parçası: katalogdaki seçenek ya da oyuncu tahmini ([test] yalnızca skorla belli olanda, [need] olabilirlik koşulu) */
    class Part(val code: String, val label: String, val test: ((Int, Int) -> Boolean)?, val need: ((Int, Int) -> Boolean)?, val group: String)

    private fun part(x: String): Part? =
        byCode[x]?.let { Part(it.code, it.label, it.test, it.test ?: it.need, "g" + groupOf[x]) }
            ?: player(x)?.let { Part(it.code, it.label, null, null, "p" + it.code) }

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
     * Maça özel oyuncu tahmini (supabase/forum_v55.sql; kullanıcı isteği): "G<kimlik>:<kısa ad>" oyuncu gol atar,
     * "K<kimlik>:<kısa ad>" oyuncu kart görür. Öteki seçeneklerle birleşebilir (forum_v58.sql), yalnızca maçın oyuncu
     * pazarı açıksa (veri hattının pazar kaydında "G<kimlik>" oranları); sonucu sunucu canlı skor tablosundan yazar
     * (`pick_hit`: 90 dakika, kendi kalesine gol ve VAR'ın iptal ettiği gol sayılmaz, sarı ya da kırmızı kart, oynamazsa iade).
     */
    class Player(val goal: Boolean, val id: String, val name: String) {
        val code: String get() = (if (goal) "G" else "K") + id + ":" + name
        val label: String get() = name + if (goal) " gol atar" else " kart görür"
    }

    /**
     * Seçicideki oyuncu: kimlik, görünen kısa ad, ev sahibinden mi; [goal] gol atar pazarında, [card] kart görür pazarında
     * oranı açık (yalnızca açık olan seçenek gösterilir)
     */
    class PickPlayer(val id: String, val name: String, val home: Boolean, val goal: Boolean = true, val card: Boolean = false)

    private val PLAYER = Regex("^([GK])([0-9]{1,10}):([^:&]{2,32})$")

    fun player(code: String?): Player? {
        val m = PLAYER.matchEntire(code ?: return null) ?: return null
        return Player(m.groupValues[1] == "G", m.groupValues[2], m.groupValues[3])
    }

    /** Sunucunun kabul ettiği ada çevirir (forum_v55.sql forum_pick_player_ok: rakam ve işaret yok, en çok 32 harf); olmazsa null */
    fun cleanName(raw: String?): String? {
        val t = raw.orEmpty().replace(Regex("[0-9<>\"\\\\/@#_=+*!?%$;{}\\[\\]|~^`:&\\p{Cntrl}]"), "")
            .replace(Regex("\\s+"), " ").trim().take(32).trim()
        return t.takeIf { it.length >= 2 }
    }

    /** Açık seçeneklerdeki ("Pk") kart görür pazarının oyuncu kimlikleri ("K<kimlik>") */
    fun cardPlayers(picks: Set<String>?): List<String> =
        picks.orEmpty().filter { it.length > 1 && it[0] == 'K' && it.drop(1).all(Char::isDigit) }.map { it.drop(1) }.sorted()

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
