package com.mactahmin.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

val LONDON: ZoneId = ZoneId.of("Europe/London")
val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")

/** Yarışma türü: ulusal lig, Avrupa kupası, yerel (ulusal) kupa, milli takım turnuvası. */
enum class Kind { LEAGUE, EURO, CUP, NATIONAL }

enum class Competition(
    val code: String,
    val title: String,
    val short: String,
    val kind: Kind,
    /** ligin / yerel kupanın ülkesi ve bayrağı (Avrupa kupalarında yok) */
    val country: String? = null,
    val flag: String? = null,
    /** API-Football lig kimliği (canlı skor, logolar): bütün kodun tek kaynağı */
    val apiId: Int,
    /** lig basamağı (1: üst lig, 2: ikinci lig); kupalarda 0 */
    val tier: Int = 0,
    /** berabere biten maç uzatmasız doğrudan penaltıya gider (final hariç) */
    val noExtraTime: Boolean = false,
) {
    T1("T1", "Süper Lig", "TR", Kind.LEAGUE, "Türkiye", TR, 203, 1),
    E0("E0", "Premier Lig", "ENG", Kind.LEAGUE, "İngiltere", ENG, 39, 1),
    SP1("SP1", "La Liga", "ESP", Kind.LEAGUE, "İspanya", ESP, 140, 1),
    D1("D1", "Bundesliga", "GER", Kind.LEAGUE, "Almanya", GER, 78, 1),
    I1("I1", "Serie A", "ITA", Kind.LEAGUE, "İtalya", ITA, 135, 1),
    F1("F1", "Ligue 1", "FRA", Kind.LEAGUE, "Fransa", FRA, 61, 1),
    T2("T2", "1. Lig", "TR2", Kind.LEAGUE, "Türkiye", TR, 204, 2),
    E1("E1", "Championship", "EN2", Kind.LEAGUE, "İngiltere", ENG, 40, 2),
    SP2("SP2", "LaLiga 2", "ES2", Kind.LEAGUE, "İspanya", ESP, 141, 2),
    D2("D2", "2. Bundesliga", "GE2", Kind.LEAGUE, "Almanya", GER, 79, 2),
    I2("I2", "Serie B", "IT2", Kind.LEAGUE, "İtalya", ITA, 136, 2),
    F2("F2", "Ligue 2", "FR2", Kind.LEAGUE, "Fransa", FRA, 62, 2),
    UCL("UCL", "UEFA Şampiyonlar Ligi", "ŞL", Kind.EURO, apiId = 2),
    UEL("UEL", "UEFA Avrupa Ligi", "AL", Kind.EURO, apiId = 3),
    UECL("UECL", "UEFA Konferans Ligi", "KL", Kind.EURO, apiId = 848),
    TKF("TKF", "Türkiye Kupası", "TK", Kind.CUP, "Türkiye", TR, 206),
    FAC("FAC", "FA Cup", "FAC", Kind.CUP, "İngiltere", ENG, 45),
    EFL("EFL", "Lig Kupası (Carabao Cup)", "EFL", Kind.CUP, "İngiltere", ENG, 48, noExtraTime = true),
    CDR("CDR", "Kral Kupası (Copa del Rey)", "CDR", Kind.CUP, "İspanya", ESP, 143),
    DFB("DFB", "Almanya Kupası (DFB-Pokal)", "DFB", Kind.CUP, "Almanya", GER, 81),
    CIT("CIT", "İtalya Kupası (Coppa Italia)", "CIT", Kind.CUP, "İtalya", ITA, 137, noExtraTime = true),
    CDF("CDF", "Fransa Kupası (Coupe de France)", "CDF", Kind.CUP, "Fransa", FRA, 66, noExtraTime = true),
    // milli takımlar (API sezonları veri hattında bizim sezonlara dağıtılır; dosyalar national/<sezon>/<KOD>.csv)
    WC("WC", "Dünya Kupası", "DK", Kind.NATIONAL, apiId = 1),
    EC("EC", "Avrupa Şampiyonası", "AŞ", Kind.NATIONAL, apiId = 4),
    UNL("UNL", "UEFA Uluslar Ligi", "UL", Kind.NATIONAL, apiId = 5),
    WCQ("WCQ", "Dünya Kupası Avrupa Elemeleri", "DKE", Kind.NATIONAL, apiId = 32),
    ECQ("ECQ", "Avrupa Şampiyonası Elemeleri", "AŞE", Kind.NATIONAL, apiId = 960),
    FRI("FRI", "Hazırlık Maçları", "HZ", Kind.NATIONAL, apiId = 10);

    /** Ulusal lig (puan durumu, lig modeli). */
    val domestic: Boolean get() = kind == Kind.LEAGUE
    val euro: Boolean get() = kind == Kind.EURO
    /** Yerel (ulusal) kupa */
    val localCup: Boolean get() = kind == Kind.CUP
    /** Milli takım turnuvası (Dünya Kupası, Avrupa Şampiyonası, Uluslar Ligi, elemeler, hazırlık maçları) */
    val national: Boolean get() = kind == Kind.NATIONAL
    /** Eleme / kupa yapısı (Avrupa ya da yerel kupa): tur bilgisi, turnuva ağacı */
    val knockout: Boolean get() = kind != Kind.LEAGUE

    /** Başlıklarda kullanılan tam ad: "🏴 İngiltere - Premier Lig" (Avrupa kupalarında yalnızca kupa adı) */
    val label: String get() = if (country != null) "$flag $country - $title" else title

    companion object {
        /** Ulusal ligler */
        val DOMESTIC = entries.filter { it.kind == Kind.LEAGUE }
        /** Avrupa kupaları */
        val EURO = entries.filter { it.kind == Kind.EURO }
        /** Yerel kupalar */
        val CUPS = entries.filter { it.kind == Kind.CUP }
        /** Milli takım turnuvaları */
        val NATIONAL = entries.filter { it.kind == Kind.NATIONAL }
        /** Kupa görünümü olanlar (Avrupa + yerel kupalar + milli turnuvalar) */
        val KNOCKOUT = entries.filter { it.kind != Kind.LEAGUE }
        fun of(code: String?): Competition? = entries.firstOrNull { it.code == code?.trim() }
    }
}

