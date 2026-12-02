package com.mactahmin.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.CupTableRow
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Names
import com.mactahmin.app.core.Stages
import com.mactahmin.app.core.Tie

private val ZONE_TOP8 = Color(0xFF2E9D5B)
private val ZONE_PLAYOFF = Color(0xFF3F88C5)

private fun zoneColor(rank: Int): Color = when {
    rank <= 8 -> ZONE_TOP8
    rank <= 24 -> ZONE_PLAYOFF
    else -> Color.Transparent
}

@Composable
fun CupScreen(
    engine: Engine,
    comp: Competition,
    onComp: (Competition) -> Unit,
    mode: Int,
    onMode: (Int) -> Unit,
    onOpen: (Analysis) -> Unit,
) {
    val cup = engine.cups.getValue(comp)
    val table = remember(engine, comp) { cup.table }
    val ties = remember(engine, comp) { cup.ties }
    val remaining = remember(engine, comp) { cup.remaining.map { engine.analyze(it) } }
    val zebra = MaterialTheme.colorScheme.surfaceContainer

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
    ) {
        item { CompetitionChips(comp, onComp) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                FilterChip(selected = mode == 0, onClick = { onMode(0) }, label = { Text("Lig Aşaması") })
                FilterChip(selected = mode == 1, onClick = { onMode(1) }, label = { Text("Eleme Turları") })
                FilterChip(selected = mode == 2, onClick = { onMode(2) }, label = { Text("Kalan Maçlar") })
            }
        }

        when (mode) {
            0 -> {
                if (table.isEmpty()) {
                    item { InfoCard("Bu sezonun lig aşaması tablosu henüz yok.") }
                } else {
                    val sim = table.any { it.probTop8 != null }
                    item {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp)) {
                            CupHead("#", 30.dp, TextAlign.Start)
                            Text("Takım (Elo)", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                            CupHead("O", 22.dp); CupHead("AV", 34.dp); CupHead("P", 28.dp)
                            if (sim) { CupHead("İlk 8", 44.dp); CupHead("İlk 24", 48.dp) }
                        }
                        HorizontalDivider()
                    }
                    itemsIndexed(table, key = { _, r -> r.team }) { i, r ->
                        CupTableLine(r, sim, if (i % 2 == 1) zebra else Color.Transparent, engine.euroElo[r.team])
                    }
                    item { TableLegend(sim) }
                }
            }
            1 -> {
                if (ties.isEmpty()) {
                    item {
                        InfoCard(
                            "Eleme turu eşleşmeleri kura çekildikten sonra burada görünecek.\n\n" +
                                "Lig aşaması sonunda 1–8. sıradakiler doğrudan Son 16'ya, 9–24. sıradakiler play-off turuna kalır. " +
                                "Play-off kurasında 9–10. sıradakiler 23–24., 11–12. sıradakiler 21–22., " +
                                "13–14. sıradakiler 19–20., 15–16. sıradakiler 17–18. sıradakilerle eşleşir."
                        )
                    }
                } else {
                    var lastStage = ""
                    ties.forEach { t ->
                        if (t.stage != lastStage) {
                            lastStage = t.stage
                            item(key = "s${t.stage}") {
                                Text(
                                    Stages.label(t.stage),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp),
                                )
                            }
                        }
                        item(key = "t${t.stage}${t.teamA}${t.teamB}") {
                            TieCard(t) { m -> onOpen(engine.analyze(m)) }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
            else -> {
                if (remaining.isEmpty()) {
                    item { InfoCard("Bu kupada şu an listelenmiş oynanmamış maç yok.") }
                } else {
                    val groups = remaining.groupBy { it.stageLabel ?: Stages.label(it.match?.cup?.stage.orEmpty()) }
                    groups.forEach { (label, list) ->
                        item(key = "g$label") {
                            Text(
                                label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp),
                            )
                        }
                        items(list, key = { it.key }) { a ->
                            MatchCard(a, showLeague = false) { onOpen(a) }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CupTableLine(r: CupTableRow, sim: Boolean, bg: Color, elo: Double) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.width(30.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(18.dp).background(zoneColor(r.rank)))
            Text(" ${r.rank}", style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            teamWithRating(Names.display(r.team), elo),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        CupCell("${r.played}", 22.dp)
        CupCell(if (r.goalDiff > 0) "+${r.goalDiff}" else "${r.goalDiff}", 34.dp)
        CupCell("${r.points}", 28.dp, bold = true)
        if (sim) {
            CupCell(r.probTop8?.let { pct(it) } ?: "-", 44.dp)
            CupCell(r.probTop24?.let { pct(it) } ?: "-", 48.dp)
        }
    }
}

@Composable
private fun TableLegend(sim: Boolean) {
    Column(Modifier.padding(top = 10.dp, start = 4.dp)) {
        LegendLine(ZONE_TOP8, "1–8: doğrudan Son 16")
        LegendLine(ZONE_PLAYOFF, "9–24: play-off turu (9–16 seribaşı)")
        LegendLine(Color.Transparent, "25–36: elendi")
        Spacer(Modifier.height(6.dp))
        Text(
            "Puan tablosu UEFA'nın resmi sıralamasıdır (ESPN). Parantez içindeki sayı Avrupa Elo puanıdır. " +
                if (sim) "\"İlk 8\" ve \"İlk 24\": kalan lig aşaması maçları Avrupa Elo'suyla 4000 kez oynatılarak hesaplanan olasılıklar." else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LegendLine(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Box(Modifier.size(10.dp).background(color))
        Text("  $text", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TieCard(t: Tie, onMatch: (com.mactahmin.app.core.Match) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TieTeam(t.teamA, t.winner == t.teamA, Modifier.weight(1f), TextAlign.Start)
                Text(
                    if (t.anyPlayed) "${t.goalsA} - ${t.goalsB}" else "–",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                TieTeam(t.teamB, t.winner == t.teamB, Modifier.weight(1f), TextAlign.End)
            }
            if (t.legs.size > 1 && t.anyPlayed) {
                Text(
                    "toplam skor",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(8.dp))
            t.legs.forEach { m ->
                Card(onClick = { onMatch(m) }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val legLabel = when (m.cup?.leg) {
                            1 -> "1. maç"
                            2 -> "Rövanş"
                            else -> "Maç"
                        }
                        Text(
                            "$legLabel · ${m.kickoff.format(DAY_MONTH)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(110.dp),
                        )
                        Text(
                            "${Names.display(m.home)} " +
                                (if (m.played) "${m.homeGoals}-${m.awayGoals}" else m.kickoff.format(HOUR_MIN)) +
                                " ${Names.display(m.away)}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            val note = t.legs.lastOrNull { it.played }?.cup?.note.orEmpty()
            if (t.winner != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Tur atlayan: ${Names.display(t.winner)}" + (if (note.contains("penalt", true)) " (penaltılarla)" else ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = ResultColors.win,
                    fontWeight = FontWeight.SemiBold,
                )
            } else if (t.probA != null) {
                Spacer(Modifier.height(8.dp))
                ProbBar(t.probA, 0.0, 1 - t.probA)
                Spacer(Modifier.height(4.dp))
                Row {
                    Text("Tur atlama ${pct(t.probA)}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    Text(pct(1 - t.probA), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun TieTeam(team: String, winner: Boolean, modifier: Modifier, align: TextAlign) {
    Text(
        Names.display(team),
        modifier,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = if (winner) FontWeight.Bold else FontWeight.Normal,
        color = if (winner) ResultColors.win else Color.Unspecified,
        textAlign = align,
        maxLines = 2,
    )
}

@Composable
private fun CupHead(text: String, width: Dp, align: TextAlign = TextAlign.End) {
    Text(text, Modifier.width(width), style = MaterialTheme.typography.labelMedium, textAlign = align)
}

@Composable
private fun CupCell(text: String, width: Dp, bold: Boolean = false) {
    Text(
        text,
        Modifier.width(width),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.End,
        fontWeight = if (bold) FontWeight.Bold else null,
    )
}
