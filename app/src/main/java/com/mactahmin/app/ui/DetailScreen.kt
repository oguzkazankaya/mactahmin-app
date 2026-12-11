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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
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
/** maç başlayınca ilk sekme: olaylar, maç sonu, maçın oyuncusu, en altta maç bilgisi */
private const val EVENTS_TAB = "Maç olayları"

private const val FORUM_TAB = "Forum"

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DetailScreen(
    engine: Engine,
    a: Analysis,
    liveAll: Map<String, LiveScore> = emptyMap(),
    loadEvents: suspend (Match) -> LiveScore? = { null },
    loadSummary: suspend (Match) -> com.mactahmin.app.core.MatchSummary? = { null },
    /** bitmiş maçın o maçtaki teknik direktörleri (veri deposundaki teknik direktör dosyasından) */
    loadCoaches: suspend (Match) -> Pair<String?, String?>? = { null },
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
    // forumda oyuncu tahmini (forum_v55 / v59.sql): maçın oyuncu pazarlarındaki oyuncular, adları kadrolardan;
    // site aynı listeyi bültenin "pp" alanından okur (tools/bulletin/Export.kt pickPlayers)
    val pickPlayers by produceState(emptyList<com.mactahmin.app.data.ForumPick.PickPlayer>(), a.key) {
        val m = m0 ?: return@produceState
        if (m.played || !currentSeason) return@produceState
        // oyuncu pazarları: gol atar ("G<kimlik>" oranları, en olasıdan) ve açık seçeneklerdeki ("K<kimlik>", "PF.<kimlik>",
        // "PS2.<kimlik>" …) oyuncular, her biri yalnızca oranı açık pazarlarıyla
        val markets = com.mactahmin.app.data.ForumPick.playerMarkets(m.picks, com.mactahmin.app.data.ForumPick.marketPlayers(m.odds?.book))
        val ids = markets.keys.toList()
        if (ids.isEmpty()) return@produceState
        val home = engine.data.teamInfo[a.home]?.id ?: return@produceState
        val away = engine.data.teamInfo[a.away]?.id ?: return@produceState
        val sh = runCatching { com.mactahmin.app.data.Players.squad(appCtx, engine.currentSeason, home) }.getOrNull()
        val sa = runCatching { com.mactahmin.app.data.Players.squad(appCtx, engine.currentSeason, away) }.getOrNull()
        value = ids.mapNotNull { id ->
            val hp = sh?.player(id)?.takeIf { !it.left }
            val ap = if (hp == null) sa?.player(id)?.takeIf { !it.left } else null
            val p = hp ?: ap ?: return@mapNotNull null
            com.mactahmin.app.data.ForumPick.cleanName(p.short ?: p.name)?.let {
                com.mactahmin.app.data.ForumPick.PickPlayer(id, it, hp != null, markets[id].orEmpty())
            }
        }
    }
    // canlı maçta sahadaki kadronun gücü: (ilk 11, şu an sahada olanlar) — oyuncu değişikliklerinin etkisi canlı tahmine
    // eklenir. Kadrolar maç özetinden 5 dakikada bir okunur.
    val squadXi by produceState<Pair<Pair<Double, Double>, Pair<Double, Double>>?>(null, a.key, live?.state == "in") {
        val m = m0 ?: return@produceState
        if (!LiveSim.ENABLED || live?.state != "in" || !currentSeason || a.limited) return@produceState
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
        value = if (LiveSim.ENABLED && l != null && l.state == "in" && (liveSim == null || xi != null))
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                LiveSim.run(a, l, onField = xi?.second, starting = xi?.first)
            }
        else null
    }
    // maç özeti (kadrolar + ayrıntılı istatistikler): ilgili sekme açılınca yüklenir, canlı maçta yenilenir
    var summaryLoaded by remember(a.key) { mutableStateOf(false) }
    var summary by remember(a.key) { mutableStateOf<com.mactahmin.app.core.MatchSummary?>(null) }
    // skor kartındaki teknik direktörler: yalnızca bu maçınkiler. Açıklanmış kadrodan (canlı / bitmiş / ilk 11'i
    // açıklanmış maç), yoksa bitmiş maçta teknik direktör dosyasından, başlamamış maçta muhtemel 11'in kaydından.
    LaunchedEffect(a.key, live?.state) {
        val m = m0 ?: return@LaunchedEffect
        if (summary == null && (started || lineupSoon(m))) {
            // yalnızca başarılı yüklemede "yüklendi" sayılır; yoksa sekme yükleniyor durumunda kalır ve yeniden dener
            loadSummary(m)?.let { summary = it; summaryLoaded = true }
        }
    }
    val fileCoaches by produceState<Pair<String?, String?>?>(null, a.key) {
        m0?.takeIf { it.played }?.let { value = loadCoaches(it) }
    }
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
            // maç olayları hep ilk sekme (maç bilgisi burada; başlamamış maçta yalnızca maç bilgisi)
            add(EVENTS_TAB)
            if (started) add("İstatistikler")
            add(RECS_TAB)
            if (currentSeason) add("Kadrolar")
            // yerel kupada ve milli maçlarda canlı puan durumu yok (eleme turları / resmi grup tablosu puan durumları sayfasında)
            add("Karşılaştırma")
            if (!a.comp.localCup && !a.comp.national) add("Canlı puan durumu")
            add(FORUM_TAB)
        }
    }
    // seçili sekme adıyla tutulur: maç başlayınca öne sekme eklendiğinde kullanıcı bulunduğu sekmede kalır
    // açılış: ilk sekme (başlamış maçta maç olayları, başlamamışta Tahminler; "Yerinde gör" ile gelindiyse forum)
    var selectedTab by rememberSaveable(a.key) { mutableStateOf<String?>(if (focusComment != null) FORUM_TAB else null) }
    // "Yerinde gör" ile gelindiyse sayfa doğrudan Forum sekmesinde açılır
    val pager = rememberPagerState(
        initialPage = (selectedTab ?: if (started) null else RECS_TAB)?.let { tabs.indexOf(it) }?.coerceAtLeast(0) ?: 0,
        pageCount = { tabs.size },
    )
    val scope = rememberCoroutineScope()
    val tabsNow by rememberUpdatedState(tabs)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { i -> tabsNow.getOrNull(i)?.let { selectedTab = it } }
    }
    LaunchedEffect(tabs) {
        val i = selectedTab?.let { tabs.indexOf(it) } ?: -1
        if (i >= 0 && i != pager.currentPage) pager.scrollToPage(i)
    }
    // maç başlığı sayfa aşağı kaydırılınca küçülüp ince skor şeridine dönüşür: içerik (kadro sahası vb.) ekranın
    // tamamını kullanır. Yukarı dönülünce yeniden açılır.
    // küçülme durumu saklanır: geri dönünce (kenardan kaydırma dahil) liste kaldığı yerdeyken başlık da öyle kalsın
    val collapse = rememberSaveable(a.key, saver = androidx.compose.runtime.saveable.Saver<HeaderCollapse, Float>(
        save = { it.offset }, restore = { HeaderCollapse().apply { offset = it } },
    )) { HeaderCollapse() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    var tabsH by remember { mutableStateOf(0) }
    // Kadrolar sekmesinde seçili takım (0 ev sahibi, 1 deplasman); seçici kaydırırken listenin üstünde sabit kalır
    var lineupTeam by rememberSaveable(a.key) { mutableStateOf(0) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    // başlık küçükken sayfanın görünen yüksekliği (saha bu ölçüye sığdırılır)
    val viewport = if (collapse.min > 0 && tabsH > 0) with(density) { (constraints.maxHeight - tabsH - collapse.min).toDp() }
        else androidx.compose.ui.unit.Dp.Unspecified
    Column(Modifier.fillMaxSize().nestedScroll(collapse.conn).markOnScreen(a.key)) {
        androidx.compose.ui.layout.Layout(
            content = {
                Box(
                    Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
                        .graphicsLayer { alpha = 1f - collapse.fraction },
                ) {
                    val lu = summary?.lineups?.takeIf { it.announced }
                    val upcoming = m0?.played != true && !started
                    Header(
                        a, live, goal, penalty, engine.today, onTeam,
                        lu?.home?.coach ?: fileCoaches?.first ?: extra?.expected?.home?.coach?.takeIf { upcoming },
                        lu?.away?.coach ?: fileCoaches?.second ?: extra?.expected?.away?.coach?.takeIf { upcoming },
                    )
                }
                Box(Modifier.graphicsLayer { alpha = collapse.fraction }) { CompactHeader(a, live, engine.today, goal) }
            },
            modifier = Modifier.fillMaxWidth().clipToBounds(),
        ) { ms, c ->
            val loose = c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)
            val full = ms[0].measure(loose)
            val compact = ms[1].measure(loose)
            if (collapse.full != full.height) collapse.full = full.height
            if (collapse.min != compact.height) collapse.min = compact.height
            val o = (-collapse.offset).roundToInt().coerceIn(0, (full.height - compact.height).coerceAtLeast(0))
            layout(c.maxWidth, full.height - o) {
                full.place(0, -o)
                if (o > 0) compact.place(0, 0)
            }
        }
        Box(Modifier.onSizeChanged { tabsH = it.height }) {
            // canlı maçta Tahminler sekmesinde canlı işareti (sekmedeki başlık yerine)
            val liveTabs = if (live?.state == "in" && a.match?.played != true) setOf(tabs.indexOf("Tahminler")).filter { it >= 0 }.toSet() else emptySet()
            PillTabRow(pager.currentPage, tabs, { i -> scope.launch { pager.animateScrollToPage(i) } }, live = liveTabs)
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalViewportHeight provides viewport) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.Top) { page ->
            // her maçın kendi forumu: yorum listesi ve altta yazma kutusu
            if (tabs[page] == FORUM_TAB) {
                // forum öğreticisi yalnızca Forum sekmesi ekranda yerleşmişken (yan sayfa olarak çizilirken değil)
                ForumPane(a, onLogin, focusComment, onScreen = pager.settledPage == page, live = live, pickPlayers = pickPlayers)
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
                    if (a.preMatch && tabs[page] == RECS_TAB) "Tahminler yalnızca maç öncesi verilerle hesaplandı." else null,
                )
                when (tabs[page]) {
                    EVENTS_TAB -> {
                        if (started) item(key = "events") {
                            // asistler maç özetinden (skor tabelası verisinde yok)
                            SummaryPoller(m0!!, live?.state, loadSummary) { summary = it; summaryLoaded = true }
                            // oyuncu verisi yalnızca güncel sezonda var: eski sezon maçında oyuncu sayfası açılmaz
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalOpenPlayer provides if (currentSeason && !a.comp.national) LocalOpenPlayer.current else null,
                            ) {
                                EventsCard(
                                    a.home, a.away, a.match, info, live, loading = pastLoading, assists = summary?.assists.orEmpty(),
                                    teamIds = summary?.lineups?.let { it.home.teamId to it.away.teamId } ?: (null to null),
                                    lineups = summary?.lineups,
                                )
                            }
                        }
                        // maç bilgisi (turnuva, tarih, stadyum, hakem, yayın) olayların en altında
                        item(key = "info") {
                            MatchInfoCard(
                                summary?.venue ?: extra?.venue, summary?.city ?: extra?.city, summary?.referee ?: extra?.referee,
                                competition = (a.comp.country?.let { "$it - " } ?: "") + a.comp.title.substringBefore(" ("),
                                kickoff = m0?.let { if (it.timeTbd) it.kickoff.format(DAY_MONTH) + " (tarih / saat kesinleşmedi)" else it.kickoff.format(INFO_DAY) },
                            )
                        }
                    }
                    "İstatistikler" -> {
                        item(key = "stats") {
                            SummaryPoller(m0!!, live?.state, loadSummary) { summary = it; summaryLoaded = true }
                            StatsCard(a.home, a.away, a.match, info, summary, !summaryLoaded)
                        }
                    }
                    "Kadrolar" -> {
                        // takım seçici yalnızca kadro (ya da muhtemel 11) gösterilirken; sekmelerin altında sabit durur
                        val lineupsKnown = summaryLoaded && (summary?.lineups?.announced == true ||
                            (extra?.expected?.announced == true && m0?.played != true && info?.state != "post" && info?.state != "in"))
                        if (lineupsKnown) stickyHeader(key = "lineup_team") {
                            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(bottom = 2.dp)) {
                                TeamSwitch(a.home, a.away, lineupTeam) { lineupTeam = it }
                            }
                        }
                        item(key = "lineups") {
                            SummaryPoller(m0!!, live?.state, loadSummary) { summary = it; summaryLoaded = true }
                            // oyuncu verisi yalnızca güncel sezonda var: eski sezon maçında oyuncu sayfası açılmaz
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalOpenPlayer provides if (currentSeason && !a.comp.national) LocalOpenPlayer.current else null,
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
                                        // eksikler seçilen takımın kadrosunun altında
                                        absences = extra?.let { x -> x.absences[x.homeApi].orEmpty() to x.absences[x.awayApi].orEmpty() },
                                        absenceTeams = extra?.let { x -> x.homeApi.toString() to x.awayApi.toString() } ?: (null to null),
                                        played = ended,
                                        team = if (lineupsKnown) lineupTeam else null,
                                        onTeam = { lineupTeam = it },
                                    )
                                }
                            }
                        }
                    }
                    RECS_TAB -> {
                        val mode = when {
                            a.preMatch || info?.state == "post" -> RecMode.PAST
                            // canlı tahmin şimdilik kapalı: devam eden maçta maç öncesi (kilitli) tahminler
                            live?.state == "in" -> if (LiveSim.ENABLED) RecMode.LIVE else RecMode.PAST
                            else -> RecMode.UPCOMING
                        }
                        val recs: List<Rec> = when (mode) {
                            RecMode.LIVE -> (liveSimLocal ?: liveSim)?.recs.orEmpty()
                            // veride henüz olmayan korner / kart sonuçları canlı verinin maç sonu istatistiklerinden değerlendirilir
                            RecMode.PAST -> info?.takeIf { it.state == "post" }?.let { LiveSim.judge(a.sim.recs, it) } ?: a.sim.recs
                            RecMode.UPCOMING -> (lineupAnalysis ?: a).sim.recs
                        }
                        // tahmin yapılmayan maç ya da ilk 11'e göre güncellenen tahmin notu (olasılık yüzdesi gösterilmez)
                        if (a.limited || (mode == RecMode.UPCOMING && (lineupAnalysis ?: a).lineupXi != null)) item(key = "summary") {
                            PredictionSummary(if (mode == RecMode.UPCOMING) lineupAnalysis ?: a else a, mode)
                        }
                        // emin ve sürpriz tahmin kendi kartlarında (maç başına en fazla birer tane); "Diğer tahminler" listesi yok
                        // (kullanıcı kararı): yalnızca altın, ideal, sürpriz, joker
                        val sure = if (mode == RecMode.LIVE) emptyList() else recs.filter { it.sure }.take(1)
                        val shownA = if (mode == RecMode.UPCOMING) lineupAnalysis ?: a else a
                        // biten maçta korner / kart sonucu canlı verinin maç sonu istatistiklerinden değerlendirilir
                        fun judged(x: Rec?): Rec? = if (x == null || mode == RecMode.LIVE || a.limited) null
                            else if (mode == RecMode.PAST) info?.takeIf { it.state == "post" }?.let { LiveSim.judge(listOf(x), it).firstOrNull() } ?: x
                            else x
                        val surprise = judged(shownA.sim.surprise)
                        val joker = judged(shownA.sim.joker)
                        val ideal = judged(shownA.sim.ideal)
                        val cards = sure + listOfNotNull(ideal, surprise, joker)
                        // canlıda başlık yok: canlı olduğu sekmedeki işaretten ve kırmızı kartlardan anlaşılır
                        if (!a.limited && mode != RecMode.LIVE) item(key = "rh") {
                            RecsHeader(
                                mode, cards,
                                if (mode == RecMode.LIVE) "${live!!.clock}  ${live.home}-${live.away}" else null,
                            )
                        }
                        sure.forEach { r ->
                            item(key = "sure_" + r.label) { SureCard(r, Modifier.animateItem()) }
                        }
                        // sıra hep: altın, ideal, sürpriz, joker
                        ideal?.let { r ->
                            item(key = "ideal_" + r.label) { IdealCard(r, Modifier.animateItem()) }
                        }
                        surprise?.let { r ->
                            item(key = "surprise_" + r.label) { SurpriseCard(r, Modifier.animateItem()) }
                        }
                        joker?.let { r ->
                            item(key = "joker_" + r.label) { JokerCard(r, Modifier.animateItem()) }
                        }
                        if (cards.isEmpty() && !a.limited) {
                            item(key = "re") {
                                InfoCard(
                                    if (mode == RecMode.LIVE) "Şu an öne çıkan bir tahmin yok."
                                    else "Bu maç için öne çıkan bir tahmin yok."
                                )
                            }
                        }
                        item(key = "rf") {
                            Text(
                                (if (!a.limited) recsNote(mode) + "\n" else "") +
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
                            SectionCard("Aralarındaki son maçlar") {
                                if (a.h2h.isEmpty()) {
                                    Text("Kayıtlı maç yok.", style = MaterialTheme.typography.bodyMedium)
                                } else {
                                    a.h2h.forEach { ResultLine(it) }
                                }
                            }
                        }
                        item {
                            SectionCard("Son 5 maç") {
                                TeamForm(Names.display(a.home), a.homeForm)
                                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                                TeamForm(Names.display(a.away), a.awayForm)
                            }
                        }
                        // bu sezon, bu maçtan önce: iki takımın sayıları yan yana (TeamStats.compare; site bültenin ts alanı)
                        item(key = "ts") {
                            val lines by produceState<List<com.mactahmin.app.core.TeamStats.Line>?>(null, a) {
                                value = a.match?.let { mt ->
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { com.mactahmin.app.core.TeamStats.compare(engine, mt) }
                                }
                            }
                            lines?.let { SeasonCompareCard(a.home, a.away, it) }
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
    }
}

/** Başlığın küçülme durumu: [offset] 0 (açık) .. -(full - min) (ince şerit) */
private class HeaderCollapse {
    var full by mutableIntStateOf(0)
    var min by mutableIntStateOf(0)
    var offset by mutableFloatStateOf(0f)
    private val range get() = (full - min).coerceAtLeast(0).toFloat()
    val fraction get() = if (range > 0f) (-offset / range).coerceIn(0f, 1f) else 0f
    private fun move(dy: Float): Float {
        val old = offset
        offset = (offset + dy).coerceIn(-range, 0f)
        return offset - old
    }
    val conn = object : NestedScrollConnection {
        // yukarı kaydırma önce başlığı küçültür; aşağı kaydırma liste en üste varınca başlığı açar
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
            if (available.y < 0) Offset(0f, move(available.y)) else Offset.Zero
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
            if (available.y > 0) Offset(0f, move(available.y)) else Offset.Zero
    }
}

/** Küçülmüş başlık: armalar, kısa adlar ve skor (canlıda dakika) tek satırda */
@Composable
private fun CompactHeader(a: Analysis, live: LiveScore?, today: java.time.LocalDate, goal: GoalEvent? = null) {
    val fx = rememberGoalFx(goal, "kucuk|" + a.key, alert = LocalMatchAlerts.current[a.key])
    val m = a.match
    val played = m?.played == true
    val liveOn = !played && live != null && live.state != "pre" && live.home != null && live.away != null
    val red = Color(0xFFE53935)
    val (score, sub) = when {
        played -> "${m!!.homeGoals} - ${m.awayGoals}" to "MS"
        liveOn -> "${live!!.home} - ${live.away}" to (if (live.state == "in") live.clock else "MS")
        m != null && !m.timeTbd -> m.kickoff.format(HOUR_MIN) to when (m.kickoff.toLocalDate()) {
            today -> "Bugün"
            today.plusDays(1) -> "Yarın"
            else -> m.kickoff.format(SHORT_DAY)
        }
        else -> "v" to ""
    }
    val inPlay = liveOn && live?.state == "in"
    val cs = MaterialTheme.colorScheme
    // açık başlıkla aynı kart; skor marka yeşili hapta (canlıda kırmızı), altında durum / dakika
    SoftCard(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 4.dp)) {
        Box {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TeamLogo(a.home, 24.dp)
            Spacer(Modifier.width(8.dp))
            val redH = if (liveOn) redCards(live, true) else 0
            val redA = if (liveOn) redCards(live, false) else 0
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Names.display(a.home), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (redH > 0) { Spacer(Modifier.width(5.dp)); RedCardsBadge(redH) }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp)) {
                val pill = when {
                    inPlay -> red
                    played || liveOn -> cs.primary
                    else -> cs.primary.copy(alpha = if (isDarkTheme()) 0.22f else 0.12f)
                }
                val onPill = if (inPlay || played || liveOn) Color.White else cs.primary
                Surface(shape = RoundedCornerShape(50), color = pill) {
                    Text(
                        score, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = onPill,
                        maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                    )
                }
                if (sub.isNotEmpty()) Text(
                    sub, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1,
                    color = if (inPlay) red else cs.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp),
                )
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (redA > 0) { RedCardsBadge(redA); Spacer(Modifier.width(5.dp)) }
                Text(
                    Names.display(a.away), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                )
            }
            Spacer(Modifier.width(8.dp))
            TeamLogo(a.away, 24.dp)
        }
        if (inPlay) GoalOverlay(fx, a.home, a.away, live, compact = true, modifier = Modifier.matchParentSize(), shape = androidx.compose.ui.graphics.RectangleShape)
        }
    }
}


