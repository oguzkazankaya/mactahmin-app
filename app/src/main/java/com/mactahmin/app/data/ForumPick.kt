package com.mactahmin.app.data

/**
 * Forumda paylaşılan maç tahmini (supabase/forum_v54.sql `forum_pick_ok`, site forum.js `PICK` ile aynı kodlar).
 * Üye yorum kutusundaki + düğmesiyle tek seçenek ya da piyasada gerçekten olan birleşik seçeneklerden birini seçer
 * ([market]: MS & KG, MS & 1,5 / 2,5 Alt-Üst, 2,5 Alt-Üst & KG; çifte şans tek başına; kullanıcı kuralı); yalnızca maç başlamadan,
 * yalnızca ana yorumda, maç başına bir kez. Kod gruplar sırasıyla "&" ile birleşir: "1&BY", "X2&O2.5".
 */
object ForumPick {
    class Option(val code: String, val label: String, val test: (Int, Int) -> Boolean)
    class Group(val title: String, val options: List<Option>)

    val GROUPS = listOf(
        Group(
            "MAÇ SONUCU",
            listOf(
                Option("1", "MS 1") { h, a -> h > a },
                Option("X", "MS X") { h, a -> h == a },
                Option("2", "MS 2") { h, a -> h < a },
                Option("1X", "ÇŞ 1-X") { h, a -> h >= a },
                Option("12", "ÇŞ 1-2") { h, a -> h != a },
                Option("X2", "ÇŞ X-2") { h, a -> h <= a },
            ),
        ),
        Group(
            "TOPLAM GOL",
            listOf(
                Option("U1.5", "1,5 ALT") { h, a -> h + a <= 1 },
                Option("O1.5", "1,5 ÜST") { h, a -> h + a >= 2 },
                Option("U2.5", "2,5 ALT") { h, a -> h + a <= 2 },
                Option("O2.5", "2,5 ÜST") { h, a -> h + a >= 3 },
                Option("U3.5", "3,5 ALT") { h, a -> h + a <= 3 },
                Option("O3.5", "3,5 ÜST") { h, a -> h + a >= 4 },
            ),
        ),
        Group(
            "KARŞILIKLI GOL",
            listOf(
                Option("BY", "KG VAR") { h, a -> h > 0 && a > 0 },
                Option("BN", "KG YOK") { h, a -> h == 0 || a == 0 },
            ),
        ),
    )

    private val byCode = GROUPS.flatMap { it.options }.associateBy { it.code }

    /** Kodun seçenekleri (geçersizse null) */
    fun parts(code: String?): List<Option>? {
        if (code.isNullOrEmpty()) return null
        val p = code.split('&').map { byCode[it] ?: return null }
        if (p.isEmpty() || p.size > GROUPS.size) return null
        return p
    }

    /** Ekranda görünen başlık: "MS 1 & KG VAR" (geçersiz kodda null) */
    fun label(code: String?): String? = parts(code)?.joinToString(" & ") { it.label }

    /** Seçimin (her gruptan en fazla bir) kodu, gruplar sırasıyla; boşsa null */
    fun code(selected: Map<Int, String>): String? =
        GROUPS.indices.mapNotNull { selected[it] }.takeIf { it.isNotEmpty() }?.joinToString("&")

    /**
     * Seçim Türkiye'de yasal bahiste (İddaa) açılan bir tahmin mi (kullanıcı kuralları: "ÇŞ X-2 & 2,5 Alt" diye bir seçenek
     * yok; yalnızca İddaa'da açılan seçenekler): tek seçenek ya da İddaa'nın birleşik pazarları: Maç Sonucu ve 1,5 / 2,5 /
     * 3,5 Alt-Üst, Maç Sonucu ve Karşılıklı Gol, 2,5 Alt-Üst ve Karşılıklı Gol. Çifte şans hiçbir şeyle birleşmez; üçlü yok.
     */
    fun market(codes: List<String>): Boolean {
        if (codes.size <= 1) return true
        if (codes.size > 2) return false
        val set = codes.toSet()
        val ms = set.any { it in MS }
        return (ms && set.any { it in MS_GOALS }) || (ms && set.any { it in KG }) || (set.any { it in KG } && set.any { it in KG_GOALS })
    }

    private val MS = setOf("1", "X", "2")
    private val MS_GOALS = setOf("U1.5", "O1.5", "U2.5", "O2.5", "U3.5", "O3.5")
    private val KG = setOf("BY", "BN")
    private val KG_GOALS = setOf("U2.5", "O2.5")

    /** Seçenekler birlikte gerçekleşebilir mi (ör. "1,5 ALT & KG VAR" olamaz) */
    fun possible(parts: List<Option>): Boolean =
        (0..10).any { h -> (0..10).any { a -> parts.all { it.test(h, a) } } }

    /** Maç sonucuna (90 dakika) göre: tuttu mu (kod geçersizse null) */
    fun judge(code: String?, home: Int, away: Int): Boolean? = parts(code)?.all { it.test(home, away) }
}
