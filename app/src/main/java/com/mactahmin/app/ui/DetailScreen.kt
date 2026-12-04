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
import androidx.compose.foundation.layout.heightIn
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
import com.mactahmin.app.data.matchRatings
import com.mactahmin.app.data.seasonRatings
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
    val currentSeason = m0 != null && m0.season == engine.currentSeason
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    // maç ek bilgileri (veri deposundan): sakat / cezalı oyuncular, muhtemel 11, stadyum, hakem
    val extra by produceState<com.mactahmin.app.data.MatchExtra?>(null, a.key) {
        val m = m0 ?: return@produceState
        if (!currentSeason) return@produceState
        val h = engine.data.teamInfo[a.home]?.let { it.apiId ?: it.id?.toIntOrNull() } ?: return@produceState
        val aw = engine.data.teamInfo[a.away]?.let { it.apiId ?: it.id?.toIntOrNull() } ?: return@produceState
        value = runCatching { com.mactahmin.app.data.MatchData.extra(appCtx, engine.currentSeason, m.date, h, aw) }.getOrNull()
    }
    // canlı maçta sahadaki kadronun gücü: (ilk 11, şu an sahada olanlar) — oyuncu değişikliklerinin etkisi canlı tahmine
    // eklenir. Kadrolar maç özetinden 5 dakikada bir okunur.
    val squadXi by produceState<Pair<Pair<Double, Double>, Pair<Double, Double>>?>(null, a.key, live?.state == "in") {
        val m = m0 ?: return@produceState
        if (live?.state != "in" || !currentSeason || a.limited) return@produceState
        val home = engine.data.teamInfo[a.home]?.id ?: return@produceState
        val away = engine.data.teamInfo[a.away]?.id ?: return@produceState
        val sh = runCatching { com.mactahmin.app.data.Players.squad(appCtx, engine.currentSeason, home) }.getOrNull() ?: return@produceState
        val sa = runCatching { com.mactahmin.app.data.Players.squad(appCtx, engine.currentSeason, away) }.getOrNull() ?: return@produceState
        val (rh, ra) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { sh.recentMinutes(m.date) to sa.recentMinutes(m.date) }
        fun ids(t: com.mactahmin.app.core.TeamLineup, now: Boolean) = t.players
            .filter { if (now) (it.starter && !it.subbedOut) || it.subbedIn else it.starter }
            .map { it.id }.filter { it.isNotBlank() }
        while (true) {
            val lu = runCatching { loadSummary(m) }.getOrNull()?.lineups
            if (lu != null) {
                val start = com.mactahmin.app.core.LineupEffect.xi(ids(lu.home, false), rh) to com.mactahmin.app.core.LineupEffect.xi(ids(lu.away, false), ra)
                val now = com.mactahmin.app.core.LineupEffect.xi(ids(lu.home, true), rh) to com.mactahmin.app.core.LineupEffect.xi(ids(lu.away, true), ra)
                val s1 = start.first; val s2 = start.second; val n1 = now.first; val n2 = now.second
                if (s1 != null && s2 != null && n1 != null && n2 != null) value = (s1 to s2) to (n1 to n2)
            }
            kotlinx.coroutines.delay(5 * 60_000L)
        }
    }
    // canlı tahmin: liste yoklamasının hesabı yoksa (ör. ilk yoklama) ya da sahadaki kadro biliniyorsa burada,
    // ana iş parçacığını bekletmeden simüle edilir
    val liveSimLocal by produceState<SimResult?>(null, a.key, live, liveSim, squadXi) {
        val l = live
        val xi = squadXi
        value = if (l != null && l.state == "in" && (liveSim == null || xi != null))
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                LiveSim.run(a, l, onField = xi?.second, starting = xi?.first)
            }
        else null
    }
    // maç özeti (kadrolar + ayrıntılı istatistikler): ilgili sekme açılınca yüklenir, canlı maçta yenilenir
    var summaryLoaded by remember(a.key) { mutableStateOf(false) }
    var summary by remember(a.key) { mutableStateOf<com.mactahmin.app.core.MatchSummary?>(null) }
    // İlk 11'ler açıklanınca (genelde maçtan ~1 saat önce) tahmin kadrolara göre güncellenir
    val lineupAnalysis by produceState<Analysis?>(null, a, started) { // veri yenilenip analiz yeniden kurulunca kadro ayarı da yenilenir
        val m = m0 ?: return@produceState
        // merkezi tahmin kaydı varsa ilk 11 ayarını veri güncellemesi yapar (maç öncesi motoru, 15 dakikada bir)
        if (started || a.limited || a.fromRecord || m.played || !currentSeason) return@produceState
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
                        // veri kaynağı gecikince sonuç canlı skordan alınır: "Doğrulandı: … henüz girmemiş" çelişkili okunuyordu
                        if (it.startsWith("Sonuç veri kaynağına henüz girmemiş")) "Sonuç canlı skordan alındı (ana veri kaynağına henüz girmedi)."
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
                                val ended = m0?.played == true || info?.state == "post"
                                val announced = summary?.lineups?.announced == true
                                // kadrolar açıklanmadıysa muhtemel 11 (sakat / cezalı oyuncular çıkarılmış son diziliş)
                                val expected = extra?.expected?.takeIf { summaryLoaded && !announced && !ended && info?.state != "in" }
                                val shown = if (expected != null) expected else summary?.lineups
                                // puanlar: canlı / bitmiş maçta bu maçın puanı (sunucudan; yoksa veri güncellemesine girmiş
                                // bitmiş maçın kaydından), maç öncesinde oyuncunun bu sezonki ortalaması. Ek API isteği yok.
                                val liveRatings = summary?.ratings.orEmpty()
                                val hasPlayers = shown?.announced == true
                                val squadRatings by produceState<Pair<Map<String, Double>, Boolean>?>(null, a.key, hasPlayers, ended) {
                                    val m = m0 ?: return@produceState
                                    if (!hasPlayers || !currentSeason) return@produceState
                                    val ids = listOfNotNull(engine.data.teamInfo[a.home]?.id, engine.data.teamInfo[a.away]?.id)
                                    val squads = ids.mapNotNull { id -> runCatching { com.mactahmin.app.data.Players.squad(appCtx, engine.currentSeason, id) }.getOrNull() }
                                    if (squads.isEmpty()) return@produceState
                                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                        val played = if (ended) squads.fold(HashMap<String, Double>()) { acc, sq -> acc.apply { putAll(sq.matchRatings(m.date)) } } else emptyMap()
                                        if (played.isNotEmpty()) played to true
                                        else squads.fold(HashMap<String, Double>()) { acc, sq -> acc.apply { putAll(sq.seasonRatings(m.date)) } } to false
                                    }
                                }
                                val ratings = if (liveRatings.isNotEmpty() && expected == null) liveRatings to true
                                    // canlı maçta puan henüz gelmediyse sezon ortalaması gösterilir; bitmiş maçta ortalama gösterilmez
                                    else squadRatings?.takeIf { it.second || !ended }
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    LineupsSection(
                                        a.home, a.away, !summaryLoaded, shown, if (expected != null) emptyList() else info?.events.orEmpty(),
                                        ratings = ratings?.first.orEmpty(), matchRatings = ratings?.second == true,
                                        pstats = if (expected != null) emptyMap() else summary?.pstats.orEmpty(),
                                        expected = expected != null,
                                        expectedFrom = extra?.let { x -> x.expectedFrom[x.homeApi] to x.expectedFrom[x.awayApi] },
                                    )
                                    extra?.let { x ->
                                        AbsencesCard(
                                            a.home, a.away, x.homeApi.toString(), x.awayApi.toString(),
                                            x.absences[x.homeApi].orEmpty(), x.absences[x.awayApi].orEmpty(), played = ended,
                                        )
                                    }
                                    MatchInfoCard(
                                        summary?.venue ?: extra?.venue, summary?.city ?: extra?.city, summary?.referee ?: extra?.referee,
                                        a.home, a.away, shown?.home?.coach ?: extra?.expected?.home?.coach, shown?.away?.coach ?: extra?.expected?.away?.coach,
                                    )
                                }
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
                            RecMode.LIVE -> (liveSimLocal ?: liveSim)?.recs.orEmpty()
                            // veride henüz olmayan korner / kart sonuçları canlı verinin maç sonu istatistiklerinden değerlendirilir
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
                                (if (mode == RecMode.LIVE && !a.limited) recsNote(mode) + "\n" else "") +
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

