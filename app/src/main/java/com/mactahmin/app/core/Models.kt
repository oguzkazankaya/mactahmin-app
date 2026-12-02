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
)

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
