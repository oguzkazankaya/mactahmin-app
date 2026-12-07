package com.mactahmin.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Names

private class TeamHit(val name: String, val display: String, val key: String, val league: String?, val national: Boolean = false)

/**
 * Takım arama: lig verisindeki ve takvimdeki (kupalar dahil) bütün takımlar; Türkçe karakterlere duyarsız.
 * Sonuca dokununca takım sayfası açılır.
 */
@Composable
fun SearchPage(
    engine: Engine,
    query: String,
    onQuery: (String) -> Unit,
    onPlayer: (String, String?, String) -> Unit = { _, _, _ -> },
    onTeam: (String) -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    // oyuncu dizini sayfa açılınca arka planda yüklenir (telefondaki kopya varsa ağ beklenmez)
    val players by androidx.compose.runtime.produceState(emptyList<com.mactahmin.app.data.PlayerHit>(), engine.currentSeason) {
        value = com.mactahmin.app.data.Players.index(ctx, engine.currentSeason)
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // takım listesi arka planda kurulur (sayfa açılırken klavye ve animasyon takılmasın)
    val all by androidx.compose.runtime.produceState(emptyList<TeamHit>(), engine) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val names = LinkedHashSet<String>()
            names += engine.knownTeams
            names += engine.nationalTeams()
            for (ms in engine.calendar.values) for (m in ms) { names += m.home; names += m.away }
            names.map { n ->
                val d = Names.display(n)
                // milli takım: bayrak + "Milli takım" (ülke adıyla da bulunur)
                val nat = engine.isNationalTeam(n)
                val sub = if (nat) listOfNotNull(flagOfTr(n), "Milli takım").joinToString(" ") else engine.teamLeague(n)?.label
                TeamHit(n, d, Names.normalize(d) + " " + Names.normalize(n) + if (nat) " " + Names.normalize("Milli takımı") else "", sub, nat)
            }.sortedBy { it.display }
        }
    }
    val q = Names.normalize(query.trim())
    val hits = remember(q, all) {
        if (q.length < 2) emptyList()
        else all.filter { q in it.key }
            // adı aranan sözcükle başlayanlar önce; ülke adı yazılınca milli takım en başta
            .sortedBy { (if (Names.normalize(it.display).startsWith(q)) 0 else 2) + (if (it.national) 0 else 1) }
            .take(60)
    }
    val playerHits = remember(q, players) {
        if (q.length < 3) emptyList()
        else players.asSequence().filter { q in it.key }
            .sortedBy { if (it.key.startsWith(q) || it.key.contains(" $q")) 0 else 1 }
            .take(40).toList()
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth().padding(12.dp).focusRequester(focus),
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text("Takım ya da oyuncu adı") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            if (q.length >= 2 && hits.isEmpty() && playerHits.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Filled.Search,
                        "Sonuç bulunamadı",
                        "Adın bir kısmını yazmayı dene (ör. \"Gala\", \"United\" ya da \"Türkiye\").",
                    )
                }
            } else if (q.length < 2) {
                item {
                    Text(
                        "En az iki harf yaz. Bütün takımlar, milli takımlar (ülke adıyla) ve oyuncular (en az üç harfle) aranır.",
                        Modifier.padding(8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(hits, key = { it.name }) { t ->
                Row(
                    Modifier.fillMaxWidth().clickable { onTeam(t.name) }.padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TeamLogo(t.name, 24.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(t.display, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (t.league != null) {
                            Text(t.league, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                HorizontalDivider()
            }
            if (playerHits.isNotEmpty()) {
                item(key = "players-title") {
                    Text(
                        "Oyuncular",
                        Modifier.padding(start = 4.dp, top = 14.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(playerHits, key = { "p" + it.id + "/" + it.teamId }) { p ->
                    val team = engine.teamById[p.teamId]
                    Row(
                        Modifier.fillMaxWidth().clickable { onPlayer(p.id, p.teamId, p.name) }.padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // oyuncu fotoğrafı (yoksa baş harfler), köşesinde takım arması
                        Box(Modifier.size(40.dp)) {
                            PlayerAvatar(p.id.toIntOrNull()?.let { com.mactahmin.app.core.Media.player(it) }, initialsOf(p.name), 36.dp)
                            if (team != null) Box(
                                Modifier.align(Alignment.BottomEnd).size(18.dp)
                                    .background(MaterialTheme.colorScheme.surface, androidx.compose.foundation.shape.CircleShape)
                                    .padding(1.5.dp),
                            ) { TeamLogo(team, 15.dp) }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(team?.let { Names.display(it) }, positionLabel(p.pos)).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
