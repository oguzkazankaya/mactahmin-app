package com.mactahmin.app.core

import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.min

/** Canlı skor (ESPN). state: "pre" başlamadı, "in" oynanıyor, "post" bitti. */
data class LiveScore(
    val state: String,
    val home: Int?,
    val away: Int?,
    /** Dakika ya da durum: "67'", "İY", "MS" ... */
    val clock: String,
)

/** ESPN skor tablosundaki bir maç. */
class EspnEvent(
    val comp: Competition,
    val home: String,
    val away: String,
    val kickoff: Instant,
    val live: LiveScore,
)

/**
 * ESPN maçlarını uygulamadaki maçlarla eşleştirir: aynı turnuva, başlama saati en fazla 3 saat farklı,
 * takım adları benzer (önce bilinen ad eşlemeleri, sonra harf / kelime benzerliği).
 */
object LiveMatcher {
    private val STOP = setOf(
        "fc", "cf", "ac", "as", "sc", "afc", "cd", "ud", "ss", "us", "club", "de", "the", "and", "1", "sv",
        "vfb", "vfl", "tsg", "rc", "ogc", "stade", "olympique", "calcio", "sk", "fk", "bk", "kv", "05", "04", "98", "07", "1846",
    )

    private fun tokens(s: String): List<String> =
        Names.normalize(s).replace(Regex("[^a-z0-9 ]"), " ").split(' ').filter { it.isNotBlank() && it !in STOP }

    /** 0..1 arası ad benzerliği */
    fun similarity(a: String, b: String): Double {
        if (Names.normalize(a) == Names.normalize(b)) return 1.0
        val ta = tokens(a)
        val tb = tokens(b)
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        var hit = 0
        for (t in ta) {
            if (tb.any { u -> u == t || (min(u.length, t.length) >= 4 && (u.startsWith(t.take(4)) || t.startsWith(u.take(4)))) }) hit++
        }
        return hit.toDouble() / min(ta.size, tb.size) * 0.9
    }

    fun match(events: List<EspnEvent>, matches: List<Match>, known: Set<String>): Map<String, LiveScore> {
        val out = HashMap<String, LiveScore>()
        val used = HashSet<String>()
        val scored = ArrayList<Triple<Double, EspnEvent, Match>>()
        for (e in events) {
            val h = Names.canonical(e.home, known)
            val a = Names.canonical(e.away, known)
            for (m in matches) {
                if (m.comp != e.comp) continue
                val ko = ZonedDateTime.of(m.kickoff, ISTANBUL).toInstant()
                if (abs(ko.epochSecond - e.kickoff.epochSecond) > 3 * 3600) continue
                val sh = similarity(h, m.home)
                val sa = similarity(a, m.away)
                if (sh < 0.4 || sa < 0.4) continue
                scored += Triple(sh + sa, e, m)
            }
        }
        val usedEvents = HashSet<EspnEvent>()
        for ((_, e, m) in scored.sortedByDescending { it.first }) {
            if (m.key in used || e in usedEvents) continue
            used += m.key
            usedEvents += e
            out[m.key] = e.live
        }
        return out
    }
}
