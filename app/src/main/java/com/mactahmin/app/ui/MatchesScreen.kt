package com.mactahmin.app.ui

import androidx.compose.material.icons.filled.DateRange
import kotlin.math.roundToInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.produceState
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.LiveSim
import com.mactahmin.app.core.SimResult
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.text.withStyle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mactahmin.app.core.Rec
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Names
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val CHIP_WEEKDAY = DateTimeFormatter.ofPattern("EEE", TR)
private val CHIP_DATE = DateTimeFormatter.ofPattern("d MMM", TR)
private val CHIP_SPOKEN = DateTimeFormatter.ofPattern("d MMMM EEEE", TR)

@Composable
fun MatchesScreen(
    engine: Engine,
    day: LocalDate,
    onDay: (LocalDate) -> Unit,
    /** yalnızca canlı maçlar (durum App'te: maç sayfasından dönünce kaybolmasın; gün değişince kapanır) */
    onlyLive: Boolean = false,
    onOnlyLive: (Boolean) -> Unit = {},
    collapsed: Set<String>,
    onToggle: (String) -> Unit,
    listState: LazyListState,
    onOpen: (Analysis) -> Unit,
    live: Map<String, LiveScore>,
    goals: Map<String, GoalEvent>,
    onTable: (Competition) -> Unit,
    liveRecs: Map<String, SimResult> = emptyMap(),
    cards: Map<String, CardFlash> = emptyMap(),
    penalties: Map<String, Boolean> = emptyMap(),
    /** bütün lig bölümlerini daralt (true) / aç (false) */
    onSetAll: (Boolean, Collection<String>) -> Unit = { _, _ -> },
    /** bütün günlerin favori maçları sayfası */
    onAllFavorites: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val changeDay: (LocalDate) -> Unit = { d ->
        onDay(d)
        scope.launch { listState.scrollToItem(0) }
    }
    // bugünse dünün maçları da hazırlanır: gece yarısını geçen ve hâlâ süren maçlar bugünün listesinde de görünür
    // bugünün maçı yoksa açılış günü sonraki maç günüdür: dünden süren maçlar o zaman orada görünür
    val carryDay = engine.today.minusDays(1)
    val carries = day != carryDay &&
        (day == engine.today || (!engine.calendar.containsKey(engine.today) && day == engine.defaultDay()))
    val loaded by produceState<Triple<LocalDate, List<Analysis>, List<Analysis>>?>(null, engine, day) {
        value = withContext(Dispatchers.Default) {
            val job = coroutineContext[kotlinx.coroutines.Job]
            val cancelled = { job?.isActive == false }
            Triple(day, engine.dayAnalyses(day, cancelled), if (carries) engine.dayAnalyses(carryDay, cancelled) else emptyList())
        }
    }
    // gün değişince yeni günün listesi hazırlanana kadar önceki liste soluk görünür (boş ekran / dönen simge yerine),
    // hazır olunca yeni liste gidilen yönden kayarak belirir
    // (durum değil, düz tutucu: kompozisyon sırasında yazılabilir; "loaded" değişince zaten yeniden çizilir)
    val keep = remember { arrayOfNulls<Triple<LocalDate, List<Analysis>, List<Analysis>>>(1) }
    loaded?.takeIf { it.first == day }?.let { keep[0] = it }
    val shown = keep[0]
    val stale = shown != null && shown?.first != day
    val analyses = shown?.second
    val carried = shown?.third.orEmpty().filter { live[it.key]?.state == "in" }
    val fav = LocalFavorites.current
    // favorilenen maçlar listenin başında ayrı bölümde, lig bölümlerinde tekrar görünmez
    val isLiveNow: (Analysis) -> Boolean = { live[it.key]?.state == "in" && it.match?.played != true }
    val liveTotal = (carried + analyses.orEmpty()).count(isLiveNow)
    val showLiveOnly = onlyLive && liveTotal > 0
    val favList = (carried + analyses.orEmpty()).filter { it.key in fav.keys && (!showLiveOnly || isLiveNow(it)) }.sortedBy { it.match?.kickoff }
    val allGroups = remember(analyses, carried, fav.keys) {
        (carried + analyses.orEmpty()).filter { it.key !in fav.keys }.groupBy { it.comp }.toSortedMap(compareBy { it.ordinal })
    }
    val groups = if (!showLiveOnly) allGroups else allGroups.mapValues { (_, l) -> l.filter(isLiveNow) }.filterValues { it.isNotEmpty() }

    // gün geçişi: yön (ileri gün sağdan, geri gün soldan) ve beliriş
    val shownDay = shown?.first
    var lastDay by remember { mutableStateOf(shownDay) }
    val appear = remember { androidx.compose.animation.core.Animatable(1f) }
    var dir by remember { mutableIntStateOf(0) }
    LaunchedEffect(shownDay) {
        val prev = lastDay
        lastDay = shownDay
        if (prev == null || shownDay == null || prev == shownDay) return@LaunchedEffect
        dir = if (shownDay.isAfter(prev)) 1 else -1
        appear.snapTo(0f)
        appear.animateTo(1f, androidx.compose.animation.core.tween(Motion.PAGE_IN, easing = Motion.EmphasizedDecelerate))
    }
    // listeyi sağa / sola sürükleyerek önceki / sonraki maç gününe geçilir; liste parmağı hafifçe izler
    val drag = remember { androidx.compose.animation.core.Animatable(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val swipeLimit = with(density) { 72.dp.toPx() }
    val dimmed by androidx.compose.animation.core.animateFloatAsState(if (stale) 0.45f else 1f, androidx.compose.animation.core.tween(180), label = "soluk")

    Column(Modifier.fillMaxSize()) {
        DateBar(engine, day, changeDay)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(day, engine) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragCancel = { scope.launch { drag.animateTo(0f, Motion.softSpring()) } },
                        onDragEnd = {
                            val target = when {
                                total <= -swipeLimit -> engine.calendar.higherKey(day)
                                total >= swipeLimit -> engine.calendar.lowerKey(day)
                                else -> null
                            }
                            if (target != null) changeDay(target)
                            scope.launch { drag.animateTo(0f, Motion.softSpring()) }
                        },
                    ) { change, dx ->
                        change.consume()
                        total += dx
                        // direnç: parmağın yarısı kadar, en fazla ekranın beşte biri
                        scope.launch { drag.snapTo((total * 0.45f).coerceIn(-size.width / 5f, size.width / 5f)) }
                    }
                }
                .graphicsLayer {
                    val v = appear.value
                    translationX = drag.value + dir * (1f - v) * 56.dp.toPx()
                    alpha = (0.25f + 0.75f * v) * dimmed * (1f - kotlin.math.abs(drag.value) / (size.width.coerceAtLeast(1f)) * 0.8f)
                },
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (analyses == null) {
                // yüklenirken dönen simge yerine listenin silik bir taslağı
                items(3, key = { "iskelet$it" }) { SkeletonCard(rows = 3 - it % 2) }
            } else if (groups.isEmpty() && favList.isEmpty()) {
                item(key = "empty") {
                    val today = engine.defaultDay()
                    EmptyState(
                        androidx.compose.material.icons.Icons.Filled.DateRange,
                        "Bu tarihte maç yok",
                        "Başka bir güne geçmek için üstteki günlere dokun ya da listeyi yana kaydır.",
                        action = if (day != today) "Bugüne dön" to { onDay(today) } else null,
                    )
                }
            } else {
                // küçük araç satırı: bugüne dön, yalnızca canlı maçlar, bütün ligleri daralt / aç
                val notToday = day != engine.defaultDay()
                if (notToday || liveTotal > 0 || allGroups.size > 1) {
                    item(key = "araclar") {
                        ListTools(
                            notToday = notToday,
                            onToday = { changeDay(engine.defaultDay()) },
                            liveTotal = liveTotal,
                            onlyLive = showLiveOnly,
                            onOnlyLive = onOnlyLive,
                            allClosed = allGroups.isNotEmpty() && allGroups.keys.all { it.code in collapsed },
                            showCollapse = allGroups.size > 1 && !showLiveOnly,
                            onCollapse = { close -> onSetAll(close, allGroups.keys.map { it.code }) },
                        )
                    }
                }
                if (favList.isNotEmpty()) {
                    item(key = "favoriler") {
                        Box(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)) { FavoritesSection(favList, live, goals, liveRecs, cards, penalties, onOpen, onAllFavorites) }
                    }
                }
                groups.forEach { (comp, list) ->
                    // yalnızca canlı maçlar gösterilirken daraltılmış lig de açık görünür
                    val closed = comp.code in collapsed && !showLiveOnly
                    item(key = "g${comp.code}") {
                        // bölümler eklenip çıkarken (canlı süzgeç, favori) diğerleri yumuşakça kayar
                        Box(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)) {
                        LeagueSection(
                            comp = comp,
                            list = list,
                            closed = closed,
                            live = live,
                            goals = goals,
                            liveRecs = liveRecs,
                            cards = cards,
                            penalties = penalties,
                            // canlı süzgeçte daraltma görünmez: düğme gizli (kayıtlı durum farkında olmadan değişmesin)
                            onToggle = if (showLiveOnly) null else { { onToggle(comp.code) } },
                            onTable = { onTable(comp) },
                            onOpen = onOpen,
                        )
                        }
                    }
                }
            }
            val lastFixture = engine.lastDomesticFixtureDay
            if (lastFixture != null && day.isAfter(lastFixture)) {
                item(key = "note") {
                    Text(
                        "Lig fikstürleri veri kaynağında yalnızca önümüzdeki birkaç gün için yayınlanır; " +
                            "bu tarihte şimdilik yalnızca kupa maçları görünür.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

/** Liste üstündeki küçük araçlar: "Bugün", "Canlı (n)" süzgeci, bütün ligleri daralt / aç. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ListTools(
    notToday: Boolean,
    onToday: () -> Unit,
    liveTotal: Int,
    onlyLive: Boolean,
    onOnlyLive: (Boolean) -> Unit,
    allClosed: Boolean,
    showCollapse: Boolean,
    onCollapse: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (notToday) {
            SoftChip("Bugüne dön", onToday)
        }
        if (liveTotal > 0) {
            SoftChip(
                "Yalnızca canlı ($liveTotal)",
                { onOnlyLive(!onlyLive) },
                selected = onlyLive,
                leading = { Box(Modifier.size(8.dp).background(LIVE_RED, androidx.compose.foundation.shape.CircleShape)) },
            )
        }
        if (showCollapse) {
            SoftChip(if (allClosed) "Tüm ligleri aç" else "Tüm ligleri daralt", { onCollapse(!allClosed) })
        }
    }
}

@Composable
private fun DateBar(engine: Engine, day: LocalDate, onDay: (LocalDate) -> Unit) {
    val days = remember(engine) { engine.calendar.keys.toList() }
    val prev = engine.calendar.lowerKey(day)
    val next = engine.calendar.higherKey(day)
    val strip = rememberLazyListState()
    LaunchedEffect(day, days) {
        val i = days.indexOf(day).takeIf { it >= 0 } ?: days.indexOfFirst { it.isAfter(day) }.coerceAtLeast(0)
        strip.animateScrollToItem((i - 3).coerceAtLeast(0))
    }
    // tek satırlık kompakt tarih seçici: ‹ [gün şeridi] ›
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(enabled = prev != null, onClick = { prev?.let(onDay) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Önceki gün")
        }
        LazyRow(
            state = strip,
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(days, key = { it.toString() }) { d -> DayChip(d, d == day, d == engine.today) { onDay(d) } }
        }
        IconButton(enabled = next != null, onClick = { next?.let(onDay) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Sonraki gün")
        }
    }
}

@Composable
private fun DayChip(d: LocalDate, selected: Boolean, isToday: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.semantics {
            this.selected = selected
            contentDescription = (if (isToday) "Bugün, " else "") + d.format(CHIP_SPOKEN)
        },
        shape = RoundedCornerShape(12.dp),
        color = androidx.compose.animation.animateColorAsState(
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
            androidx.compose.animation.core.tween(Motion.SHORT, easing = Motion.Emphasized), label = "gün",
        ).value,
        contentColor = androidx.compose.animation.animateColorAsState(
            if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            androidx.compose.animation.core.tween(Motion.SHORT, easing = Motion.Emphasized), label = "gün yazı",
        ).value,
        border = if (isToday && !selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(
            // yazı boyutu büyükse çip de genişler ("Bugün", "1 Ara" kesilmesin)
            Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                .width((38f * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.6f)).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (isToday) "Bugün" else d.format(CHIP_WEEKDAY),
                fontSize = 10.sp,
                lineHeight = 12.sp,
                maxLines = 1,
            )
            Text(d.format(CHIP_DATE), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun LeagueSection(
    comp: Competition,
    list: List<Analysis>,
    closed: Boolean,
    live: Map<String, LiveScore>,
    goals: Map<String, GoalEvent>,
    liveRecs: Map<String, SimResult>,
    cards: Map<String, CardFlash>,
    penalties: Map<String, Boolean>,
    onToggle: (() -> Unit)?,
    onTable: () -> Unit,
    onOpen: (Analysis) -> Unit,
) {
    // başlıkta parantez içinde: Avrupa'da ortak tur, ligde günün haftası (ertelenen maç varsa en sık görülen hafta)
    val sharedStage = if (comp.domestic) {
        list.mapNotNull { it.stageLabel }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    } else {
        list.map { it.stageLabel }.distinct().singleOrNull()
    }
    val headerColor = if (comp.domestic) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer
    val headerText = if (comp.domestic) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
    SoftCard(Modifier.fillMaxWidth()) {
        Surface(color = headerColor, contentColor = headerText) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .weight(1f)
                        .clickable(onClick = onTable)
                        .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // lig adına dokununca puan durumu açılır; bütün maçlar aynı turdaysa tur bilgisi başlıkta küçük yazılır
                    if (!comp.domestic) {
                        CupLogo(comp, 20.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    // üstte lig adı (yer kaplayan hafta / maç sayısı altta küçük, böylece ad kesilmez)
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                comp.label.substringBefore(" ("),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            // dokununca puan durumu açıldığını gösteren küçük ok (yazı kalınlığı değişmez)
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Puan durumu",
                                modifier = Modifier.size(18.dp).alpha(0.7f),
                            )
                        }
                        val liveCount = list.count { live[it.key]?.state == "in" }
                        Text(
                            listOfNotNull(sharedStage, if (liveCount > 0) "$liveCount canlı" else null, "${list.size} maç").joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alpha(0.8f),
                        )
                    }
                }
                if (onToggle != null) {
                    // ok döndürülerek çevrilir (simge birden değişmez)
                    val turn by androidx.compose.animation.core.animateFloatAsState(if (closed) 180f else 0f, Motion.softSpring(), label = "ok")
                    IconButton(onClick = onToggle) {
                        Icon(
                            Icons.Filled.KeyboardArrowUp,
                            contentDescription = if (closed) "Maçları göster" else "Maçları gizle",
                            modifier = Modifier.graphicsLayer { rotationZ = turn },
                        )
                    }
                } else {
                    Spacer(Modifier.width(12.dp))
                }
            }
        }
        // lig bölümü yumuşakça açılıp kapanır
        androidx.compose.animation.AnimatedVisibility(
            visible = !closed,
            enter = androidx.compose.animation.expandVertically(Motion.softSpring(), expandFrom = Alignment.Top) +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(Motion.SHORT, delayMillis = 40)),
            exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(Motion.SHORT, easing = Motion.Emphasized), shrinkTowards = Alignment.Top) +
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)),
        ) {
            Column {
                list.forEachIndexed { i, a ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    key(a.key) { MatchRow(a, live[a.key], goals[a.key], liveRecs[a.key], cards[a.key], penalties[a.key], showStage = a.stageLabel != sharedStage) { onOpen(a) } }
                }
            }
        }
    }
}

private val LIVE_RED = Color(0xFFE53935)

private val GOAL_GLOW = Color(0xFF2E9D5B)
private val CARD_YELLOW = Color(0xFFFFD000)
private val CARD_RED = Color(0xFFE53935)

/**
 * Kompakt maç satırı: "Ev - Deplasman" yatay; solda saat / MS / canlı dakika, ortada "-" ya da skor.
 * Altında en güçlü öneri. Canlı maçta gol olunca satır parlar ve golü atan tarafta "GOL!" görünür.
 */
/** Maç listesinde bütün takım adları aynı boyutta; sığmayan ad kısaltılmaz, iki satıra bölünür */
private val TEAM_FONT = 13.sp

/**
 * Satırdaki takım adı (en çok 2 satır). Tek kelimesi sütuna sığmayan uzun adlarda ("Middlesbrough",
 * "Kaiserslautern") kelime ortadan bölünmesin diye yazı, en uzun kelime sığana kadar (en az 10 sp) küçülür.
 */
@Composable
private fun TeamName(name: String, bold: Boolean, textAlign: TextAlign, modifier: Modifier = Modifier) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 8)
        val density = androidx.compose.ui.platform.LocalDensity.current
        val maxPx = constraints.maxWidth
        // ölçüm yazının asıl stiliyle (temadaki harf aralığı dahil)
        val base = androidx.compose.material3.LocalTextStyle.current
        val size = remember(name, bold, maxPx, density, base) {
            val words = name.split(' ', '-').filter { it.isNotEmpty() }
            var sp = TEAM_FONT.value
            // alt sınır ekranda normal yazı boyutundaki en küçük hâl kadar (büyük yazı ayarında kelime ortadan bölünmesin)
            val floor = 10f / density.fontScale.coerceAtLeast(1f)
            // sığar: hiçbir kelime satırdan taşmaz ve adın tamamı en çok iki satıra girer
            fun fits(sp: Float): Boolean {
                val st = base.merge(fontSize = sp.sp, fontWeight = weight)
                if (words.any { measurer.measure(it, st, softWrap = false, maxLines = 1).size.width > maxPx }) return false
                return !measurer.measure(
                    name, st, maxLines = 2,
                    constraints = androidx.compose.ui.unit.Constraints(maxWidth = maxPx),
                ).hasVisualOverflow
            }
            if (maxPx != androidx.compose.ui.unit.Constraints.Infinity) {
                while (sp > floor && !fits(sp)) sp -= 0.5f
            }
            sp.sp
        }
        Text(
            name,
            fontSize = size,
            fontWeight = weight,
            textAlign = textAlign,
            maxLines = 2,
            lineHeight = 15.sp,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MatchRow(
    a: Analysis,
    live: LiveScore?,
    goal: GoalEvent?,
    liveSim: SimResult? = null,
    cardFlash: CardFlash? = null,
    penalty: Boolean? = null,
    /** tur bilgisi (ör. "Lig Aşaması · 6. hafta") satırda yazılsın mı (başlıkta yazıyorsa hayır) */
    showStage: Boolean = true,
    /** yarışma adı da yazılsın (farklı liglerin karıştığı listeler: Favoriler) */
    showComp: Boolean = false,
    onClick: () -> Unit,
) {
    val m = a.match
    val played = m?.played == true
    val isLive = !played && live?.state == "in"
    val liveDone = !played && live?.state == "post"
    val hs: Int? = if (played) m!!.homeGoals else if (isLive || liveDone) live!!.home else null
    val aws: Int? = if (played) m!!.awayGoals else if (isLive || liveDone) live!!.away else null
    // ESPN'de ertelenmiş / iptal edilmiş maç: saat yerine "Ert." yazılır
    val postponed = !played && !isLive && live?.postponed == true

    // gol efekti: skorun üzerinde "GOL!" iki kez görünüp kaybolur; aynı gol bir daha gösterilmez
    val flash = remember { Animatable(0f) }
    val golAlpha = remember { Animatable(0f) }
    // satır ekrana yerleşmeden (ör. listenin önceden hazırlanan kısmı) efekt "görüldü" sayılmasın
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(goal?.at, placed) {
        if (!placed) return@LaunchedEffect
        val g = goal ?: return@LaunchedEffect
        if (System.currentTimeMillis() - g.at < 60_000 && GoalSeen.first("${a.key}|${g.at}")) {
            repeat(2) {
                kotlinx.coroutines.coroutineScope {
                    launch { flash.animateTo(1f, tween(350)); flash.animateTo(0f, tween(550)) }
                    golAlpha.animateTo(1f, tween(250))
                    delay(450)
                    golAlpha.animateTo(0f, tween(250))
                }
                delay(150)
            }
        }
        golAlpha.snapTo(0f)
        flash.snapTo(0f)
    }
    // yeni kart: her kart için satır o kartın renginde yanıp söner
    val cardAnim = remember { Animatable(0f) }
    var cardColor by remember { mutableStateOf(CARD_YELLOW) }
    LaunchedEffect(cardFlash?.at, placed) {
        if (!placed) return@LaunchedEffect
        val cf = cardFlash
        // aynı kart için bir kez (maça girip çıkınca tekrar etmez)
        if (cf != null && System.currentTimeMillis() - cf.at < 60_000 && GoalSeen.first("card|${a.key}|${cf.at}")) {
            for (red in cf.reds) {
                cardColor = if (red) CARD_RED else CARD_YELLOW
                repeat(3) {
                    cardAnim.animateTo(1f, tween(220))
                    cardAnim.animateTo(0f, tween(380))
                }
            }
        }
        cardAnim.snapTo(0f)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(GOAL_GLOW.copy(alpha = 0.35f * flash.value))
            .background(cardColor.copy(alpha = 0.45f * cardAnim.value))
            .onGloballyPositioned { if (!placed && it.isAttached && it.size.height > 0) placed = true }
            .clickable(onClick = onClick)
            // ekran okuyucu: satır tek parça okunur (takımlar, durum, skor)
            .semantics(mergeDescendants = true) {
                val teams = "${Names.display(a.home)} - ${Names.display(a.away)}"
                contentDescription = when {
                    isLive -> "$teams, canlı, ${live!!.clock}, skor $hs - $aws"
                    played || liveDone -> "$teams, maç sonu $hs - $aws"
                    postponed -> "$teams, ertelendi"
                    else -> if (m?.timeTbd == true) "$teams, saati belli değil" else "$teams, saat ${m?.let { kickoffTime(it) }.orEmpty()}"
                }
                role = Role.Button
            }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        // sütun genişlikleri telefonun yazı boyutu ayarına göre ölçeklenir; takım adları sığmazsa küçülür
        val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(0.85f, 1.4f)
        val timeW = (40f * fs).dp
        val scoreW = (52f * fs).dp
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(timeW), contentAlignment = Alignment.CenterStart) {
                when {
                    isLive -> LiveClock(live!!.clock)
                    played || liveDone -> Text("MS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    postponed -> Text("Ert.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error, maxLines = 1)
                    // saati belli değilse boş (ortada zaten "v" var)
                    else -> Text(m?.takeIf { !it.timeTbd }?.let { kickoffTime(it) }.orEmpty(), style = MaterialTheme.typography.labelMedium)
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TeamName(
                        Names.display(a.home),
                        bold = hs != null && aws != null && hs > aws,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(5.dp))
                    TeamLogo(a.home, 18.dp)
                }
                if (isLive && penalty == true) PenaltyBadge()
            }
            Box(Modifier.width(scoreW), contentAlignment = Alignment.Center) {
                if (hs != null && aws != null) {
                    // skor yumuşak bir hap içinde: canlıda kırmızımsı, bitmiş maçta nötr
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (isLive) LIVE_RED.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.alpha(1f - golAlpha.value),
                    ) {
                        Text(
                            "$hs - $aws",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isLive) LIVE_RED else Color.Unspecified,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                } else {
                    // başlamamış maç: takımlar arasında "v"
                    Text("v", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (golAlpha.value > 0f) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = GOAL_GLOW,
                        contentColor = Color.White,
                        modifier = Modifier.alpha(golAlpha.value),
                    ) {
                        Text(
                            "GOL!",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamLogo(a.away, 18.dp)
                    Spacer(Modifier.width(5.dp))
                    TeamName(
                        Names.display(a.away),
                        bold = hs != null && aws != null && aws > hs,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (isLive && penalty == false) PenaltyBadge()
            }
            // soldaki saat sütununun karşılığı: skor satırın tam ortasında kalır (üyeler için favori yıldızı)
            Box(Modifier.width(timeW), contentAlignment = Alignment.CenterEnd) {
                val favs = LocalFavorites.current
                favs.toggle?.let { toggle ->
                    val on = a.key in favs.keys
                    FavStar(on, Modifier.size(30.dp), 19.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) { toggle(a) }
                }
            }
        }
        listOfNotNull(
            a.comp.title.substringBefore(" (").takeIf { showComp },
            a.stageLabel?.takeIf { showStage },
        ).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = timeW, top = 1.dp),
            )
        }
    }
}

/** Satırın altındaki öneri: tek satır, olasılık ve oran */
@Composable
private fun RecMini(r: Rec) {
    val bg = when (r.hit) {
        true -> ResultColors.win.copy(alpha = 0.18f)
        false -> ResultColors.loss.copy(alpha = 0.18f)
        null -> MaterialTheme.colorScheme.primaryContainer
    }
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(22.dp).background(tierColor(r.prob)))
            Spacer(Modifier.width(7.dp))
            Text(
                r.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                "  ${pct(r.prob)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = tierColor(r.prob),
                maxLines = 1,
            )
            Text(
                " · ${if (r.realOdds) "" else "~"}${dec(r.odds)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            r.hit?.let {
                Spacer(Modifier.width(4.dp))
                HitIcon(it, 15.dp)
            }
        }
    }
}

