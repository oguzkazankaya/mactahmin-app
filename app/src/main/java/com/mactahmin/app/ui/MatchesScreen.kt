package com.mactahmin.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Names

private val FILTERS: List<Pair<String, String>> =
    listOf("ALL" to "Tümü") + Competition.DOMESTIC.map { it.code to it.title } + ("EURO" to "Avrupa Kupaları")

@Composable
fun MatchesScreen(
    engine: Engine,
    filter: String,
    onFilter: (String) -> Unit,
    listState: LazyListState,
    onOpen: (Analysis) -> Unit,
) {
    val analyses = remember(engine) { engine.upcoming().map { engine.analyze(it) } }
    val shown = remember(analyses, filter) {
        analyses.filter { a ->
            when (filter) {
                "ALL" -> true
                "EURO" -> !a.comp.domestic
                else -> a.comp.code == filter
            }
        }
    }
    val groups = remember(shown) { shown.groupBy { it.match!!.kickoff.toLocalDate() } }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FILTERS) { (code, title) ->
                    FilterChip(selected = filter == code, onClick = { onFilter(code) }, label = { Text(title) })
                }
            }
        }
        item(key = "info") {
            val upd = updatedLabel(engine.data.updated)
            Text(
                buildString {
                    if (upd != null) append("Veriler: $upd")
                    if (engine.data.offline) append(" • çevrimdışı (kayıtlı veri)")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        if (shown.isEmpty()) {
            item(key = "empty") {
                InfoCard(
                    "Bu seçim için yakın tarihli maç bulunamadı.\n" +
                        "Fikstür veri kaynağında genelde yalnızca önümüzdeki birkaç gün yer alır. " +
                        "\"Tahmin Yap\" sekmesinden istediğin iki takımı karşılaştırabilirsin."
                )
            }
        }
        groups.forEach { (day, list) ->
            item(key = "d$day") {
                Text(
                    dayLabel(day, engine.today),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
            items(list, key = { it.key }) { a -> MatchCard(a) { onOpen(a) } }
        }
    }
}

@Composable
fun MatchCard(a: Analysis, onClick: () -> Unit) {
    val p = a.prediction
    val top = p.mostLikely
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LeagueTag(a.comp)
                a.stageLabel?.let {
                    Text(
                        "  $it",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(a.match?.kickoff?.format(HOUR_MIN).orEmpty(), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Names.display(a.home),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(
                        "${top.home} - ${top.away}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("olası skor", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    Names.display(a.away),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            ProbBar(p.home, p.draw, p.away)
            Spacer(Modifier.height(4.dp))
            Row {
                Text("1  ${pct(p.home)}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Text("X  ${pct(p.draw)}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                Text("2  ${pct(p.away)}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Beklenen gol ${dec(p.lambdaHome)} - ${dec(p.lambdaAway)}  •  2.5 Üst ${pct(p.over(2.5))}  •  KG Var ${pct(p.btts)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            a.cupNote?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}