private val INFO_DAY = java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy EEEE, HH:mm", TR)
private val HEADER_DAY = java.time.format.DateTimeFormatter.ofPattern("d MMMM EEEE", TR)
private val SHORT_DAY = java.time.format.DateTimeFormatter.ofPattern("d MMM", TR)

@Composable
private fun Header(
    a: Analysis, live: LiveScore?, goal: GoalEvent?, penalty: Boolean?, today: java.time.LocalDate, onTeam: (String) -> Unit,
    homeCoach: String? = null, awayCoach: String? = null,
) {
    val fx = rememberGoalFx(goal, "buyuk|" + a.key, alert = LocalMatchAlerts.current[a.key])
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
        // golde alttan çıkan gol kartının aynısı skor kartının üstünde, aynı yerde 1,5 saniye
        Box {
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
                TeamHead(a.home, a.homeRank, Modifier.weight(1f).clickable { onTeam(a.home) }, penalty == true && live?.state == "in", a.homeElo, a.homeForm.map { it.result }, homeCoach,
                    reds = if (liveOn) redCards(live, true) else 0)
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
                TeamHead(a.away, a.awayRank, Modifier.weight(1f).clickable { onTeam(a.away) }, penalty == false && live?.state == "in", a.awayElo, a.awayForm.map { it.result }, awayCoach,
                    reds = if (liveOn) redCards(live, false) else 0)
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
        if (liveOn && live?.state == "in") GoalOverlay(fx, a.home, a.away, live, compact = false, modifier = Modifier.matchParentSize())
        }
    }
}