private const val TR = "\uD83C\uDDF9\uD83C\uDDF7"
private const val ENG = "\uD83C\uDFF4\uDB40\uDC67\uDB40\uDC62\uDB40\uDC65\uDB40\uDC6E\uDB40\uDC67\uDB40\uDC7F"
private const val ESP = "\uD83C\uDDEA\uD83C\uDDF8"
private const val GER = "\uD83C\uDDE9\uD83C\uDDEA"
private const val ITA = "\uD83C\uDDEE\uD83C\uDDF9"
private const val FRA = "\uD83C\uDDEB\uD83C\uDDF7"

/** Ortalama bahis oranları (ondalık). */
data class Odds(
    val home: Double,
    val draw: Double,
    val away: Double,
    val over25: Double?,
    val under25: Double?,
    /** Asya handikapı: ev sahibine göre çizgi ve (1, 2) ortalama oranları */
    val ahLine: Double? = null,
    val ahHome: Double? = null,
    val ahAway: Double? = null,
    /**
     * Bütün pazarların ortalama oranları: kod -> oran (veri hattındaki "Mk" sütunu; bkz. [MarketBook]).
     * Motor yalnızca burada oranı olan seçenekleri öneri için hesaplar.
     */
    val book: Map<String, Double> = emptyMap(),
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
    /** Tarafsız saha (ör. final). */
    val neutral: Boolean = false,
    /** Avrupa kupası tur bilgisi (lig maçlarında null). */
    val cup: CupInfo? = null,
    /** Doğrulamada yapılan düzeltmenin açıklaması (ör. "Skor düzeltildi ...") */
    val note: String? = null,
    /** Saat (ve tarih) henüz kesinleşmedi */
    val timeTbd: Boolean = false,
    /** Uzatmaya giden kupa maçında 90 dakikanın skoru (tahminler buna göre değerlendirilir); [homeGoals] uzatmalar dahildir */
    val regHomeGoals: Int? = null,
    val regAwayGoals: Int? = null,
    /** İlk yarı skoru (veri dosyasının HTHG / HTAG sütunları; yalnızca oynanmış maçta, bilinmiyorsa null): takım istatistikleri */
    val halfHome: Int? = null,
    val halfAway: Int? = null,
    /**
     * Forumda paylaşılabilen, maçta oranı açılmış tahmin seçenekleri (veri hattının "Pk" sütunu, fetch_apif.pick_book; kodlar
     * data/ForumPick.kt ile aynı; "K<oyuncu kimliği>": kart görür pazarındaki oyuncu). Bilinmiyorsa null (bkz. [MarketBook.forumPicks]).
     */
    val picks: Set<String>? = null,
) {
    val played: Boolean get() = homeGoals != null && awayGoals != null

    /**
     * Türkiye saatine çevrilmiş başlama zamanı. Maç oluşurken bir kez hesaplanır: sıralamalarda ve süzmelerde binlerce kez
     * okunuyor (eskiden kilitli "lazy" idi; her okumada eşitleme maliyeti vardı).
     */
    val kickoff: LocalDateTime = kickoffOf(date, time)

    val key: String get() = "${comp.code}|$date|$home|$away"

    fun involves(team: String) = home == team || away == team
}

