package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.CountPrediction
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.LiveSim
import com.mactahmin.app.core.Rec
import com.mactahmin.app.core.SimResult
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.draw.alpha
import com.mactahmin.app.core.EventKind
import androidx.compose.foundation.layout.FlowRow
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.MatchEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import com.mactahmin.app.core.Simulator
import com.mactahmin.app.core.RateModel
import com.mactahmin.app.core.FormItem
import com.mactahmin.app.core.Names
import kotlin.math.roundToInt

private const val RECS_TAB = "Tahminler"

@OptIn(ExperimentalFoundationApi::class)
private const val FORUM_TAB = "Forum"

@Composable
fun DetailScreen(
    engine: Engine,
    a: Analysis,
    liveAll: Map<String, LiveScore> = emptyMap(),
    loadEvents: suspend (Match) -> LiveScore? = { null },
    loadSummary: suspend (Match) -> com.mactahmin.app.core.MatchSummary? = { null },
    liveSim: SimResult? = null,
    goal: GoalEvent? = null,
    penalty: Boolean? = null,
    onTeam: (String) -> Unit = {},
    onLogin: () -> Unit = {},
    /** Yorumlarım'dan gelindiyse Forum sekmesinde bu yoruma gidilir */
    focusComment: Long? = null,
) {
    val live = liveAll[a.key]
    val m0 = a.match
    val started = m0 != null && (m0.played || (live != null && live.state != "pre"))
    // Geçmiş maçın olayları (canlı maçta canlı veriden gelir)
    var pastLoading by remember(a.key) { mutableStateOf(m0?.played == true) }
    val past by produceState<LiveScore?>(null, a.key) {
        try {
            if (m0 != null && m0.played) value = loadEvents(m0)
        } finally {
            pastLoading = false
        }
    }
    val info: LiveScore? = if (live != null && live.state != "pre") live else past
    // canlı tahmin hazır değilse (ör. ilk yoklama) burada, ana iş parçacığını bekletmeden simüle edilir
    val liveSimLocal by produceState<SimResult?>(null, a.key, live, liveSim) {
        val l = live
        value = if (liveSim == null && l != null && l.state == "in")
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { LiveSim.run(a, l) }
        else null
    }
    // maç özeti (kadrolar + ayrıntılı istatistikler): ilgili sekme açılınca yüklenir, canlı maçta yenilenir
    var summaryLoaded by remember(a.key) { mutableStateOf(false) }
    var summary by remember(a.key) { mutableStateOf<com.mactahmin.app.core.MatchSummary?>(null) }
    val currentSeason = m0 != null && m0.season == engine.currentSeason
    // İlk 11'ler açıklanınca (genelde maçtan ~1 saat önce) tahmin kadrolara göre güncellenir
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val lineupAnalysis by produceState<Analysis?>(null, a, started) { // veri yenilenip analiz yeniden kurulunca kadro ayarı da yenilenir
        val m = m0 ?: return@produceState
        if (started || a.limited || m.played || !currentSeason) return@produceState
        val home = engine.data.teamInfo[a.home]?.id ?: return@produceState
        val away = engine.data.teamInfo[a.away]?.id ?: return@produceState
        while (true) {
            val toKick = java.time.Duration.between(java.time.LocalDateTime.now(com.mactahmin.app.core.ISTANBUL), m.kickoff).toMinutes()
            if (toKick < -30) return@produceState
            if (toKick > 75) {
                kotlinx.coroutines.delay(((toKick - 75) * 60_000L).coerceIn(60_000L, 15 * 60_000L))
                continue
            }
            val lu = runCatching { loadSummary(m) }.getOrNull()?.lineups
            val hs = lu?.home?.starters?.map { it.id }?.filter { it.isNotBlank() }.orEmpty()
            val aws = lu?.away?.starters?.map { it.id }?.filter { it.isNotBlank() }.orEmpty()
            if (hs.size >= 10 && aws.size >= 10) {
                val sh = com.mactahmin.app.data.Players.squad(appCtx, engine.currentSeason, home)
                val sa = com.mactahmin.app.data.Players.squad(appCtx, engine.currentSeason, away)
                val xh = sh?.let { com.mactahmin.app.core.LineupEffect.xi(hs, it.recentMinutes(m.date)) }
                val xa = sa?.let { com.mactahmin.app.core.LineupEffect.xi(aws, it.recentMinutes(m.date)) }
                if (xh != null && xa != null) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        runCatching { engine.withLineups(a, xh, xa) }.getOrNull()
                    }
                }
                return@produceState
            }
            kotlinx.coroutines.delay(3 * 60_000L)
        }
    }
    val p = a.prediction
    val tabs = remember(a, started) {
        buildList {
            if (started) add("Maç olayları")
            if (started) add("İstatistikler")
            add(RECS_TAB)
            if (currentSeason) add("Kadrolar")
            // yerel kupada puan tablosu yok (yalnızca eleme turları)
            if (!a.comp.localCup) add("Canlı puan durumu")
            add("Karşılaştırma")
            if (ODDS_VISIBLE) add("Oranlar")
            add(FORUM_TAB)
        }
    }
    // seçili sekme adıyla tutulur: maç başlayınca öne sekme eklendiğinde kullanıcı bulunduğu sekmede kalır
    var selectedTab by rememberSaveable(a.key) { mutableStateOf<String?>(if (focusComment != null) FORUM_TAB else null) }
    // "Yerinde gör" ile gelindiyse sayfa doğrudan Forum sekmesinde açılır
    val pager = rememberPagerState(initialPage = selectedTab?.let { tabs.indexOf(it) }?.coerceAtLeast(0) ?: 0, pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    val tabsNow by rememberUpdatedState(tabs)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { i -> tabsNow.getOrNull(i)?.let { selectedTab = it } }
    }
    LaunchedEffect(tabs) {
        val i = selectedTab?.let { tabs.indexOf(it) } ?: -1
        if (i >= 0 && i != pager.currentPage) pager.scrollToPage(i)
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)) { Header(a, live, goal, penalty, engine.today, onTeam) }
        PillTabRow(pager.currentPage, tabs, { i -> scope.launch { pager.animateScrollToPage(i) } })
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.Top) { page ->
            // her maçın kendi forumu: yorum listesi ve altta yazma kutusu
            if (tabs[page] == FORUM_TAB) {
                ForumPane(a, onLogin, focusComment)
                return@HorizontalPager
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val footNotes = listOfNotNull(
                    a.match?.note?.let {
                        // veri kaynağı gecikince sonuç ESPN'den alınır: "Doğrulandı: … henüz girmemiş" çelişkili okunuyordu
                        if (it.startsWith("Sonuç veri kaynağına henüz girmemiş")) "Sonuç ESPN'den alındı (ana veri kaynağına henüz girmedi)."
                        else "Doğrulandı: $it"
                    },
                    if (a.preMatch) "Tahminler yalnızca maç öncesi verilerle hesaplandı." else null,
                )
                when (tabs[page]) {
                    "Maç olayları" -> {
                        item {
                            // asistler maç özetinden (skor tabelası verisinde yok)
                            SummaryPoller(m0!!, live?.state, loadSummary) { summary = it; summaryLoaded = true }
                            EventsCard(a.home, a.away, a.match, info, live, loading = pastLoading, assists = summary?.assists.orEmpty())
                        }
                    }
                    "İstatistikler" -> {
                        item(key = "stats") {
                            SummaryPoller(m0!!, live?.state, loadSummary) { summary = it; summaryLoaded = true }
                            StatsCard(a.home, a.away, a.match, info, summary, !summaryLoaded)
                        }
                    }
                    "Kadrolar" -> {
                        item(key = "lineups") {
                            SummaryPoller(m0!!, live?.state, loadSummary) { summary = it; summaryLoaded = true }
                            // oyuncu verisi yalnızca güncel sezonda var: eski sezon maçında oyuncu sayfası açılmaz
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalOpenPlayer provides if (currentSeason) LocalOpenPlayer.current else null,
                            ) {
                                LineupsSection(a.home, a.away, !summaryLoaded, summary?.lineups, info?.events.orEmpty())
                            }
                        }
                    }
                    RECS_TAB -> {
                        val mode = when {
                            a.preMatch || info?.state == "post" -> RecMode.PAST
                            live?.state == "in" -> RecMode.LIVE
                            else -> RecMode.UPCOMING
                        }
                        val recs: List<Rec> = when (mode) {
                            RecMode.LIVE -> (liveSim ?: liveSimLocal)?.recs.orEmpty()
                            // veride henüz olmayan korner / kart sonuçları ESPN'in maç sonu verisinden değerlendirilir
                            RecMode.PAST -> info?.takeIf { it.state == "post" }?.let { LiveSim.judge(a.sim.recs, it) } ?: a.sim.recs
                            RecMode.UPCOMING -> (lineupAnalysis ?: a).sim.recs
                        }
                        // başlamamış maçta olasılık kartı; oynanan / canlı maçta tahmin listesi tek başına yeterli
                        if (mode == RecMode.UPCOMING || a.limited) item(key = "summary") {
                            PredictionSummary(if (mode == RecMode.UPCOMING) lineupAnalysis ?: a else a, mode)
                        }
                        if (!a.limited) item(key = "rh") {
                            RecsHeader(
                                mode, recs,
                                if (mode == RecMode.LIVE) "${live!!.clock}  ${live.home}-${live.away}" else null,
                            )
                        }
                        if (recs.isEmpty() && !a.limited) {
                            item(key = "re") {
                                InfoCard(
                                    if (mode == RecMode.LIVE) "Şu an öne çıkan bir tahmin yok."
                                    else "Uygun tahmin bulunamadı."
                                )
                            }
                        }
                        itemsIndexed(recs, key = { _, r -> r.label }) { i, r ->
                            RecCard(r, i + 1, mode, Modifier.animateItem())
                        }
                        item(key = "rf") {
                            Text(
                                (if (ODDS_VISIBLE) "\"oran ~\" bahis sitelerinin olası oranının tahminidir; \"oran\" yazanlar ortalama gerçek orandır. " else "") +
                                    "Tahminler istatistikseldir, kesinlik içermez ve bahis tavsiyesi değildir.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                    "Canlı puan durumu" -> {
                        item { SectionCard(tableTitle(a.comp, live = true)) { LeagueTable(engine, a.comp, setOf(a.home, a.away), liveAll, onTeam) } }
                    }
                    "Karşılaştırma" -> {
                        item(key = "cmp") { SeasonComparison(engine, a) }
                        item {
                            SectionCard("Son 5 maç") {
                                TeamForm(Names.display(a.home), a.homeForm)
                                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                                TeamForm(Names.display(a.away), a.awayForm)
                            }
                        }
                        item {
                            SectionCard("Aralarındaki son maçlar") {
                                if (a.h2h.isEmpty()) {
                                    Text("Kayıtlı maç yok.", style = MaterialTheme.typography.bodyMedium)
                                } else {
                                    a.h2h.forEach { ResultLine(it) }
                                }
                            }
                        }
                    }
                    "Oranlar" -> {
                        item { OddsSection(a) }
                    }
                }
                if (footNotes.isNotEmpty()) {
                    item(key = "foot") {
                        Text(
                            footNotes.joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                        )
                    }

                }
            }
        }
    }
}

