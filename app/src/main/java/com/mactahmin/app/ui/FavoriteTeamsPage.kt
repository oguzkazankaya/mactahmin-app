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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.Names
import java.time.format.DateTimeFormatter
import java.util.Locale

private val NEXT_FMT = DateTimeFormatter.ofPattern("d MMM EEE HH:mm", Locale.forLanguageTag("tr"))

/**
 * Favori takımlarım: takımın maçları favorilere kendiliğinden eklenir, bildirimleri hep açıktır;
 * ilk 11 açıklanınca da bildirim gelir. Yıldıza dokununca takım favorilerden çıkar.
 */
@Composable
fun FavoriteTeamsPage(
    engine: Engine,
    teams: Set<String>,
    loggedIn: Boolean,
    onTeam: (String) -> Unit,
    onRemove: (String) -> Unit,
    onAdd: () -> Unit,
    onLogin: () -> Unit,
) {
    if (!loggedIn) {
        EmptyState(
            Icons.Filled.Star,
            "Favori takımlar için giriş yap",
            "Favori takımlarının maçları otomatik olarak favorilerine eklenir; ilk 11, gol ve sonuç bildirimleri telefonuna gelir.",
            action = "Giriş yap" to onLogin,
        )
        return
    }
    if (teams.isEmpty()) {
        EmptyState(
            Icons.Filled.Star,
            "Henüz favori takımın yok",
            "Takım sayfasındaki \"Favorilere ekle\" düğmesine dokun. Maçları favorilerine kendiliğinden eklenir; " +
                "ilk 11 açıklanınca, gollerde ve maç sonunda bildirim gelir.",
            action = "Takım ara" to onAdd,
        )
        return
    }
    val sorted = remember(teams) { teams.sortedBy { Names.display(it) } }
    // her takımın sıradaki maçı (bugünden itibaren, oynanmamış)
    val next = remember(engine, teams) {
        val upcoming = engine.calendar.tailMap(engine.today, true).values.asSequence().flatten().filter { !it.played }
        teams.associateWith { t -> upcoming.firstOrNull { it.home == t || it.away == t } }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "info") {
            SoftCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(34.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Notifications, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Bildirimler hep açık: ilk 11, gol, kart ve maç sonucu",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        items(sorted, key = { it }) { t ->
            TeamRow(t, next[t], engine, onClick = { onTeam(t) }, onRemove = { onRemove(t) })
        }
        item(key = "add") {
            Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
                SoftChip("Takım ekle", onAdd, leading = { Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp)) })
            }
        }
    }
}

@Composable
private fun TeamRow(team: String, next: Match?, engine: Engine, onClick: () -> Unit, onRemove: () -> Unit) {
    SoftCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TeamLogo(team, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                TeamNameText(team, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                val sub = next?.let { m ->
                    val opp = if (m.home == team) m.away else m.home
                    "Sıradaki: ${Names.display(opp)} · ${m.kickoff.format(NEXT_FMT)}"
                } ?: engine.teamLeague(team)?.title
                if (sub != null) Text(
                    sub,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Star, contentDescription = "Favorilerden çıkar", tint = Color(0xFFFFB300))
            }
        }
    }
}
