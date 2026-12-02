package com.mactahmin.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

val LONDON: ZoneId = ZoneId.of("Europe/London")
val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")

enum class Competition(val code: String, val title: String, val short: String, val domestic: Boolean) {
    T1("T1", "Süper Lig", "TR", true),
    E0("E0", "Premier League", "ENG", true),
    SP1("SP1", "La Liga", "ESP", true),
    D1("D1", "Bundesliga", "GER", true),
    I1("I1", "Serie A", "ITA", true),
    F1("F1", "Ligue 1", "FRA", true),
    UCL("UCL", "Şampiyonlar Ligi", "ŞL", false),
    UEL("UEL", "Avrupa Ligi", "AL", false),
    UECL("UECL", "Konferans Ligi", "KL", false);

    companion object {
        val DOMESTIC = entries.filter { it.domestic }
        val EURO = entries.filter { !it.domestic }
        fun of(code: String?): Competition? = entries.firstOrNull { it.code == code?.trim() }
    }
}

/** Ortalama bahis oranları (ondalık). */
data class Odds(
    val home: Double,
    val draw: Double,
    val away: Double,
    val over25: Double?,
    val under25: Double?,
    /** Şirket şirket oranlar (Oranlar sekmesindeki tablolar için) */
    val book: OddsBook? = null,
)

/** Bir bahis şirketinin oranları: maç sonucu (1-X-2), 2,5 alt/üst (alt, üst), Asya handikapı (1, 2) */
data class BookPrices(
    val name: String,
    val ms: Triple<Double, Double, Double>?,
    val ou25: Pair<Double, Double>?,
    val ah: Pair<Double, Double>?,
    /** ortalama / en yüksek gibi özet satırı */
    val summary: Boolean = false,
)

/** Maçın oran tablosu; closing = maç başlamadan hemen önceki (kapanış) oranlar */
data class OddsBook(val closing: Boolean, val ahLine: Double?, val books: List<BookPrices>)

data class MatchStats(
    val homeShots: Int?, val awayShots: Int?,
    val homeOnTarget: Int?, val awayOnTarget: Int?,
    val homeCorners: Int?, val awayCorners: Int?,
    val homeYellow: Int?, val awayYellow: Int?,
    val homeRed: Int?, val awayRed: Int?,
)

data class Match(
    val comp: Competition,
    val season: String,
    /** İngiltere saatine göre tarih (veri kaynağındaki gibi). */
    val date: LocalDate,
    /** İngiltere saati, "HH:mm". */
    val time: String,
    val home: String,
    val away: String,
    val homeGoals: Int?,
    val awayGoals: Int?,
    val homeXg: Double? = null,
    val awayXg: Double? = null,
    val stats: MatchStats? = null,
    val odds: Odds? = null,
    /** Tarafsız saha (ör. final). */
    val neutral: Boolean = false,
    /** Avrupa kupası tur bilgisi (lig maçlarında null). */
    val cup: CupInfo? = null,
    /** Doğrulamada yapılan düzeltmenin açıklaması (ör. "Skor düzeltildi ...") */
    val note: String? = null,
    /** Saat (ve tarih) henüz kesinleşmedi (ESPN fikstürü) */
    val timeTbd: Boolean = false,
) {
    val played: Boolean get() = homeGoals != null && awayGoals != null

    /** Türkiye saatine çevrilmiş başlama zamanı. */
    val kickoff: LocalDateTime by lazy {
        val t = runCatching { LocalTime.parse(time.padStart(5, '0')) }.getOrNull() ?: LocalTime.NOON
        ZonedDateTime.of(date, t, LONDON).withZoneSameInstant(ISTANBUL).toLocalDateTime()
    }

    val key: String get() = "${comp.code}|$date|$home|$away"

    fun involves(team: String) = home == team || away == team
}

object Seasons {
    fun startYear(d: LocalDate): Int = if (d.monthValue >= 7) d.year else d.year - 1
    fun code(startYear: Int): String =
        (startYear % 100).toString().padStart(2, '0') + ((startYear + 1) % 100).toString().padStart(2, '0')
    fun current(d: LocalDate) = code(startYear(d))
    fun previous(d: LocalDate) = code(startYear(d) - 1)
}

/** Avrupa kupası maçının tur bilgisi (ESPN). */
data class CupInfo(
    /** league-phase, knockout-round-playoffs, round-of-16, quarterfinals, semifinals, final ... */
    val stage: String,
    /** Eleme turunda 1. ya da 2. maç */
    val leg: Int?,
    /** Bu maçtan sonraki toplam skor (rövanşlarda) */
    val aggHome: Int?,
    val aggAway: Int?,
    /** Tur atlayan: 'H' ev sahibi, 'A' deplasman */
    val advance: Char?,
    val note: String,
)

object Stages {
    const val LEAGUE_PHASE = "league-phase"

    private val ORDER = listOf(
        LEAGUE_PHASE, "knockout-round-playoffs", "round-of-16", "quarterfinals", "semifinals", "final",
    )

    fun label(stage: String): String = when (stage) {
        LEAGUE_PHASE -> "Lig Aşaması"
        "knockout-round-playoffs" -> "Play-off Turu"
        "round-of-16" -> "Son 16"
        "quarterfinals" -> "Çeyrek Final"
        "semifinals" -> "Yarı Final"
        "final" -> "Final"
        "" -> "Diğer"
        else -> stage.replace('-', ' ').replaceFirstChar { it.uppercase() }
    }

    fun order(stage: String): Int = ORDER.indexOf(stage).let { if (it < 0) 99 else it }

    fun isKnockout(stage: String): Boolean = stage.isNotEmpty() && stage != LEAGUE_PHASE && order(stage) < 99
}

/** Avrupa kupası lig aşaması resmi puan tablosu satırı. */
data class EuroTableRow(
    val rank: Int,
    val team: String,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val points: Int,
    val note: String,
) {
    val goalDiff get() = goalsFor - goalsAgainst
}

/** Doğrulama düzeltmesi (veri deposundaki data/corrections.csv). */
data class Correction(
    val div: String,
    val date: String,
    val home: String,
    val away: String,
    val homeGoals: Int?,
    val awayGoals: Int?,
    val newDate: java.time.LocalDate?,
    val newTime: String?,
    val note: String,
)