/** Bir takımın sezon özeti (kendi liginde, maçtan önceki maçlarla) */
private class SeasonLine(
    val league: com.mactahmin.app.core.Competition,
    val rank: Int?,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val points: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val cleanSheets: Int,
    val over25: Int,
    val btts: Int,
    /** ev sahibi için iç saha, deplasman takımı için dış saha maçları: (maç, puan) */
    val venueGames: Int,
    val venuePoints: Int,
)

private fun seasonLine(engine: Engine, team: String, atHome: Boolean, season: String, before: java.time.LocalDate?): SeasonLine? {
    val (league, all) = engine.data.league.entries
        .firstOrNull { (_, ms) -> ms.any { it.season == season && it.involves(team) } }
        ?.let { (c, ms) -> c to ms.filter { it.season == season && it.played && (before == null || it.date.isBefore(before)) } }
        ?: return null
    val mine = all.filter { it.involves(team) }
    if (mine.isEmpty()) return null
    var w = 0; var d = 0; var l = 0; var gf = 0; var ga = 0; var cs = 0; var o25 = 0; var bt = 0; var vg = 0; var vp = 0
    for (m in mine) {
        val home = m.home == team
        val f = if (home) m.homeGoals!! else m.awayGoals!!
        val g = if (home) m.awayGoals!! else m.homeGoals!!
        gf += f; ga += g
        val pts = when { f > g -> { w++; 3 }; f == g -> { d++; 1 }; else -> { l++; 0 } }
        if (g == 0) cs++
        if (f + g >= 3) o25++
        if (f > 0 && g > 0) bt++
        if (home == atHome) { vg++; vp += pts }
    }
    // maç önündeki sıra: oynanmamış maçta güncel resmi tablo, oynanmışta o güne kadarki maçlarla kurulan tablo
    val table = if (before == null || season == engine.currentSeason && before.isAfter(engine.today)) engine.standings(league)
        else com.mactahmin.app.core.Stats.standings(all, engine.data.deductions[league].orEmpty())
    val rank = table.indexOfFirst { it.team == team }.takeIf { it >= 0 }?.plus(1)
    return SeasonLine(league, rank, mine.size, w, d, l, w * 3 + d, gf, ga, cs, o25, bt, vg, vp)
}

