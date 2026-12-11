package com.mactahmin.app

import androidx.compose.material.icons.automirrored.filled.Send
import com.mactahmin.app.ui.GoalBoard
import com.mactahmin.app.ui.SideMenu
import com.mactahmin.app.ui.tutorialTarget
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
        // hakem profili (SANTRA_REFS: bülten üreticisinin yazdığı referees.json)
        System.getenv("SANTRA_REFS")?.let { java.io.File(it) }?.takeIf { it.isFile }?.let { f ->
            val book = com.mactahmin.app.data.RefereeBook.parse(f.readText())
            for (dark in listOf(false, true)) shot(if (dark) "hakem_koyu" else "hakem", dark) {
                com.mactahmin.app.ui.RefereePage("Michael Oliver, England", { book }) { _, _, _ -> }
            }
        }
        // yönetim paneli (sahte veri: ağ yok)
        run {
            val t = java.time.OffsetDateTime.parse("2026-12-07T18:30:00+03:00")
            val staffList = listOf(
                com.mactahmin.app.data.Admin.Staff("sv", "Admin", true, true, "Admin", "altin", null, null, null, 41, 12, t.minusHours(5), mapOf("yorum_sil" to 7, "engel" to 3, "yetki_ver" to 2)),
                com.mactahmin.app.data.Admin.Staff("me", "kaptan", true, false, "Supervisor", "ametist", null, null, t.minusDays(90), 128, 23, t.minusHours(2),
                    mapOf("yorum_sil" to 9, "yorum_gizle" to 6, "sikayet_temizle" to 2, "engel" to 3, "ad_degistir" to 1, "yetki_ver" to 1, "istek_durum" to 1)),
                com.mactahmin.app.data.Admin.Staff("m1", "mod_veli", true, false, "Moderatör", "safir", "me", "kaptan", t.minusDays(1), 4, 4, t.minusHours(8), mapOf("yorum_gizle" to 4)),
                com.mactahmin.app.data.Admin.Staff("s2", "ayse_sup", true, false, "Supervisor", "ametist", null, null, t.minusDays(70), 57, 9, t.minusDays(1), mapOf("yorum_sil" to 9)),
                com.mactahmin.app.data.Admin.Staff("m2", "mod_can", true, false, "Moderatör", "safir", "s2", "ayse_sup", t.minusDays(15), 11, 6, t.minusDays(2), mapOf("yorum_gizle" to 6)),
                com.mactahmin.app.data.Admin.Staff("a2", "moderator_ali", true, false, "Kıdemli moderatör", "zumrut", null, null, t.minusDays(60), 33, 5, t.minusDays(3), mapOf("engel" to 5)),
                com.mactahmin.app.data.Admin.Staff("o1", "eski_mod", false, false, null, null, null, null, null, 19, 0, t.minusDays(40), emptyMap()),
            )

            val data = com.mactahmin.app.ui.AdminData(
                reports = listOf(
                    com.mactahmin.app.data.Admin.Report(1, "T1|2026-12-07|Kasimpasa|Goztep", "u1", "taraftar34", "Hakem maçı sattı, rezalet!", false, t, 3, listOf("hakaret", "spam"), false, false),
                    com.mactahmin.app.data.Admin.Report(2, "E0|2026-12-06|Arsenal|Chelsea", "u2", "golcu_10", "Bu yorum gizlendi mi?", true, t.minusHours(5), 1, listOf("spam"), true, false),
                ),
                bugs = listOf(
                    com.mactahmin.app.data.Admin.Bug(5, t, "Maç sayfasında tarih iki satıra bölünüyor.", "ornek@ornek.com", "app", "1.2.73", "Samsung SM-A546E (Android 15)", "yeni", null, emptyList(), null),
                    com.mactahmin.app.data.Admin.Bug(4, t.minusDays(2), "Bildirim gelmedi.", null, "web", null, null, "çözüldü", "v1.2.72'de düzeldi", emptyList(), t.minusDays(1)),
                ),
                members = listOf(
                    com.mactahmin.app.data.Admin.Member("me", "kaptan", "kaptan@ornek.com", t.minusDays(90), true, true, 12, null, null, t, null, roleId = 3, roleName = "Supervisor", frame = "ametist"),
                    com.mactahmin.app.data.Admin.Member("sv", "Admin", "admin@ornek.com", t.minusDays(200), true, true, 30, null, null, t, null, isSupervisor = true, frame = "altin"),
                    com.mactahmin.app.data.Admin.Member("m1", "mod_veli", "veli@ornek.com", t.minusDays(20), true, true, 5, null, null, t, null, roleId = 1, roleName = "Moderatör", frame = "safir", appointedBy = "me", appointedByName = "kaptan"),
                    com.mactahmin.app.data.Admin.Member("s2", "ayse_sup", "ayse@ornek.com", t.minusDays(70), true, true, 9, null, null, t, null, roleId = 3, roleName = "Supervisor", frame = "ametist"),
                    com.mactahmin.app.data.Admin.Member("m2", "mod_can", "can@ornek.com", t.minusDays(15), true, true, 3, null, null, t, null, roleId = 1, roleName = "Moderatör", frame = "safir", appointedBy = "s2", appointedByName = "ayse_sup"),
                    com.mactahmin.app.data.Admin.Member("a2", "moderator_ali", "ali@ornek.com", t.minusDays(60), true, true, 8, null, null, t.minusDays(1), null, roleId = 2, roleName = "Kıdemli moderatör", frame = "zumrut"),
                    com.mactahmin.app.data.Admin.Member("u2", "golcu_10", "golcu@ornek.com", t.minusDays(30), true, false, 41, java.time.OffsetDateTime.MAX, "Tekrarlanan hakaret", t.minusDays(1), null),
                    com.mactahmin.app.data.Admin.Member("u4", "derbi_ates", "derbi@ornek.com", t.minusDays(40), true, false, 19, java.time.OffsetDateTime.now().plusDays(2).plusHours(5), "Küfürlü yorum", t.minusDays(3), null),
                    com.mactahmin.app.data.Admin.Member("u3", "taraftar34", "taraftar@ornek.com", t.minusDays(12), true, false, 7, null, null, t.minusDays(2), null),
                ),
                roles = listOf(
                    com.mactahmin.app.data.Admin.Role(1, "Moderatör", "safir", setOf("gizle", "sil"), 3, assignable = true),
                    com.mactahmin.app.data.Admin.Role(2, "Kıdemli moderatör", "zumrut", setOf("gizle", "sil", "engel", "ad", "foto"), 1, assignable = true),
                    com.mactahmin.app.data.Admin.Role(3, "Supervisor", "ametist", com.mactahmin.app.data.AdminPerm.ALL.map { it.key }.toSet(), 2),
                ),
                staff = staffList,
            )
            val all = com.mactahmin.app.data.AdminPerm.ALL.map { it.key }.toSet()
            val full = com.mactahmin.app.ui.AdminScope(all, false)
            val logs = listOf(
                com.mactahmin.app.data.Admin.LogEntry(9, "me", "kaptan", "yorum_sil", "u2", "golcu_10", "Hakem şike yaptı, bu maç satıldı!!", "2026-12-07|T1|Galatasaray|Fenerbahçe", t.minusHours(2)),
                com.mactahmin.app.data.Admin.LogEntry(8, "me", "kaptan", "engel", "u2", "golcu_10", "7 gün · Tekrarlanan hakaret", null, t.minusHours(2).minusMinutes(1)),
                com.mactahmin.app.data.Admin.LogEntry(7, "me", "kaptan", "yetki_ver", "m1", "mod_veli", "Moderatör", null, t.minusDays(1)),
                com.mactahmin.app.data.Admin.LogEntry(6, "me", "kaptan", "yorum_gizle", "u3", "taraftar34", "Reklam: bedava bahis için tıkla", "2026-12-06|EPL|Arsenal|Chelsea", t.minusDays(2)),
                com.mactahmin.app.data.Admin.LogEntry(5, "me", "kaptan", "istek_durum", null, null, "çözüldü · Bildirim gelmedi.", null, t.minusDays(3)),
            )
            val received = listOf(com.mactahmin.app.data.Admin.LogEntry(3, "sv", "Admin", "yetki_ver", "me", "kaptan", "Supervisor", null, t.minusDays(90)))
            for (dark in listOf(false, true)) shot("yetkili_profil" + if (dark) "_koyu" else "", dark) {
                com.mactahmin.app.ui.StaffPage("me", { _, _ -> }, com.mactahmin.app.ui.StaffProfileData(staffList[1], staffList, received, logs))
            }
            for (tab in listOf(0, 1, 2, 3)) for (dark in listOf(false, true)) {
                shot("yonetim_$tab" + (if (dark) "_koyu" else ""), dark) {
                    com.mactahmin.app.ui.AdminContent(data, null, tab, {}, "me", com.mactahmin.app.ui.AdminActions(), scope0 = full)
                }
            }
            // sınırlı rol (yalnızca yorum silme + engelleme): yalnızca işine yarayan sekme ve düğmeler
            shot("yonetim_sinirli") {
                com.mactahmin.app.ui.AdminContent(data, null, 0, {}, "me", com.mactahmin.app.ui.AdminActions(), scope0 = com.mactahmin.app.ui.AdminScope(setOf("sil", "engel"), false))
            }
            // Admin gözüyle: yetkililere de engel düğmesi, ⋮ (yetki ver / rolünü değiştir / kaldır) ve Roller sekmesi
            com.mactahmin.app.data.Forum.isSupervisor = true
            try {
                val sv = com.mactahmin.app.ui.AdminScope(all, true)
                shot("yonetim_2_supervisor") { com.mactahmin.app.ui.AdminContent(data, null, 2, {}, "me", com.mactahmin.app.ui.AdminActions(), scope0 = sv) }
                for (dark in listOf(false, true)) shot("yonetim_roller" + if (dark) "_koyu" else "", dark) {
                    com.mactahmin.app.ui.AdminContent(data, null, 5, {}, "me", com.mactahmin.app.ui.AdminActions(), scope0 = sv)
                }
                for (dark in listOf(false, true)) shot("yonetim_yetkililer" + if (dark) "_koyu" else "", dark) {
                    com.mactahmin.app.ui.AdminContent(data, null, 6, {}, "sv", com.mactahmin.app.ui.AdminActions(), scope0 = sv)
                }
                com.mactahmin.app.data.MediaSwitch.apply(logos = true, photos = false)
                for (dark in listOf(false, true)) shot("yonetim_gorseller" + if (dark) "_koyu" else "", dark) {
                    com.mactahmin.app.ui.AdminContent(data, null, 7, {}, "sv", com.mactahmin.app.ui.AdminActions(), scope0 = sv)
                }
                com.mactahmin.app.data.MediaSwitch.apply(logos = true, photos = true)
            } finally {
                com.mactahmin.app.data.Forum.isSupervisor = false
            }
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
        shot("arama_milli") { com.mactahmin.app.ui.SearchPage(e, "türkiye", {}) {} }
        shot("puan_sl") { StandingsPage(e, Competition.UCL, emptyMap(), onTeam = {}) }
        shot("puan_kupa") { StandingsPage(e, Competition.FAC, emptyMap(), onTeam = {}) }
        shot("puan_dfb") { StandingsPage(e, Competition.DFB, emptyMap(), onTeam = {}) }
        shot("puan_cdf") { StandingsPage(e, Competition.CDF, emptyMap(), onTeam = {}) }
        shot("puan_t2") { StandingsPage(e, Competition.T2, emptyMap(), onTeam = {}, onComp = {}) }
        shot("puan_tkf") { StandingsPage(e, Competition.TKF, emptyMap(), onTeam = {}) }
        // milli takımlar (veride milli maçlar varsa): Uluslar Ligi grupları / eleme turları, takım sayfası, maç
        if (e.data.national.isNotEmpty()) {
            shot("puan_milli") { StandingsPage(e, Competition.UNL, emptyMap(), onTeam = {}, onComp = {}) }
            shot("puan_milli_koyu", dark = true) { StandingsPage(e, Competition.WCQ, emptyMap(), onTeam = {}, onComp = {}) }
            if (e.isNationalTeam("Türkiye")) shot("takim_milli") { TeamPage(e, "Türkiye", e.currentSeason, emptyMap(), followed = true, onMatch = {}) }
            e.data.national.lastOrNull { it.played && it.season == e.currentSeason }?.let { nm -> shot("detay_milli") { DetailScreen(e, e.analyze(nm)) } }
        }
        // yeni kupaların gelecek maçı (varsa): tahmin ekranı
        e.calendar.values.flatten().firstOrNull { it.comp == Competition.CIT && !it.played }?.let { cm -> shot("detay_cit") { DetailScreen(e, e.analyze(cm)) } }
        e.calendar.values.flatten().firstOrNull { it.comp == Competition.CDF && !it.played }?.let { cm -> shot("detay_cdf") { DetailScreen(e, e.analyze(cm)) } }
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
    /** Üyelik seviyeleri: forumda rozetler, üye kartı, Hesabım > Seviyem (açık ve koyu) */
    @Test
    fun levels() {
        val names = listOf("ali_1907", "kanarya.sari", "Karakartal_34", "trabzonlu61", "uzunbirkullaniciadi20", "efsane_taraftar", "gs.aslan", "Admin")
        val pts = listOf(3, 60, 250, 700, 1400, 2500, 7000, 30000)
        val stats = names.indices.associate { i -> "u$i" to com.mactahmin.app.data.MemberStats("u$i", pts[i] * 2 / 3, pts[i] - pts[i] * 2 / 3, pts[i], "2026-03-14T10:00:00+00:00", supervisor = i == 7,
            frame = when (i) { 7 -> "altin"; 6 -> "ametist"; 5 -> "zumrut"; else -> null }, role = when (i) { 7 -> "Admin"; 6 -> "Supervisor"; 5 -> "Kıdemli moderatör"; else -> null }) }
        for (dark in listOf(false, true)) {
            shot("seviye_forum" + if (dark) "_koyu" else "", dark) {
                androidx.compose.foundation.layout.Column(Modifier.padding(12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    names.forEachIndexed { i, n ->
                        com.mactahmin.app.ui.CommentBubble(
                            c = com.mactahmin.app.data.Comment(i.toLong(), "u$i", n, "Bu maçta orta saha çok iyi, ikinci yarı gol gelir.", "2026-12-07T19:${10 + i}:00Z", parentId = if (i == 3) 2L else null, likes = i),
                            mine = i == 1, reply = i == 3, onLike = {}, onReply = {}, onReport = {}, onDelete = {}, stats = stats["u$i"],
                        )
                    }
                }
            }
            shot("seviye_kart" + if (dark) "_koyu" else "", dark) {
                androidx.compose.foundation.layout.Column(Modifier.padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                    for (i in listOf(0, 5, 7)) {
                        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp) {
                            com.mactahmin.app.ui.MemberSummary(names[i], stats.getValue("u$i"), Modifier.padding(24.dp))
                        }
                    }
                }
            }
            shot("seviye_hesap" + if (dark) "_koyu" else "", dark) {
                androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) {
                    com.mactahmin.app.ui.MyLevelCard("u3", names[3], preview = stats.getValue("u3"))
                }
            }
        }
    }

    /** Forumda tahmin paylaşma (forum_v54.sql): yorumun başında tahmin başlığı, + düğmeli yorum kutusu, tahmin seçme paneli */
    @Test
    fun forumPick() {
        val names = listOf("ali_1907", "kanarya.sari", "trabzonlu61", "gs.aslan")
        val stats = names.indices.associate { i -> "u$i" to com.mactahmin.app.data.MemberStats("u$i", 20 + i * 30, i * 7, 20 + i * 37, "2026-03-14T10:00:00+00:00") }
        val rows = listOf(
            Triple("1&O2.5&BY&IM.21&G2:V. Osimhen", null as Boolean?, "İlk yarı geride kalır, ikinci yarı döner; Osimhen de atar."),
            Triple("G2:V. Osimhen", true, "Son beş maçın dördünde gol attı, yine atar."),
            Triple("IM.21", false, "İlk yarı geride kalır ama ikinci yarı döner."),
            Triple("CO9.5", null, "Kanatlardan çok orta açılır, korner bol olur."),
        )
        for (dark in listOf(false, true)) {
            val sfx = if (dark) "_koyu" else ""
            shot("forum_tahmin$sfx", dark) {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Column(
                        Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        rows.forEachIndexed { i, (code, hit, text) ->
                            val c = com.mactahmin.app.data.Comment(i.toLong(), "u$i", names[i], text, "2026-12-07T19:${10 + i}:00Z", likes = i, pick = code)
                            com.mactahmin.app.ui.CommentBubble(
                                c = c, mine = i == 1, reply = false, onLike = {}, onReply = {}, onReport = {}, onDelete = {}, stats = stats["u$i"],
                                pick = com.mactahmin.app.data.ForumPick.label(code)?.let { com.mactahmin.app.ui.PickView(it, hit, void = i == 3) },
                            )
                        }
                    }
                    androidx.compose.material3.HorizontalDivider()
                    com.mactahmin.app.ui.PickAttached("MS 1 & 2,5 ÜST", onEdit = {}, onRemove = {}, modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp))
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        com.mactahmin.app.ui.PickAddButton({})
                        androidx.compose.material3.OutlinedTextField(
                            value = "", onValueChange = {}, modifier = Modifier.weight(1f),
                            placeholder = { androidx.compose.material3.Text("Tahminin hakkında yaz…") },
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                        )
                        androidx.compose.material3.IconButton(onClick = {}) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.Send, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            // İddaa pazarları (forum_v58.sql): sekmeler; yalnızca maçta oranı açılmış seçenekler (bu örnekte kırmızı kart, penaltı,
            // "yarı kazanamaz" ve 3:0 handikap kapalı); "_temel" sunucu hazır değilken (yalnızca temel seçenekler)
            val open = buildSet {
                addAll(listOf("1", "X", "2", "1X", "12", "X2", "BY", "BN", "TEK", "CIFT", "YK.E1", "YK.D1", "FK.0", "IG.0", "IG.1", "IG.2"))
                for (l in listOf("0.5", "1.5", "2.5", "3.5", "4.5", "5.5", "6.5")) { add("O$l"); add("U$l") }
                for (p in listOf("I", "2")) for (l in listOf("0.5", "1.5", "2.5")) { add("${p}O$l"); add("${p}U$l") }
                for (p in listOf("E", "D")) for (l in listOf("0.5", "1.5", "2.5", "3.5")) { add("${p}O$l"); add("${p}U$l") }
                for (l in listOf("7.5", "8.5", "9.5", "10.5", "11.5")) { add("CO$l"); add("CU$l") }
                for (l in listOf("2.5", "3.5", "4.5", "5.5")) { add("KO$l"); add("KU$l") }
                for (r in listOf("1", "X", "2")) { add("IY.$r"); add("2Y.$r"); add("CY.$r"); add("CR.$r"); for (b in listOf("1", "X", "2")) add("IM.$r$b") }
                for (r in listOf("1", "X", "2")) for (h in listOf("01", "02", "03", "10", "20")) add("HC$h.$r")
                addAll(listOf("IYC.1X", "IYC.12", "IYC.X2", "IKG.1", "IKG.0", "TA01", "TA23", "TA45", "TA6"))
                for (t in listOf("HY", "GY", "KS")) for (x in listOf("E1", "E0", "D1", "D0")) add("$t.$x")
                for (x in 1..3) { add("FK.E$x"); add("FK.D$x") }
                for (h in 0..2) for (a in 0..2) add("IS$h-$a")
                for (h in 0..4) for (a in 0..4) add("S$h-$a")
            }
            for ((name, initial, markets) in listOf(
                Triple("forum_tahmin_secici", "1&O2.5&BY", true), Triple("forum_tahmin_secici_yari", "IM.21", true),
                Triple("forum_tahmin_secici_handikap", "HC03.2", true), Triple("forum_tahmin_secici_goller", "GY.E1", true), Triple("forum_tahmin_secici_skor", "S2-1", true),
                Triple("forum_tahmin_secici_korner", "CO9.5", true), Triple("forum_tahmin_secici_temel", "X2", false),
            )) {
                shot("$name$sfx", dark) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        androidx.compose.foundation.layout.Column(Modifier.padding(top = 24.dp)) {
                            com.mactahmin.app.ui.PickPicker(
                                "Galatasaray", "Fenerbahçe", initial, tabs = com.mactahmin.app.ui.pickTabs(markets, emptyList(), open), combine = markets,
                            ) {}
                        }
                    }
                }
            }
            // oyuncu tahmini (forum_v55.sql): panelin sonuna kaydırılmış, "Kart görür" seçili
            val pls = listOf(
                "1" to "M. Icardi", "2" to "V. Osimhen", "3" to "B. Yılmaz", "4" to "L. Sané", "5" to "G. Sara", "6" to "D. Sánchez",
                "11" to "E. Džeko", "12" to "Y. En-Nesyri", "13" to "D. Tadić", "14" to "S. Amrabat", "15" to "F. Kostić", "16" to "M. Škriniar",
            ).mapIndexed { i, (id, n) ->
                // forum_v59: gol / ilk gol / son gol / asist / gol veya asist / kart / şut eşikleri
                val mk = buildSet {
                    if (i != 11) { add("G"); add("PF"); add("PL"); add("PB") }
                    if (i % 3 == 0) add("PA")
                    if (i % 4 != 0) add("K")
                    for (n2 in 1..(if (i < 3 || i in 6..8) 4 else 2)) { add("PS$n2"); add("PT$n2") }
                }
                com.mactahmin.app.data.ForumPick.PickPlayer(id, n, i < 6, mk)
            }
            for ((name, initial) in listOf(
                "forum_tahmin_secici_oyuncu" to "1&K16:M. Škriniar&G2:V. Osimhen",
                "forum_tahmin_secici_oyuncu_sut" to "PS2.1:M. Icardi",
            )) shot("$name$sfx", dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    androidx.compose.foundation.layout.Column(Modifier.padding(top = 24.dp)) {
                        com.mactahmin.app.ui.PickPicker("Galatasaray", "Fenerbahçe", initial, pls, scroll = androidx.compose.foundation.ScrollState(100000)) {}
                    }
                }
            }
        }
    }

    /** Forum: sabit kurallar kartı, ortak foruma geçiş, çerçeveli fotoğraflar, yazma molası, üyelere açık ekranı, forum öğreticisi */
    @Test
    fun forum() {
        val names = listOf("ali_1907", "kanarya.sari", "Admin", "trabzonlu61")
        val pts = listOf(3, 60, 250, 700)
        val stats = names.indices.associate { i -> "u$i" to com.mactahmin.app.data.MemberStats("u$i", pts[i] / 10, pts[i] % 7, pts[i], "2026-03-14T10:00:00+00:00", supervisor = i == 2,
            frame = when (i) { 2 -> "altin"; 3 -> "safir"; else -> null }, role = when (i) { 2 -> "Admin"; 3 -> "Moderatör"; else -> null }) }
        @Composable
        fun pane(cooldown: Boolean) {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Column(
                    Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    com.mactahmin.app.ui.ForumRulesCard(Modifier.tutorialTarget("f_rules"))
                    com.mactahmin.app.ui.ForumFeedLink()
                    names.forEachIndexed { i, n ->
                        com.mactahmin.app.ui.CommentBubble(
                            c = com.mactahmin.app.data.Comment(i.toLong(), "u$i", n, "Bu maçta orta saha çok iyi, ikinci yarı gol gelir.", "2026-12-07T19:${10 + i}:00Z", likes = i),
                            mine = i == 1, reply = false, onLike = {}, onReply = {}, onReport = {}, onDelete = {}, stats = stats["u$i"],
                        )
                    }
                }
                if (cooldown) com.mactahmin.app.ui.CooldownBar(4 * 60_000L + 32_000L, Modifier.tutorialTarget("f_write"), nextMin = 30)
                else Surface(Modifier.fillMaxWidth().tutorialTarget("f_write"), color = MaterialTheme.colorScheme.surfaceContainer) {
                    androidx.compose.material3.Text("kanarya.sari olarak yorum yaz…", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        for (dark in listOf(false, true)) {
            val sfx = if (dark) "_koyu" else ""
            shot("forum_mac$sfx", dark) { pane(cooldown = false) }
            shot("forum_mola$sfx", dark) { pane(cooldown = true) }
            shot("forum_uyelere_acik$sfx", dark) { com.mactahmin.app.ui.ForumMembersOnly(onLogin = {}) }
            shot("forum_kurallar$sfx", dark) {
                androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) { com.mactahmin.app.ui.RuleList() }
            }
            val steps = com.mactahmin.app.ui.ForumTutorial.steps
            for (step in steps.indices) {
                if (dark && step != 2 && step != steps.lastIndex) continue
                shot("forum_ogretici_$step$sfx", dark) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                        pane(cooldown = false)
                        com.mactahmin.app.ui.TutorialOverlay(start = step, steps = steps, finish = "Foruma devam et") {}
                    }
                }
            }
        }
    }

    /** Takım tribünü: takım sayfasındaki giriş kartı, tribün başı + yorumlar, ortak forumdaki tribün başlığı */
    @Test
    fun tribune() {
        val names = listOf("cimbom_1905", "aslan.kral", "Admin", "sampiyon_gs")
        val pts = listOf(14, 90, 250, 700)
        val texts = listOf(
            "Derbi haftası geldi, kadro tamam mı sizce? Orta sahaya bir takviye şart.",
            "Kanatlar bu sezon çok iyi, sağ bek de toparlandı.",
            "Tribün kurallarını unutmayalım arkadaşlar, rakip taraftara da saygı.",
            "Deplasmanda da bu oyunu oynarsak şampiyonluk zor değil.",
        )
        val stats = names.indices.associate { i -> "u$i" to com.mactahmin.app.data.MemberStats("u$i", pts[i] / 10, pts[i] % 7, pts[i], "2026-03-14T10:00:00+00:00", supervisor = i == 2,
            frame = when (i) { 2 -> "altin"; else -> null }, role = when (i) { 2 -> "Admin"; else -> null }) }
        val team = "Galatasaray"
        for (dark in listOf(false, true)) {
            val sfx = if (dark) "_koyu" else ""
            shot("tribun$sfx", dark) {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Column(
                        Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        com.mactahmin.app.ui.TribuneHeader(team) {}
                        com.mactahmin.app.ui.ForumRulesCard()
                        names.forEachIndexed { i, n ->
                            com.mactahmin.app.ui.CommentBubble(
                                c = com.mactahmin.app.data.Comment(i.toLong(), "u$i", n, texts[i], "2026-12-11T19:${10 + i}:00Z", likes = 3 - i),
                                mine = i == 1, reply = i == 3, onLike = {}, onReply = {}, onReport = {}, onDelete = {}, stats = stats["u$i"],
                            )
                        }
                    }
                    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
                        androidx.compose.material3.Text("aslan.kral olarak yorum yaz…", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            shot("tribun_takim$sfx", dark) {
                com.mactahmin.app.ui.TeamPage(engine, team, engine.currentSeason, emptyMap(), followed = true, onTribune = {}) {}
            }
            shot("tribun_ortak$sfx", dark) {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(12.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    com.mactahmin.app.ui.FeedMatchHeader(com.mactahmin.app.data.Forum.tribuneKey(team), null) {}
                    com.mactahmin.app.ui.CommentBubble(
                        c = com.mactahmin.app.data.Comment(9, "u1", names[1], texts[1], "2026-12-11T19:20:00Z", likes = 2),
                        mine = false, reply = false, onLike = {}, onReply = {}, onReport = {}, onDelete = {}, stats = stats["u1"],
                    )
                }
            }
        }
    }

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
    fun goalSplash() {
        // golün ilk anı: büyük "GOOOL!" yazısı satırın, küçük ve büyük skor kartının ve alttan çıkan kartın tamamını kaplar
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
        // gol iptali, kırmızı kart ve penaltı kararları: skor kartlarında büyük yazı (çekilince kart normal hâline döner)
        val ev = listOf(com.mactahmin.app.core.MatchEvent(com.mactahmin.app.core.EventKind.RED, true, "71'", 0, "Davinson Sánchez"))
        val lv = com.mactahmin.app.core.LiveScore("in", 1, 1, "71'", ev)
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h760dp-xxhdpi")
        for (dark in listOf(false, true)) for (kind in listOf(com.mactahmin.app.ui.FxKind.RED, com.mactahmin.app.ui.FxKind.PENALTY, com.mactahmin.app.ui.FxKind.MISSED, com.mactahmin.app.ui.FxKind.CANCELLED, com.mactahmin.app.ui.FxKind.GOAL_CANCELLED)) {
            shot("uyari_" + kind.name.lowercase() + if (dark) "_koyu" else "", dark) {
                val splashing = androidx.compose.runtime.remember {
                    com.mactahmin.app.ui.GoalFx().apply { active = true; homeScored = true; seed = 7L; this.kind = kind }
                }
                androidx.compose.runtime.LaunchedEffect(Unit) { splashing.splash.snapTo(0.45f) }
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(12.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                ) {
                    for (fx in listOf(splashing)) {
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
            com.mactahmin.app.core.TrackTally(3538, 1903),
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
            }
            }
        }
        // karnede bir türün sayfası: sıradaki tahminler (6: "Tümünü gör") ve son tahminler
        val up = java.time.LocalDateTime.now(java.time.ZoneId.of("Europe/Istanbul")).plusDays(1).withHour(20).withMinute(0)
        val hist = (0 until 6).map { i ->
            com.mactahmin.app.data.HistoryItem(up.toLocalDate().plusDays(i / 3L), "E0", "Arsenal", "Chelsea", "Gol 2,5 Üst", null, up.plusDays(i / 3L).plusMinutes(15L * i))
        } + listOf(
            com.mactahmin.app.data.HistoryItem(java.time.LocalDate.of(2026, 12, 6), "SP1", "Atlético Madrid", "Real Betis", "Kart 3,5 Üst", null),
            com.mactahmin.app.data.HistoryItem(java.time.LocalDate.of(2026, 12, 5), "D1", "RB Leipzig", "Mainz 05", "MS 1 · RB Leipzig kazanır", false),
            com.mactahmin.app.data.HistoryItem(java.time.LocalDate.of(2026, 12, 5), "T1", "Galatasaray", "Fenerbahçe", "Gol 2,5 Üst", true),
            com.mactahmin.app.data.HistoryItem(java.time.LocalDate.of(2026, 12, 1), "CIT", "Inter", "Genoa", "Korner 9,5 Üst", true),
        )
        for (dark in listOf(false, true)) shot("oneri_gecmisi" + if (dark) "_koyu" else "", dark) {
            com.mactahmin.app.ui.RecordHistoryPage(com.mactahmin.app.ui.TrackKind.IDEAL, { mapOf("ideal" to hist) }) {}
        }
        // başlıktaki − ile daraltılmış "Geçmiş tahminler" (başlıkta +)
        for (dark in listOf(false, true)) shot("oneri_gecmisi_dar" + if (dark) "_koyu" else "", dark) {
            com.mactahmin.app.ui.RecordHistoryPage(com.mactahmin.app.ui.TrackKind.IDEAL, { mapOf("ideal" to hist) }, initialFold = setOf("rec")) {}
        }
        // karne: türlerin yüzdesi maç kartlarıyla aynı sayaçtan, altında gün gün tür sayımı (yüzdesiz)
        val t = engine.today
        val kindDays = mapOf(
            t to mapOf("ideal" to intArrayOf(6, 10), "surprise" to intArrayOf(6, 10), "joker" to intArrayOf(5, 10)),
            t.minusDays(1) to mapOf("gold" to intArrayOf(1, 1), "ideal" to intArrayOf(23, 37), "surprise" to intArrayOf(15, 37), "joker" to intArrayOf(4, 36)),
            t.minusDays(2) to mapOf("gold" to intArrayOf(0, 1), "ideal" to intArrayOf(29, 55), "surprise" to intArrayOf(25, 55), "joker" to intArrayOf(18, 55)),
        )
        for (dark in listOf(false, true)) shot("karne_turler" + if (dark) "_koyu" else "", dark) {
            com.mactahmin.app.ui.RecordPage(engine, { kindDays to emptyMap() }) {}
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
                    com.mactahmin.app.ui.MatchInfoCard(x.venue, x.city, x.referee)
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
                com.mactahmin.app.ui.LineupsSection(h, a, false, sm.lineups, emptyList(), ratings = sm.ratings, matchRatings = true, pstats = sm.pstats, played = true)
                com.mactahmin.app.ui.MatchInfoCard(sm.venue, sm.city, sm.referee, competition = "İngiltere - Premier Lig", kickoff = "6 Aralık 2026 Pazar, 17:00")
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

    /** Lig sayfası: iç saha / deplasman tabloları ve lig istatistikleri */
    @Test
    fun leagueStats() {
        val e = engine
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h3000dp-xxhdpi")
        for (dark in listOf(false, true)) {
            val k = if (dark) "_koyu" else ""
            shot("lig_istatistik$k", dark) { StandingsPage(e, Competition.T1, emptyMap(), onTeam = {}, onComp = {}) }
            shot("lig_ic_saha$k", dark) { StandingsPage(e, Competition.T1, emptyMap(), onTeam = {}, onComp = {}, initialView = 1) }
        }
        shot("lig_deplasman_eng") { StandingsPage(e, Competition.E0, emptyMap(), onTeam = {}, onComp = {}, initialView = 2) }
        // takım sayfasının İstatistik sekmesi (Galatasaray: lig + Avrupa + kupa)
        val gs = e.knownTeams.firstOrNull { it == "Galatasaray" } ?: e.standings(Competition.T1).first().team
        shot("takim_istatistik") { TeamPage(e, gs, e.currentSeason, emptyMap(), followed = false, initialTab = 2, onMatch = {}) }
        shot("takim_istatistik_koyu", dark = true) { TeamPage(e, gs, e.currentSeason, emptyMap(), followed = true, initialTab = 2, onMatch = {}) }
        // lig sıralaması grafiği: sezon boyunca sırası değişen bir takım (Fenerbahçe, yoksa ligin ortasındaki)
        val fb = e.knownTeams.firstOrNull { it == "Fenerbahce" } ?: e.standings(Competition.T1).let { it[it.size / 2].team }
        for (dark in listOf(false, true)) {
            shot("takim_siralama" + if (dark) "_koyu" else "", dark) { TeamPage(e, fb, e.currentSeason, emptyMap(), followed = false, initialTab = 2, onMatch = {}) }
        }
        // maç sayfası Karşılaştırma sekmesindeki "Bu sezon" kartı: bu sezonun oynanmamış ilk Süper Lig maçı
        e.calendar.values.flatten().filter { it.comp == Competition.T1 && !it.played }.minByOrNull { it.kickoff }?.let { nm ->
            com.mactahmin.app.core.TeamStats.compare(e, nm)?.let { lines ->
                for (dark in listOf(false, true)) shot("bu_sezon" + if (dark) "_koyu" else "", dark) {
                    androidx.compose.foundation.layout.Box(Modifier.padding(12.dp)) { com.mactahmin.app.ui.SeasonCompareCard(nm.home, nm.away, lines) }
                }
            }
        }
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h844dp-xxhdpi")
    }
}
