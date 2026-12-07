package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Kind
import com.mactahmin.app.core.Names

/** Favori takım seçme: liglerin takımları sekmelerde, istenen kadar takım seçilir (sınır yok). */
@Composable
fun TeamPickerPage(
    engine: Engine,
    selected: Set<String>,
    /** ilk kurulumda ya da üye olunca açıldı: "Şimdi değil" ile geçilebilir */
    onboarding: Boolean,
    onToggle: (String) -> Unit,
    onDone: () -> Unit,
) {
    val leagues = remember { Competition.entries.filter { it.kind == Kind.LEAGUE } }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // son sekme milli takımlar (verideki milli maçlarda oynayanlar, Türkçe alfabe sırasıyla)
    val nationalTab = tab >= leagues.size
    val comp = leagues[tab.coerceIn(0, leagues.lastIndex)]
    val teams = remember(engine, comp, nationalTab) {
        if (nationalTab) {
            val tr = java.text.Collator.getInstance(java.util.Locale.forLanguageTag("tr"))
            engine.nationalTeams().sortedWith(compareBy(tr) { Names.display(it) })
        } else engine.teams(comp)
    }
    val listState = rememberLazyListState()
    // başka lige geçince liste başa döner
    LaunchedEffect(comp, nationalTab) { listState.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        SoftCard(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(34.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Notifications, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
                Spacer(Modifier.width(12.dp))
                Text(
                    "İstediğin kadar takım seç: lig, kupa, Avrupa ve milli maçlarda ilk 11, gol, kırmızı kart, kaçan penaltı ve sonuç bildirimleri gelir.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Box(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            PillTabRow(tab, leagues.map { listOfNotNull(it.flag, it.title).joinToString(" ") } + "🌍 Milli takımlar", { tab = it })
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
        ) {
            if (teams.isEmpty()) {
                item(key = "bos") {
                    Text(
                        if (nationalTab) "Milli takım listesi henüz yok." else "Bu ligin takım listesi henüz yok.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                item(key = "liste") {
                    SoftCard(Modifier.fillMaxWidth()) {
                        Column {
                            teams.forEachIndexed { i, t ->
                                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                PickRow(t, t in selected) { onToggle(t) }
                            }
                        }
                    }
                }
            }
        }
        // alt çubuk: seçilen takım sayısı ve bitir
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onboarding) TextButton(onClick = onDone) { Text("Şimdi değil", maxLines = 1) }
                Button(onClick = onDone, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text(if (selected.isEmpty()) "Bitti" else "Bitti · ${selected.size} takım", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PickRow(team: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickableRow(onClick)
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeamLogo(team, 34.dp)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            TeamNameText(team, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
        Icon(
            if (on) Icons.Filled.Star else ImageVector.vectorResource(com.mactahmin.app.R.drawable.ic_star_border),
            contentDescription = if (on) "Favorilerden çıkar" else "Favorilerime ekle",
            tint = if (on) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(26.dp),
        )
    }
}

/** Satırın tamamı dokunulabilir; seçimde hafif titreşim */
@Composable
private fun Modifier.clickableRow(onClick: () -> Unit): Modifier {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    return this.clickable {
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        onClick()
    }
}
