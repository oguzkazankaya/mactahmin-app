package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Headline
import com.mactahmin.app.core.Headlines
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.MatchSummary

/**
 * Biten maçın manşeti (skor, olaylar, istatistik ve oyuncu puanlarından; ek istek yok).
 * Maç bitmediyse ya da skor bilinmiyorsa hiçbir şey çizmez.
 */
@Composable
fun HeadlineCard(
    home: String, away: String, m: Match?, info: LiveScore?, summary: MatchSummary?,
    /** oyuncu adlarının doğru yazımı için bu sezonun oyuncu dizini kullanılsın (eski sezon maçında yok) */
    playerNames: Boolean = false,
) {
    val finished = m?.played == true || info?.state == "post"
    val hg = m?.homeGoals ?: info?.home
    val ag = m?.awayGoals ?: info?.away
    if (!finished || hg == null || ag == null) return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val season = m?.season
    // oyuncu dizini (oyuncu arama ile aynı dosya, bellekte tutulur); gelene kadar maçtaki adlarla yazılır
    val names by androidx.compose.runtime.produceState(emptyMap<String, String>(), playerNames, season) {
        if (playerNames && season != null) value = playerNameMap(ctx, season)
    }
    val headline = remember(home, away, hg, ag, m?.cup, m?.neutral, m?.regHomeGoals, info, summary, names) {
        runCatching {
            Headlines.build(
                home, away, hg, ag,
                events = info?.events.orEmpty(),
                stats = summary?.stats?.takeIf { it.isNotEmpty() } ?: info?.stats.orEmpty(),
                ratings = summary?.ratings.orEmpty(),
                lineups = summary?.lineups,
                cup = m?.cup,
                extraTime = info?.extraTime == true || m?.regHomeGoals != null,
                neutral = m?.neutral == true,
                points = m?.comp?.kind == com.mactahmin.app.core.Kind.LEAGUE || m?.cup?.stage == com.mactahmin.app.core.Stages.LEAGUE_PHASE,
                names = names,
                seed = (m?.key ?: "$home|$away|$hg|$ag").hashCode(),
            )
        }.getOrNull()
    } ?: return
    HeadlineView(headline)
}

/** Oyuncu kimliği -> ad (oyuncu dizininden; sezon başına bir kez kurulur) */
private suspend fun playerNameMap(ctx: android.content.Context, season: String): Map<String, String> {
    nameMapCache?.let { (s, map) -> if (s == season) return map }
    val list = runCatching { com.mactahmin.app.data.Players.index(ctx, season) }.getOrNull().orEmpty()
    if (list.isEmpty()) return emptyMap()
    val map = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { list.associate { it.id to it.name } }
    nameMapCache = season to map
    return map
}

@Volatile private var nameMapCache: Pair<String, Map<String, String>>? = null

@Composable
fun HeadlineView(headline: Headline) {
    SoftCard(Modifier.fillMaxWidth()) {
        // başlık bandı: marka yeşili geçiş, beyaz yazı
        Column(Modifier.fillMaxWidth().background(BrandGradient).padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(18.dp).height(3.dp).background(Color.White.copy(alpha = 0.85f), RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(8.dp))
                Text(
                    "MAÇ SONU",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                headline.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
        if (headline.lines.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                headline.lines.forEachIndexed { i, line ->
                    if (i > 0) Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier.padding(top = 7.dp).size(6.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
