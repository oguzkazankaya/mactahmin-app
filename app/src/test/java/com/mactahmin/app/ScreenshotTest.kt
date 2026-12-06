package com.mactahmin.app

import com.mactahmin.app.ui.GoalBoard
import com.mactahmin.app.ui.SideMenu
import com.mactahmin.app.ui.revealStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.background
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
        // favoriler: takımların maçları en üstte, favori lig (Premier Lig) ligler arasında ilk sırada, lig başlıklarında yıldız
        run {
            val dayMatches = e.calendar[day].orEmpty()
            val ft = dayMatches.firstOrNull { it.comp.code == "T1" }?.let { setOf(it.home) }.orEmpty()
            // tek tek favorilenmiş bir maç (başka ligden) da Favoriler bölümünde; satırlarda yıldız
            val fm = dayMatches.firstOrNull { it.comp.code != "T1" && it.comp.code != "E0" }?.let { setOf(it.key) }.orEmpty()
            for (dark in listOf(false, true)) shot("maclar_favori" + if (dark) "_koyu" else "", dark) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.mactahmin.app.ui.LocalFavorites provides com.mactahmin.app.ui.FavState(ft, setOf("E0"), fm, toggleMatch = {}) {},
                ) {
                    MatchesScreen(
                        engine = e, day = day, onDay = {}, collapsed = emptySet(), onToggle = {},
                        listState = rememberLazyListState(), onOpen = {}, live = emptyMap(), goals = emptyMap(), onTable = {},
                    )
                }
            }
            for (dark in listOf(false, true)) shot("takim_sec" + if (dark) "_koyu" else "", dark) {
                com.mactahmin.app.ui.TeamPickerPage(e, setOf("Galatasaray", "Fenerbahce"), onboarding = true, onToggle = {}, onDone = {})
            }
            for (dark in listOf(false, true)) shot("favori_ligler" + if (dark) "_koyu" else "", dark) {
                com.mactahmin.app.ui.FavoriteTeamsPage(
                    e, setOf("Galatasaray"), onTeam = {}, onRemove = {}, onAdd = {},
                    comps = setOf("T1", "UCL"), initialTab = 1,
                )
            }
            // maç sonu manşeti: geç gelen galibiyet golü, kırmızı kart, maçın oyuncusu, şut istatistiği
            for (dark in listOf(false, true)) shot("manset" + if (dark) "_koyu" else "", dark) {
                val ev = listOf(
                    com.mactahmin.app.core.MatchEvent(com.mactahmin.app.core.EventKind.GOAL, false, "23'", 23 * 60, "E. Bulut"),
                    com.mactahmin.app.core.MatchEvent(com.mactahmin.app.core.EventKind.GOAL, true, "58'", 58 * 60, "Barış Alper Yılmaz"),
                    com.mactahmin.app.core.MatchEvent(com.mactahmin.app.core.EventKind.RED, false, "71'", 71 * 60, "A. Mocsi"),
                    com.mactahmin.app.core.MatchEvent(com.mactahmin.app.core.EventKind.GOAL, true, "90'+3'", 90 * 60 + 3, "V. Osimhen"),
                )
                val h = com.mactahmin.app.core.Headlines.build(
                    "Galatasaray", "Rizespor", 2, 1, ev,
                    stats = listOf(Triple("Toplam şut", "21", "6"), Triple("Topa sahip olma %", "68", "32")),
                )
                androidx.compose.foundation.layout.Box(Modifier.padding(12.dp)) { com.mactahmin.app.ui.HeadlineView(h) }
            }
        }
        val m = e.calendar[day].orEmpty().first { e.predictable(it) }
        val a = e.analyze(m)
        shot("detay") { DetailScreen(e, a) }
        // menü uygulamada Scaffold dışında (kök kutuda) çizilir: yazı rengi devralınmaz (varsayılan siyah) —
        // test de aynı koşulda; "_buyuk": telefonun büyük yazı boyutu (1,3)
        for (dark in listOf(false, true)) for (user in listOf<String?>(null, "oguz")) for (scale in listOf(0f, 1.3f, 2f)) {
            val big = scale > 0f
            if (big && !(dark && user != null)) continue
            shot("menu" + (if (user != null) "_uye" else "") + (if (dark) "_koyu" else "") + if (big) "_yazi" + (scale * 10).toInt() else "", dark) {
                val d = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides androidx.compose.ui.graphics.Color.Black,
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, if (big) scale else d.fontScale),
                ) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(800.dp)) {
                        SideMenu(
                            open = true, onClose = {}, username = user?.let { if (big) "oguzkazankaya" else it }, isAdmin = false, notificationsOn = true,
                            themeLabel = "Cihaza göre", version = "1.2.58", onLogin = {}, onAccount = {}, onLogout = {}, onNotifications = {},
                            onTheme = {}, onAdmin = {}, onPrivacy = {}, onAbout = {}, onBug = {},
                        )
                    }
                }
            }
        }
        val favTeams = listOf("Fenerbahce", "Galatasaray", "Liverpool").filter { it in e.knownTeams }.toSet()
        for (dark in listOf(false, true)) shot("favori_takimlar" + if (dark) "_koyu" else "", dark) {
            com.mactahmin.app.ui.FavoriteTeamsPage(e, favTeams, onTeam = {}, onRemove = {}, onAdd = {})
        }
        shot("favori_takimlar_bos") { com.mactahmin.app.ui.FavoriteTeamsPage(e, emptySet(), onTeam = {}, onRemove = {}, onAdd = {}) }
        shot("detay_koyu", dark = true) { DetailScreen(e, a) }
        java.io.File(System.getenv("SANTRA_DATA") ?: "", "players/${e.currentSeason}/leaders.csv").takeIf { it.isFile }
            ?.let { com.mactahmin.app.data.Players.primeLeaders(e.currentSeason, it.readText()) }
        shot("puan") { StandingsPage(e, Competition.T1, emptyMap(), onTeam = {}, onComp = {}) }
        shot("puan_avrupa") { StandingsPage(e, Competition.UCL, emptyMap(), onTeam = {}, onComp = {}) }
        shot("krallik") {
            val l = com.mactahmin.app.ui.rememberLeaders(e, Competition.T1)
            if (!l.isNullOrEmpty()) androidx.compose.foundation.layout.Box(Modifier.padding(12.dp)) { com.mactahmin.app.ui.LeadersCard(e, l, null, {}) }
        }
        shot("krallik_koyu", dark = true) {
            val l = com.mactahmin.app.ui.rememberLeaders(e, Competition.E0)
            if (!l.isNullOrEmpty()) androidx.compose.foundation.layout.Box(Modifier.padding(12.dp)) { com.mactahmin.app.ui.LeadersCard(e, l, null, {}, initial = "RATING") }
        }
        shot("krallik_kilit") {
            val l = com.mactahmin.app.ui.rememberLeaders(e, Competition.E0)
            if (!l.isNullOrEmpty()) androidx.compose.foundation.layout.Box(Modifier.padding(12.dp)) { com.mactahmin.app.ui.LeadersCard(e, l, null, {}, initial = "SHOTS") }
        }
        if ("Man City" in e.knownTeams) shot("takim_ing") { TeamPage(e, "Man City", "2324", emptyMap(), followed = false, onMatch = {}) }
        shot("sezon_secici") {
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().height(64.dp).background(androidx.compose.ui.graphics.Color(0xFF1B7A3E)).padding(horizontal = 12.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) { com.mactahmin.app.ui.SeasonPill("2026/27", false) {} }
        }
        shot("takim") { TeamPage(e, m.home, e.currentSeason, emptyMap(), followed = false, onMatch = {}) }
        shot("takim_koyu", dark = true) { TeamPage(e, m.home, e.currentSeason, emptyMap(), followed = true, onMatch = {}, loadCoach = { "Unai Emery" }) }
        // teknik direktör profili: takımın bu sezon oynanmış maçları
        val coachGames = e.teamSeasonMatches(m.home, e.currentSeason).filter { it.played }.map { com.mactahmin.app.ui.CoachGame(it, m.home, "Unai Emery") }
        for (dark in listOf(false, true)) shot(if (dark) "teknik_direktor_koyu" else "teknik_direktor", dark) {
            com.mactahmin.app.ui.CoachPage(e, "U. Emery", m.home, emptyMap(), loadGames = { s -> (if (s.contains(e.currentSeason)) coachGames else emptyList()) to 0 }, onTeam = { _, _ -> }) {}
        }
        shot("favoriler") {
            androidx.compose.runtime.CompositionLocalProvider(
                com.mactahmin.app.ui.LocalFavorites provides com.mactahmin.app.ui.FavState(setOf(m.home, m.away)),
            ) { com.mactahmin.app.ui.FavoritesPage(e, emptyMap(), emptyMap(), emptyMap(), followed = setOf(m.home, m.away)) {} }
        }
        // oynanmış maç (dün ve öncesi)
        e.calendar.headMap(today).entries.reversed().asSequence().flatMap { it.value.asSequence() }
            .firstOrNull { it.played && e.predictable(it) }?.let { pm ->
                val pa = e.analyze(pm)
                shot("detay_oynandi") { DetailScreen(e, pa, loadCoaches = { "Okan Buruk" to "Vincenzo Italiano" }) }
            }
        // oyuncu verisi: veri kopyasındaki takım dosyası belleğe yüklenir (ağ yok)
        val spurs = e.data.teamInfo.entries.firstOrNull { it.value.id == "47" }?.key
        val pf = java.io.File(System.getenv("SANTRA_DATA") ?: "", "players/${e.currentSeason}/team/47.json")
        if (spurs != null && pf.isFile) {
            com.mactahmin.app.data.Players.prime(e.currentSeason, "47", pf.readText())
            shot("kadro") { TeamPage(e, spurs, e.currentSeason, emptyMap(), followed = false, initialTab = 1, onMatch = {}) }
            com.mactahmin.app.data.Players.peek(e.currentSeason, "47")?.let { sq ->
                val ps = sq.players.filter { !it.left }.sortedByDescending { it.minutes }
                val abs = listOfNotNull(
                    ps.firstOrNull { it.group == 1 }?.let { com.mactahmin.app.data.Absence(it.id, it.name, false, "Achilles Tendon Injury") },
                    ps.firstOrNull { it.group == 2 }?.let { com.mactahmin.app.data.Absence(it.id, it.name, true, "Knee Injury") },
                    ps.firstOrNull { it.group == 3 }?.let { com.mactahmin.app.data.Absence(it.id, it.name, false, "Red Card") },
                )
                for (dark in listOf(false, true)) shot("kadro_eksik" + if (dark) "_koyu" else "", dark = dark) {
                    androidx.compose.foundation.lazy.LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                        with(com.mactahmin.app.ui.SquadPreview) { items(sq, abs) }
                    }
                }
            }
            shot("oyuncu") { com.mactahmin.app.ui.PlayerPage(e, "18784", "47", "James Maddison", {}, {}) }
            shot("oyuncu_koyu", dark = true) { com.mactahmin.app.ui.PlayerPage(e, "18784", "47", "James Maddison", {}, {}) }
            val gk = java.io.File(System.getenv("SANTRA_DATA") ?: "", "players/${e.currentSeason}/team/47.json").readText()
                .let { org.json.JSONObject(it).getJSONArray("players") }
                .let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) }.filter { it.optString("pos") == "G" }.maxByOrNull { it.getJSONArray("log").length() } }
            if (gk != null) shot("oyuncu_kaleci") { com.mactahmin.app.ui.PlayerPage(e, gk.getString("id"), "47", gk.getString("name"), {}, {}) }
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
        // kenardan geri kaydırma: kayan sayfanın altında önceki sayfa bulanık ve soluk belirir
        for (dark in listOf(false, true)) shot("geri_kaydirma" + if (dark) "_koyu" else "", dark) {
            val g = 0.45f
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { revealStyle(g) }
                    .background(MaterialTheme.colorScheme.background),
            ) {
                MatchesScreen(engine = e, day = day, onDay = {}, collapsed = emptySet(), onToggle = {}, listState = rememberLazyListState(), onOpen = {}, live = emptyMap(), goals = emptyMap(), onTable = {})
            }
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { translationX = size.width * g; shadowElevation = 24.dp.toPx() }
                    .background(MaterialTheme.colorScheme.background),
            ) { DetailScreen(e, a) }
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
        // üç reytingli takım (Lig + Avrupa + Kupa): reytingler ve favori düğmesi büyük yazıda sığmalı
        if ("Galatasaray" in e.knownTeams) shot("buyuk_takim_gs") { big { TeamPage(e, "Galatasaray", e.currentSeason, emptyMap(), followed = false, onMatch = {}, loadCoach = { "Okan Buruk" }) } }
        shot("buyuk_karne") { big { com.mactahmin.app.ui.RecordPage(e) {} } }
        if (com.mactahmin.app.data.Players.peek(e.currentSeason, "47") != null) shot("buyuk_oyuncu") { big { com.mactahmin.app.ui.PlayerPage(e, "18784", "47", "James Maddison", {}, {}) } }
    }

    /** Takım adı standardı: oynanmış maçlar (kazanan vurgulu), normal ve büyük sistem yazı boyutu */
    @Test
    fun changelog() {
        // sürüm geçmişi: GitHub sürüm listesi (SANTRA_RELEASES, api.github.com/.../releases yanıtı)
        val f = System.getenv("SANTRA_RELEASES")?.let { java.io.File(it) }?.takeIf { it.isFile } ?: return
        val arr = org.json.JSONArray(f.readText())
        val notes = (0 until arr.length()).map { arr.getJSONObject(it) }.filter { it.optString("tag_name").startsWith("v1.2.") }.map { o ->
            com.mactahmin.app.data.ReleaseNote(
                o.optString("tag_name").removePrefix("v"), 0L,
                runCatching { java.time.Instant.parse(o.optString("published_at")) }.getOrNull(), "",
                com.mactahmin.app.data.ChangelogService.split(o.optString("body")),
            )
        }
        for ((i, v) in listOf(notes[0].version, notes[2].version, notes[4].version).withIndex()) {
            shot("surumler_$i", dark = i == 1) { com.mactahmin.app.ui.ChangelogPage(v) { notes } }
        }
    }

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
    fun tutorial() {
        // ilk kurulum öğreticisi: ilk ve tahmin kartları sayfası, açık ve koyu
        // uygulamanın kendi ekranı üzerinde: maç listesi karartılır, anlatılan öğe açılır (her adım ayrı görüntü)
        val e = engine
        val day = e.calendar.keys.filter { !it.isBefore(today) }.firstOrNull { e.calendar[it].orEmpty().size >= 6 } ?: today
        for (step in 0..4) for (dark in listOf(false, true)) {
            if (dark && step != 3) continue
            shot("ogretici_$step" + if (dark) "_koyu" else "", dark) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.mactahmin.app.ui.LocalFavorites provides com.mactahmin.app.ui.FavState(emptySet(), toggleMatch = {}),
                ) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                        MatchesScreen(
                            engine = e, day = day, onDay = {}, collapsed = emptySet(), onToggle = {},
                            listState = rememberLazyListState(), onOpen = {}, live = emptyMap(), goals = emptyMap(), onTable = {},
                        )
                        com.mactahmin.app.ui.TutorialOverlay(start = step) {}
                    }
                }
            }
        }
    }

    @Test
    fun archiveEvents() {
        // arşiv olay dosyası (data/events/<sezon>/<KOD>.json, SANTRA_EVENTS): ilk maçın olay kartı (goller, kartlar, değişiklikler)
        val f = System.getenv("SANTRA_EVENTS")?.let { java.io.File(it) }?.takeIf { it.isFile } ?: return
        val row = org.json.JSONArray(f.readText()).getJSONArray(0)
        val info = com.mactahmin.app.data.ArchiveService.scoreOf(row, null, null)
        for (dark in listOf(false, true)) {
            org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h1200dp-xxhdpi")
            shot("arsiv_olaylar" + if (dark) "_koyu" else "", dark) {
                androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) {
                    com.mactahmin.app.ui.EventsCard(row.getString(1), row.getString(2), null, info, null)
                }
            }
        }
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
    }

    @Test
    fun goalBoard() {
        // maç listesinde gol tabelası: yerinde (efektin ortasında) ve büyük yazıyla
        val ev = listOf(com.mactahmin.app.core.MatchEvent(com.mactahmin.app.core.EventKind.GOAL, false, "67'", 0, "Kerem Aktürkoğlu"))
        val lv = com.mactahmin.app.core.LiveScore("in", 1, 2, "67'", ev)
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h300dp-xxhdpi")
        for (dark in listOf(false, true)) for (fs in listOf(1f, 1.3f)) {
            shot("gol_tabelasi" + (if (fs > 1f) "_buyuk" else "") + if (dark) "_koyu" else "", dark) {
                val d = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, fs),
                ) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                        GoalBoard(
                            "Galatasaray", "Fenerbahce", com.mactahmin.app.core.Competition.T1, lv,
                            com.mactahmin.app.ui.GoalEvent(0L, false), slide = 0f, pop = 1f, burst = 0.35f, onClick = null,
                        )
                    }
                }
            }
        }
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
    }

    @Test
    fun goalOverlay() {
        // ekrandaki maçın golü: gol kartı satırın ve skor kartının üstünde (efektin ortasında)
        val ev = listOf(com.mactahmin.app.core.MatchEvent(com.mactahmin.app.core.EventKind.GOAL, false, "67'", 0, "Kerem Aktürkoğlu"))
        val lv = com.mactahmin.app.core.LiveScore("in", 1, 2, "67'", ev)
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h520dp-xxhdpi")
        for (dark in listOf(false, true)) for (fs in listOf(1f, 1.3f)) {
            shot("gol_karti" + (if (fs > 1f) "_buyuk" else "") + if (dark) "_koyu" else "", dark) {
                val d = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, fs),
                ) {
                    val fx = androidx.compose.runtime.remember {
                        com.mactahmin.app.ui.GoalFx().apply { active = true; homeScored = false; seed = 7L }
                    }
                    androidx.compose.runtime.LaunchedEffect(Unit) { fx.burst.snapTo(0.3f) }
                    androidx.compose.foundation.layout.Column(
                        Modifier.padding(12.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                    ) {
                        // maç listesi satırı (iki satır) ve küçülmüş skor kartı (tek satır): kart, satırı kenardan kenara kaplar
                        for (h in listOf(58 * fs, 44 * fs)) com.mactahmin.app.ui.SoftCard(Modifier.fillMaxWidth()) {
                            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(h.dp)) {
                                com.mactahmin.app.ui.GoalOverlay(fx, "Galatasaray", "Fenerbahce", lv, compact = true, modifier = Modifier.matchParentSize(),
                                    shape = androidx.compose.ui.graphics.RectangleShape)
                            }
                        }
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(230.dp)) {
                            com.mactahmin.app.ui.GoalOverlay(fx, "Galatasaray", "Fenerbahce", lv, compact = false, modifier = Modifier.matchParentSize())
                        }
                    }
                }
            }
        }
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
    }

    @Test
    fun goalSplash() {
        // golün ilk anı: büyük "GOL!" yazısı satırın, küçük ve büyük skor kartının ve alttan çıkan kartın tamamını kaplar
        val lv = com.mactahmin.app.core.LiveScore("in", 1, 2, "67'", emptyList())
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h680dp-xxhdpi")
        for (dark in listOf(false, true)) {
            shot("gol_yazisi" + if (dark) "_koyu" else "", dark) {
                val fx = androidx.compose.runtime.remember {
                    com.mactahmin.app.ui.GoalFx().apply { active = true; homeScored = false; seed = 7L }
                }
                androidx.compose.runtime.LaunchedEffect(Unit) { fx.splash.snapTo(0.45f) }
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(12.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                ) {
                    for (h in listOf(58, 44)) com.mactahmin.app.ui.SoftCard(Modifier.fillMaxWidth()) {
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(h.dp)) {
                            com.mactahmin.app.ui.GoalOverlay(fx, "Galatasaray", "Fenerbahce", lv, compact = true, modifier = Modifier.matchParentSize(),
                                shape = androidx.compose.ui.graphics.RectangleShape)
                        }
                    }
                    com.mactahmin.app.ui.SoftCard(Modifier.fillMaxWidth()) {
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(200.dp)) {
                            com.mactahmin.app.ui.GoalOverlay(fx, "Galatasaray", "Fenerbahce", lv, compact = false, modifier = Modifier.matchParentSize(),
                                shape = androidx.compose.ui.graphics.RectangleShape)
                        }
                    }
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(170.dp)) {
                        GoalBoard(
                            "Galatasaray", "Fenerbahce", com.mactahmin.app.core.Competition.T1, lv,
                            com.mactahmin.app.ui.GoalEvent(0L, false), slide = 0f, pop = 0f, burst = 0f, onClick = null, splash = 0.45f,
                        )
                    }
                }
            }
        }
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
    }

    @Test
    fun logo() {
        // logo: çim zemin, tebeşir çizgiler, futbol topu ve tek ışık; büyük, açılış boyu ve üst çubuk boyu
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h500dp-xxhdpi")
        for (dark in listOf(false, true)) shot("logo" + if (dark) "_koyu" else "", dark) {
            androidx.compose.foundation.layout.Column(
                Modifier.padding(16.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
            ) {
                com.mactahmin.app.ui.LogoMark(300.dp)
                androidx.compose.foundation.layout.Row(
                    Modifier.background(com.mactahmin.app.ui.BrandGradient).padding(12.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    com.mactahmin.app.ui.AppBarLogo()
                    com.mactahmin.app.ui.LogoMark(56.dp, ring = 0.6f, spin = 30f, ballScale = 0.9f)
                    com.mactahmin.app.ui.LogoMark(96.dp)
                }
            }
        }
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
    }

    @Test
    fun intro() {
        // açılış: tamamlanmış sahne, geçiş anı (sistem açılış ekranından sahaya) ve maçlar hazır (çubuk dolu); küçük ekran
        shot("acilis") { com.mactahmin.app.ui.IntroScene(spin = { 40f }, slide = { 0.5f }) }
        shot("acilis_gecis") { com.mactahmin.app.ui.IntroScene(reveal = { 0.4f }, lines = { 0.3f }, text = { 0.3f }, slide = { 0.2f }) }
        shot("acilis_hazir") { com.mactahmin.app.ui.IntroScene(done = { 1f }, slide = { 0f }) }
        org.robolectric.RuntimeEnvironment.setQualifiers("w360dp-h640dp-xxhdpi")
        shot("acilis_kucuk") { com.mactahmin.app.ui.IntroScene(slide = { 0.5f }) }
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
    }

    @Test
    fun alertOverlay() {
        // kırmızı kart ve penaltı kararı: skor kartlarında büyük yazı (üstte) ve ardından yanıp sönen kart (altta)
        val ev = listOf(com.mactahmin.app.core.MatchEvent(com.mactahmin.app.core.EventKind.RED, true, "71'", 0, "Davinson Sánchez"))
        val lv = com.mactahmin.app.core.LiveScore("in", 1, 1, "71'", ev)
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h760dp-xxhdpi")
        for (dark in listOf(false, true)) for (kind in listOf(com.mactahmin.app.ui.FxKind.RED, com.mactahmin.app.ui.FxKind.PENALTY, com.mactahmin.app.ui.FxKind.MISSED, com.mactahmin.app.ui.FxKind.CANCELLED)) {
            shot("uyari_" + kind.name.lowercase() + if (dark) "_koyu" else "", dark) {
                val splashing = androidx.compose.runtime.remember {
                    com.mactahmin.app.ui.GoalFx().apply { active = true; homeScored = true; seed = 7L; this.kind = kind }
                }
                val blinking = androidx.compose.runtime.remember {
                    com.mactahmin.app.ui.GoalFx().apply { active = true; homeScored = true; seed = 7L; this.kind = kind }
                }
                androidx.compose.runtime.LaunchedEffect(Unit) { splashing.splash.snapTo(0.45f); blinking.blink.snapTo(0.8f) }
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(12.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                ) {
                    for (fx in listOf(splashing, blinking)) {
                        com.mactahmin.app.ui.SoftCard(Modifier.fillMaxWidth()) {
                            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(58.dp)) {
                                com.mactahmin.app.ui.GoalOverlay(fx, "Galatasaray", "Fenerbahce", lv, compact = true, modifier = Modifier.matchParentSize(),
                                    shape = androidx.compose.ui.graphics.RectangleShape)
                            }
                        }
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(200.dp)) {
                            com.mactahmin.app.ui.GoalOverlay(fx, "Galatasaray", "Fenerbahce", lv, compact = false, modifier = Modifier.matchParentSize())
                        }
                    }
                }
            }
        }
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
    }

    @Test
    fun lineups() {
        val e = engine
        // maç kadroları: kaydedilmiş gerçek canlı veri satırları (live_fx, SANTRA_LINEUPS klasörü), uzun ekranda
        System.getenv("SANTRA_LINEUPS")?.let { java.io.File(it) }?.listFiles { f -> f.name.endsWith(".json") }?.sorted()?.forEach { f ->
            val js = org.json.JSONObject(f.readText())
            val sum = com.mactahmin.app.data.LiveService().parseSummary(js)
            fun nameOf(idKey: String, nameKey: String): String =
                e.apiTeams[js.optInt(idKey)] ?: js.optString(nameKey)
            val homeName = nameOf("home_id", "home_name")
            val awayName = nameOf("away_id", "away_name")
            val row = org.json.JSONArray().put(js.put("comp", "E0").put("kickoff", "2026-01-01T15:00:00+00:00").put("state", "post"))
            val events = com.mactahmin.app.data.LiveService().parseRows(row.toString()).firstOrNull()?.live?.events.orEmpty()
            for (dark in listOf(false, true)) {
                org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h1900dp-xxhdpi")
                shot("dizilis_" + f.nameWithoutExtension + if (dark) "_koyu" else "", dark) {
                    androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) {
                        // puan rozetleri: kayıtta puan yoksa sınama için oyuncu kimliğinden türetilen sabit puanlar
                        val ratings = sum.ratings.ifEmpty {
                            sum.lineups?.let { it.home.players + it.away.players }.orEmpty().filter { it.id.isNotBlank() && (it.starter || it.subbedIn) }
                                .associate { it.id to 5.6 + (it.id.hashCode().and(0x7fffffff) % 31) / 10.0 }
                        }
                        com.mactahmin.app.ui.LineupsSection(homeName, awayName, false, sum.lineups, events, ratings = ratings, matchRatings = true)
                    }
                }
                org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
                if (!dark && !f.name.startsWith("E0")) break
            }
        }
    }

    @Test
    fun sureRecs() {
        com.mactahmin.app.ui.TrackRecordState.stats = com.mactahmin.app.core.TrackStats(
            java.time.LocalDate.of(2026, 1, 1), com.mactahmin.app.core.TrackTally(101, 70),
            com.mactahmin.app.core.TrackTally(2073, 809), com.mactahmin.app.core.TrackTally(1298, 376),
        )
        // emin tahmin rozeti: büyük kartta (1.) ve küçük kartta; emin olmayan kart rozetsiz
        val recs = listOf(
            com.mactahmin.app.core.Rec("Maç sonucu", "MS 1 · Arsenal kazanır", 0.62, null, odds = 1.55, key = "1", sure = true),
            com.mactahmin.app.core.Rec("Toplam gol", "Gol 2,5 Üst", 0.61, true, odds = 1.57, key = "O2.5", sure = true),
            com.mactahmin.app.core.Rec("Korner", "Korner 9,5 Üst", 0.58, false, kind = "CORNERS", odds = 1.62, key = "CO9.5"),
        )
        val surprise = com.mactahmin.app.core.Rec("Kombine", "MS 1 & KG Var", 0.38, null, odds = 2.45, key = "1&BTTS")
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h1300dp-xxhdpi")
        for (dark in listOf(false, true)) for (fs in listOf(1f, 1.3f)) shot("emin_tahmin" + (if (fs > 1f) "_buyuk" else "") + if (dark) "_koyu" else "", dark) {
            val d0 = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d0.density, fs)) {
            androidx.compose.foundation.layout.Column(Modifier.padding(12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                // bir maçın kartları: hep altın, ideal, sürpriz, joker sırasıyla (uzun takım adıyla)
                com.mactahmin.app.ui.SureCard(recs[0].copy(label = "MS 1 · Borussia Mönchengladbach kazanır"))
                com.mactahmin.app.ui.IdealCard(com.mactahmin.app.core.Rec("Toplam gol", "Gol 2,5 Üst", 0.58, null, odds = 1.45, key = "O2.5"))
                com.mactahmin.app.ui.SurpriseCard(surprise)
                com.mactahmin.app.ui.JokerCard(surprise.copy(label = "Kırmızı kart: Var", family = "Kart", prob = 0.24, hit = false))
                androidx.compose.material3.Text("DİĞER TAHMİNLER")
                com.mactahmin.app.ui.RecCard(recs[2], 1, com.mactahmin.app.ui.RecMode.UPCOMING, hero = false)
            }
            }
        }
        // karnede bir türün son 7 günlük öneri geçmişi (bugünün maçları sonuç bekliyor)
        val hist = listOf(
            com.mactahmin.app.data.HistoryItem(java.time.LocalDate.of(2026, 12, 6), "SP1", "Atlético Madrid", "Real Betis", "Kart 3,5 Üst", null),
            com.mactahmin.app.data.HistoryItem(java.time.LocalDate.of(2026, 12, 5), "D1", "RB Leipzig", "Mainz 05", "MS 1 · RB Leipzig kazanır", false),
            com.mactahmin.app.data.HistoryItem(java.time.LocalDate.of(2026, 12, 5), "T1", "Galatasaray", "Fenerbahçe", "Gol 2,5 Üst", true),
            com.mactahmin.app.data.HistoryItem(java.time.LocalDate.of(2026, 12, 1), "CIT", "Inter", "Genoa", "Korner 9,5 Üst", true),
        )
        for (dark in listOf(false, true)) shot("oneri_gecmisi" + if (dark) "_koyu" else "", dark) {
            com.mactahmin.app.ui.RecordHistoryPage(com.mactahmin.app.ui.TrackKind.IDEAL, { mapOf("ideal" to hist) }) {}
        }
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
    }

    @Test
    fun matchExtras() {
        val e = engine
        val dir = java.io.File(System.getenv("SANTRA_DATA") ?: return)
        val infoText = java.io.File(dir, "matchinfo/${e.currentSeason}.json").takeIf { it.isFile }?.readText() ?: return
        val all = com.mactahmin.app.data.MatchData.parseInfo(infoText)
        fun teamName(id: Int) = e.apiTeams[id] ?: id.toString()
        // muhtemel 11 + eksikler: en çok eksiği olan, muhtemel 11'i bulunan maç
        val x = all.filter { it.expected != null && it.absences.isNotEmpty() }.maxByOrNull { it.absences.values.sumOf { l -> l.size } }
        if (x != null) for (dark in listOf(false, true)) {
            org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h2400dp-xxhdpi")
            shot("muhtemel11" + if (dark) "_koyu" else "", dark) {
                androidx.compose.foundation.layout.Column(Modifier.padding(12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    com.mactahmin.app.ui.LineupsSection(
                        teamName(x.homeApi), teamName(x.awayApi), false, x.expected, emptyList(),
                        expected = true,
                    )
                    com.mactahmin.app.ui.AbsencesCard(
                        teamName(x.homeApi), teamName(x.awayApi), x.homeApi.toString(), x.awayApi.toString(),
                        x.absences[x.homeApi].orEmpty(), x.absences[x.awayApi].orEmpty(), played = false,
                    )
                    com.mactahmin.app.ui.MatchInfoCard(x.venue, x.city, x.referee, "beIN SPORTS")
                }
            }
            org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
        }
        // bitmiş maç dosyası: kadro + maç bilgileri + oyuncu maç kartı
        val mf = java.io.File(dir, "match/${e.currentSeason}").listFiles { f -> f.name.contains("_47_") }?.maxByOrNull { it.name } ?: return
        val file = com.mactahmin.app.data.MatchData.parseFile(mf.readText()) ?: return
        val sm = file.summary
        val h = sm.lineups?.home?.teamId?.toIntOrNull()?.let(::teamName) ?: "?"
        val a = sm.lineups?.away?.teamId?.toIntOrNull()?.let(::teamName) ?: "?"
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h2600dp-xxhdpi")
        shot("mac_dosyasi") {
            androidx.compose.foundation.layout.Column(Modifier.padding(12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                com.mactahmin.app.ui.LineupsSection(h, a, false, sm.lineups, emptyList(), ratings = sm.ratings, matchRatings = true, pstats = sm.pstats)
                com.mactahmin.app.ui.MatchInfoCard(sm.venue, sm.city, sm.referee, "tabii", competition = "İngiltere - Premier Lig", kickoff = "6 Aralık 2026 Pazar, 17:00")
            }
        }
        // maçın oyuncusu (maç olaylarının altında): en yüksek puanlı oyuncu, fotoğrafıyla
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h400dp-xxhdpi")
        for (dark in listOf(false, true)) shot("macin_oyuncusu" + if (dark) "_koyu" else "", dark) {
            androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) {
                com.mactahmin.app.ui.ManOfTheMatchCard(sm.lineups, sm.ratings, sm.pstats, h, a)
            }
        }
        // takım seçicide deplasman seçili: kadro ve yedekler yalnızca deplasmanınki
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h1900dp-xxhdpi")
        shot("mac_dosyasi_dep", dark = true) {
            androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) {
                com.mactahmin.app.ui.LineupsSection(h, a, false, sm.lineups, emptyList(), ratings = sm.ratings, matchRatings = true, pstats = sm.pstats, initialTeam = 1,
                    absences = emptyList<com.mactahmin.app.data.Absence>() to listOf(
                        com.mactahmin.app.data.Absence("1", "Harry Wilson", false, "Hamstring Injury"),
                        com.mactahmin.app.data.Absence("2", "Calvin Bassey", false, "Red Card"),
                        com.mactahmin.app.data.Absence("3", "Kenny Tete", true, "Knock"),
                    ),
                    absenceTeams = "1" to "2")
            }
        }
        // küçük ekran + büyük yazı: saha sayfanın görünen yüksekliğine sığdırılır (başlık küçülmüş: ~560 dp)
        org.robolectric.RuntimeEnvironment.setQualifiers("w360dp-h1400dp-xxhdpi")
        for (fs in listOf(1.0f, 1.3f)) shot("dizilis_sigdir" + (fs * 10).toInt(), dark = true) {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, fs),
                com.mactahmin.app.ui.LocalViewportHeight provides 560.dp,
            ) {
                androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) {
                    com.mactahmin.app.ui.LineupsSection(h, a, false, sm.lineups, emptyList(), ratings = sm.ratings, matchRatings = true, pstats = sm.pstats)
                }
            }
        }
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
        val p = sm.lineups!!.home.starters.firstOrNull { it.id in sm.pstats && !it.position.startsWith("G") } ?: return
        for (dark in listOf(false, true)) shot("oyuncu_mac_karti" + if (dark) "_koyu" else "", dark) {
            androidx.compose.foundation.layout.Column(Modifier.padding(20.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                com.mactahmin.app.ui.PlayerMatchContent(p, sm.pstats[p.id], sm.ratings[p.id], h)
            }
        }
    }
}
