package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
 * Favorilerim: iki sekme.
 *  - Takımlar: maçları listenin başında, lig / kupa / Avrupa maçlarının bildirimleri hep açık (ilk 11 dahil).
 *  - Ligler ve turnuvalar: maç listesinde en üstte sıralanır.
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
    comps: Set<String> = emptySet(),
    onToggleComp: (com.mactahmin.app.core.Competition) -> Unit = {},
    onComp: (com.mactahmin.app.core.Competition) -> Unit = {},
    initialTab: Int = 0,
) {
    var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(initialTab) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 2.dp)) {
            PillTabRow(tab, listOf("Takımlar", "Ligler ve turnuvalar"), { tab = it }, scrollable = false)
        }
        Box(Modifier.weight(1f)) {
            if (tab == 0) FavoriteTeamsTab(engine, teams, loggedIn, onTeam, onRemove, onAdd, onLogin)
            else FavoriteCompsTab(comps, onToggleComp, onComp)
        }
    }
}

@Composable
private fun FavoriteTeamsTab(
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
            "İstediğin kadar takım seç: maçları listenin başında görünür; lig, kupa ve Avrupa maçlarında " +
                "ilk 11 açıklanınca, gollerde ve maç sonunda bildirim gelir.",
            action = "Takım seç" to onAdd,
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
                        "Lig, kupa ve Avrupa maçlarında bildirimler hep açık: ilk 11, gol, kırmızı kart, kaçan penaltı ve maç sonucu",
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

/** Ligler ve turnuvalar: yıldızlananlar maç listesinde en üstte; satıra dokununca puan durumu / fikstür açılır */
@Composable
private fun FavoriteCompsTab(
    comps: Set<String>,
    onToggle: (com.mactahmin.app.core.Competition) -> Unit,
    onOpen: (com.mactahmin.app.core.Competition) -> Unit,
) {
    val groups = remember {
        val all = com.mactahmin.app.core.Competition.entries
        listOf(
            "Ligler" to all.filter { it.kind == com.mactahmin.app.core.Kind.LEAGUE },
            "Avrupa kupaları" to all.filter { it.kind == com.mactahmin.app.core.Kind.EURO },
            "Yerel kupalar" to all.filter { it.kind == com.mactahmin.app.core.Kind.CUP },
        ).filter { it.second.isNotEmpty() }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "bilgi") {
            SoftCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(34.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Star, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Favori ligler ve turnuvalar maç listesinde en üstte görünür",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        groups.forEach { (title, list) ->
            item(key = "b:$title") {
                Text(
                    title.uppercase(Locale.forLanguageTag("tr")),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = androidx.compose.ui.unit.TextUnit(1.2f, androidx.compose.ui.unit.TextUnitType.Sp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                )
            }
            item(key = "l:$title") {
                SoftCard(Modifier.fillMaxWidth()) {
                    Column {
                        list.forEachIndexed { i, c ->
                            if (i > 0) androidx.compose.material3.HorizontalDivider(
                                Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            )
                            CompRow(c, c.code in comps, onToggle = { onToggle(c) }, onClick = { onOpen(c) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompRow(c: com.mactahmin.app.core.Competition, on: Boolean, onToggle: () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            if (c.domestic && c.flag != null) Text(c.flag, style = MaterialTheme.typography.titleMedium)
            else CupLogo(c, 26.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c.title.substringBefore(" ("), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            c.country?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        FavStar(on, Modifier.size(44.dp), 22.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), onClick = onToggle)
    }
}