/** "HH:mm" (İngiltere saati) -> Türkiye saati; saat okunamazsa öğlen 12:00 */
private fun kickoffOf(date: LocalDate, time: String): LocalDateTime {
    val t = fastTime(time) ?: runCatching { LocalTime.parse(time.padStart(5, '0')) }.getOrNull() ?: LocalTime.NOON
    return ZonedDateTime.of(date, t, LONDON).withZoneSameInstant(ISTANBUL).toLocalDateTime()
}

/** Sık görülen "H:mm" / "HH:mm" biçimi için ayrıştırıcı (LocalTime.parse ile aynı sonuç; geçersizse null) */
private fun fastTime(s: String): LocalTime? {
    val c = s.indexOf(':')
    if (c !in 1..2 || s.length != c + 3) return null
    var h = 0
    for (i in 0 until c) { val d = s[i] - '0'; if (d !in 0..9) return null; h = h * 10 + d }
    val m1 = s[c + 1] - '0'; val m2 = s[c + 2] - '0'
    if (m1 !in 0..9 || m2 !in 0..9) return null
    val m = m1 * 10 + m2
    if (h > 23 || m > 59) return null
    return LocalTime.of(h, m)
}

object Seasons {
    fun startYear(d: LocalDate): Int = if (d.monthValue >= 7) d.year else d.year - 1
    fun code(startYear: Int): String =
        (startYear % 100).toString().padStart(2, '0') + ((startYear + 1) % 100).toString().padStart(2, '0')
    fun current(d: LocalDate) = code(startYear(d))
    fun previous(d: LocalDate) = code(startYear(d) - 1)
}

/** Takım kütüphanesindeki bilgiler (veri deposundaki data/teams.json). */
data class TeamInfo(
    /** Görünen tam ad (ör. "Sheffield Wednesday"; dosyada tarihsel olarak "Espn" sütunu) */
    val espn: String,
    val id: String?,
    val short: String?,
    val logo: String?,
    /** Takımın bu sezon oynadığı yarışma kodları */
    val comps: List<String>,
    /** canlı veri kaynağındaki (API-Football) takım kimliği */
    val apiId: Int? = null,
)

