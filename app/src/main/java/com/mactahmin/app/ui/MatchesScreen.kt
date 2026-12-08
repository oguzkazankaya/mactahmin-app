package com.mactahmin.app.ui

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.animateScrollBy
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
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
    // sayfa yeniden kurulunca (ör. kenardan geri kaydırırken altta) son liste hemen gösterilir: iskelet çizilirse
    // liste kısalıp kaydırma konumu başa dönüyordu
    val keep = remember(engine) {
        arrayOfNulls<Triple<LocalDate, List<Analysis>, List<Analysis>>>(1).also { k ->
            dayListCache?.let { (e, t) -> if (e === engine) k[0] = t }
        }
    }
    loaded?.takeIf { it.first == day }?.let { keep[0] = it; dayListCache = engine to it }
    val shown = keep[0]
    val stale = shown != null && shown?.first != day
    val analyses = shown?.second
    val carried = shown?.third.orEmpty().filter { live[it.key]?.state == "in" }
    val fav = LocalFavorites.current
    // favori takımların ve favori maçlar listenin başında ayrı bölümde, lig bölümlerinde tekrar görünmez;
    // favori ligler ve turnuvalar en üstte sıralanır
    val isLiveNow: (Analysis) -> Boolean = { live[it.key]?.state == "in" && it.match?.played != true }
    val liveTotal = (carried + analyses.orEmpty()).count(isLiveNow)
    val showLiveOnly = onlyLive && liveTotal > 0
    val favList = (carried + analyses.orEmpty()).filter { fav.isFav(it) && (!showLiveOnly || isLiveNow(it)) }.sortedBy { it.match?.kickoff }
    // sıra: Avrupa kupalarındaki Türk takımları (kupa başına ayrı başlık), Avrupa kupaları, favori ligler, diğerleri
    val allGroups = remember(analyses, carried, fav.teams, fav.matches, fav.comps) {
        (carried + analyses.orEmpty()).filter { !fav.isFav(it) }
            .groupBy { ListGroup(it.comp, engine.turkishEuro(it)) }
            .toSortedMap(
                compareBy<ListGroup> { !it.turkish }.thenBy { !it.comp.euro }.thenBy { it.comp.code !in fav.comps }.thenBy { it.comp.ordinal },
            )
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

    Box(Modifier.fillMaxSize()) {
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
            // kenar boşlukları dar: maç satırında yan yana iki takım adına yer kalsın
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (analyses == null) {
                // yüklenirken dönen simge yerine listenin silik bir taslağı
                items(3, key = { "iskelet$it" }) { SkeletonCard(rows = 3 - it % 2) }
            } else if (groups.isEmpty() && favList.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        androidx.compose.material.icons.Icons.Filled.DateRange,
                        "Bu tarihte maç yok",
                        "Başka bir güne geçmek için üstteki günlere dokun ya da listeyi yana kaydır. Bugüne dönmek için en üstteki logoya dokun.",
                    )
                }
            } else {
                // küçük araç satırı: yalnızca canlı maçlar (bugüne dönüş: üst çubuktaki logoya dokunmak)
                if (liveTotal > 0) {
                    item(key = "araclar") {
                        ListTools(
                            liveTotal = liveTotal,
                            onlyLive = showLiveOnly,
                            onOnlyLive = onOnlyLive,
                        )
                    }
                }
                if (favList.isNotEmpty()) {
                    item(key = "favoriler") {
                        Box(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)) { FavoritesSection(favList, live, goals, liveRecs, cards, penalties, onOpen, onAllFavorites) }
                    }
                }
                groups.forEach { (g, list) ->
                    val comp = g.comp
                    // yalnızca canlı maçlar gösterilirken daraltılmış lig de açık görünür
                    val closed = g.code in collapsed && !showLiveOnly
                    item(key = "g${g.code}") {
                        // lig favoriye eklenip çıkarılınca bölüm kaymadan hemen yeni yerine geçer (animasyon yok)
                        Box {
                        LeagueSection(
                            comp = comp,
                            list = list,
                            closed = closed,
                            turkish = g.turkish,
                            live = live,
                            goals = goals,
                            liveRecs = liveRecs,
                            cards = cards,
                            penalties = penalties,
                            // canlı süzgeçte daraltma görünmez: düğme gizli (kayıtlı durum farkında olmadan değişmesin)
                            onToggle = if (showLiveOnly) null else { { onToggle(g.code) } },
                            onTable = { onTable(comp) },
                            onOpen = onOpen,
                            favorite = comp.code in fav.comps,
                            // Türk takımları başlığında yıldız yok (favori lig kupanın kendi başlığında)
                            // liste olduğu yerde kalır: kaydırma konumu lig anahtarına bağlı kalsaydı ekran
                            // yerini değiştiren ligle birlikte aşağı / yukarı giderdi
                            onFavorite = fav.toggleComp?.takeIf { !g.turkish }?.let { t ->
                                {
                                    listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                                    t(comp)
                                }
                            },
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
}

/** Liste üstündeki küçük araçlar: "Canlı (n)" süzgeci (yalnızca canlı maç varken). Favoriler listenin başında. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ListTools(
    liveTotal: Int,
    onlyLive: Boolean,
    onOnlyLive: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (liveTotal > 0) {
                SoftChip(
                    "Canlı ($liveTotal)",
                    { onOnlyLive(!onlyLive) },
                    selected = onlyLive,
                    leading = { Box(Modifier.size(8.dp).background(LIVE_RED, androidx.compose.foundation.shape.CircleShape)) },
                )
            }
        }
    }
}

@Composable
private fun DateBar(engine: Engine, day: LocalDate, onDay: (LocalDate) -> Unit) {
    val days = remember(engine) { engine.calendar.keys.toList() }
    val prev = engine.calendar.lowerKey(day)
    val next = engine.calendar.higherKey(day)
    val strip = rememberLazyListState()
    // seçili gün şeridin ortasında (uçlarda şerit kenara dayanır; site list.js placeStrip ile aynı)
    LaunchedEffect(day, days) {
        if (days.isEmpty()) return@LaunchedEffect
        val i = days.indexOf(day).takeIf { it >= 0 } ?: days.indexOfFirst { it.isAfter(day) }.coerceAtLeast(0)
        // ilk açılışta şerit ölçülene kadar beklenir
        snapshotFlow { strip.layoutInfo.viewportSize.width }.first { it > 0 }
        fun delta(): Int? = strip.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }?.let { item ->
            val info = strip.layoutInfo
            item.offset + item.size / 2 - (info.viewportStartOffset + info.viewportEndOffset) / 2
        }
        val d = delta()
        if (d != null) {
            strip.animateScrollBy(d.toFloat())
        } else {
            strip.scrollToItem(i)
            delta()?.let { strip.scrollBy(it.toFloat()) }
        }
    }
    // tek satırlık kompakt tarih seçici: ‹ [gün şeridi] ›
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).tutorialTarget("days"), verticalAlignment = Alignment.CenterVertically) {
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

/** Maç listesinde bir bölüm: yarışma, ya da Avrupa kupasında Türk takımlarının maçları ("Türk takımları" başlığı) */
private data class ListGroup(val comp: Competition, val turkish: Boolean) {
    /** daraltma kaydının anahtarı (Türk takımları bölümü kupanın kendi bölümünden ayrı) */
    val code: String get() = if (turkish) "TR-" + comp.code else comp.code
}

@Composable
private fun LeagueSection(
    comp: Competition,
    list: List<Analysis>,
    closed: Boolean,
    /** Avrupa kupasında Türk takımlarının maçları: başlık "Türk takımları", altında kupanın adı; dokununca kupanın tablosu / ağacı */
    turkish: Boolean = false,
    live: Map<String, LiveScore>,
    goals: Map<String, GoalEvent>,
    liveRecs: Map<String, SimResult>,
    cards: Map<String, CardFlash>,
    penalties: Map<String, Boolean>,
    onToggle: (() -> Unit)?,
    onTable: () -> Unit,
    onOpen: (Analysis) -> Unit,
    favorite: Boolean = false,
    onFavorite: (() -> Unit)? = null,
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
                        // hazırlık maçlarının puan durumu yok
                        .then(if (comp != Competition.FRI) Modifier.clickable(onClick = onTable) else Modifier)
                        .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // lig adına dokununca puan durumu açılır; bütün maçlar aynı turdaysa tur bilgisi başlıkta küçük yazılır
                    // Avrupa kupası: logo + ad; ülke yarışması: "bayrak Ülke - Lig" (lig logosu yok)
                    if (comp.country == null) {
                        CupLogo(comp, 20.dp)
                        if (com.mactahmin.app.data.MediaSwitch.logos) Spacer(Modifier.width(6.dp))
                    }
                    // üstte lig adı (yer kaplayan hafta / maç sayısı altta küçük, böylece ad kesilmez)
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (turkish) Text(
                                "${Competition.T1.flag} Türk takımları",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            else CompTitle(comp, Modifier.weight(1f, fill = false), MaterialTheme.typography.titleSmall, showLogo = false)
                            // dokununca puan durumu açıldığını gösteren küçük ok (yazı kalınlığı değişmez; hazırlık maçlarında yok)
                            if (comp != Competition.FRI) Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Puan durumu",
                                modifier = Modifier.size(18.dp).alpha(0.7f),
                            )
                        }
                        val liveCount = list.count { live[it.key]?.state == "in" }
                        Text(
                            listOfNotNull(
                                // Türk takımları: altta kupanın adı ("UEFA" öneki yer kaplamasın)
                                if (turkish) comp.title.removePrefix("UEFA ") else null,
                                sharedStage, if (liveCount > 0) "$liveCount canlı" else null, "${list.size} maç",
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alpha(0.8f),
                        )
                    }
                }
                // lig / turnuva favori yıldızı: favoriler maç listesinde en üstte sıralanır
                if (onFavorite != null) {
                    FavStar(favorite, Modifier.size(40.dp), 20.dp, headerText.copy(alpha = 0.55f), onClick = onFavorite)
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

private val CARD_YELLOW = Color(0xFFFFD000)
private val CARD_RED = Color(0xFFE53935)

/**
 * Kompakt maç satırı: solda saat / MS / canlı dakika, takımlar yan yana (ev sahibi, ortada skor ya da "v", deplasman), sağda yıldız.
 * Canlı maçta gol olunca (satır ekrandaysa) satırın üstünde 1,5 saniye gol kartı görünür ([GoalOverlay]).
 */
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
    // ertelenmiş / iptal edilmiş maç: saat yerine "Ert." yazılır
    val postponed = !played && !isLive && live?.postponed == true

    // satır ekrana yerleşmeden (ör. listenin önceden hazırlanan kısmı) efekt "görüldü" sayılmasın
    var placed by remember { mutableStateOf(false) }
    val rowFx = rememberGoalFx(goal, "satir|" + a.key, ready = placed, alert = LocalMatchAlerts.current[a.key])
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

    // ekranda görünen maçın golü: alttan çıkan gol kartının aynısı satırın üstünde, aynı yerde (satır yer değiştirmez)
    Box(Modifier.fillMaxWidth().markOnScreen(a.key).tutorialTarget("match", a.key)) {
    Column(
        Modifier
            .fillMaxWidth()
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
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        // solda saat / durum (MS, canlı dakika, Ert.), takımlar yan yana, ortada skor ya da "v". Takım adları tek satırda,
        // her yazı boyutu ayarında tek ölçüde: tam ad sığmazsa kısa ad, o da sığmazsa sonu "…" (TeamNameText kuralı)
        val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(0.85f, 1.4f)
        val timeW = (44f * fs).dp
        val finished = (played || liveDone) && hs != null && aws != null
        val homeWon = finished && hs!! > aws!!
        val awayWon = finished && aws!! > hs!!
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(timeW), contentAlignment = Alignment.CenterStart) {
                when {
                    isLive -> LiveClock(live!!.clock)
                    played || liveDone -> Text("MS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    postponed -> Text("Ert.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error, maxLines = 1)
                    // saati belli değilse boş
                    else -> Text(m?.takeIf { !it.timeTbd }?.let { kickoffTime(it) }.orEmpty(), style = MaterialTheme.typography.labelMedium)
                }
            }
            // yan yana düzen (kullanıcı isteği): ev sahibi sağa yaslı (ad + arma), ortada skor, deplasman sola yaslı
            TeamLine(a.home, home = true, emphasis = homeWon || (isLive && hs != null && aws != null && hs > aws), dim = awayWon,
                penalty = isLive && penalty == true, reds = if (isLive || liveDone) redCards(live, true) else 0, modifier = Modifier.weight(1f))
            Box(Modifier.padding(horizontal = 3.dp).widthIn(min = (36f * fs).dp), contentAlignment = Alignment.Center) {
                if (hs != null && aws != null) ScorePill(hs, aws, isLive, finished)
                else Text("v", style = TeamType.list, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            TeamLine(a.away, home = false, emphasis = awayWon || (isLive && hs != null && aws != null && aws > hs), dim = homeWon,
                penalty = isLive && penalty == false, reds = if (isLive || liveDone) redCards(live, false) else 0, modifier = Modifier.weight(1f))
            // favori yıldızı (üyelik gerekmez): favori takımın maçında hep dolu
            val fav = LocalFavorites.current
            fav.toggleMatch?.let { toggle -> RowStar(fav.isFav(a), Modifier.tutorialTarget("star", a.key)) { toggle(a) } }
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
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(start = timeW, end = 34.dp, top = 3.dp),
            )
        }
    }
    if (isLive) GoalOverlay(rowFx, a.home, a.away, live, compact = true, modifier = Modifier.matchParentSize(), shape = androidx.compose.ui.graphics.RectangleShape)
    }
}

/**
 * Maç satırında bir takım: arma (22dp) + ad ([TeamType.list]); ev sahibinde ad sağa yaslı ve arma skora bitişik,
 * deplasmanda arma skora bitişik ve ad sola yaslı. Kazanan yarı kalın, kaybeden soluk; kırmızı kart ve bekleyen
 * penaltı adın skordan uzak yanında (gol kutlaması satırın üstündeki gol kartında: [GoalOverlay]).
 */
@Composable
private fun TeamLine(team: String, home: Boolean, emphasis: Boolean, dim: Boolean, penalty: Boolean, reds: Int = 0, modifier: Modifier = Modifier) {
    val badges: @Composable () -> Unit = {
        if (reds > 0) {
            if (!home) Spacer(Modifier.width(6.dp))
            RedCardsBadge(reds)
            if (home) Spacer(Modifier.width(6.dp))
        }
        if (penalty) {
            if (!home) Spacer(Modifier.width(6.dp))
            PenaltyBadge()
            if (home) Spacer(Modifier.width(6.dp))
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (home) Arrangement.End else Arrangement.Start) {
        if (home) badges()
        if (!home) { TeamLogo(team, 22.dp); Spacer(Modifier.width(6.dp)) }
        TeamNameText(
            team,
            Modifier.weight(1f, fill = false),
            style = TeamType.list,
            fontWeight = if (emphasis) TeamType.emphasis else null,
            textAlign = if (home) androidx.compose.ui.text.style.TextAlign.End else null,
            color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
        )
        if (home) { Spacer(Modifier.width(6.dp)); TeamLogo(team, 22.dp) }
        if (!home) badges()
    }
}

/** Satırın ortasındaki skor: "2 - 1" yumuşak bir hap içinde (canlıda kırmızımsı) */
@Composable
private fun ScorePill(hs: Int, aws: Int, isLive: Boolean, finished: Boolean) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (isLive) LIVE_RED.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            val digit: @Composable (Int, Boolean) -> Unit = { v, win ->
                Text(
                    "$v",
                    style = TeamType.list.copy(fontWeight = if (win || isLive) FontWeight.ExtraBold else FontWeight.SemiBold),
                    color = when {
                        isLive -> LIVE_RED
                        finished && !win && hs != aws -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    softWrap = false,
                )
            }
            digit(hs, hs > aws)
            Text(" - ", style = TeamType.list, color = if (isLive) LIVE_RED else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
            digit(aws, aws > hs)
        }
    }
}

/** Canlı maçta tarafın gördüğü kırmızı kart sayısı */
fun redCards(live: LiveScore?, home: Boolean): Int =
    live?.events?.count { it.kind == com.mactahmin.app.core.EventKind.RED && it.home == home } ?: 0

/**
 * Takım adının yanında sabit kırmızı kart simgesi: bir kartta düz kart, iki ve fazlasında kartın içinde sayı.
 * Ölçü yazı boyutu ayarından bağımsız (kart simgesi gibi).
 */
@Composable
fun RedCardsBadge(count: Int, height: Dp = 14.dp) {
    if (count <= 0) return
    val d = androidx.compose.ui.platform.LocalDensity.current
    Box(
        Modifier
            .size(width = height * (if (count > 1) 0.86f else 0.72f), height = height)
            .background(CARD_RED, RoundedCornerShape(2.5.dp))
            .semantics { contentDescription = if (count > 1) "$count kırmızı kart" else "Kırmızı kart" },
        contentAlignment = Alignment.Center,
    ) {
        if (count > 1) {
            val fs = with(d) { (height * 0.72f).toSp() }
            Text("$count", fontSize = fs, lineHeight = fs, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1, softWrap = false)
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


/** Gösterilen gol ve kart efektleri (uygulama açıkken aynı olay ikinci kez canlandırılmaz) */
object GoalSeen {
    private val seen = java.util.Collections.synchronizedSet(HashSet<String>())
    /** İlk kez görülüyorsa true döner ve işaretler */
    fun first(key: String): Boolean = seen.add(key)
}

/**
 * Favoriler (üyelik gerekmez): takımlar (maçları listenin başındaki Favoriler bölümünde, bildirimleri hep açık),
 * tek tek favorilenen maçlar ([matches], maç anahtarı) ve ligler / turnuvalar (yarışma kodu; maç listesinde en üstte).
 * [toggleComp] null ise lig başlıklarında, [toggleMatch] null ise maç satırlarında yıldız gösterilmez.
 */
class FavState(
    val teams: Set<String>,
    val comps: Set<String> = emptySet(),
    val matches: Set<String> = emptySet(),
    val toggleMatch: ((Analysis) -> Unit)? = null,
    val toggleComp: ((Competition) -> Unit)? = null,
) {
    fun isTeamMatch(a: Analysis) = a.home in teams || a.away in teams
    /** Favoriler bölümünde mi: favori takımın maçı ya da tek tek favorilenmiş maç */
    fun isFav(a: Analysis) = isTeamMatch(a) || a.key in matches
}

val LocalFavorites = androidx.compose.runtime.compositionLocalOf { FavState(emptySet()) }

/** Maç satırındaki küçük favori yıldızı (satır yüksekliğini büyütmez); dokununca hafif titreşim ve zıplama */
@Composable
private fun RowStar(on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val bounce = remember { Animatable(1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(on) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        bounce.snapTo(0.6f)
        bounce.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium))
    }
    Box(
        modifier
            .padding(start = 4.dp)
            .size(34.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .clickable(onClickLabel = if (on) "Favorilerden çıkar" else "Favorilerime ekle") {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (on) Icons.Filled.Star else androidx.compose.ui.graphics.vector.ImageVector.vectorResource(com.mactahmin.app.R.drawable.ic_star_border),
            contentDescription = if (on) "Favorilerden çıkar" else "Favorilerime ekle",
            tint = if (on) Color(0xFFFFC107) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(20.dp).graphicsLayer { scaleX = bounce.value; scaleY = bounce.value },
        )
    }
}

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

/** son hazırlanan maç günü listesi (motor başına; sayfa yeniden kurulunca iskelet yerine hemen gösterilir) */
@Volatile private var dayListCache: Pair<Engine, Triple<LocalDate, List<Analysis>, List<Analysis>>>? = null
