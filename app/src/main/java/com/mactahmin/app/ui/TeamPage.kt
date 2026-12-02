package com.mactahmin.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.Names
import com.mactahmin.app.core.Stages
import kotlin.math.roundToInt

private val LIVE_RED_T = Color(0xFFE53935)

/** "2627" -> "2026/27" */
fun seasonLabel(code: String): String = "20${code.take(2)}/${code.takeLast(2)}"

/**
 * Takım sayfası: seçili sezonun bütün maçları tek liste hâlinde (oynanmışlar skoruyla, devam eden maç
 * canlı skoruyla, oynanacaklar saatiyle). Sezon sağ üstten seçilir.
 */
@Composable
fun TeamPage(
    engine: Engine,
    team: String,
    season: String,
    live: Map<String, LiveScore>,
    onMatch: (Match) -> Unit,
) {
    val matches = remember(engine, team, season) { engine.teamSeasonMatches(team, season) }
    val isCurrent = season == engine.currentSeason
    val league = remember(engine, team) { engine.teamLeague(team) }

    // oynanmış (veri ya da canlı sonuç) maçlar
    fun scoreOf(m: Match): Pair<Int, Int>? = when {
        m.played -> m.homeGoals!! to m.awayGoals!!
        live[m.key]?.state == "post" -> live[m.key]!!.home?.let { h -> live[m.key]!!.away?.let { a -> h to a } }
        else -> null
    }
    val done = matches.mapNotNull { m -> scoreOf(m)?.let { m to it } }

    val listState = rememberLazyListState()
    // sıradaki maça kaydır (özet kartı + başlık = 2 öğe)
    LaunchedEffect(team, season) {
        val next = matches.indexOfFirst { scoreOf(it) == null }
        if (next > 3) listState.scrollToItem(next + 2 - 2)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item(key = "summary") {
            Card(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(Names.display(team), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (isCurrent) {
                        val rank = league?.let { c -> engine.standings(c).indexOfFirst { it.team == team }.takeIf { it >= 0 }?.plus(1) }
                        Text(
                            listOfNotNull(
                                league?.title,
                                rank?.let { "$it. sırada" },
                                if (league != null) "Lig reytingi ${engine.leagueElo[team].roundToInt()}" else null,
                                if (engine.euroElo.has(team)) "Avrupa reytingi ${engine.euroElo[team].roundToInt()}" else null,
                            ).joinToString("  ·  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    var w = 0; var d = 0; var l = 0; var gf = 0; var ga = 0
                    for ((m, sc) in done) {
                        val home = m.home == team
                        val f = if (home) sc.first else sc.second
                        val a = if (home) sc.second else sc.first
                        gf += f; ga += a
                        when {
                            f > a -> w++
                            f == a -> d++
                            else -> l++
                        }
                    }
                    Text(
                        "${seasonLabel(season)} sezonu (bütün turnuvalar)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TeamStat("Maç", "${done.size}", Modifier.weight(1f))
                        TeamStat("G", "$w", Modifier.weight(1f))
                        TeamStat("B", "$d", Modifier.weight(1f))
                        TeamStat("M", "$l", Modifier.weight(1f))
                        TeamStat("Gol", "$gf-$ga", Modifier.weight(1.3f))
                    }
                    if (done.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Son 5: ", style = MaterialTheme.typography.labelMedium)
                            FormRow(done.takeLast(5).reversed().map { (m, sc) -> resultOf(m, team, sc) })
                        }
                    }
                }
            }
        }
        item(key = "title") {
            Text(
                "${seasonLabel(season)} · ${matches.size} maç (${done.size} oynandı, ${matches.size - done.size} kaldı)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            )
        }
        if (matches.isEmpty()) {
            item(key = "empty") { InfoCard("Bu sezon için kayıtlı maç yok.") }
        }
        itemsIndexed(matches, key = { _, m -> m.key }) { i, m ->
            val shape = when {
                matches.size == 1 -> RoundedCornerShape(12.dp)
                i == 0 -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                i == matches.lastIndex -> RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
                else -> RoundedCornerShape(0.dp)
            }
            Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                    SeasonRow(m, team, live[m.key]) { onMatch(m) }
                }
            }
        }
    }
}

private fun resultOf(m: Match, team: String, sc: Pair<Int, Int>): Char {
    val home = m.home == team
    val f = if (home) sc.first else sc.second
    val a = if (home) sc.second else sc.first
    return if (f > a) 'G' else if (f == a) 'B' else 'M'
}

@Composable
private fun TeamStat(label: String, value: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

private val SHORT_DATE = java.time.format.DateTimeFormatter.ofPattern("dd.MM", TR)

/** Sezon listesindeki kompakt maç satırı: tarih + turnuva, ev - deplasman, skor (canlıda kırmızı) ya da saat, G/B/M */
@Composable
private fun SeasonRow(m: Match, team: String, live: LiveScore?, onClick: () -> Unit) {
    val isLive = !m.played && live?.state == "in"
    val liveDone = !m.played && live?.state == "post"
    val sc: Pair<Int, Int>? = when {
        m.played -> m.homeGoals!! to m.awayGoals!!
        (isLive || liveDone) && live!!.home != null && live.away != null -> live.home!! to live.away!!
        else -> null
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(40.dp)) {
            Text(m.kickoff.format(SHORT_DATE), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            Text(
                m.comp.short,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Text(
            Names.display(m.home),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (m.home == team) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Column(Modifier.width(50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                when {
                    sc != null -> "${sc.first}-${sc.second}"
                    else -> m.kickoff.format(HOUR_MIN)
                },
                style = if (sc != null) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                fontWeight = if (sc != null) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isLive -> LIVE_RED_T
                    sc == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> Color.Unspecified
                },
            )
            if (isLive) Text(live!!.clock, style = MaterialTheme.typography.labelSmall, color = LIVE_RED_T, fontWeight = FontWeight.Bold)
        }
        Text(
            Names.display(m.away),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (m.away == team) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.width(22.dp), contentAlignment = Alignment.CenterEnd) {
            if (sc != null && !isLive) FormBadge(resultOf(m, team, sc), 17.dp)
        }
    }
}
