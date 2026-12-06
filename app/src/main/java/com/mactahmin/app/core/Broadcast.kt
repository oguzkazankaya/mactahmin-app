package com.mactahmin.app.core

import java.time.LocalDate

/**
 * Maçın Türkiye'deki yayıncısı (maç bilgisi kartında "Yayın"). Yayın hakları yarışma ve sezon başına: maç bazında
 * kanal (ör. beIN SPORTS 1 / 2) veri kaynağında yok, yayıncı kuruluş gösterilir.
 *
 * 2026-27 sezonu (Aralık 2026'da basındaki yayın haritalarından): TRT'nin UEFA anlaşması ve beIN'in Süper Lig / 1. Lig
 * anlaşması bu sezonun sonunda biter. Sezon dışındaki maçta yayın satırı gösterilmez (yanlış kanal yazılmasın);
 * yeni sezonda tablo ve tarihler güncellenir. Listede olmayan yarışmanın (alt ligler, Fransa Kupası) Türkiye
 * yayıncısı doğrulanamadı: satır çıkmaz.
 *
 * Site aynı tabloyu okur (tools/site/comps.py bu dosyadan üretir): yalnızca `"KOD" to "yayıncı"` satırları ve tarihler.
 */
object Broadcast {
    val FROM: LocalDate = LocalDate.of(2026, 7, 1)
    val UNTIL: LocalDate = LocalDate.of(2027, 6, 30)

    private val TR = mapOf(
        "T1" to "beIN SPORTS",
        "T2" to "beIN SPORTS · TRT Spor / tabii (seçili maçlar)",
        "TKF" to "ATV · A Spor",
        "E0" to "beIN SPORTS",
        "SP1" to "S Sport / S Sport Plus",
        "D1" to "S Sport / S Sport Plus",
        "I1" to "S Sport / S Sport Plus",
        "F1" to "beIN SPORTS",
        "UCL" to "TRT 1 · TRT Spor · tabii",
        "UEL" to "TRT Spor · tabii",
        "UECL" to "TRT Spor · tabii",
        "FAC" to "TRT Spor · tabii",
        "EFL" to "beIN SPORTS",
        "CDR" to "HT Spor",
        "DFB" to "S Sport Plus",
        "CIT" to "TRT Spor",
    )

    /** Maçın yayıncısı; bilinmiyorsa ya da maç tablonun sezonunda değilse null */
    fun channel(comp: Competition, date: LocalDate): String? =
        if (date.isBefore(FROM) || date.isAfter(UNTIL)) null else TR[comp.code]

    const val NOTE = "Türkiye yayıncısı; kanal maça göre değişebilir, her maç yayınlanmayabilir."
}