@Composable
private fun TeamHead(
    team: String, rank: Int?, modifier: Modifier, penalty: Boolean = false, rating: Double? = null,
    /** son 5 maç (G / B / M), en yenisi solda */
    form: List<Char> = emptyList(),
    /** o maçtaki teknik direktör */
    coach: String? = null,
    /** canlı maçta gördüğü kırmızı kartlar: adın yanında sabit simge */
    reds: Int = 0,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TeamLogo(team, 44.dp)
        Spacer(Modifier.height(4.dp))
        // ad alanı her iki takımda iki satır yüksekliğinde: tek satırlık adda da form rozetleri karşı takımla aynı hizada
        val nameHeight = with(androidx.compose.ui.platform.LocalDensity.current) { (TeamType.title.lineHeight * 2).toDp() }
        Box(Modifier.fillMaxWidth().heightIn(min = nameHeight), contentAlignment = Alignment.Center) {
            if (reds > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                TeamNameText(team, Modifier.weight(1f, fill = false), style = TeamType.title, textAlign = TextAlign.Center, maxLines = 2, preferFull = true)
                Spacer(Modifier.width(5.dp))
                RedCardsBadge(reds, 16.dp)
            } else TeamNameText(team, Modifier.fillMaxWidth(), style = TeamType.title, textAlign = TextAlign.Center, maxLines = 2, preferFull = true)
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
        CoachLine(coach, team)
    }
}

