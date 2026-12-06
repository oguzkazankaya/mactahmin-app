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
    /** o maçtaki teknik direktörler (veri deposundaki teknik direktör dosyasından) */
    loadCoaches: suspend (Match) -> Pair<String?, String?>? = { null },
) {
    val coaches by produceState<Pair<String?, String?>?>(null, m.key) { if (m.played) value = loadCoaches(m) }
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
    // arşiv sezonu (modelin kullanmadığı eski sezonlar): önceki karşılaşmalar elde yok
    val archived = remember(engine, m.season) { m.season !in com.mactahmin.app.core.DataAssembler.plan(engine.today).seasons }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SoftCard(Modifier.fillMaxWidth()) {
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
                        InfoTeam(m.home, Modifier.weight(1f).clickable { onTeam(m.home) }, coaches?.first)
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                if (m.played) "${m.homeGoals} - ${m.awayGoals}" else "-",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            if (m.played) Text("MS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        InfoTeam(m.away, Modifier.weight(1f).clickable { onTeam(m.away) }, coaches?.second)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (archived) "Arşiv maçı: tahmin yapılmaz." else "2026 öncesi maç: tahmin yapılmaz, yalnızca modele veri olarak kullanılır.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        item {
            // eski sezon maçı: oyuncu sayfası (bu sezonun verisi) açılmaz
            androidx.compose.runtime.CompositionLocalProvider(LocalOpenPlayer provides null) {
                EventsCard(m.home, m.away, m, info, null, loading = infoLoading, assists = summary?.assists.orEmpty())
            }
        }
        // maç sonu manşeti ve maçın oyuncusu olayların altında (maç sayfasıyla aynı sıra)
        item { HeadlineCard(m.home, m.away, m, info, summary) }
        item {
            androidx.compose.runtime.CompositionLocalProvider(LocalOpenPlayer provides null) {
                ManOfTheMatchCard(summary?.lineups, summary?.ratings.orEmpty(), summary?.pstats.orEmpty(), m.home, m.away)
            }
        }
        item { StatsCardPublic(m.home, m.away, m, info, summary, !summaryLoaded) }
        if (!archived || h2h.isNotEmpty()) item {
            SectionCard("O tarihe kadarki karşılaşmalar") {
                if (h2h.isEmpty()) {
                    Text("Kayıtlı maç yok.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    h2h.forEach { x ->
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(x.kickoff.format(DAY_MONTH), Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TeamNameText(x.home, Modifier.weight(1f), style = TeamType.compact, textAlign = TextAlign.End)
                            Text(" ${x.homeGoals} - ${x.awayGoals} ", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            TeamNameText(x.away, Modifier.weight(1f), style = TeamType.compact)
                            Text(x.comp.short, Modifier.width(32.dp), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoTeam(team: String, modifier: Modifier, coach: String? = null) {
    // maç ayrıntısındaki başlıkla aynı: arma + standart başlık ölçüsünde ad
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TeamLogo(team, 44.dp)
        androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
        TeamNameText(team, Modifier.fillMaxWidth(), style = TeamType.title, textAlign = TextAlign.Center, maxLines = 2, preferFull = true)
        CoachLine(coach, team)
    }
}
