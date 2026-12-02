package com.mactahmin.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.LiveSim
import com.mactahmin.app.core.SimResult
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mactahmin.app.core.Rec
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.graphics.Color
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

private val FULL_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", TR)
private val CHIP_WEEKDAY = DateTimeFormatter.ofPattern("EEE", TR)
private val CHIP_DATE = DateTimeFormatter.ofPattern("d MMM", TR)

@Composable
fun MatchesScreen(
    engine: Engine,
    day: LocalDate,
    onDay: (LocalDate) -> Unit,
    collapsed: Set<String>,
    onToggle: (String) -> Unit,
    onSetAll: (Boolean, Collection<String>) -> Unit,
    listState: LazyListState,
    onOpen: (Analysis) -> Unit,
    live: Map<String, LiveScore>,
    goals: Map<String, GoalEvent>,
    onTable: (Competition) -> Unit,
    liveRecs: Map<String, SimResult> = emptyMap(),
    cards: Map<String, CardFlash> = emptyMap(),
    penalties: Map<String, Boolean> = emptyMap(),
) {
    val scope = rememberCoroutineScope()
    val changeDay: (LocalDate) -> Unit = { d ->
        onDay(d)
        scope.launch { listState.scrollToItem(0) }
    }
    val loaded by produceState<Pair<LocalDate, List<Analysis>>?>(null, engine, day) {
        value = day to withContext(Dispatchers.Default) { engine.dayAnalyses(day) }
    }
    val analyses = loaded?.takeIf { it.first == day }?.second
    val groups = remember(analyses) { analyses.orEmpty().groupBy { it.comp } }

    Column(Modifier.fillMaxSize()) {
        DateBar(engine, day, changeDay)
        HorizontalDivider()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (analyses == null) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            } else if (groups.isEmpty()) {
                item(key = "empty") { InfoCard("Bu tarihte listelenmiş maç yok.") }
            } else {
                item(key = "summary") {
                    val codes = groups.keys.map { it.code }
                    val allClosed = codes.all { it in collapsed }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val judged = analyses.mapNotNull { it.sim.best }.filter { it.hit != null }
                        if (judged.isNotEmpty()) {
                            val hits = judged.count { it.hit == true }
                            HitIcon(true, 16.dp)
                            Text(
                                " $hits/${judged.size} öneri tuttu  ",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            "${analyses.size} maç • ${groups.size} turnuva",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(start = 4.dp),
                        )
                        TextButton(onClick = { onSetAll(!allClosed, codes) }) {
                            Text(if (allClosed) "Tümünü aç" else "Tümünü kapat")
                        }
                    }
                }
                groups.forEach { (comp, list) ->
                    val closed = comp.code in collapsed
                    item(key = "g${comp.code}") {
                        LeagueSection(
                            comp = comp,
                            list = list,
                            closed = closed,
                            live = live,
                            goals = goals,
                            liveRecs = liveRecs,
                            cards = cards,
                            penalties = penalties,
                            onToggle = { onToggle(comp.code) },
                            onTable = { onTable(comp) },
                            onOpen = onOpen,
                        )
                    }
                }
            }
            val lastFixture = engine.lastDomesticFixtureDay
            if (lastFixture != null && day.isAfter(lastFixture)) {
                item(key = "note") {
                    Text(
                        "Lig fikstürleri veri kaynağında yalnızca önümüzdeki birkaç gün için yayınlanır; " +
                            "bu tarihte şimdilik yalnızca Avrupa kupası maçları görünür.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
            item(key = "updated") {
                val upd = updatedLabel(engine.data.updated)
                Text(
                    buildString {
                        if (upd != null) append("Veriler: $upd")
                        if (engine.data.offline) append(" • çevrimdışı (kayıtlı veri)")
                        engine.data.verifySummary?.split("|")?.map { it.trim() }?.let { parts ->
                            if (parts.size >= 3) {
                                val at = updatedLabel(parts[0].replace("Z", ":00Z"))
                                append("\nDoğrulama")
                                if (at != null) append(" ($at)")
                                append(": ${parts[1]}, ${parts[2].substringBefore(" (")}")
                            }
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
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
    LaunchedEffect(day, days) {
        val i = days.indexOf(day).takeIf { it >= 0 } ?: days.indexOfFirst { it.isAfter(day) }.coerceAtLeast(0)
        strip.animateScrollToItem((i - 2).coerceAtLeast(0))
    }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(enabled = prev != null, onClick = { prev?.let(onDay) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Önceki gün")
            }
            Column(
                Modifier
                    .weight(1f)
                    .clickable { onDay(engine.defaultDay()) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(dayLabel(day, engine.today), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (day == engine.today) day.format(FULL_DATE) else "${day.format(FULL_DATE)} • bugüne dönmek için dokun",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            IconButton(enabled = next != null, onClick = { next?.let(onDay) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Sonraki gün")
            }
        }
        LazyRow(
            state = strip,
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(days, key = { it.toString() }) { d -> DayChip(d, d == day, d == engine.today, engine.calendar[d]?.size ?: 0) { onDay(d) } }
        }
    }
}

@Composable
private fun DayChip(d: LocalDate, selected: Boolean, isToday: Boolean, count: Int, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        border = if (isToday && !selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp).width(44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (isToday) "Bugün" else d.format(CHIP_WEEKDAY),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
            Text(d.format(CHIP_DATE), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("$count maç", style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
    onToggle: () -> Unit,
    onTable: () -> Unit,
    onOpen: (Analysis) -> Unit,
) {
    val headerColor = if (comp.domestic) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer
    val headerText = if (comp.domestic) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
    Card(Modifier.fillMaxWidth()) {
        Surface(color = headerColor, contentColor = headerText) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .weight(1f)
                        .clickable(onClick = onTable)
                        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(comp.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "  Puan durumu ›",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                    )
                    val liveCount = list.count { live[it.key]?.state == "in" }
                    Text(
                        if (liveCount > 0) "$liveCount canlı • ${list.size} maç" else "${list.size} maç",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                IconButton(onClick = onToggle) {
                    Icon(
                        if (closed) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                        contentDescription = if (closed) "Maçları göster" else "Maçları gizle",
                    )
                }
            }
        }
        if (!closed) {
            list.forEachIndexed { i, a ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                MatchRow(a, live[a.key], goals[a.key], liveRecs[a.key], cards[a.key], penalties[a.key]) { onOpen(a) }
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
@Composable
fun MatchRow(
    a: Analysis,
    live: LiveScore?,
    goal: GoalEvent?,
    liveSim: SimResult? = null,
    cardFlash: CardFlash? = null,
    penalty: Boolean? = null,
    onClick: () -> Unit,
) {
    val m = a.match
    val played = m?.played == true
    val isLive = !played && live?.state == "in"
    val liveDone = !played && live?.state == "post"
    val hs: Int? = if (played) m!!.homeGoals else if (isLive || liveDone) live!!.home else null
    val aws: Int? = if (played) m!!.awayGoals else if (isLive || liveDone) live!!.away else null

    // gol efekti
    val flash = remember { Animatable(0f) }
    var badge by remember { mutableStateOf(false) }
    LaunchedEffect(goal?.at) {
        if (goal != null && System.currentTimeMillis() - goal.at < 60_000) {
            badge = true
            repeat(4) {
                flash.animateTo(1f, tween(300))
                flash.animateTo(0f, tween(500))
            }
            delay((60_000 - (System.currentTimeMillis() - goal.at)).coerceAtLeast(0))
            badge = false
        }
    }
    val scoreBlink = rememberGoalBlink(goal)
    // yeni kart: her kart için satır o kartın renginde yanıp söner
    val cardAnim = remember { Animatable(0f) }
    var cardColor by remember { mutableStateOf(CARD_YELLOW) }
    LaunchedEffect(cardFlash?.at) {
        val cf = cardFlash
        if (cf != null && System.currentTimeMillis() - cf.at < 60_000) {
            for (red in cf.reds) {
                cardColor = if (red) CARD_RED else CARD_YELLOW
                repeat(3) {
                    cardAnim.animateTo(1f, tween(220))
                    cardAnim.animateTo(0f, tween(380))
                }
            }
        }
    }
    val homeGoalBadge = badge && goal?.homeScored == true
    val awayGoalBadge = badge && goal?.homeScored == false

    Column(
        Modifier
            .fillMaxWidth()
            .background(GOAL_GLOW.copy(alpha = 0.35f * flash.value))
            .background(cardColor.copy(alpha = 0.45f * cardAnim.value))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(44.dp), contentAlignment = Alignment.CenterStart) {
                when {
                    isLive -> Text(live!!.clock, style = MaterialTheme.typography.labelMedium, color = LIVE_RED, fontWeight = FontWeight.Bold, maxLines = 1)
                    played || liveDone -> Text("MS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> Text(m?.kickoff?.format(HOUR_MIN).orEmpty(), style = MaterialTheme.typography.labelMedium)
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (homeGoalBadge) GoalBadge()
                    Text(
                        Names.display(a.home),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (hs != null && aws != null && hs > aws) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isLive && penalty == true) PenaltyBadge()
            }
            Box(Modifier.width(58.dp), contentAlignment = Alignment.Center) {
                if (hs != null && aws != null) {
                    Text(
                        "$hs - $aws",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isLive) LIVE_RED else Color.Unspecified,
                        modifier = Modifier.alpha(scoreBlink),
                    )
                } else {
                    Text("-", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Names.display(a.away),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (hs != null && aws != null && aws > hs) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (awayGoalBadge) GoalBadge()
                }
                if (isLive && penalty == false) PenaltyBadge()
            }
        }
        Row(Modifier.padding(start = 44.dp, top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            val rec = when {
                isLive -> liveSim?.best
                liveDone -> a.sim.best?.let { LiveSim.judge(listOf(it), live!!).first() }
                else -> a.sim.best
            }
            if (isLive && rec != null) {
                Text("CANLI ", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = LIVE_RED)
            }
            rec?.let { RecMini(it) }
            a.stageLabel?.let {
                Text(
                    "  $it",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun GoalBadge() {
    Surface(shape = RoundedCornerShape(4.dp), color = GOAL_GLOW, contentColor = Color.White, modifier = Modifier.padding(horizontal = 4.dp)) {
        Text("GOL!", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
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
                    if (played) "ÖNERİMİZ" else "EN GÜÇLÜ ÖNERİ",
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
                Text(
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
fun rememberGoalBlink(goal: GoalEvent?): Float {
    val blink = remember { Animatable(1f) }
    LaunchedEffect(goal?.at) {
        if (goal != null && System.currentTimeMillis() - goal.at < 60_000) {
            repeat(8) {
                blink.animateTo(0.1f, tween(260))
                blink.animateTo(1f, tween(260))
            }
        }
    }
    return blink.value
}