/** Skor kartında takımın altında o maçtaki teknik direktör */
@Composable
internal fun CoachLine(coach: String?, team: String? = null) {
    if (coach.isNullOrBlank()) return
    Spacer(Modifier.height(4.dp))
    // adına dokununca teknik direktörün profili açılır
    val open = LocalOpenCoach.current
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            withStyle(androidx.compose.ui.text.SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append("TD ") }
            withStyle(
                androidx.compose.ui.text.SpanStyle(
                    fontWeight = FontWeight.SemiBold,
                    color = if (open != null && team != null) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Unspecified,
                ),
            ) { append(coach) }
        },
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = if (open != null && team != null) Modifier.clip(RoundedCornerShape(6.dp)).clickable { open(coach, team) }.padding(horizontal = 4.dp, vertical = 2.dp)
            else Modifier,
    )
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
    // tarih ve turnuva sütunları yazı boyutuyla genişler, hiç alt satıra kırılmaz ("30.05.2 / 5" olmasın)
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 2f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(if (open != null) Modifier.clickable { open(m) } else Modifier)
            .padding(vertical = 2.dp),
    ) {
        Text(
            m.kickoff.format(DAY_MONTH),
            Modifier.width((64f * scale).dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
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
            Modifier.width((32f * scale).dp),
            maxLines = 1,
            softWrap = false,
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
    /** takımların kaynaktaki kimlikleri (ev, deplasman): olaydaki oyuncuya dokununca açılan oyuncu sayfası için */
    teamIds: Pair<String?, String?> = null to null,
    /** kadrolar: olaylarda oyuncunun kısa adı ("M. Caicedo") */
    lineups: com.mactahmin.app.core.Lineups? = null,
) {
    val namer = remember(lineups) { eventShortNamer(lineups) }
    androidx.compose.runtime.CompositionLocalProvider(LocalShortName provides namer) { EventsCardBody(home, away, m, info, live, loading, assists, teamIds) }
}

/** Maç olaylarında oyuncunun kısa adı: kadrodaki kısa ad (kimlikle, yoksa adla), yoksa baş harf + soyad ("Jack Grealish" -> "J. Grealish") */
internal fun eventShortNamer(lineups: com.mactahmin.app.core.Lineups?): (String?, String?) -> String? {
    val players = lineups?.let { it.home.players + it.away.players }.orEmpty()
    val byId = players.filter { it.id.isNotBlank() }.associateBy { it.id }
    val byName = players.associateBy { it.name }
    return { name, id ->
        if (name == null) null else {
            val p = id?.let { byId[it] } ?: byName[name]
            p?.shortName?.takeIf { it.isNotBlank() && it != p.name } ?: abbreviateName(name)
        }
    }
}

private val NAME_PARTICLES = setOf("van", "von", "de", "da", "di", "del", "der", "den", "dos", "das", "du", "la", "le", "ter", "ten", "al", "el", "bin", "ben")

/** Uzun adı kısaltır: baş harf + soyad ("Virgil van Dijk" -> "V. van Dijk"); tek kelime ya da zaten kısaltılmış ad olduğu gibi */
internal fun abbreviateName(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.size < 2 || parts[0].endsWith(".")) return name.trim()
    val start = if (parts.size >= 3 && parts[parts.size - 2].lowercase() in NAME_PARTICLES) parts.size - 2 else parts.size - 1
    return parts[0].take(1) + ". " + parts.subList(start, parts.size).joinToString(" ")
}

private val LocalShortName = androidx.compose.runtime.staticCompositionLocalOf<(String?, String?) -> String?> { { n, _ -> n } }

@Composable
private fun EventsCardBody(
    home: String, away: String, m: Match?, info: LiveScore?, live: LiveScore?, loading: Boolean,
    assists: Map<String, String>, teamIds: Pair<String?, String?>,
) {
    val isLive = live?.state == "in"
    val red = Color(0xFFE53935)
    SectionCard(if (isLive) "Maç olayları · canlı ${live!!.clock}" else "Maç olayları") {
        // takımlar: ev sahibi solda, deplasman sağda (olaylar da kendi tarafında)
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TeamLogo(home, 22.dp)
            Spacer(Modifier.width(8.dp))
            TeamNameText(home, Modifier.weight(1f), fontWeight = TeamType.emphasis)
            Spacer(Modifier.width(56.dp))
            TeamNameText(away, Modifier.weight(1f), fontWeight = TeamType.emphasis, textAlign = TextAlign.End)
            Spacer(Modifier.width(8.dp))
            TeamLogo(away, 22.dp)
        }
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
            // dikey zaman akışı: ortada çizgi ve dakika, olay kendi takımının tarafında; gollerde o anki skor
            val goalKinds = setOf(EventKind.GOAL, EventKind.PENALTY, EventKind.OWN_GOAL)
            val firstHalf = events.filter { it.seconds <= 2700 }
            val secondHalf = events.filter { it.seconds > 2700 }
            var hg = 0
            var ag = 0
            fun scoreAfter(e: MatchEvent): String? {
                if (e.kind !in goalKinds) return null
                if (e.home) hg++ else ag++
                return "$hg - $ag"
            }
            // aynı dakikadaki kart ve oyuncu değişiklikleri tek satırda (ev sahibi solda, deplasman sağda); goller hep ayrı satır
            fun groups(list: List<MatchEvent>): List<List<MatchEvent>> {
                val out = ArrayList<MutableList<MatchEvent>>()
                for (e in list) {
                    val last = out.lastOrNull()
                    if (last != null && e.kind !in goalKinds && last[0].kind !in goalKinds && last[0].minute == e.minute) last.add(e)
                    else out.add(mutableListOf(e))
                }
                return out
            }
            TimelineMark("Başlama", first = true)
            groups(firstHalf).forEach { g -> EventRow(g, assists, if (g.size == 1) scoreAfter(g[0]) else null, teamIds) }
            val halfDone = secondHalf.isNotEmpty() || m?.played == true || info.state == "post" || info.clock == "İY"
            if (halfDone) TimelineMark("İlk yarı  ${firstHalf.count { it.kind in goalKinds && it.home }} - ${firstHalf.count { it.kind in goalKinds && !it.home }}")
            groups(secondHalf).forEach { g -> EventRow(g, assists, if (g.size == 1) scoreAfter(g[0]) else null, teamIds) }
            val hs = if (m?.played == true) m.homeGoals else info.home
            val aws = if (m?.played == true) m.awayGoals else info.away
            when {
                hs != null && aws != null && (m?.played == true || info.state == "post") -> TimelineMark("Maç sonu  $hs - $aws", last = true, strong = true)
                isLive -> TimelineMark("Canlı ${live!!.clock}", last = true, color = red)
            }
        }
    }
}

