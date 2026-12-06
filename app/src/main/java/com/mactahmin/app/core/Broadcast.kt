package com.mactahmin.app.core

import java.time.LocalDate

/**
 * Maçın Türkiye'deki yayıncısı (maç bilgisi kartında "Yayın"). Kullanıcı kuralı: yayın kanalı yalnızca biliniyorsa
 * gösterilir. Maç bazında yayın verisi yok; yalnızca yayıncının o yarışmanın BÜTÜN maçlarını yayınladığı bilinen
 * yarışmalar listede (seçili maçları yayınlanan ya da kanalı maça göre değişen yarışmalar: 1. Lig, yerel kupalar yok).
 *
 * 2026-27 sezonu (Aralık 2026'da basındaki yayın haritalarından). Sezon dışındaki maçta satır gösterilmez (yanlış kanal
 * yazılmasın); yeni sezonda tablo ve tarihler güncellenir.
 *
 * Site aynı tabloyu okur (tools/site/comps.py bu dosyadan üretir): yalnızca `"KOD" to "yayıncı"` satırları ve tarihler.
 */
object Broadcast {
    val FROM: LocalDate = LocalDate.of(2026, 7, 1)
    val UNTIL: LocalDate = LocalDate.of(2027, 6, 30)

    private val TR = mapOf(
        "T1" to "beIN SPORTS",
        "E0" to "beIN SPORTS",
        "F1" to "beIN SPORTS",
        "SP1" to "S Sport Plus",
        "I1" to "S Sport Plus",
        "D1" to "S Sport Plus",
        "UCL" to "tabii",
        "UEL" to "tabii",
        "UECL" to "tabii",
    )

    /** Maçın yayıncısı; bilinmiyorsa ya da maç tablonun sezonunda değilse null */
    fun channel(comp: Competition, date: LocalDate): String? =
        if (date.isBefore(FROM) || date.isAfter(UNTIL)) null else TR[comp.code]
}
