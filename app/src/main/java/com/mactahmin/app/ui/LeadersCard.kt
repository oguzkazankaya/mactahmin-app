package com.mactahmin.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Names
import com.mactahmin.app.data.Leader
import com.mactahmin.app.data.Players

/** Yarışmanın gol krallığı yüklenir; yarışmada kayıt yoksa (ya da indirilemediyse) boş liste */
@Composable
fun rememberLeaders(engine: Engine, comp: Competition): List<Leader>? {
    val ctx = LocalContext.current.applicationContext
    val all by produceState<List<Leader>?>(null, engine.currentSeason) {
        value = Players.leaders(ctx, engine.currentSeason)
    }
    return remember(all, comp) { all?.filter { it.comp == comp.code } }
}

/**
 * Gol / asist krallığı: maç maç oyuncu istatistiklerinden (bütün sezon, yalnızca bu yarışma).
 * İlk 10 gösterilir, gerisi "Tümünü göster" ile açılır; oyuncuya dokununca oyuncu sayfası.
 */
@Composable
fun LeadersCard(
    engine: Engine,
    list: List<Leader>,
    onPlayer: ((id: String, teamId: String, name: String) -> Unit)?,
    onTeam: ((String) -> Unit)?,
) {
    var assists by rememberSaveable { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf(false) }
    val ranked = remember(list, assists) {
        fun v(l: Leader) = if (assists) l.assists else l.goals
        val sorted = list.filter { v(it) > 0 }
            .sortedWith(
                if (assists) compareBy<Leader>({ -it.assists }, { -it.goals }, { it.minutes })
                else compareBy({ -it.goals }, { -it.assists }, { it.minutes }),
            )
        // dosyada her iki listenin ilk 25'i var: öbür liste için girenler bu listeyi eksik göstermesin
        if (sorted.size > 25) sorted.filter { v(it) >= v(sorted[24]) } else sorted
    }
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (assists) "Asist krallığı" else "Gol krallığı",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                SoftChip("Gol", { assists = false; all = false }, selected = !assists)
                SoftChip("Asist", { assists = true; all = false }, selected = assists)
            }
            Spacer(Modifier.height(8.dp))
            if (ranked.isEmpty()) {
                Text("Bu yarışmada henüz kayıt yok.", style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            val shown = if (all) ranked else ranked.take(10)
            var prevValue = -1
            var rank = 0
            shown.forEachIndexed { i, p ->
                val v = if (assists) p.assists else p.goals
                if (v != prevValue) { rank = i + 1; prevValue = v }
                val team = engine.teamById[p.teamId]
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LeaderRow(
                    rank = if (i > 0 && rank != i + 1) null else rank,
                    leader = p,
                    team = team,
                    value = v,
                    other = if (assists) p.goals else p.assists,
                    otherLabel = if (assists) "gol" else "asist",
                    top = rank == 1,
                    modifier = Modifier.clickable(enabled = onPlayer != null || (team != null && onTeam != null)) {
                        if (onPlayer != null) onPlayer(p.id, p.teamId, p.name) else if (team != null) onTeam?.invoke(team)
                    },
                )
            }
            if (ranked.size > 10) {
                TextButton({ all = !all }, Modifier.align(Alignment.CenterHorizontally)) {
                    Text(if (all) "Daha az göster" else "Tümünü göster (${ranked.size})")
                }
            }
            Text(
                "Maç maç oyuncu istatistiklerinden; eşitlikte daha az dakikada yapan önde.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LeaderRow(
    rank: Int?,
    leader: Leader,
    team: String?,
    value: Int,
    other: Int,
    otherLabel: String,
    top: Boolean,
    modifier: Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            rank?.toString().orEmpty(),
            Modifier.width(24.dp),
            style = MaterialTheme.typography.labelLarge,
            color = if (top) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (top) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.width(6.dp))
        PlayerAvatar(
            leader.id.toIntOrNull()?.let { com.mactahmin.app.core.Media.player(it) },
            initialsOf(leader.name),
            36.dp,
            ring = if (top) accent else null,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                leader.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (team != null) {
                    TeamLogo(team, 14.dp)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    listOfNotNull(
                        team?.let { Names.display(it) },
                        "${leader.games} maç",
                        other.takeIf { it > 0 }?.let { "$it $otherLabel" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            value.toString(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = if (top) accent else MaterialTheme.colorScheme.onSurface,
        )
    }
}
