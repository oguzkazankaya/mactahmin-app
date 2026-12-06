package com.mactahmin.app.ui

import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import com.mactahmin.app.core.Names
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.LiveScore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY_TITLE = DateTimeFormatter.ofPattern("d MMMM EEEE", Locale.forLanguageTag("tr"))

/**
 * Favori takımların maçları: dünden itibaren takvimdeki bütün maçları, günlere göre.
 * (Ana listede favoriler yalnızca seçili günün başında görünür; burada önümüzdeki günler de tek bakışta.)
 */
@Composable
fun FavoritesPage(
    engine: Engine,
    live: Map<String, LiveScore>,
    goals: Map<String, GoalEvent>,
    penalties: Map<String, Boolean>,
    /** favori takımlar (üstte; dokununca takım sayfası, oradan favoriden çıkarılır) */
    followed: Set<String> = emptySet(),
    onTeam: (String) -> Unit = {},
    onOpen: (Analysis) -> Unit,
) {
    val fav = LocalFavorites.current
    val teams = fav.teams
    val days by produceState<List<Pair<LocalDate, List<Analysis>>>?>(null, engine, teams, fav.matches) {
        value = withContext(Dispatchers.Default) {
            // sayfadan çıkılınca hesap yarıda bırakılır (ana listenin yüklenmesini bekletmesin)
            val job = coroutineContext[kotlinx.coroutines.Job]
            val cancelled = { job?.isActive == false }
            val from = engine.today.minusDays(1)
            engine.calendar.tailMap(from, true).entries
                .filter { (_, ms) -> ms.any { it.home in teams || it.away in teams || it.key in fav.matches } }
                .map { (d, _) -> d to engine.dayAnalyses(d, cancelled).filter { fav.isFav(it) }.sortedBy { it.match?.kickoff } }
                .filter { it.second.isNotEmpty() }
        }
    }
    val list = days
    Column(Modifier.fillMaxSize()) {
    if (followed.isNotEmpty()) {
        Text(
            "Favori takımların",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(followed.sortedBy { Names.display(it) }) { t ->
                SoftChip(Names.display(t), { onTeam(t) }, leading = { TeamLogo(t, 18.dp) })
            }
        }
        HorizontalDivider()
    }
    when {
        list == null -> androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        list.isEmpty() -> EmptyState(
            androidx.compose.material.icons.Icons.Filled.Star,
            "Favori takımlarının yaklaşan maçı yok",
            "Takım sayfasındaki yıldıza dokunarak takımları ekle. " +
                "Maçları burada ve maç listesinin başında görünür; ilk 11, gol, kart ve sonuç bildirimleri telefonuna gelir.",
        )
        else -> LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            list.forEach { (day, ms) ->
                item(key = day.toString()) {
                    val title = when (day) {
                        engine.today -> "Bugün"
                        engine.today.minusDays(1) -> "Dün"
                        engine.today.plusDays(1) -> "Yarın"
                        else -> day.format(DAY_TITLE).replaceFirstChar { it.titlecase(Locale.forLanguageTag("tr")) }
                    }
                    SoftCard(Modifier.fillMaxWidth()) {
                        Text(
                            "$title · ${ms.size} maç",
                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        HorizontalDivider()
                        ms.forEachIndexed { i, a ->
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                            key(a.key) {
                                MatchRow(a, live[a.key], goals[a.key], penalty = penalties[a.key], showStage = true, showComp = true) { onOpen(a) }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}