/** Sarı / kırmızı kart simgesi */
@Composable
private fun CardIcon(color: Color, w: androidx.compose.ui.unit.Dp = 9.dp) {
    Box(Modifier.width(w).height(w * 1.4f).background(color, RoundedCornerShape(2.dp)))
}

/** Zaman akışının orta çizgisi (satırın tam yüksekliğinde) */
private fun Modifier.timelineLine(color: Color, top: Boolean = true, bottom: Boolean = true) = drawBehind {
    val x = size.width / 2
    val w = 2.dp.toPx()
    drawLine(color, androidx.compose.ui.geometry.Offset(x, if (top) 0f else size.height / 2), androidx.compose.ui.geometry.Offset(x, if (bottom) size.height else size.height / 2), w)
}

/** Akıştaki durak: başlama, devre arası, maç sonu, canlı dakika */
@Composable
private fun TimelineMark(text: String, first: Boolean = false, last: Boolean = false, strong: Boolean = false, color: Color? = null) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().timelineLine(cs.outlineVariant, top = !first, bottom = !last), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(50),
            color = when {
                color != null -> color.copy(alpha = 0.14f)
                strong -> cs.primary
                else -> cs.surfaceContainerHigh
            },
            border = if (strong || color != null) null else androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier.padding(vertical = 3.dp),
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                if (color != null) { PulsingDot(color); Spacer(Modifier.width(6.dp)) }
                Text(
                    text,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        color != null -> color
                        strong -> cs.onPrimary
                        else -> cs.onSurface
                    },
                )
            }
        }
    }
}

