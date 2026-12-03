package com.mactahmin.app.core

/**
 * Ulusal liglerde sıralamanın anlamı: Avrupa kupalarına katılım, üst lige yükselme ve küme düşme bölgeleri.
 * UEFA katsayı sıralamasına ve ligin kurallarına bağlıdır; sezonda bir kez, sezon sonuna doğru güncellenir.
 * Kupa şampiyonları ve UEFA'nın ek kontenjanları bu sıraları kaydırabilir (sayfadaki notta yazılır).
 */
enum class Zone(val code: String, val label: String, val color: Long) {
    UCL("ucl", "Şampiyonlar Ligi", 0xFF13804A),
    UCL_Q("uclq", "Şampiyonlar Ligi ön eleme", 0xFF57B87A),
    UEL("uel", "Avrupa Ligi", 0xFF3F88C5),
    UEL_Q("uelq", "Avrupa Ligi ön eleme", 0xFF86B6E2),
    UECL_Q("ueclq", "Konferans Ligi ön eleme", 0xFF8E5BD0),
    PRO("pro", "Üst lige yükselme", 0xFF13804A),
    PRO_PO("propo", "Yükselme play-off'u", 0xFF57B87A),
    REL_PO("relpo", "Düşme play-off'u", 0xFFF0A030),
    REL("rel", "Küme düşme", 0xFFE53935),
}

object Zones {
    /** Bu kuralların geçerli olduğu sezon (sezon sonunda gözden geçirilir). */
    const val SEASON = "2026-27"

    /** Bölgelerin gösterdiği (gelecek) sezon. */
    const val NEXT = "2027-28"

    const val NOTE = "Renkler: sezon şu an bitse $NEXT sezonunda takımların gideceği Avrupa kupası ya da küme düşme. " +
        "Kupa şampiyonları ve UEFA'nın ek kontenjanlarına göre sıralar kayabilir."

    const val NOTE_SECOND = "Renkler: sezon şu an bitse $NEXT sezonunda üst lige yükselen, yükselme play-off'u oynayan " +
        "ve küme düşen takımlar (play-off / play-out sonuçlarına göre değişebilir)."

    /** Ligin bölge açıklaması (üst ligde Avrupa kupaları, ikinci ligde yükselme) */
    fun note(comp: Competition): String = when (comp) {
        // B takımları (ör. Real Sociedad B) üst lige çıkamaz: yükselme / play-off yeri bir sonraki takıma geçer
        Competition.SP2 -> "$NOTE_SECOND B takımları üst lige çıkamaz; bu sıralardaki B takımının yeri bir sonraki takıma geçer."
        // Serie B: 16.-17. arası 4 puandan fazlaysa play-out oynanmaz, 17. doğrudan düşer
        Competition.I2 -> "$NOTE_SECOND 16. ile 17. arasında 4 puandan fazla fark varsa play-out oynanmaz, 17. doğrudan düşer."
        else -> if (comp.tier == 2) NOTE_SECOND else NOTE
    }

    /** [top]: 1., 2., … sıranın bölgesi; [bottom]: sondan başa (son, sondan ikinci, …). */
    private class Rule(val top: List<Zone>, val bottom: List<Zone>)

    private val RULES: Map<Competition, Rule> = mapOf(
        Competition.E0 to Rule(listOf(Zone.UCL, Zone.UCL, Zone.UCL, Zone.UCL, Zone.UEL, Zone.UECL_Q), listOf(Zone.REL, Zone.REL, Zone.REL)),
        Competition.SP1 to Rule(listOf(Zone.UCL, Zone.UCL, Zone.UCL, Zone.UCL, Zone.UEL, Zone.UECL_Q), listOf(Zone.REL, Zone.REL, Zone.REL)),
        Competition.I1 to Rule(listOf(Zone.UCL, Zone.UCL, Zone.UCL, Zone.UCL, Zone.UEL, Zone.UECL_Q), listOf(Zone.REL, Zone.REL, Zone.REL)),
        Competition.D1 to Rule(listOf(Zone.UCL, Zone.UCL, Zone.UCL, Zone.UCL, Zone.UEL, Zone.UECL_Q), listOf(Zone.REL, Zone.REL, Zone.REL_PO)),
        Competition.F1 to Rule(listOf(Zone.UCL, Zone.UCL, Zone.UCL_Q, Zone.UEL, Zone.UECL_Q), listOf(Zone.REL, Zone.REL, Zone.REL_PO)),
        Competition.T1 to Rule(listOf(Zone.UCL, Zone.UCL_Q, Zone.UEL_Q, Zone.UECL_Q), listOf(Zone.REL, Zone.REL, Zone.REL)),
        // ikinci ligler: yükselme (doğrudan / play-off), küme düşme (doğrudan / play-off, play-out)
        // 2026-27'den itibaren Championship play-off'u 6 takımlı (3.-8.)
        Competition.E1 to Rule(listOf(Zone.PRO, Zone.PRO) + List(6) { Zone.PRO_PO }, List(3) { Zone.REL }),
        Competition.SP2 to Rule(listOf(Zone.PRO, Zone.PRO) + List(4) { Zone.PRO_PO }, List(4) { Zone.REL }),
        Competition.D2 to Rule(listOf(Zone.PRO, Zone.PRO, Zone.PRO_PO), listOf(Zone.REL, Zone.REL, Zone.REL_PO)),
        Competition.I2 to Rule(listOf(Zone.PRO, Zone.PRO) + List(6) { Zone.PRO_PO }, listOf(Zone.REL, Zone.REL, Zone.REL, Zone.REL_PO, Zone.REL_PO)),
        // 1. Lig: ilk iki doğrudan, 3.-6. play-off (tek takım çıkar), son dört düşer
        Competition.T2 to Rule(listOf(Zone.PRO, Zone.PRO) + List(4) { Zone.PRO_PO }, List(4) { Zone.REL }),
        Competition.F2 to Rule(listOf(Zone.PRO, Zone.PRO) + List(3) { Zone.PRO_PO }, listOf(Zone.REL, Zone.REL, Zone.REL_PO)),
    )

    /** [teams] takımlı ligde [rank]. sıranın bölgesi (yoksa null). */
    fun of(comp: Competition, rank: Int, teams: Int): Zone? {
        val r = RULES[comp] ?: return null
        r.top.getOrNull(rank - 1)?.let { return it }
        return r.bottom.getOrNull(teams - rank)
    }

    /** Bu ligde kullanılan bölgeler (açıklama satırı için, sıralı). */
    fun legend(comp: Competition): List<Zone> {
        val r = RULES[comp] ?: return emptyList()
        return (r.top + r.bottom).distinct().sortedBy { it.ordinal }
    }
}
