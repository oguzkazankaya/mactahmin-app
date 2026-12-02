package com.mactahmin.app.data

import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.EspnEvent
import com.mactahmin.app.core.LiveScore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/** ESPN'in herkese açık skor tablosundan canlı skorları çeker. */
class LiveService {
    private val slugs = mapOf(
        Competition.T1 to "tur.1",
        Competition.E0 to "eng.1",
        Competition.SP1 to "esp.1",
        Competition.D1 to "ger.1",
        Competition.I1 to "ita.1",
        Competition.F1 to "fra.1",
        Competition.UCL to "uefa.champions",
        Competition.UEL to "uefa.europa",
        Competition.UECL to "uefa.europa.conf",
    )

    suspend fun fetch(comps: Collection<Competition>, day: LocalDate): List<EspnEvent> = withContext(Dispatchers.IO) {
        coroutineScope {
            comps.mapNotNull { c -> slugs[c]?.let { c to it } }
                .map { (c, slug) -> async { runCatching { fetchOne(c, slug, day) }.getOrDefault(emptyList()) } }
                .awaitAll()
                .flatten()
        }
    }

    private fun fetchOne(comp: Competition, slug: String, day: LocalDate): List<EspnEvent> {
        val url = "https://site.api.espn.com/apis/site/v2/sports/soccer/$slug/scoreboard?dates=${day.format(DateTimeFormatter.BASIC_ISO_DATE)}"
        val c = URL(url).openConnection() as HttpURLConnection
        val text = try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            if (c.responseCode != 200) return emptyList()
            c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
        val events = JSONObject(text).optJSONArray("events") ?: return emptyList()
        val out = ArrayList<EspnEvent>()
        for (i in 0 until events.length()) {
            val ev = events.getJSONObject(i)
            val kickoff = parseInstant(ev.optString("date")) ?: continue
            val comp0 = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val competitors = comp0.optJSONArray("competitors") ?: continue
            var home: JSONObject? = null
            var away: JSONObject? = null
            for (j in 0 until competitors.length()) {
                val x = competitors.getJSONObject(j)
                if (x.optString("homeAway") == "home") home = x else away = x
            }
            if (home == null || away == null) continue
            val status = ev.optJSONObject("status") ?: comp0.optJSONObject("status")
            val type = status?.optJSONObject("type")
            val state = type?.optString("state") ?: "pre"
            val short = type?.optString("shortDetail").orEmpty()
            val clock = when {
                state == "post" -> "MS"
                state == "in" && (short.equals("HT", true) || type?.optString("name") == "STATUS_HALFTIME") -> "İY"
                state == "in" -> status?.optString("displayClock")?.takeIf { it.isNotBlank() } ?: short
                else -> ""
            }
            out += EspnEvent(
                comp = comp,
                home = home.optJSONObject("team")?.optString("displayName").orEmpty(),
                away = away.optJSONObject("team")?.optString("displayName").orEmpty(),
                kickoff = kickoff,
                live = LiveScore(
                    state = state,
                    home = home.optString("score").toIntOrNull(),
                    away = away.optString("score").toIntOrNull(),
                    clock = clock,
                ),
            )
        }
        return out
    }

    private fun parseInstant(s: String): Instant? =
        runCatching { Instant.parse(s) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(s.replace("Z", ":00Z")).toInstant() }.getOrNull()
}