@Composable
fun HitIcon(hit: Boolean, size: Dp = 18.dp) {
    Icon(
        if (hit) Icons.Filled.Check else Icons.Filled.Close,
        contentDescription = if (hit) "Tuttu" else "Tutmadı",
        tint = if (hit) ResultColors.win else ResultColors.loss,
        modifier = Modifier.size(size),
    )
}

/** En güçlü öneri: belirgin kutu. Oynanmış maçta tuttuysa yeşil tik, tutmadıysa kırmızı çarpı. */
@Composable
fun MainPickPill(rec: Rec, played: Boolean) {
    val hit = rec.hit
    val bg = when (hit) {
        true -> ResultColors.win.copy(alpha = 0.18f)
        false -> ResultColors.loss.copy(alpha = 0.18f)
        null -> MaterialTheme.colorScheme.primaryContainer
    }
    Surface(shape = RoundedCornerShape(10.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (played) "Tahminimiz" else "En güçlü tahmin",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    rec.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(pct(rec.prob), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                if (ODDS_VISIBLE) Text(
                    oddsText(rec),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (hit != null) {
                Spacer(Modifier.width(8.dp))
                HitIcon(hit, 24.dp)
            }
        }
    }
}

fun oddsText(r: Rec): String = if (r.realOdds) "oran ${dec(r.odds)}" else "oran ~${dec(r.odds)}"

/** Diğer öneriler: olasılığı yüksek olanlar daha belirgin. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventChips(recs: List<Rec>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        recs.forEach { r ->
            val strong = r.prob >= 0.6
            val bg = when (r.hit) {
                true -> ResultColors.win.copy(alpha = 0.14f)
                false -> ResultColors.loss.copy(alpha = 0.14f)
                null -> if (strong) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
            }
            Surface(shape = RoundedCornerShape(8.dp), color = bg) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.label, style = MaterialTheme.typography.labelMedium)
                    Text(
                        "  ${pct(r.prob)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (strong) FontWeight.ExtraBold else FontWeight.SemiBold,
                    )
                    r.hit?.let {
                        Spacer(Modifier.width(4.dp))
                        HitIcon(it, 15.dp)
                    }
                }
            }
        }
    }
}

/** Golden sonra skorun yanıp sönmesi için saydamlık değeri (1 = normal) */
@Composable
fun rememberGoalBlink(goal: GoalEvent?, key: String = ""): Float {
    val blink = remember { Animatable(1f) }
    LaunchedEffect(goal?.at) {
        // aynı gol için bir kez (sayfaya geri dönünce tekrar etmez)
        if (goal != null && System.currentTimeMillis() - goal.at < 60_000 && GoalSeen.first("blink|$key|${goal.at}")) {
            repeat(2) {
                blink.animateTo(0.1f, tween(260))
                blink.animateTo(1f, tween(260))
            }
        }
    }
    return blink.value
}

/** Gösterilen gol ve kart efektleri (uygulama açıkken aynı olay ikinci kez canlandırılmaz) */
object GoalSeen {
    private val seen = java.util.Collections.synchronizedSet(HashSet<String>())
    /** İlk kez görülüyorsa true döner ve işaretler */
    fun first(key: String): Boolean = seen.add(key)
}

/** Üyenin favori maçları ve favorileme işlemi (üye değilse toggle null: yıldız gösterilmez) */
class FavState(val keys: Set<String>, val toggle: ((Analysis) -> Unit)?)

val LocalFavorites = androidx.compose.runtime.compositionLocalOf { FavState(emptySet(), null) }

/** Listenin başındaki Favoriler bölümü */
@Composable
private fun FavoritesSection(
    list: List<Analysis>,
    live: Map<String, LiveScore>,
    goals: Map<String, GoalEvent>,
    liveRecs: Map<String, SimResult>,
    cards: Map<String, CardFlash>,
    penalties: Map<String, Boolean>,
    onOpen: (Analysis) -> Unit,
    onAll: (() -> Unit)? = null,
) {
    SoftCard(Modifier.fillMaxWidth()) {
        Surface(color = Color(0xFF5A4A12), contentColor = Color(0xFFFFE08A)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Favoriler", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                val liveCount = list.count { live[it.key]?.state == "in" }
                Text(if (liveCount > 0) "$liveCount canlı • ${list.size} maç" else "${list.size} maç", style = MaterialTheme.typography.labelMedium)
                if (onAll != null) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Tümü ›",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClickLabel = "Bütün favori maçları göster", onClick = onAll)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
        }
        list.forEachIndexed { i, a ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
            key(a.key) { MatchRow(a, live[a.key], goals[a.key], liveRecs[a.key], cards[a.key], penalties[a.key], showStage = true, showComp = true) { onOpen(a) } }
        }
    }
}

/** Canlı maç dakikası: sondaki ' işareti yavaşça yanıp söner (maçın sürdüğünü hissettirir) */
@Composable
private fun LiveClock(clock: String) {
    val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "canlı").animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(800, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "dakika",
    )
    val tick = clock.endsWith("'")
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            append(if (tick) clock.dropLast(1) else clock)
            if (tick) withStyle(androidx.compose.ui.text.SpanStyle(color = LIVE_RED.copy(alpha = pulse))) { append("'") }
        },
        style = MaterialTheme.typography.labelMedium,
        color = LIVE_RED,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
    )
}
