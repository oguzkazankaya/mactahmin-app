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
    val p = a.prediction
    val tabs = remember(a, started) {
        buildList {
            if (started) add("Maç Olayları")
            if (started) add("İstatistikler")
            add(RECS_TAB)
            if (currentSeason) add("Kadrolar")
            // yerel kupada puan tablosu yok (yalnızca eleme turları)
            if (!a.comp.localCup) add("Canlı Puan Durumu")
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
        Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)) { Header(a, live, goal, penalty, onTeam) }
        ScrollableTabRow(
            selectedTabIndex = pager.currentPage,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            tabs.forEachIndexed { i, t ->
                Tab(
                    selected = pager.currentPage == i,
                    onClick = { scope.launch { pager.animateScrollToPage(i) } },
                    text = { Text(t, maxLines = 1) },
                )
            }
        }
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
                    "Maç Olayları" -> {
                        item { EventsCard(a.home, a.away, a.match, info, live, loading = pastLoading) }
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
                            LineupsSection(a.home, a.away, !summaryLoaded, summary?.lineups, info?.events.orEmpty())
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
                            RecMode.UPCOMING -> a.sim.recs
                        }
                        item(key = "summary") { PredictionSummary(a, mode) }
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
                    "Canlı Puan Durumu" -> {
                        item { SectionCard(tableTitle(a.comp, live = true)) { LeagueTable(engine, a.comp, setOf(a.home, a.away), liveAll, onTeam) } }
                    }
                    "Karşılaştırma" -> {
                        item {
                            SectionCard("Son 5 Maç") {
                                TeamForm(Names.display(a.home), a.homeForm)
                                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                                TeamForm(Names.display(a.away), a.awayForm)
                            }
                        }
                        item {
                            SectionCard("Aralarındaki Son Maçlar") {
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

/** Küçük istatistik kutusu (yan yana dizilir) */
@Composable
private fun Stat(label: String, prob: Double?, modifier: Modifier, text: String? = null) {
    // olasılık kartı, yüzde kadar alttan dolar
    val fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    val fill = (prob ?: 0.0).toFloat().coerceIn(0f, 1f)
    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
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

@Composable
private fun Header(a: Analysis, live: LiveScore?, goal: GoalEvent?, penalty: Boolean?, onTeam: (String) -> Unit) {
    val blink = rememberGoalBlink(goal, a.key)
    val p = a.prediction
    val m = a.match
    val played = m?.played == true
    val liveOn = !played && live != null && live.state != "pre" && live.home != null && live.away != null
    val red = Color(0xFFE53935)
    Card(Modifier.fillMaxWidth(), border = cardBorder()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LeagueTag(a.comp)
                Spacer(Modifier.width(8.dp))
                Text(
                    listOfNotNull(
                        a.stageLabel,
                        m?.let { if (it.timeTbd) it.kickoff.format(DAY_MONTH) + " (tarih / saat kesinleşmedi)" else it.kickoff.format(DAY_MONTH) + " " + it.kickoff.format(HOUR_MIN) },
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamHead(a.home, a.homeRank, Modifier.weight(1f).clickable { onTeam(a.home) }, penalty == true && live?.state == "in", a.homeElo)
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp)) {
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
                                if (live.state == "in") "CANLI ${live.clock}" else "MS",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (live.state == "in") red else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        else -> {
                            Text("-", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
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
        Text(Names.display(team), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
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
        Text("Kayıtlı maç yok.", style = MaterialTheme.typography.bodySmall)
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
        Text(
            Names.display(m.home),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            " ${m.homeGoals} - ${m.awayGoals} ",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = result?.let { resultColor(it) } ?: Color.Unspecified,
        )
        Text(
            Names.display(m.away),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
fun EventsCard(home: String, away: String, m: Match?, info: LiveScore?, live: LiveScore?, loading: Boolean = false) {
    val isLive = live?.state == "in"
    SectionCard(if (isLive) "Maç Olayları · CANLI ${live!!.clock}" else "Maç Olayları") {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Names.display(home), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("dk", Modifier.width(64.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Names.display(away), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            firstHalf.forEach { EventRow(it) }
            val halfDone = secondHalf.isNotEmpty() || m?.played == true || info.state == "post" || info.clock == "İY"
            if (halfDone) {
                PeriodRow("İlk yarı  ${goals(firstHalf, true)} - ${goals(firstHalf, false)}")
            }
            secondHalf.forEach { EventRow(it) }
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
private fun EventLabel(e: MatchEvent, end: Boolean) {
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
        val name = (e.player ?: "–") + suffix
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
private fun EventRow(e: MatchEvent) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { if (e.home) EventLabel(e, end = true) }
        Text(
            e.minute,
            Modifier.width(64.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { if (!e.home) EventLabel(e, end = false) }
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
    Card(Modifier.fillMaxWidth(), border = cardBorder()) {
        Column(Modifier.padding(12.dp)) {
            Text(
                if (mode == RecMode.UPCOMING) "MAÇ TAHMİNİ" else "MAÇ ÖNCESİ TAHMİN",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            LabeledProbBar(p.home, p.draw, p.away)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // olası skor ve beklenen gol yerine diğer durumların olasılıkları
                Stat("1,5 Üst", p.over(1.5), Modifier.weight(1f))
                Stat("2,5 Üst", p.over(2.5), Modifier.weight(1f))
                Stat("3,5 Üst", p.over(3.5), Modifier.weight(1f))
                Stat("KG Var", p.btts, Modifier.weight(1f))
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
        parts.forEach { (label, v, colors) ->
            Box(
                Modifier
                    .weight(v.toFloat().coerceAtLeast(0.16f))
                    .fillMaxHeight()
                    .background(colors.first),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$label  ${pct(v)}",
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
    SectionCard("Maç İstatistikleri") {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            Text(Names.display(home), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(Names.display(away), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
