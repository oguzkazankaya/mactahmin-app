package com.mactahmin.app

import androidx.compose.material.icons.filled.DateRange
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.DataAssembler
import com.mactahmin.app.core.Engine
import com.mactahmin.app.ui.DetailScreen
import com.mactahmin.app.ui.MacTahminTheme
import com.mactahmin.app.ui.MatchesScreen
import com.mactahmin.app.ui.StandingsPage
import com.mactahmin.app.ui.TeamPage
import com.mactahmin.app.ui.ThemeMode
import com.mactahmin.app.ui.ThemePrefs
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * Ekran görüntüsü denetimi: gerçek veriyle (mactahmin-data) başlıca ekranlar telefonsuz çizilir.
 *   SANTRA_DAY=2026-12-05 ./gradlew testDebugUnitTest -Pshots   → PNG dosyaları app/build/shots klasörüne
 * Yayın derlemesini etkilemez (yalnızca -Pshots ile çalışır).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ScreenshotTest {
    private val out = File(System.getProperty("santra.out") ?: "build/shots").apply { mkdirs() }
    private val today: LocalDate = System.getenv("SANTRA_DAY")?.let(LocalDate::parse) ?: LocalDate.now(com.mactahmin.app.core.ISTANBUL)

    private val engine: Engine by lazy {
        val dir = File(System.getProperty("santra.data")!!)
        val plan = DataAssembler.plan(today)
        val texts = DataAssembler.files(plan).associate { (p, _) -> p to File(dir, p).takeIf { it.isFile }?.readText() }
        Engine(DataAssembler.build(plan, { texts[it] }, offline = false), today)
    }

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        ThemePrefs.set(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
        captureRoboImage(File(out, "$name.png").path) {
            MacTahminTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Box { content() } }
            }
        }
    }

    @Test
    fun screens() {
        val e = engine
        val day = e.calendar.keys.filter { !it.isBefore(today) }.firstOrNull { e.calendar[it].orEmpty().size >= 6 } ?: today
        for (dark in listOf(false, true)) {
            val sfx = if (dark) "_koyu" else ""
            shot("maclar$sfx", dark) {
                MatchesScreen(
                    engine = e, day = day, onDay = {}, collapsed = emptySet(), onToggle = {},
                    listState = rememberLazyListState(), onOpen = {}, live = emptyMap(), goals = emptyMap(), onTable = {},
                )
            }
        }
        val m = e.calendar[day].orEmpty().first { e.predictable(it) }
        val a = e.analyze(m)
        shot("detay") { DetailScreen(e, a) }
        shot("detay_koyu", dark = true) { DetailScreen(e, a) }
        shot("karsilastirma") { androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) { com.mactahmin.app.ui.SeasonComparison(e, a) } }
        // Avrupa maçı (farklı ligler)
        e.calendar.tailMap(today, true).values.asSequence().flatten().firstOrNull { !it.comp.domestic && !it.comp.localCup && e.predictable(it) && e.teamLeague(it.home) != null && e.teamLeague(it.away) != null }?.let { em ->
            val ea = e.analyze(em)
            shot("karsilastirma_avrupa") { androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) { com.mactahmin.app.ui.SeasonComparison(e, ea) } }
        }
        shot("puan") { StandingsPage(e, Competition.T1, emptyMap(), onTeam = {}, onComp = {}) }
        if ("Man City" in e.knownTeams) shot("takim_ing") { TeamPage(e, "Man City", "2324", emptyMap(), followed = false, onMatch = {}) }
        shot("takim") { TeamPage(e, m.home, e.currentSeason, emptyMap(), followed = false, onMatch = {}) }
        shot("favoriler") {
            androidx.compose.runtime.CompositionLocalProvider(
                com.mactahmin.app.ui.LocalFavorites provides com.mactahmin.app.ui.FavState(e.calendar[day].orEmpty().take(3).map { it.key }.toSet(), null),
            ) { com.mactahmin.app.ui.FavoritesPage(e, emptyMap(), emptyMap(), emptyMap(), followed = setOf(m.home, m.away)) {} }
        }
        // oynanmış maç (dün ve öncesi)
        e.calendar.headMap(today).entries.reversed().asSequence().flatMap { it.value.asSequence() }
            .firstOrNull { it.played && e.predictable(it) }?.let { pm ->
                val pa = e.analyze(pm)
                shot("detay_oynandi") { DetailScreen(e, pa) }
                shot("karsilastirma_oynandi") { androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) { com.mactahmin.app.ui.SeasonComparison(e, pa) } }
            }
        // oyuncu verisi: veri kopyasındaki takım dosyası belleğe yüklenir (ağ yok)
        val spurs = e.data.teamInfo.entries.firstOrNull { it.value.id == "367" }?.key
        val pf = java.io.File(System.getenv("SANTRA_DATA") ?: "", "players/${e.currentSeason}/team/367.json")
        if (spurs != null && pf.isFile) {
            com.mactahmin.app.data.Players.prime(e.currentSeason, "367", pf.readText())
            shot("kadro") { TeamPage(e, spurs, e.currentSeason, emptyMap(), followed = false, initialTab = 1, onMatch = {}) }
            shot("oyuncu") { com.mactahmin.app.ui.PlayerPage(e, "194450", "367", "James Maddison", {}, {}) }
            shot("oyuncu_koyu", dark = true) { com.mactahmin.app.ui.PlayerPage(e, "194450", "367", "James Maddison", {}, {}) }
            val gk = java.io.File(System.getenv("SANTRA_DATA") ?: "", "players/${e.currentSeason}/team/367.json").readText()
                .let { org.json.JSONObject(it).getJSONArray("players") }
                .let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) }.filter { it.optString("pos") == "G" }.maxByOrNull { it.getJSONArray("log").length() } }
            if (gk != null) shot("oyuncu_kaleci") { com.mactahmin.app.ui.PlayerPage(e, gk.getString("id"), "367", gk.getString("name"), {}, {}) }
        }
        shot("arama") { com.mactahmin.app.ui.SearchPage(e, "gala", {}) {} }
        shot("puan_sl") { StandingsPage(e, Competition.UCL, emptyMap(), onTeam = {}) }
        shot("puan_kupa") { StandingsPage(e, Competition.FAC, emptyMap(), onTeam = {}) }
        shot("puan_dfb") { StandingsPage(e, Competition.DFB, emptyMap(), onTeam = {}) }
        shot("puan_cdf") { StandingsPage(e, Competition.CDF, emptyMap(), onTeam = {}) }
        shot("puan_t2") { StandingsPage(e, Competition.T2, emptyMap(), onTeam = {}, onComp = {}) }
        shot("puan_tkf") { StandingsPage(e, Competition.TKF, emptyMap(), onTeam = {}) }
        // yeni kupaların gelecek maçı (varsa): tahmin ekranı
        e.calendar.values.flatten().firstOrNull { it.comp == Competition.CIT && !it.played }?.let { cm -> shot("detay_cit") { DetailScreen(e, e.analyze(cm)) } }
        e.calendar.values.flatten().firstOrNull { it.comp == Competition.CDF && !it.played }?.let { cm -> shot("detay_cdf") { DetailScreen(e, e.analyze(cm)) } }
        run {
            val t0 = System.currentTimeMillis()
            (0L..6L).forEach { e.dayAnalyses(today.minusDays(it)) }
            println("karne 7 gün hesap: ${System.currentTimeMillis() - t0} ms")
        }
        shot("karne") { com.mactahmin.app.ui.RecordPage(e) {} }
        shot("auth") { com.mactahmin.app.ui.AuthPage {} }
        shot("iskelet") {
            androidx.compose.foundation.layout.Column(Modifier.padding(14.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    com.mactahmin.app.ui.SoftChip("Bugüne dön", {}); com.mactahmin.app.ui.SoftChip("Yalnızca canlı (2)", {}, selected = true); com.mactahmin.app.ui.SoftChip("Tüm ligleri daralt", {})
                }
            }
        }
        for (dark in listOf(false, true)) shot("bos" + if (dark) "_koyu" else "", dark) {
            com.mactahmin.app.ui.EmptyState(
                androidx.compose.material.icons.Icons.Filled.DateRange,
                "Bu tarihte maç yok",
                "Başka bir güne geçmek için üstteki günlere dokun ya da listeyi yana kaydır.",
                action = "Bugüne dön" to {},
            )
        }
        for (dark in listOf(false, true)) shot("altcubuk" + if (dark) "_koyu" else "", dark) {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Bottom) {
                com.mactahmin.app.ui.MainNavBar(com.mactahmin.app.ui.MainTab.Favorites) {}
            }
        }
        // telefonda büyük yazı boyutu (1,3): kesilen / kayan yazı var mı
        @androidx.compose.runtime.Composable
        fun big(content: @androidx.compose.runtime.Composable () -> Unit) {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 1.3f), content = content)
        }
        shot("buyuk_maclar") { big { MatchesScreen(engine = e, day = day, onDay = {}, collapsed = emptySet(), onToggle = {}, listState = rememberLazyListState(), onOpen = {}, live = emptyMap(), goals = emptyMap(), onTable = {}) } }
        shot("buyuk_detay") { big { DetailScreen(e, a) } }
        shot("buyuk_puan") { big { StandingsPage(e, Competition.T1, emptyMap(), onTeam = {}, onComp = {}) } }
        shot("buyuk_takim") { big { TeamPage(e, m.home, e.currentSeason, emptyMap(), followed = true, onMatch = {}) } }
        shot("buyuk_karne") { big { com.mactahmin.app.ui.RecordPage(e) {} } }
        shot("buyuk_karsilastirma") { big { androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) { com.mactahmin.app.ui.SeasonComparison(e, a) } } }
        if (com.mactahmin.app.data.Players.peek(e.currentSeason, "367") != null) shot("buyuk_oyuncu") { big { com.mactahmin.app.ui.PlayerPage(e, "194450", "367", "James Maddison", {}, {}) } }
        // büyük sistem yazı boyutu: "Puan durumu" sığmazsa küçülür / kısalır, her zaman ortalı
        for (fs in listOf(1.0f, 1.3f, 1.6f)) shot("altcubuk_yazi" + (fs * 10).toInt()) {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, fs)) {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Bottom) {
                    com.mactahmin.app.ui.MainNavBar(com.mactahmin.app.ui.MainTab.Matches) {}
                }
            }
        }
    }

    /** Takım adı standardı: oynanmış maçlar (kazanan vurgulu), normal ve büyük sistem yazı boyutu */
    @Test
    fun names() {
        val e = engine
        val day = System.getenv("SANTRA_NAMES_DAY")?.let(LocalDate::parse) ?: LocalDate.of(2026, 11, 21)
        for (fs in listOf(1.0f, 1.3f)) shot("adlar_yazi" + (fs * 10).toInt()) {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, fs)) {
                MatchesScreen(
                    engine = e, day = day, onDay = {}, collapsed = emptySet(), onToggle = {},
                    listState = rememberLazyListState(), onOpen = {}, live = emptyMap(), goals = emptyMap(), onTable = {},
                )
            }
        }
        // uzun adlı iki takımın maçı: ayrıntı başlığı
        val long = e.calendar.entries.sortedBy { it.key }.flatMap { it.value }.filter { e.predictable(it) }
            .maxByOrNull { com.mactahmin.app.core.Names.display(it.home).length + com.mactahmin.app.core.Names.display(it.away).length }
        if (long != null) shot("adlar_detay") { DetailScreen(e, e.analyze(long)) }
    }

    @Test
    fun lineups() {
        val e = engine
        // maç kadroları: kaydedilmiş gerçek ESPN maç özetleri (SANTRA_LINEUPS klasörü), uzun ekranda
        System.getenv("SANTRA_LINEUPS")?.let { java.io.File(it) }?.listFiles { f -> f.name.endsWith(".json") }?.sorted()?.forEach { f ->
            val js = org.json.JSONObject(f.readText())
            val sum = com.mactahmin.app.data.LiveService().parseSummary(js)
            val comps = js.getJSONObject("header").getJSONArray("competitions").getJSONObject(0).getJSONArray("competitors")
            val homeC = (0 until comps.length()).map { comps.getJSONObject(it) }.first { it.optString("homeAway") == "home" }
            val awayC = (0 until comps.length()).map { comps.getJSONObject(it) }.first { it.optString("homeAway") == "away" }
            fun nameOf(c: org.json.JSONObject): String {
                val id = c.getJSONObject("team").getString("id")
                return e.data.teamInfo.entries.firstOrNull { it.value.id == id }?.key ?: c.getJSONObject("team").getString("displayName")
            }
            val homeId = homeC.getJSONObject("team").getString("id")
            val ke = js.optJSONArray("keyEvents") ?: org.json.JSONArray()
            val events = (0 until ke.length()).mapNotNull { k ->
                val ev = ke.getJSONObject(k)
                val kind = when (ev.optJSONObject("type")?.optString("type")) {
                    "goal", "goal---header", "goal---free-kick" -> com.mactahmin.app.core.EventKind.GOAL
                    "penalty---scored" -> com.mactahmin.app.core.EventKind.PENALTY
                    "yellow-card" -> com.mactahmin.app.core.EventKind.YELLOW
                    "red-card" -> com.mactahmin.app.core.EventKind.RED
                    else -> null
                } ?: return@mapNotNull null
                val who = ev.optJSONArray("participants")?.optJSONObject(0)?.optJSONObject("athlete")?.optString("displayName")
                com.mactahmin.app.core.MatchEvent(kind, ev.optJSONObject("team")?.optString("id") == homeId, "", 0, who)
            }
            for (dark in listOf(false, true)) {
                org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h1900dp-xxhdpi")
                shot("dizilis_" + f.nameWithoutExtension + if (dark) "_koyu" else "", dark) {
                    androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) {
                        com.mactahmin.app.ui.LineupsSection(nameOf(homeC), nameOf(awayC), false, sum.lineups, events)
                    }
                }
                org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
                if (!dark && !f.name.startsWith("E0")) break
            }
        }
    }
}