/** Küçük istatistik kutusu (yan yana dizilir) */
@Composable
private fun Stat(label: String, prob: Double?, modifier: Modifier, text: String? = null) {
    // olasılık kartı, yüzde kadar alttan dolar
    val fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    val fill = animatedShare((prob ?: 0.0).toFloat().coerceIn(0f, 1f), delayMillis = 120)
    // zemin hafif tonlu: kutunun sınırı kart zemininden ayrılsın, dolgu kutunun içinde bir seviye gibi okunsun
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkTheme()) 0.10f else 0.06f),
        modifier = modifier,
    ) {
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
                TeamHead(a.home, a.homeRank, Modifier.weight(1f).clickable { onTeam(a.home) }, penalty == true && live?.state == "in", a.homeElo, a.homeForm.map { it.result })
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
                TeamHead(a.away, a.awayRank, Modifier.weight(1f).clickable { onTeam(a.away) }, penalty == false && live?.state == "in", a.awayElo, a.awayForm.map { it.result })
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
private fun TeamHead(
    team: String, rank: Int?, modifier: Modifier, penalty: Boolean = false, rating: Double? = null,
    /** son 5 maç (G / B / M), en yenisi solda */
    form: List<Char> = emptyList(),
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TeamLogo(team, 44.dp)
        Spacer(Modifier.height(4.dp))
        // ad alanı her iki takımda iki satır yüksekliğinde: tek satırlık adda da form rozetleri karşı takımla aynı hizada
        val nameHeight = with(androidx.compose.ui.platform.LocalDensity.current) { (TeamType.title.lineHeight * 2).toDp() }
        Box(Modifier.fillMaxWidth().heightIn(min = nameHeight), contentAlignment = Alignment.Center) {
            TeamNameText(team, Modifier.fillMaxWidth(), style = TeamType.title, textAlign = TextAlign.Center, maxLines = 2, preferFull = true)
        }
        if (form.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { form.take(5).forEach { FormBadge(it, 16.dp) } }
            Spacer(Modifier.height(2.dp))
        }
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





/** Skor tabelasıyla birlikte çalışan olay tablosu: goller, kartlar ve oyuncu değişiklikleri, dakikalarıyla, iki taraflı. */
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
        // goller / kartlar ve oyuncu değişiklikleri maç saatine göre tek listede (aynı dakikada önce gol ve kart)
        val events = (info?.events.orEmpty() + info?.subs.orEmpty()).sortedBy { it.seconds }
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
            MatchTimeline(home, away, events, if (isLive) live?.clock?.let { com.mactahmin.app.core.eventSeconds(it) }?.takeIf { it > 0 } else null)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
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
            if (info?.subs?.isNotEmpty() == true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("↑", style = MaterialTheme.typography.labelSmall, color = ResultColors.win, fontWeight = FontWeight.Bold)
                    Text("↓", style = MaterialTheme.typography.labelSmall, color = ResultColors.loss, fontWeight = FontWeight.Bold)
                    Text(" oyuncu değişikliği (giren / çıkan)", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun CardIcon(color: Color) {
    Box(Modifier.width(9.dp).height(13.dp).background(color, RoundedCornerShape(2.dp)))
}

@Composable
private fun EventLabel(e: MatchEvent, end: Boolean, assists: Map<String, String>) {
    if (e.kind == EventKind.SUB) {
        // giren oyuncu üstte, çıkan altta (soluk)
        Column(horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
            e.assist?.let { SubLine("↑", it, ResultColors.win, MaterialTheme.colorScheme.onSurface, end) }
            e.player?.let { SubLine("↓", it, ResultColors.loss, MaterialTheme.colorScheme.onSurfaceVariant, end) }
        }
        return
    }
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
        val assist = if (e.kind == EventKind.GOAL && e.player != null) assists[com.mactahmin.app.core.assistKey(e.minute, e.player)] ?: e.assist else null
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
private fun SubLine(arrow: String, name: String, arrowColor: Color, color: Color, end: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!end) Text("$arrow ", style = MaterialTheme.typography.bodySmall, color = arrowColor, fontWeight = FontWeight.Bold)
        Text(name, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (end) Text(" $arrow", style = MaterialTheme.typography.bodySmall, color = arrowColor, fontWeight = FontWeight.Bold)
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


/** Maçın başlamasına 80 dakikadan az kaldı (ilk 11 açıklanmak üzere ya da açıklandı) */
internal fun lineupSoon(m: Match): Boolean {
    if (m.played) return false
    val now = java.time.LocalDateTime.now(java.time.ZoneId.of("Europe/Istanbul"))
    return now.isAfter(m.kickoff.minusMinutes(80)) && now.isBefore(m.kickoff.plusMinutes(5))
}

/** Maç özetini (kadro + istatistik) yükler; canlı maçta 30 saniyede bir, ilk 11 beklenirken 2, oynanmamışta 5 dakikada bir yeniler. */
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
            kotlinx.coroutines.delay(if (state == "in") 30_000 else if (lineupSoon(m)) 2 * 60_000 else 5 * 60_000)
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

/** Ayrıntılı maç istatistikleri: maç özeti varsa o, yoksa skor tablosu / veri deposu */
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

/** Maç özeti yoksa: canlı skor tablosu istatistikleri ya da veri deposu (şut, korner, kartlar) */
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