/** Olayın içeriği: gol balonu (asist, o anki skor), kart ya da oyuncu değişikliği */
@Composable
private fun EventLabel(e: MatchEvent, end: Boolean, assists: Map<String, String>, score: String?, teamId: String?) {
    val cs = MaterialTheme.colorScheme
    val sn = LocalShortName.current
    val align = if (end) Alignment.End else Alignment.Start
    val textAlign = if (end) TextAlign.End else TextAlign.Start
    when (e.kind) {
        EventKind.SUB -> {
            // giren oyuncu üstte, çıkan altta (soluk)
            Column(horizontalAlignment = align) {
                e.assist?.let { SubLine("▲", sn(it, e.assistId) ?: it, ResultColors.win, cs.onSurface, end, FontWeight.SemiBold, Modifier.openPlayer(e.assistId, teamId, it)) }
                e.player?.let { SubLine("▼", sn(it, e.playerId) ?: it, ResultColors.loss, cs.onSurfaceVariant, end, FontWeight.Normal, Modifier.openPlayer(e.playerId, teamId, it)) }
            }
        }
        EventKind.YELLOW, EventKind.RED -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val icon: @Composable () -> Unit = { CardIcon(if (e.kind == EventKind.RED) ResultColors.loss else ResultColors.value, 10.dp) }
                if (!end) { icon(); Spacer(Modifier.width(8.dp)) }
                // tek satır: kartın rengi simgede (sarı / kırmızı), alt yazı yok
                Text(
                    sn(e.player, e.playerId) ?: "", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).openPlayer(e.playerId, teamId, e.player),
                )
                if (end) { Spacer(Modifier.width(8.dp)); icon() }
            }
        }
        else -> {
            // gol: hafif renkli balon; altında asist / penaltı (kendi kalesine gol: adın yanında "(K.K)"), köşede o anki skor
            val assist = if (e.kind == EventKind.GOAL && e.player != null) assists[com.mactahmin.app.core.assistKey(e.minute, e.player)] ?: e.assist else null
            val note = when (e.kind) {
                EventKind.PENALTY -> "Penaltı"
                else -> assist?.let { "Asist: " + (sn(it, e.assistId?.takeIf { _ -> assist == e.assist }) ?: it) }
            }
            // skor ortadaki dakikanın altında: balonda ad ve asist için yer kalsın
            Surface(shape = RoundedCornerShape(12.dp), color = cs.primary.copy(alpha = if (isDarkTheme()) 0.18f else 0.10f)) {
                Row(Modifier.padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val ball: @Composable () -> Unit = { Text("⚽", style = MaterialTheme.typography.bodySmall) }
                    if (!end) { ball(); Spacer(Modifier.width(6.dp)) }
                    Column(Modifier.weight(1f, fill = false), horizontalAlignment = align) {
                        // kendi kalesine golde olay lehine yazılan tarafa aittir, oyuncu rakip takımdandır: takım kimliği verilmez
                        Text(
                            (sn(e.player, e.playerId) ?: "") + if (e.kind == EventKind.OWN_GOAL) " (K.K)" else "",
                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = textAlign,
                            modifier = Modifier.openPlayer(e.playerId, if (e.kind == EventKind.OWN_GOAL) null else teamId, e.player),
                        )
                        note?.let {
                            // asist satırı: asist yapan biliniyorsa onun sayfası
                            val assistId = e.assistId?.takeIf { assist != null && assist == e.assist }
                            Text(
                                it, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = textAlign,
                                modifier = Modifier.openPlayer(assistId, teamId, assist),
                            )
                        }
                    }
                    if (end) { Spacer(Modifier.width(6.dp)); ball() }
                }
            }
        }
    }
}

