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
import com.mactahmin.app.core.Rec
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
                    item(key = "h${comp.code}") {
                        LeagueHeader(comp, list.size, list.count { it.match?.played == true }, closed) { onToggle(comp.code) }
                    }
                    if (!closed) {
                        items(list, key = { it.key }) { a -> MatchCard(a, showLeague = false) { onOpen(a) } }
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
private fun LeagueHeader(comp: Competition, count: Int, played: Int, closed: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (comp.domestic) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = if (comp.domestic) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(comp.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(
                if (played > 0) "$count maç • $played bitti" else "$count maç",
                style = MaterialTheme.typography.labelMedium,
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                if (closed) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                contentDescription = if (closed) "Göster" else "Gizle",
            )
        }
    }
}

@Composable
fun MatchCard(a: Analysis, showLeague: Boolean = true, onClick: () -> Unit) {
    val p = a.prediction
    val m = a.match
    val played = m?.played == true
    val top = p.likelyScore
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showLeague) {
                    LeagueTag(a.comp)
                    Spacer(Modifier.width(6.dp))
                }
                a.stageLabel?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    if (played) "Bitti" else m?.kickoff?.format(HOUR_MIN).orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (played) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Names.display(a.home),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (played && m!!.homeGoals!! > m.awayGoals!!) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp)) {
                    if (played) {
                        Box(
                            Modifier
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "${m!!.homeGoals} - ${m.awayGoals}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text("maç sonucu", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(
                            "${top.home} - ${top.away}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text("olası skor", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    Names.display(a.away),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (played && m!!.awayGoals!! > m.homeGoals!!) FontWeight.Bold else FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            a.sim.best?.let { MainPickPill(it, played) }
            Spacer(Modifier.height(8.dp))
            ProbBar(p.home, p.draw, p.away, height = 6.dp)
            Spacer(Modifier.height(3.dp))
            Row {
                Text("1  ${pct(p.home)}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Text("X  ${pct(p.draw)}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                Text("2  ${pct(p.away)}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            }
            Spacer(Modifier.height(8.dp))
            EventChips(a.sim.recs.drop(1).take(4))
            Spacer(Modifier.height(6.dp))
            Text(
                listOfNotNull(
                    "Beklenen gol ${dec(p.lambdaHome)} - ${dec(p.lambdaAway)}",
                    a.corners?.let { "korner ${dec1(it.home)} - ${dec1(it.away)}" },
                    a.cards?.let { "kart ${dec1(it.home)} - ${dec1(it.away)}" },
                ).joinToString("  •  "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (played) {
                val s = m!!.stats
                if (s != null && (s.homeShots != null || s.homeCorners != null)) {
                    Text(
                        "Maçta: " + listOfNotNull(
                            if (s.homeShots != null && s.awayShots != null) "şut ${s.homeShots}-${s.awayShots}" else null,
                            if (s.homeCorners != null && s.awayCorners != null) "korner ${s.homeCorners}-${s.awayCorners}" else null,
                            com.mactahmin.app.core.RateModel.cards(m)?.let { "kart ${it.first}-${it.second}" },
                        ).joinToString("  •  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            a.cupNote?.let {
                Spacer(Modifier.height(2.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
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