/** Kupa maçının tur bilgisi. */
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

    /** Tur sırası (Avrupa kupaları ve yerel kupalar; tur kodları) */
    private val ORDER = listOf(
        LEAGUE_PHASE, "preliminary-round", "qualifying-round", "first-round", "second-round", "third-round",
        "fourth-round", "fifth-round", "sixth-round", "seventh-round", "eighth-round", "round-of-64", "round-of-32", "knockout-round-playoffs", "round-of-16", "quarterfinals",
        "semifinals", "third-place", "final",
        // milli takım elemeleri / Uluslar Ligi play-off'ları
        "playoffs", "playoff-semifinals", "playoff-final",
    )

    fun label(stage: String): String = when (stage) {
        LEAGUE_PHASE -> "Lig Aşaması"
        "preliminary-round" -> "Ön Tur"
        "qualifying-round" -> "Eleme Turu"
        "first-round" -> "1. Tur"
        "second-round" -> "2. Tur"
        "third-round" -> "3. Tur"
        "fourth-round" -> "4. Tur"
        "fifth-round" -> "5. Tur"
        "sixth-round" -> "6. Tur"
        "seventh-round" -> "7. Tur"
        "eighth-round" -> "8. Tur"
        "round-of-64" -> "Son 64"
        "round-of-32" -> "Son 32"
        "knockout-round-playoffs" -> "Play-off Turu"
        "round-of-16" -> "Son 16"
        "quarterfinals" -> "Çeyrek Final"
        "semifinals" -> "Yarı Final"
        "final" -> "Final"
        "third-place" -> "Üçüncülük Maçı"
        "playoffs" -> "Play-off"
        "playoff-semifinals" -> "Play-off Yarı Final"
        "playoff-final" -> "Play-off Finali"
        FRIENDLY -> "Hazırlık Maçı"
        "" -> "Diğer"
        else -> if (isGroup(stage)) groupLabel(stage) else stage.replace('-', ' ').replaceFirstChar { it.uppercase() }
    }

    /** "group-a" -> "A Grubu"; Uluslar Ligi "group-b-c" -> "B Ligi · C Grubu", "group-a-1" -> "A Ligi · 1. Grup" */
    private fun groupLabel(stage: String): String {
        val parts = stage.removePrefix("group-").split('-')
        fun g(x: String) = if (x.all { it.isDigit() }) "$x. Grup" else x.uppercase() + " Grubu"
        return if (parts.size == 2) "${parts[0].uppercase()} Ligi · ${g(parts[1])}" else g(parts.joinToString("-"))
    }

    /** Milli takım hazırlık maçı (tur yok) */
    const val FRIENDLY = "friendly"

    fun order(stage: String): Int = if (isGroup(stage)) ORDER.indexOf("eighth-round") + 1 else ORDER.indexOf(stage).let { if (it < 0) 99 else it }

    /** Grup aşaması maçı ("group-a" …; ör. Türkiye Kupası) */
    fun isGroup(stage: String): Boolean = stage.startsWith("group-")

    fun isKnockout(stage: String): Boolean = stage.isNotEmpty() && stage != LEAGUE_PHASE && !isGroup(stage) && order(stage) < 99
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

/** Lisanslı veri kaynağının (API-Football) görsel adresleri: takım ve kupa logoları, oyuncu fotoğrafları */
object Media {
    fun team(apiId: Int) = "https://media.api-sports.io/football/teams/$apiId.png"
    fun league(apiId: Int) = "https://media.api-sports.io/football/leagues/$apiId.png"
    fun player(apiId: Int) = "https://media.api-sports.io/football/players/$apiId.png"

    /** Veri deposundaki logo önbelleği (logos/t/<kimlik>.png): veri güncellemesi her logoyu bir kez indirir */
    const val MIRROR = "https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/logos/"
    fun teamMirror(apiId: Int) = "${MIRROR}t/$apiId.png"
    /** lig / kupa logosu (logos/l/<kimlik>.png, veri güncellemesi indirir) */
    fun leagueMirror(apiId: Int) = "${MIRROR}l/$apiId.png"
}
