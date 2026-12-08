package com.mactahmin.app.data

/**
 * Üyelik seviyeleri (site core.js M.levels ile birebir; puan sunucuda supabase/level_v46.sql member_stats):
 * yorum / yanıt saatte 1 puan (saat içindeki ilk yorum), yorumlarına başka üyelerden gelen her beğeni 1 puan.
 * Eşikler katlanarak gider: ilk adım 1 puan, her adım bir öncekinden %5 (en az 1 puan) fazla
 * (toplam 2: 1, 3: 3, 4: 6, 10: 45, 50: 1.892, 100: 28.482). Tam sayıyla hesaplanır (site ile birebir).
 * En yüksek seviye [MAX] (kullanıcı kararı: 200); çerçeve rengi her [PER_TIER] seviyede değişir (10 renk).
 * Rozet adları (Çaylak … Ölümsüz) şimdilik kullanıcıya gösterilmez (kullanıcı kararı); yalnızca seviye numarası ve renk.
 * Sınırı değiştirmek için [MAX] ve [PER_TIER] değişir (MAX = TIERS.size × PER_TIER); puan sunucuda değişmez.
 * Site core.js M.levels aynı değerleri taşır. Renkler temadan bağımsız.
 */
object Levels {
    /** her renk bu kadar seviye sürer */
    const val PER_TIER = 20
    /** saatte puan kazandıran yorum sayısı */
    const val HOURLY_COMMENTS = 1

    /** [name] şimdilik gösterilmez; [from]..[to] çerçevenin / numaranın zemini (aynıysa düz), [ink] yazı rengi */
    data class Tier(val index: Int, val name: String, val from: Long, val to: Long, val ink: Long) {
        val first: Int get() = index * PER_TIER + 1
        val last: Int get() = index * PER_TIER + PER_TIER
    }

    private const val WHITE = 0xFFFFFFFF
    val TIERS = listOf(
        Tier(0, "Çaylak", 0xFF66737C, 0xFF66737C, WHITE),
        Tier(1, "Altyapı", 0xFF2F8A43, 0xFF2F8A43, WHITE),
        Tier(2, "Yedek", 0xFF0F7F70, 0xFF0F7F70, WHITE),
        Tier(3, "As oyuncu", 0xFF2B6CC4, 0xFF2B6CC4, WHITE),
        Tier(4, "Kaptan", 0xFF7046C2, 0xFF7046C2, WHITE),
        Tier(5, "Yıldız", 0xFFF2C14E, 0xFFD08E1A, 0xFF3F2800),
        Tier(6, "Süperstar", 0xFFDCE3E8, 0xFF9DA9B3, 0xFF1E2A33),
        Tier(7, "Maestro", 0xFFC22F45, 0xFF7A1430, WHITE),
        Tier(8, "Efsane", 0xFF3A1670, 0xFF0B5162, 0xFF5CFFB2),
        Tier(9, "Ölümsüz", 0xFF2A2A2A, 0xFF0D0D0D, 0xFFF2C14E),
    )

    /** en yüksek seviye (renk sayısı × [PER_TIER]) */
    val MAX: Int get() = TIERS.size * PER_TIER

    /** her seviye adımı bir öncekinden yüzde bu kadar büyür */
    const val GROWTH_PCT = 5

    /** seviye N'nin (1'den) gereken toplam puanı: adım s₁ = 1, sₙ₊₁ = sₙ + max(1, ⌈sₙ·%5⌉) */
    private val table: LongArray by lazy {
        val t = LongArray(MAX)
        var step = 1L
        for (i in 1 until MAX) {
            t[i] = t[i - 1] + step
            step += maxOf(1L, (step * GROWTH_PCT + 99) / 100)
        }
        t
    }

    /** Seviyeye ulaşmak için gereken toplam puan */
    fun minPoints(level: Int): Long = table[level.coerceIn(1, MAX) - 1]

    /** Puanın seviyesi: minPoints(N) ≤ puan olan en büyük N (en fazla [MAX]) */
    fun level(points: Int): Int {
        var n = 1
        while (n < MAX && minPoints(n + 1) <= points) n++
        return n
    }

    fun tier(level: Int): Tier = TIERS[(level.coerceIn(1, MAX) - 1) / PER_TIER]
}

/** Bir üyenin forum sayıları: [comments] bütün görünür yorumları, [likes] başkalarından aldığı beğeniler */
data class MemberStats(
    val userId: String,
    val comments: Int,
    val likes: Int,
    val points: Int,
    /** üyelik başlangıcı (ISO) */
    val since: String?,
    /** profil fotoğrafının depodaki yolu (supabase/forum_v47.sql; yoksa null) */
    val avatar: String? = null,
    /** Supervisor hesabı mı (supabase/admin_v48.sql): forumda adı çerçeveli görünür */
    val supervisor: Boolean = false,
) {
    /** profil fotoğrafının adresi (herkese açık "avatars" deposu) */
    val avatarUrl: String? get() = avatar?.let { "$SUPABASE_URL/storage/v1/object/public/avatars/$it" }

    val level: Int get() = Levels.level(points)
}