/**
 * Karşılaştırma sekmesinin başı: iki takımın bu sezonki lig istatistikleri yan yana.
 * Oynanmış maçta yalnızca maçtan önceki maçlar sayılır (sonradan gelen sonuçlar karşılaştırmayı değiştirmez).
 */
@Composable
internal fun SeasonComparison(engine: Engine, a: Analysis) {
    val season = a.match?.season ?: engine.currentSeason
    val before = a.match?.date
    val (h, w) = remember(engine, a.key) {
        seasonLine(engine, a.home, true, season, before) to seasonLine(engine, a.away, false, season, before)
    }
    // son 5 maç (tüm kulvarlar) ve aralarındaki son maçlar: maçtan önceki maçlar (Analysis zaten öyle hesaplar)
    val hf = a.homeForm
    val af = a.awayForm
    if (h == null && w == null && hf.isEmpty() && af.isEmpty() && a.h2h.isEmpty()) return
    val tr = java.util.Locale.forLanguageTag("tr")
    fun avg(x: Int, n: Int) = if (n == 0) "–" else String.format(tr, "%.2f", x.toDouble() / n)
    fun share(x: Int, n: Int) = if (n == 0) "–" else "%${Math.round(100.0 * x / n)}"
    // (etiket, ev değeri, deplasman değeri, karşılaştırma değeri: büyük olan iyi / küçük olan iyi / yok)
    class Line(val label: String, val hv: String, val av: String, val hn: Double? = null, val an: Double? = null, val lowerBetter: Boolean = false)
    val sameLeague = h != null && w != null && h.league == w.league
    fun formPts(f: List<com.mactahmin.app.core.FormItem>) = f.sumOf { r -> when (r.result) { 'G' -> 3; 'B' -> 1; else -> 0 }.toInt() }
    fun formGoals(f: List<com.mactahmin.app.core.FormItem>) = f.fold(0 to 0) { (x, y), r ->
        val m = r.match
        if (r.atHome) (x + m.homeGoals!!) to (y + m.awayGoals!!) else (x + m.awayGoals!!) to (y + m.homeGoals!!)
    }
    val recent = buildList {
        if (hf.isNotEmpty() || af.isNotEmpty()) {
            add(Line("Son ${maxOf(hf.size, af.size)} maçta puan", if (hf.isEmpty()) "–" else "${formPts(hf)}", if (af.isEmpty()) "–" else "${formPts(af)}",
                hf.takeIf { it.isNotEmpty() }?.let { formPts(it).toDouble() / it.size }, af.takeIf { it.isNotEmpty() }?.let { formPts(it).toDouble() / it.size }))
            val (hg, hc) = formGoals(hf)
            val (ag, ac) = formGoals(af)
            add(Line("Son ${maxOf(hf.size, af.size)} maçta attığı - yediği", if (hf.isEmpty()) "–" else "$hg - $hc", if (af.isEmpty()) "–" else "$ag - $ac",
                hf.takeIf { it.isNotEmpty() }?.let { (hg - hc).toDouble() / it.size }, af.takeIf { it.isNotEmpty() }?.let { (ag - ac).toDouble() / it.size }))
        }
    }
    val h2hLine = a.h2h.takeIf { it.isNotEmpty() }?.let {
            var hw = 0; var dr = 0; var aw = 0
            a.h2h.forEach { m ->
                val x = if (m.home == a.home) m.homeGoals!! else m.awayGoals!!
                val y = if (m.home == a.home) m.awayGoals!! else m.homeGoals!!
                when { x > y -> hw++; x < y -> aw++; else -> dr++ }
            }
            Line("Galibiyet" + (if (dr > 0) " ($dr beraberlik)" else ""), "$hw", "$aw", hw.toDouble(), aw.toDouble())
    }
    val lines = if (h == null && w == null) emptyList() else buildList {
        val hr = h?.rank?.let { "$it." } ?: "–"
        val ar = w?.rank?.let { "$it." } ?: "–"
        // farklı liglerdeki sıralar (ör. Avrupa maçında) birbiriyle kıyaslanmaz
        add(if (sameLeague) Line("Lig sırası", hr, ar, h?.rank?.toDouble(), w?.rank?.toDouble(), lowerBetter = true)
            else Line("Lig sırası (kendi liginde)", hr, ar))
        add(Line(a.eloLabel.ifBlank { "Reyting" }, "${Math.round(a.homeElo)}", "${Math.round(a.awayElo)}", a.homeElo, a.awayElo))
        add(Line("Puan / maç", avg(h?.points ?: 0, h?.played ?: 0), avg(w?.points ?: 0, w?.played ?: 0),
            h?.let { it.points.toDouble() / it.played }, w?.let { it.points.toDouble() / it.played }))
        add(Line("G - B - M", h?.let { "${it.won}-${it.drawn}-${it.lost}" } ?: "–", w?.let { "${it.won}-${it.drawn}-${it.lost}" } ?: "–"))
        add(Line("Evinde / deplasmanda puan", avg(h?.venuePoints ?: 0, h?.venueGames ?: 0), avg(w?.venuePoints ?: 0, w?.venueGames ?: 0),
            h?.takeIf { it.venueGames > 0 }?.let { it.venuePoints.toDouble() / it.venueGames },
            w?.takeIf { it.venueGames > 0 }?.let { it.venuePoints.toDouble() / it.venueGames }))
        add(Line("Attığı gol / maç", avg(h?.goalsFor ?: 0, h?.played ?: 0), avg(w?.goalsFor ?: 0, w?.played ?: 0),
            h?.let { it.goalsFor.toDouble() / it.played }, w?.let { it.goalsFor.toDouble() / it.played }))
        add(Line("Yediği gol / maç", avg(h?.goalsAgainst ?: 0, h?.played ?: 0), avg(w?.goalsAgainst ?: 0, w?.played ?: 0),
            h?.let { it.goalsAgainst.toDouble() / it.played }, w?.let { it.goalsAgainst.toDouble() / it.played }, lowerBetter = true))
        add(Line("Gol yemediği maç", share(h?.cleanSheets ?: 0, h?.played ?: 0), share(w?.cleanSheets ?: 0, w?.played ?: 0),
            h?.let { it.cleanSheets.toDouble() / it.played }, w?.let { it.cleanSheets.toDouble() / it.played }))
        // bahis açısından: maçlarının ne kadarı 2,5 üst / karşılıklı golle bitti (iyi-kötü yok)
        add(Line("2,5 Üst biten maç", share(h?.over25 ?: 0, h?.played ?: 0), share(w?.over25 ?: 0, w?.played ?: 0)))
        add(Line("KG Var biten maç", share(h?.btts ?: 0, h?.played ?: 0), share(w?.btts ?: 0, w?.played ?: 0)))
    }
    SectionCard("Karşılaştırma") {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TeamLogo(a.home, 20.dp)
            Spacer(Modifier.width(6.dp))
            TeamNameText(a.home, Modifier.weight(1f), fontWeight = TeamType.emphasis)
            TeamNameText(a.away, Modifier.weight(1f), fontWeight = TeamType.emphasis, textAlign = TextAlign.End)
            Spacer(Modifier.width(6.dp))
            TeamLogo(a.away, 20.dp)
        }
        @Composable
        fun subHead(t: String) = Text(
            t, Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        if (hf.isNotEmpty() || af.isNotEmpty()) {
            subHead("Son maçlar")
            // form rozetleri: en yeni maç solda (iki takımda da)
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { hf.forEach { FormBadge(it.result, 18.dp) } }
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { af.forEach { FormBadge(it.result, 18.dp) } }
            }
        }
        val sections = buildList {
            if (recent.isNotEmpty()) add(null to recent)
            if (h2hLine != null) add("Aralarındaki son ${a.h2h.size} maç" to listOf(h2hLine))
            if (lines.isNotEmpty()) add((if (isNotEmpty()) "Bu sezon" else null) to lines)
        }
        sections.forEach { (title, group) ->
        if (title != null) subHead(title)
        group.forEachIndexed { i, ln ->
            if (i > 0 || title == null && (hf.isNotEmpty() || af.isNotEmpty())) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            val better = if (ln.hn == null || ln.an == null || ln.hn == ln.an) 0
                else if ((ln.hn > ln.an) != ln.lowerBetter) 1 else 2
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ln.hv, Modifier.width(64.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (better == 1) FontWeight.Bold else FontWeight.Normal,
                    color = if (better == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                Text(ln.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    ln.av, Modifier.width(64.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.End,
                    fontWeight = if (better == 2) FontWeight.Bold else FontWeight.Normal,
                    color = if (better == 2) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        }
        Text(
            buildString {
                if (hf.isNotEmpty() || af.isNotEmpty()) append("Son maçlar tüm kulvarlardan (lig, kupa, Avrupa). ")
                if (lines.isNotEmpty()) {
                    append("Bu sezon: lig maçlarıyla")
                    if (a.match?.played == true || a.preMatch) append(", maçtan önceki maçlar")
                    append(". \"Evinde / deplasmanda\": ev sahibinin iç saha, konuk takımın dış saha maçları.")
                }
                if (!sameLeague && h != null && w != null) append(" Takımlar farklı liglerde: ${h.league.title} ve ${w.league.title}.")
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Küçük istatistik kutusu (yan yana dizilir) */
@Composable
private fun Stat(label: String, prob: Double?, modifier: Modifier, text: String? = null) {
    // olasılık kartı, yüzde kadar alttan dolar
    val fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    val fill = animatedShare((prob ?: 0.0).toFloat().coerceIn(0f, 1f), delayMillis = 120)
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(
            Modifier
                .drawBehind {
                    if (prob != null) {
                        val h = size.height * fill
                        drawRect(fillColor, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - h), size = androidx.compose.ui.geometry.Size(size.width, h))
                    }
                }
                .padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                text ?: pct(prob ?: 0.0),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

private val HEADER_DAY = java.time.format.DateTimeFormatter.ofPattern("d MMMM EEEE", TR)
private val SHORT_DAY = java.time.format.DateTimeFormatter.ofPattern("d MMM", TR)

@Composable
private fun Header(a: Analysis, live: LiveScore?, goal: GoalEvent?, penalty: Boolean?, today: java.time.LocalDate, onTeam: (String) -> Unit) {
    val blink = rememberGoalBlink(goal, a.key)
    val p = a.prediction
    val m = a.match
    val played = m?.played == true
    val liveOn = !played && live != null && live.state != "pre" && live.home != null && live.away != null
    val red = Color(0xFFE53935)
    // maç kartı: üstten marka renginin çok açık tonuyla başlayan yumuşak degrade (sayfanın odak noktası)
    val heroTint = Brush.verticalGradient(
        listOf(MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkTheme()) 0.16f else 0.09f), Color.Transparent),
    )
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.background(heroTint).padding(horizontal = 14.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LeagueTag(a.comp)
                Spacer(Modifier.width(8.dp))
                Text(
                    listOfNotNull(
                        a.stageLabel,
                        // saat ortada büyük yazılır; burada okunaklı tarih
                        m?.let { if (it.timeTbd) it.kickoff.format(DAY_MONTH) + " (tarih / saat kesinleşmedi)" else it.kickoff.format(HEADER_DAY).replaceFirstChar { c -> c.titlecase(TR) } },
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            // logolar aynı hizada kalsın (uzun ad iki satıra taşsa da); skor logoların hizasında
            Row(verticalAlignment = Alignment.Top) {
                TeamHead(a.home, a.homeRank, Modifier.weight(1f).clickable { onTeam(a.home) }, penalty == true && live?.state == "in", a.homeElo)
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp)) {
                    when {
                        played -> {
                            Text("${m!!.homeGoals} - ${m.awayGoals}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("MS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        liveOn -> {
                            Text(
                                "${live!!.home} - ${live.away}",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (live.state == "in") red else Color.Unspecified,
                                modifier = Modifier.alpha(blink),
                            )
                            Text(
                                if (live.state == "in") "Canlı ${live.clock}" else "MS",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (live.state == "in") red else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        m != null && !m.timeTbd -> {
                            // başlamamış maç: ortada başlama saati, altında hangi gün
                            Text(m.kickoff.format(HOUR_MIN), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            val d = m.kickoff.toLocalDate()
                            Text(
                                when (d) {
                                    today -> "Bugün"
                                    today.plusDays(1) -> "Yarın"
                                    today.minusDays(1) -> "Dün"
                                    else -> d.format(SHORT_DAY)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        else -> {
                            Text("v", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                TeamHead(a.away, a.awayRank, Modifier.weight(1f).clickable { onTeam(a.away) }, penalty == false && live?.state == "in", a.awayElo)
            }
            val notes = listOfNotNull(a.cupNote)
            if (notes.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    notes.joinToString("\n"),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TeamHead(team: String, rank: Int?, modifier: Modifier, penalty: Boolean = false, rating: Double? = null) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TeamLogo(team, 44.dp)
        Spacer(Modifier.height(4.dp))
        TeamNameText(team, Modifier.fillMaxWidth(), style = TeamType.title, textAlign = TextAlign.Center, maxLines = 2, preferFull = true)
        if (penalty) PenaltyBadge()
        // sıra ve reyting alt alta, biraz küçük
        val small = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 13.sp)
        rank?.let { Text("$it. sırada", style = small, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
        rating?.let { Text("Reyting ${it.roundToInt()}", style = small, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun Outcome(label: String, team: String, prob: Double, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(pct(prob), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(team, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (ODDS_VISIBLE && prob > 0.001) {
            Text(
                "adil oran ${dec(1 / prob)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProbLine(label: String, prob: Double) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, Modifier.weight(1.3f), style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(
            progress = { prob.toFloat() },
            modifier = Modifier.weight(1f).height(6.dp),
        )
        Text(
            pct(prob),
            Modifier.width(48.dp),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.End,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun TeamForm(name: String, form: List<FormItem>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        FormRow(form.map { it.result })
    }
    Spacer(Modifier.height(6.dp))
    if (form.isEmpty()) {
        Text("Son bir yılda kayıtlı maç yok.", style = MaterialTheme.typography.bodySmall)
    }
    form.forEach { ResultLine(it.match, it.result) }
}

/** Form / aralarındaki maç satırına dokununca o maç açılır (analiz ya da maç bilgisi) */
val LocalOpenMatch = androidx.compose.runtime.staticCompositionLocalOf<((Match) -> Unit)?> { null }

@Composable
private fun ResultLine(m: Match, result: Char? = null) {
    val open = LocalOpenMatch.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(if (open != null) Modifier.clickable { open(m) } else Modifier)
            .padding(vertical = 2.dp),
    ) {
        Text(
            m.kickoff.format(DAY_MONTH),
            Modifier.width(64.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TeamNameText(m.home, Modifier.weight(1f), style = TeamType.compact, textAlign = TextAlign.End)
        Text(
            " ${m.homeGoals} - ${m.awayGoals} ",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = result?.let { resultColor(it) } ?: Color.Unspecified,
        )
        TeamNameText(m.away, Modifier.weight(1f), style = TeamType.compact)
        Text(
            m.comp.short,
            Modifier.width(32.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun CompareRow(label: String, home: String, away: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(label, Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium)
        Text(home, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
        Text(away, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}




/** Skor tabelasıyla birlikte çalışan olay tablosu: goller ve kartlar, dakikalarıyla, iki taraflı. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EventsCard(
    home: String, away: String, m: Match?, info: LiveScore?, live: LiveScore?, loading: Boolean = false,
    /** golcü + dakika -> asist yapan oyuncu ([com.mactahmin.app.core.assistKey]) */
    assists: Map<String, String> = emptyMap(),
) {
    val isLive = live?.state == "in"
    SectionCard(if (isLive) "Maç olayları · canlı ${live!!.clock}" else "Maç olayları") {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TeamNameText(home, Modifier.weight(1f), fontWeight = TeamType.emphasis, textAlign = TextAlign.End)
            Text("dk", Modifier.width(64.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TeamNameText(away, Modifier.weight(1f), fontWeight = TeamType.emphasis)
        }
        HorizontalDivider()
        val events = info?.events.orEmpty()
        if (info == null) {
            Text(
                if (m?.played == true && !loading) "Gol ve kart bilgisi alınamadı (internet bağlantısını kontrol et)." else "Bilgi bekleniyor…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        } else if (events.isEmpty()) {
            Text(
                if (isLive) "Henüz gol ya da kart yok." else "Maçta gol ya da kart yok.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        } else {
            // ilk yarı / ikinci yarı ayrımı ve devre arası skoru
            val firstHalf = events.filter { it.seconds <= 2700 }
            val secondHalf = events.filter { it.seconds > 2700 }
            fun goals(list: List<MatchEvent>, home: Boolean) = list.count { it.home == home && it.kind in setOf(EventKind.GOAL, EventKind.PENALTY, EventKind.OWN_GOAL) }
            firstHalf.forEach { EventRow(it, assists) }
            val halfDone = secondHalf.isNotEmpty() || m?.played == true || info.state == "post" || info.clock == "İY"
            if (halfDone) {
                PeriodRow("İlk yarı  ${goals(firstHalf, true)} - ${goals(firstHalf, false)}")
            }
            secondHalf.forEach { EventRow(it, assists) }
        }
        val hs = if (m?.played == true) m.homeGoals else info?.home
        val aws = if (m?.played == true) m.awayGoals else info?.away
        if (hs != null && aws != null) {
            if (m?.played == true || info?.state == "post") PeriodRow("Maç sonu  $hs - $aws")
        }
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("⚽ gol", style = MaterialTheme.typography.labelSmall)
            Text("(P) penaltı", style = MaterialTheme.typography.labelSmall)
            Text("(K.K.) kendi kalesine", style = MaterialTheme.typography.labelSmall)
            Row(verticalAlignment = Alignment.CenterVertically) { CardIcon(ResultColors.value); Text(" sarı kart", style = MaterialTheme.typography.labelSmall) }
            Row(verticalAlignment = Alignment.CenterVertically) { CardIcon(ResultColors.loss); Text(" kırmızı kart", style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@Composable
private fun CardIcon(color: Color) {
    Box(Modifier.width(9.dp).height(13.dp).background(color, RoundedCornerShape(2.dp)))
}

@Composable
private fun EventLabel(e: MatchEvent, end: Boolean, assists: Map<String, String>) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (end) Arrangement.End else Arrangement.Start) {
        val icon: @Composable () -> Unit = {
            when (e.kind) {
                EventKind.YELLOW -> CardIcon(ResultColors.value)
                EventKind.RED -> CardIcon(ResultColors.loss)
                else -> Text("⚽", style = MaterialTheme.typography.bodySmall)
            }
        }
        val suffix = when (e.kind) {
            EventKind.PENALTY -> " (P)"
            EventKind.OWN_GOAL -> " (K.K.)"
            else -> ""
        }
        // golden sonra asist yapan oyuncu parantez içinde (asist yoksa hiçbir şey yazılmaz)
        val assist = if (e.kind == EventKind.GOAL && e.player != null) assists[com.mactahmin.app.core.assistKey(e.minute, e.player)] else null
        val name = (e.player ?: "–") + suffix + (assist?.let { " ($it)" } ?: "")
        val goal = e.kind == EventKind.GOAL || e.kind == EventKind.PENALTY || e.kind == EventKind.OWN_GOAL
        if (!end) { icon(); Spacer(Modifier.width(6.dp)) }
        Text(
            name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (goal) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (end) TextAlign.End else TextAlign.Start,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (end) { Spacer(Modifier.width(6.dp)); icon() }
    }
}

@Composable
private fun EventRow(e: MatchEvent, assists: Map<String, String> = emptyMap()) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { if (e.home) EventLabel(e, end = true, assists) }
        Text(
            e.minute,
            Modifier.width(64.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { if (!e.home) EventLabel(e, end = false, assists) }
    }
}

@Composable
private fun PeriodRow(text: String, live: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = if (live) Color(0xFFE53935) else Color.Unspecified,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    }
}


/** Maç özetini (kadro + istatistik) yükler; canlı maçta 30 saniyede bir, oynanmamışta 5 dakikada bir yeniler. */
@Composable
private fun SummaryPoller(
    m: Match,
    state: String?,
    load: suspend (Match) -> com.mactahmin.app.core.MatchSummary?,
    onResult: (com.mactahmin.app.core.MatchSummary?) -> Unit,
) {
    LaunchedEffect(m.key, state) {
        while (true) {
            onResult(load(m))
            if (m.played || state == "post") break
            kotlinx.coroutines.delay(if (state == "in") 30_000 else 5 * 60_000)
        }
    }
}

/** Öneriler sayfasının başındaki sade tahmin özeti: 1/X/2 ve 1,5 / 2,5 / 3,5 Üst, KG Var olasılıkları */
/** Kupada lig verisi olmayan (alt lig) takımın maçı */
internal const val LIMITED_TEXT = "Bu maç için tahmin yapılmadı: takımlardan en az biri verisi olmayan bir alt ligde oynuyor. " +
    "Skor, maç olayları ve turnuva ağacı yine gösterilir."

@Composable
private fun PredictionSummary(a: Analysis, mode: RecMode) {
    if (a.limited) {
        InfoCard(LIMITED_TEXT)
        return
    }
    val p = a.prediction
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            // bölüm kartlarıyla aynı başlık
            Text(
                if (mode == RecMode.UPCOMING) "Maç tahmini" else "Maç öncesi tahmin",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            a.lineupXi?.let { (h, w) ->
                // kadro gücü: 100 = takımın alışılmış ilk 11'i
                fun pct(x: Double) = (x * 100).roundToInt().coerceIn(0, 120)
                Text(
                    "İlk 11'lere göre güncellendi · kadro gücü ${pct(h)} / ${pct(w)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            // sayılar tahmin listesiyle aynı simülasyondan (yoksa doğrudan model)
            val o = a.sim.outcomes
            LabeledProbBar(o?.home ?: p.home, o?.draw ?: p.draw, o?.away ?: p.away)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // olası skor ve beklenen gol yerine diğer durumların olasılıkları
                Stat("1,5 Üst", o?.over15 ?: p.over(1.5), Modifier.weight(1f))
                Stat("2,5 Üst", o?.over25 ?: p.over(2.5), Modifier.weight(1f))
                Stat("3,5 Üst", o?.over35 ?: p.over(3.5), Modifier.weight(1f))
                Stat("KG Var", o?.btts ?: p.btts, Modifier.weight(1f))
            }
        }
    }
}

/**
 * 1 / X / 2 olasılık çubuğu: kalın, her yüzde kendi renkli parçasının tam ortasında.
 * Çok küçük bir olasılıkta da yazı sığsın diye her parça en az %16 genişlikte çizilir.
 */
@Composable
private fun LabeledProbBar(home: Double, draw: Double, away: Double) {
    val cs = MaterialTheme.colorScheme
    val shown = pcts100(home, draw, away)
    val parts = listOf(
        Triple("1", home, cs.primary to cs.onPrimary),
        Triple("X", draw, cs.outlineVariant to cs.onSurface),
        Triple("2", away, cs.tertiary to cs.onTertiary),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(50)),
    ) {
        parts.forEachIndexed { idx, (label, v, colors) ->
            // çubuk açılışta eşit bölümlerden gerçek oranlara akar
            val w = animatedShare(v.toFloat().coerceAtLeast(0.16f), start = 1f / 3)
            Box(
                Modifier
                    .weight(w.coerceAtLeast(0.01f))
                    .fillMaxHeight()
                    .background(colors.first),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$label  %${shown[idx]}",
                    color = colors.second,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** Ayrıntılı maç istatistikleri: ESPN özeti varsa o, yoksa skor tablosu / veri deposu */
@Composable
private fun StatsCard(home: String, away: String, m: Match?, info: LiveScore?, summary: com.mactahmin.app.core.MatchSummary?, loading: Boolean) {
    val rows = summary?.stats?.takeIf { it.isNotEmpty() } ?: fallbackStats(m, info)
    if (rows.isEmpty()) {
        if (loading) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator() }
        else InfoCard("Bu maç için istatistik bulunamadı.")
        return
    }
    SectionCard("Maç istatistikleri") {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            TeamNameText(home, Modifier.weight(1f), fontWeight = TeamType.emphasis)
            TeamNameText(away, Modifier.weight(1f), fontWeight = TeamType.emphasis, textAlign = TextAlign.End)
        }
        rows.forEach { (label, h, aw) ->
            val hv = h.replace(',', '.').toDoubleOrNull() ?: 0.0
            val av = aw.replace(',', '.').toDoubleOrNull() ?: 0.0
            val total = (hv + av).takeIf { it > 0 } ?: 1.0
            Column(Modifier.padding(vertical = 4.dp)) {
                Row {
                    Text(h, Modifier.width(48.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = if (hv > av) FontWeight.Bold else FontWeight.Normal)
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(aw, Modifier.width(48.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, fontWeight = if (av > hv) FontWeight.Bold else FontWeight.Normal)
                }
                ProbBar((hv / total), 0.0, (av / total), height = 5.dp)
            }
        }
        if (summary?.stats.isNullOrEmpty()) {
            Text(
                "Ayrıntılı istatistik (ofsayt, kurtarış, pas vb.) bu maç için bulunamadı; eldeki temel istatistikler gösteriliyor.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** ESPN özeti yoksa: canlı skor tablosu istatistikleri ya da veri deposu (şut, korner, kartlar) */
private fun fallbackStats(m: Match?, info: LiveScore?): List<Triple<String, String, String>> {
    val rows = ArrayList<Triple<String, String, String>>()
    if (info != null && info.stats.isNotEmpty()) rows += info.stats
    else m?.stats?.let { s ->
        fun add(label: String, h: Int?, aw: Int?) { if (h != null && aw != null) rows += Triple(label, "$h", "$aw") }
        add("Toplam şut", s.homeShots, s.awayShots)
        add("İsabetli şut", s.homeOnTarget, s.awayOnTarget)
        add("Korner", s.homeCorners, s.awayCorners)
        add("Sarı kart", s.homeYellow, s.awayYellow)
        add("Kırmızı kart", s.homeRed, s.awayRed)
    }
    return rows
}

@Composable
fun StatsCardPublic(home: String, away: String, m: Match?, info: LiveScore?, summary: com.mactahmin.app.core.MatchSummary?, loading: Boolean) =
    StatsCard(home, away, m, info, summary, loading)
