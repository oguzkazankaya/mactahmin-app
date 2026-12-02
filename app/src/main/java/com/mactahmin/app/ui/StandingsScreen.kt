package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Names
import kotlin.math.roundToInt

@Composable
fun StandingsScreen(
    engine: Engine,
    comp: Competition,
    onComp: (Competition) -> Unit,
    mode: Int,
    onMode: (Int) -> Unit,
    onOpen: (Analysis) -> Unit,
) {
    if (!comp.domestic) {
        CupScreen(engine, comp, onComp, mode, onMode, onOpen)
        return
    }
    val table = remember(engine, comp) { engine.standings(comp) }
    val power = remember(engine, comp) { engine.power(comp) }
    val zebra = MaterialTheme.colorScheme.surfaceContainer

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
    ) {
        item { CompetitionChips(comp, onComp) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                FilterChip(selected = mode == 0, onClick = { onMode(0) }, label = { Text("Puan Durumu") })
                FilterChip(selected = mode == 1, onClick = { onMode(1) }, label = { Text("Güç Sıralaması") })
            }
        }
        if (table.isEmpty()) {
            item { InfoCard("Bu lig için bu sezon henüz veri yok.") }
        } else if (mode == 0) {
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp)) {
                    Head("#", 26.dp, TextAlign.Start)
                    Text("Takım (Elo)", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    Head("O"); Head("G"); Head("B"); Head("M"); Head("AV", 36.dp); Head("P", 32.dp)
                }
                HorizontalDivider()
            }
            itemsIndexed(table, key = { _, r -> r.team }) { i, r ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (i % 2 == 1) zebra else Color.Transparent)
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cell("${i + 1}", 26.dp, TextAlign.Start)
                    Text(
                        teamWithRating(Names.display(r.team), engine.leagueElo[r.team]),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Cell("${r.played}"); Cell("${r.won}"); Cell("${r.drawn}"); Cell("${r.lost}")
                    Cell(if (r.goalDiff > 0) "+${r.goalDiff}" else "${r.goalDiff}", 36.dp)
                    Cell("${r.points}", 32.dp, bold = true)
                }
            }
            item {
                Text(
                    "O: oynanan, G: galibiyet, B: beraberlik, M: mağlubiyet, AV: averaj, P: puan. " +
                        "Parantez içindeki sayı takımın lig Elo puanıdır (yalnızca lig maçlarından; 1500 ortalama).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp, start = 4.dp),
                )
            }
        } else {
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp)) {
                    Head("#", 26.dp, TextAlign.Start)
                    Text("Takım", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    Head("Hücum", 50.dp); Head("Savunma", 60.dp); Head("Elo", 44.dp)
                }
                HorizontalDivider()
            }
            itemsIndexed(power, key = { _, p -> p.first }) { i, (team, r) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (i % 2 == 1) zebra else Color.Transparent)
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cell("${i + 1}", 26.dp, TextAlign.Start)
                    Text(
                        Names.display(team),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Cell("${(r.attack * 100).roundToInt()}", 50.dp)
                    Cell("${(100 / r.defence).roundToInt()}", 60.dp)
                    Cell("${engine.leagueElo[team].roundToInt()}", 44.dp, bold = true)
                }
            }
            item {
                Text(
                    "Hücum ve savunma: lig ortalaması 100. Büyük sayı daha iyi. " +
                        "Değerler son 3 sezonun maçlarından, yakın tarihli maçlara daha fazla ağırlık verilerek hesaplanır.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp, start = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun Head(text: String, width: Dp = 28.dp, align: TextAlign = TextAlign.End) {
    Text(text, Modifier.width(width), style = MaterialTheme.typography.labelMedium, textAlign = align)
}

@Composable
private fun Cell(text: String, width: Dp = 28.dp, align: TextAlign = TextAlign.End, bold: Boolean = false) {
    Text(
        text,
        Modifier.width(width),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = align,
        fontWeight = if (bold) FontWeight.Bold else null,
    )
}

@Composable
fun CompetitionChips(comp: Competition, onComp: (Competition) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Competition.entries) { c ->
            FilterChip(selected = c == comp, onClick = { onComp(c) }, label = { Text(c.title) })
        }
    }
}
