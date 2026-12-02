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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.Names
import com.mactahmin.app.core.Stages
import kotlin.math.roundToInt

/** Takıma özel sayfa: bu sezon özeti, sıradaki maçlar ve bütün geçmiş maçlar. */
@Composable
fun TeamPage(engine: Engine, team: String, onMatch: (Match) -> Unit) {
    val history = remember(engine, team) { engine.teamHistory(team) }
    val upcoming = remember(engine, team) { engine.teamUpcoming(team) }
    val league = remember(engine, team) { engine.teamLeague(team) }
    val season = remember(history) { history.filter { it.season == engine.currentSeason } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(Names.display(team), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    val rank = league?.let { c -> engine.standings(c).indexOfFirst { it.team == team }.takeIf { it >= 0 }?.plus(1) }
                    Text(
                        listOfNotNull(
                            league?.title,
                            rank?.let { "$it. sırada" },
                            if (league != null) "Lig Elo ${engine.leagueElo[team].roundToInt()}" else null,
                            if (engine.euroElo.has(team)) "Avrupa Elo ${engine.euroElo[team].roundToInt()}" else null,
                        ).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    var w = 0; var d = 0; var l = 0; var gf = 0; var ga = 0
                    for (m in season) {
                        val home = m.home == team
                        val f = if (home) m.homeGoals!! else m.awayGoals!!
                        val a = if (home) m.awayGoals!! else m.homeGoals!!
                        gf += f; ga += a
                        when {
                            f > a -> w++
                            f == a -> d++
                            else -> l++
                        }
                    }
                    Text("Bu sezon (bütün turnuvalar)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TeamStat("Maç", "${season.size}", Modifier.weight(1f))
                        TeamStat("G", "$w", Modifier.weight(1f))
                        TeamStat("B", "$d", Modifier.weight(1f))
                        TeamStat("M", "$l", Modifier.weight(1f))
                        TeamStat("Gol", "$gf-$ga", Modifier.weight(1.3f))
                    }
                    if (season.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Son 5: ", style = MaterialTheme.typography.labelMedium)
                            FormRow(season.take(5).map { resultOf(it, team) })
                        }
                    }
                }
            }
        }

        if (upcoming.isNotEmpty()) {
            item { SectionTitle("Sıradaki Maçlar") }
            item {
                Card(Modifier.fillMaxWidth()) {
                    upcoming.forEachIndexed { i, m ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                        HistoryRow(m, team) { onMatch(m) }
                    }
                }
            }
        }

        item { SectionTitle("Maç Geçmişi (${history.size} maç)") }
        if (history.isEmpty()) {
            item { InfoCard("Kayıtlı maç yok.") }
        }
        // sezonlara göre gruplu
        history.groupBy { it.season }.forEach { (s, list) ->
            item(key = "s$s") {
                Text(
                    "${s.take(2)}/${s.takeLast(2)} sezonu",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }
            item(key = "c$s") {
                Card(Modifier.fillMaxWidth()) {
                    list.forEachIndexed { i, m ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                        HistoryRow(m, team) { onMatch(m) }
                    }
                }
            }
        }
    }
}

private fun resultOf(m: Match, team: String): Char {
    val home = m.home == team
    val f = if (home) m.homeGoals!! else m.awayGoals!!
    val a = if (home) m.awayGoals!! else m.homeGoals!!
    return if (f > a) 'G' else if (f == a) 'B' else 'M'
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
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

/** Takım sayfasındaki maç satırı: tarih, turnuva, ev - deplasman, skor ve G/B/M */
@Composable
private fun HistoryRow(m: Match, team: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(52.dp)) {
            Text(m.kickoff.format(DAY_MONTH), style = MaterialTheme.typography.labelSmall)
            Text(
                if (m.comp.domestic) m.comp.short else (m.cup?.stage?.let { Stages.label(it) } ?: m.comp.short).let { "${m.comp.short} $it".take(14) },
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
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.width(52.dp), contentAlignment = Alignment.Center) {
            Text(
                if (m.played) "${m.homeGoals} - ${m.awayGoals}" else m.kickoff.format(HOUR_MIN),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            Names.display(m.away),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (m.away == team) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.width(28.dp), contentAlignment = Alignment.CenterEnd) {
            if (m.played) FormBadge(resultOf(m, team), 20.dp)
        }
    }
}