/** Olaydaki oyuncuya dokununca oyuncu sayfası (kimlik biliniyor ve oyuncu sayfası açılabiliyorsa; yoksa değişiklik yok) */
@Composable
private fun Modifier.openPlayer(id: String?, teamId: String?, name: String?): Modifier {
    val open = LocalOpenPlayer.current
    if (open == null || id.isNullOrBlank() || name.isNullOrBlank()) return this
    return this.clip(RoundedCornerShape(6.dp)).clickable { open(id, teamId, name) }
}

@Composable
private fun SubLine(arrow: String, name: String, arrowColor: Color, color: Color, end: Boolean, weight: FontWeight, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (!end) Text("$arrow ", style = MaterialTheme.typography.labelSmall, color = arrowColor)
        Text(name, style = MaterialTheme.typography.bodySmall, color = color, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (end) Text(" $arrow", style = MaterialTheme.typography.labelSmall, color = arrowColor)
    }
}

@Composable
private fun EventRow(es: List<MatchEvent>, assists: Map<String, String> = emptyMap(), score: String? = null, teamIds: Pair<String?, String?> = null to null) {
    val cs = MaterialTheme.colorScheme
    val goal = score != null
    val e = es.first()
    // aynı dakikadaki olaylar kendi tarafında alt alta
    @Composable
    fun side(home: Boolean) {
        val list = es.filter { it.home == home }
        if (list.isEmpty()) return
        Column(horizontalAlignment = if (home) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            list.forEach { EventLabel(it, end = home, assists, score, if (home) teamIds.first else teamIds.second) }
        }
    }
    Row(
        Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 3.dp), contentAlignment = Alignment.CenterEnd) { side(true) }
        // orta sütun: çizgi ve dakika rozeti (golde dolu yeşil)
        Column(
            Modifier.width(56.dp).fillMaxHeight().timelineLine(cs.outlineVariant),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = if (goal) cs.primary else cs.surfaceContainerHigh,
                border = if (goal) null else androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant),
            ) {
                Text(
                    e.minute,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (goal) cs.onPrimary else cs.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
            // golden sonraki skor (zeminle çizgiyi örter)
            if (score != null) Text(
                score,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                modifier = Modifier.padding(top = 3.dp).background(if (isDarkTheme()) cs.surfaceContainerLow else cs.surfaceContainerLowest, RoundedCornerShape(4.dp)).padding(horizontal = 3.dp),
            )
        }
        Box(Modifier.weight(1f).padding(vertical = 3.dp), contentAlignment = Alignment.CenterStart) { side(false) }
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

/** Kupada lig verisi olmayan (alt lig) takımın maçı */
internal const val LIMITED_TEXT = "Bu maç için tahmin yapılmadı: takımlardan en az biri verisi olmayan bir alt ligde oynuyor. " +
    "Skor, maç olayları ve turnuva ağacı yine gösterilir."

@Composable
private fun PredictionSummary(a: Analysis, mode: RecMode) {
    if (a.limited) InfoCard(LIMITED_TEXT)
    else if (a.lineupXi != null) InfoCard("Tahminler açıklanan ilk 11'lere göre güncellendi.")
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

/** Karşılaştırma sekmesindeki "Bu sezon" kartı: ev sahibi solda, deplasman sağda (site `detail.js` seasonCompare) */
@Composable
internal fun SeasonCompareCard(home: String, away: String, lines: List<com.mactahmin.app.core.TeamStats.Line>) {
    SectionCard("Bu sezon") {
        Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TeamLogo(home, 18.dp)
            Spacer(Modifier.width(6.dp))
            TeamNameText(home, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(10.dp))
            TeamNameText(away, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
            Spacer(Modifier.width(6.dp))
            TeamLogo(away, 18.dp)
        }
        lines.forEach { CompareLine(it.home, it.label, it.away, it.hv, it.av) }
        Text(
            "Bu maçtan önceki bütün maçlarından (bütün turnuvalar).",
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
