package com.mactahmin.app.core

/**
 * Ulusal liglerde sıranın anlamı: Avrupa kupalarına katılım, üst lige yükselme ve küme düşme bölgeleri.
 * Resmi veri: API-Football puan durumunun her sıra için verdiği açıklama (veri hattı apif_write.zone_code →
 * data/standings/<sezon>/<LİG>.csv "Zone" sütunu). Elle tutulan kural yok; açıklaması olmayan sıra renksiz.
 */
enum class Zone(val code: String, val label: String, val color: Long) {
    UCL("ucl", "Şampiyonlar Ligi", 0xFF13804A),
    UCL_Q("uclq", "Şampiyonlar Ligi ön eleme", 0xFF57B87A),
    UEL("uel", "Avrupa Ligi", 0xFF3F88C5),
    UEL_Q("uelq", "Avrupa Ligi ön eleme", 0xFF86B6E2),
    UECL("uecl", "Konferans Ligi", 0xFF6F42C1),
    UECL_Q("ueclq", "Konferans Ligi ön eleme", 0xFF8E5BD0),
    /** API yalnızca "Qualifying" / "Play-offs" diyor (hangi kupa olduğu yazmıyor) */
    EUR_Q("eurq", "Avrupa kupası ön eleme", 0xFF2FA7A0),
    PRO("pro", "Üst lige yükselme", 0xFF13804A),
    PRO_PO("propo", "Yükselme play-off'u", 0xFF57B87A),
    REL_PO("relpo", "Düşme play-off'u", 0xFFF0A030),
    REL("rel", "Küme düşme", 0xFFE53935);

    companion object {
        private val BY_CODE = entries.associateBy { it.code }
        fun of(code: String?): Zone? = code?.trim()?.let { BY_CODE[it] }
    }
}

object Zones {
    const val NOTE = "Renkler: sezon şu an bitse takımların gideceği Avrupa kupası ya da küme düşme. " +
        "Kupa şampiyonları ve UEFA'nın ek kontenjanlarına göre sıralar kayabilir."

    const val NOTE_SECOND = "Renkler: sezon şu an bitse üst lige yükselen, yükselme play-off'u oynayan " +
        "ve küme düşen takımlar (play-off / play-out sonuçlarına göre değişebilir)."

    /** Ligin bölge açıklaması (üst ligde Avrupa kupaları, ikinci ligde yükselme) */
    fun note(comp: Competition): String = if (comp.tier == 2) NOTE_SECOND else NOTE

    /** Bu tabloda kullanılan bölgeler (açıklama satırı için, sıralı) */
    fun legend(byRank: Map<Int, Zone>): List<Zone> = byRank.values.distinct().sortedBy { it.ordinal }
}
