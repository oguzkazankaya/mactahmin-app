package com.mactahmin.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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

/** Krallık kategorisi: değer, eşitlikte ikinci ölçüt ve satırdaki ek bilgi */
private enum class LeaderCat(
    val chip: String,
    val title: String,
    val top: Int,
    val value: (Leader) -> Double,
    val second: (Leader) -> Double,
    val note: (Leader) -> String?,
) {
    GOALS("Gol", "Gol krallığı", 25, { it.goals.toDouble() }, { it.assists.toDouble() },
        { l -> l.assists.takeIf { it > 0 }?.let { "$it asist" } }),
    ASSISTS("Asist", "Asist krallığı", 25, { it.assists.toDouble() }, { it.goals.toDouble() },
        { l -> l.goals.takeIf { it > 0 }?.let { "$it gol" } }),
    RATING("Puan", "En yüksek puan ortalaması", 15, { it.rating }, { it.rated.toDouble() },
        { l -> l.rated.takeIf { it < l.games }?.let { "$it maçta puan" } }),
    SHOTS("Şut", "En çok şut", 15, { it.stat("Shots").toDouble() }, { it.stat("OnTarget").toDouble() },
        { l -> "${l.stat("OnTarget")} isabetli" }),
    KEY("Kilit pas", "En çok kilit pas", 15, { it.stat("KeyPasses").toDouble() }, { it.assists.toDouble() },
        { l -> l.assists.takeIf { it > 0 }?.let { "$it asist" } }),
    TACKLES("Top kapma", "Top kapma + araya girme", 15, { it.stat("Tackles").toDouble() }, { 0.0 }, { null }),
    DRIBBLES("Çalım", "En çok başarılı çalım", 15, { it.stat("Dribbles").toDouble() }, { 0.0 }, { null }),
    SAVES("Kurtarış", "En çok kurtarış", 15, { it.stat("Saves").toDouble() }, { 0.0 }, { null }),
    CARDS("Kart", "En çok sarı kart", 15, { it.stat("Yellow").toDouble() }, { it.stat("Red").toDouble() },
        { l -> l.stat("Red").takeIf { it > 0 }?.let { "$it kırmızı" } }),
    ;

    fun shown(l: Leader): String = if (this == RATING) String.format(java.util.Locale.forLanguageTag("tr"), "%.2f", l.rating) else value(l).toInt().toString()
}

/**
 * Krallıklar: maç maç oyuncu istatistiklerinden (bütün sezon, yalnızca bu yarışma). Gol, asist, puan ortalaması,
 * şut, kilit pas, top kapma, çalım, kurtarış ve kart; verisi olmayan kategori gösterilmez.
 * İlk 10 gösterilir, gerisi "Tümünü göster" ile açılır; oyuncuya dokununca oyuncu sayfası.
 */
@Composable
fun LeadersCard(
    engine: Engine,
    list: List<Leader>,
    onPlayer: ((id: String, teamId: String, name: String) -> Unit)?,
    onTeam: ((String) -> Unit)?,
    initial: String = "GOALS",
) {
    var catName by rememberSaveable { mutableStateOf(initial) }
    var all by rememberSaveable { mutableStateOf(false) }
    val cats = remember(list) { LeaderCat.entries.filter { c -> list.any { c.value(it) > 0 } } }
    val cat = cats.firstOrNull { it.name == catName } ?: LeaderCat.GOALS
    val ranked = remember(list, cat) {
        val sorted = list.filter { cat.value(it) > 0 }
            .sortedWith(compareBy<Leader>({ -cat.value(it) }, { -cat.second(it) }, { it.minutes }))
        // dosyada her kategorinin ilk N'i var: başka kategori için girenler bu listeyi eksik göstermesin
        if (sorted.size > cat.top) sorted.filter { cat.value(it) >= cat.value(sorted[cat.top - 1]) } else sorted
    }
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Text(
                cat.title,
                Modifier.padding(horizontal = 12.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                (cats.ifEmpty { listOf(LeaderCat.GOALS, LeaderCat.ASSISTS) }).forEach { c ->
                    SoftChip(c.chip, { catName = c.name; all = false }, selected = c == cat)
                }
            }
            Spacer(Modifier.height(4.dp))
            Column(Modifier.padding(horizontal = 12.dp)) {
                if (ranked.isEmpty()) {
                    Text("Bu yarışmada henüz kayıt yok.", style = MaterialTheme.typography.bodyMedium)
                    return@Column
                }
                val shown = if (all) ranked else ranked.take(10)
                var prevValue = -1.0
                var rank = 0
                shown.forEachIndexed { i, p ->
                    val v = cat.value(p)
                    if (v != prevValue) { rank = i + 1; prevValue = v }
                    val team = engine.teamById[p.teamId]
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    LeaderRow(
                        rank = if (i > 0 && rank != i + 1) null else rank,
                        leader = p,
                        team = team,
                        value = cat.shown(p),
                        note = cat.note(p),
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
                    if (cat == LeaderCat.RATING) "Maç puanlarının ortalaması; yarışmada en çok maç oynayanların en az %40'ı kadar maçta puan alanlar."
                    else "Maç maç oyuncu istatistiklerinden; eşitlikte daha az dakikada yapan önde.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LeaderRow(
    rank: Int?,
    leader: Leader,
    team: String?,
    value: String,
    note: String?,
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
                        note,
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
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = if (top) accent else MaterialTheme.colorScheme.onSurface,
        )
    }
}
