package com.mactahmin.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.Names
import com.mactahmin.app.core.Stages
import com.mactahmin.app.core.Stats

/**
 * Eski sezon maçı (tahmin yapılmaz, yalnızca veri): skor, gol ve kart dakikaları,
 * maç istatistikleri ve o tarihe kadarki karşılaşmalar.
 */
@Composable
fun MatchInfoScreen(
    engine: Engine,
    m: Match,
    loadEvents: suspend (Match) -> LiveScore?,
    loadSummary: suspend (Match) -> com.mactahmin.app.core.MatchSummary?,
    onTeam: (String) -> Unit,
) {
    var infoLoading by remember(m.key) { mutableStateOf(true) }
    val info by produceState<LiveScore?>(null, m.key) {
        try {
            value = loadEvents(m)
        } finally {
            infoLoading = false
        }
    }
    var summaryLoaded by remember(m.key) { mutableStateOf(false) }
    val summary by produceState<com.mactahmin.app.core.MatchSummary?>(null, m.key) {
        value = loadSummary(m)
        summaryLoaded = true
    }
    val h2h = remember(engine, m.key) { Stats.headToHead(m.home, m.away, engine.playedDesc, n = 8, before = m.kickoff) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Card(Modifier.fillMaxWidth(), border = cardBorder()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LeagueTag(m.comp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            listOfNotNull(
                                m.cup?.stage?.takeIf { it.isNotEmpty() }?.let { Stages.label(it) },
                                "${seasonLabel(m.season)} sezonu",
                                m.kickoff.format(DAY_MONTH),
                            ).joinToString("  ·  "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InfoTeam(Names.display(m.home), Modifier.weight(1f).clickable { onTeam(m.home) })
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                if (m.played) "${m.homeGoals} - ${m.awayGoals}" else "-",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            if (m.played) Text("MS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        InfoTeam(Names.display(m.away), Modifier.weight(1f).clickable { onTeam(m.away) })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Eski sezon maçı: tahmin yapılmaz, yalnızca modele veri olarak kullanılır.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        item { EventsCard(m.home, m.away, m, info, null, loading = infoLoading) }
        item { StatsCardPublic(m.home, m.away, m, info, summary, !summaryLoaded) }
        item {
            SectionCard("O Tarihe Kadarki Karşılaşmalar") {
                if (h2h.isEmpty()) {
                    Text("Kayıtlı maç yok.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    h2h.forEach { x ->
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(x.kickoff.format(DAY_MONTH), Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Names.display(x.home), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, maxLines = 1)
                            Text(" ${x.homeGoals} - ${x.awayGoals} ", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            Text(Names.display(x.away), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            Text(x.comp.short, Modifier.width(32.dp), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoTeam(name: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}
