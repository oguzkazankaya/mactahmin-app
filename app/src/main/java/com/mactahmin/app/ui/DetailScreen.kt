package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.CountPrediction
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Simulator
import com.mactahmin.app.core.RateModel
import com.mactahmin.app.core.FormItem
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.Names
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DetailScreen(
    engine: Engine,
    a: Analysis,
    liveAll: Map<String, LiveScore> = emptyMap(),
    onTeam: (String) -> Unit = {},
) {
    val live = liveAll[a.key]
    val p = a.prediction
    val tabs = remember(a) {
        buildList {
            add("Öneriler")
            add("Sonuç & Gol")
            if (a.corners != null) add("Korner")
            if (a.cards != null) add("Kart")
            add("Canlı Puan Durumu")
            add("Form")
            if (a.markets.any { it.odds != null }) add("Oranlar")
            add("Güçler")
        }
    }
    val pager = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)) { Header(a, live, onTeam) }
        ScrollableTabRow(
            selectedTabIndex = pager.currentPage,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            tabs.forEachIndexed { i, t ->
                Tab(
                    selected = pager.currentPage == i,
                    onClick = { scope.launch { pager.animateScrollToPage(i) } },
                    text = { Text(t, maxLines = 1) },
                )
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.Top) { page ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (tabs[page]) {
                    "Öneriler" -> {
                        item { RecsCard(a) }
                    }
                    "Sonuç & Gol" -> {
                        item {
                            SectionCard("Beklenen Gol") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Stat(Names.display(a.home), null, Modifier.weight(1f), dec(p.lambdaHome))
                                    Stat("Toplam", null, Modifier.weight(1f), dec(p.lambdaHome + p.lambdaAway))
                                    Stat(Names.display(a.away), null, Modifier.weight(1f), dec(p.lambdaAway))
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Olası skor: ${p.likelyScore.home} - ${p.likelyScore.away}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        item {
                            SectionCard("Maç Sonucu") {
                                ProbBar(p.home, p.draw, p.away, height = 12.dp)
                                Spacer(Modifier.height(10.dp))
                                Row {
                                    Outcome("1", Names.display(a.home), p.home, Modifier.weight(1f))
                                    Outcome("X", "Beraberlik", p.draw, Modifier.weight(1f))
                                    Outcome("2", Names.display(a.away), p.away, Modifier.weight(1f))
                                }
                            }
                        }
                        item {
                            SectionCard("En Olası Skorlar") {
                                p.topScores(6).chunked(3).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                                        row.forEach { s ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text("${s.home} - ${s.away}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                    Text(pct(s.p), style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            SectionCard("Gol Tahminleri") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Stat("1,5 Üst", p.over(1.5), Modifier.weight(1f))
                                    Stat("2,5 Üst", p.over(2.5), Modifier.weight(1f))
                                    Stat("3,5 Üst", p.over(3.5), Modifier.weight(1f))
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Stat("KG Var", p.btts, Modifier.weight(1f))
                                    Stat("KG Yok", 1 - p.btts, Modifier.weight(1f))
                                    Stat("4,5 Üst", p.over(4.5), Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    "Korner" -> a.corners?.let { c ->
                        item { CountCard("Korner Tahmini", "korner", c, a, a.match?.takeIf { it.played }?.let { RateModel.corners(it) }) }
                    }
                    "Kart" -> a.cards?.let { c ->
                        item { CountCard("Kart Tahmini (sarı + kırmızı)", "kart", c, a, a.match?.takeIf { it.played }?.let { RateModel.cards(it) }) }
                    }
                    "Canlı Puan Durumu" -> {
                        item { SectionCard(tableTitle(a.comp, live = true)) { LeagueTable(engine, a.comp, setOf(a.home, a.away), liveAll) } }
                    }
                    "Form" -> {
                        item {
                            SectionCard("Son 5 Maç") {
                                TeamForm(Names.display(a.home), a.homeForm)
                                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                                TeamForm(Names.display(a.away), a.awayForm)
                            }
                        }
                        item {
                            SectionCard("Aralarındaki Son Maçlar") {
                                if (a.h2h.isEmpty()) {
                                    Text("Kayıtlı maç yok.", style = MaterialTheme.typography.bodyMedium)
                                } else {
                                    a.h2h.forEach { ResultLine(it) }
                                }
                            }
                        }
                    }
                    "Oranlar" -> {
                        item { OddsCard(a) }
                    }
                    "Güçler" -> {
                        item {
                            SectionCard("Takım Güçleri") {
                                Row(Modifier.fillMaxWidth()) {
                                    Spacer(Modifier.weight(1.4f))
                                    Text(Names.display(a.home), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(Names.display(a.away), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.height(6.dp))
                                val hr = a.homeRating
                                val ar = a.awayRating
                                if (hr != null && ar != null) {
                                    CompareRow("Hücum (100 = lig ort.)", (hr.attack * 100).roundToInt().toString(), (ar.attack * 100).roundToInt().toString())
                                    CompareRow("Savunma (100 = lig ort.)", (100 / hr.defence).roundToInt().toString(), (100 / ar.defence).roundToInt().toString())
                                }
                                if (a.homeRank != null || a.awayRank != null) {
                                    CompareRow(
                                        if (a.comp.domestic) "Lig sırası" else "Lig aşaması sırası",
                                        a.homeRank?.let { "$it." } ?: "-",
                                        a.awayRank?.let { "$it." } ?: "-",
                                    )
                                }
                                CompareRow(a.eloLabel, a.homeElo.roundToInt().toString(), a.awayElo.roundToInt().toString())
                            }
                        }
                        item {
                            Text(
                                "Yöntem: ${a.method}.\nTahminler istatistiksel tahminlerdir, kesinlik içermez ve bahis tavsiyesi değildir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Küçük istatistik kutusu (yan yana dizilir) */
@Composable
private fun Stat(label: String, prob: Double?, modifier: Modifier, text: String? = null) {
    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(Modifier.padding(vertical = 8.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                text ?: pct(prob ?: 0.0),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Header(a: Analysis, live: LiveScore?, onTeam: (String) -> Unit) {
    val p = a.prediction
    val m = a.match
    val played = m?.played == true
    val liveOn = !played && live != null && live.state != "pre" && live.home != null && live.away != null
    val red = Color(0xFFE53935)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LeagueTag(a.comp)
                Spacer(Modifier.width(8.dp))
                Text(
                    listOfNotNull(
                        a.stageLabel,
                        m?.let { it.kickoff.format(DAY_MONTH) + " " + it.kickoff.format(HOUR_MIN) },
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamHead(Names.display(a.home), a.homeRank, Modifier.weight(1f).clickable { onTeam(a.home) })
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp)) {
                    when {
                        played -> {
                            Text("${m!!.homeGoals} - ${m.awayGoals}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("MS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val ls = p.likelyScore
                            val scoreHit = ls.home == m.homeGoals && ls.away == m.awayGoals
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Tahminimiz ${ls.home}-${ls.away}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(3.dp))
                                HitIcon(scoreHit, 13.dp)
                            }
                        }
                        liveOn -> {
                            Text("${live!!.home} - ${live.away}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = if (live.state == "in") red else Color.Unspecified)
                            Text(
                                if (live.state == "in") "CANLI ${live.clock}" else "MS",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (live.state == "in") red else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        else -> {
                            Text("-", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                TeamHead(Names.display(a.away), a.awayRank, Modifier.weight(1f).clickable { onTeam(a.away) })
            }
            if (played) {
                a.sim.best?.let { r ->
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Önerimiz: ${r.label} ${pct(r.prob)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        r.hit?.let {
                            Spacer(Modifier.width(3.dp))
                            HitIcon(it, 13.dp)
                        }
                    }
                }
            }
            val notes = listOfNotNull(
                a.cupNote,
                if (played) "Tahminler yalnızca maç öncesi verilerle hesaplandı." else null,
            )
            if (notes.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    notes.joinToString("\n"),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TeamHead(name: String, rank: Int?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (rank != null) {
            Text("$rank. sırada", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("maç geçmişi ›", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Outcome(label: String, team: String, prob: Double, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(pct(prob), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(team, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (prob > 0.001) {
            Text(
                "adil oran ${dec(1 / prob)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProbLine(label: String, prob: Double) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, Modifier.weight(1.3f), style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(
            progress = { prob.toFloat() },
            modifier = Modifier.weight(1f).height(6.dp),
        )
        Text(
            pct(prob),
            Modifier.width(48.dp),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.End,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun OddsCard(a: Analysis) {
    SectionCard("Oran Karşılaştırması") {
        Row {
            Text("Seçenek", Modifier.weight(1.4f), style = MaterialTheme.typography.labelMedium)
            Text("Oran", Modifier.weight(0.8f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            Text("Piyasa", Modifier.weight(0.8f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            Text("Model", Modifier.weight(0.8f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
        }
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        a.markets.filter { it.odds != null }.forEach { m ->
            val higher = m.implied != null && m.model - m.implied >= 0.05
            val color = if (higher) ResultColors.value else Color.Unspecified
            Row(Modifier.padding(vertical = 3.dp)) {
                Text(m.label, Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium, color = color)
                Text(dec(m.odds!!), Modifier.weight(0.8f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
                Text(m.implied?.let { pct(it) } ?: "-", Modifier.weight(0.8f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
                Text(pct(m.model), Modifier.weight(0.8f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, fontWeight = FontWeight.SemiBold, color = color)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Piyasa: bahis şirketlerinin ortalama oranından (marj çıkarılarak) hesaplanan olasılık. " +
                "Turuncu satırlarda model piyasadan en az 5 puan daha iyimser. Unutma: piyasa genelde basit modellerden daha isabetlidir.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TeamForm(name: String, form: List<FormItem>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        FormRow(form.map { it.result })
    }
    Spacer(Modifier.height(6.dp))
    if (form.isEmpty()) {
        Text("Kayıtlı maç yok.", style = MaterialTheme.typography.bodySmall)
    }
    form.forEach { ResultLine(it.match, it.result) }
}

@Composable
private fun ResultLine(m: Match, result: Char? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            m.kickoff.format(DAY_MONTH),
            Modifier.width(64.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            Names.display(m.home),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            " ${m.homeGoals} - ${m.awayGoals} ",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = result?.let { resultColor(it) } ?: Color.Unspecified,
        )
        Text(
            Names.display(m.away),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            m.comp.short,
            Modifier.width(32.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun CompareRow(label: String, home: String, away: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(label, Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium)
        Text(home, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
        Text(away, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

@Composable
private fun CountCard(title: String, unit: String, c: CountPrediction, a: Analysis, actual: Pair<Int, Int>?) {
    SectionCard(title) {
        CompareRow("Beklenen $unit", dec1(c.home), dec1(c.away))
        if (actual != null) {
            CompareRow("Maçta gerçekleşen", "${actual.first}", "${actual.second}")
        }
        Text(
            "Beklenen toplam: ${dec1(c.expected)}" + (actual?.let { " • gerçekleşen toplam: ${it.first + it.second}" } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        ProbLine("${Names.display(a.home)} daha çok", c.homeMore)
        ProbLine("Eşit", c.equal)
        ProbLine("${Names.display(a.away)} daha çok", c.awayMore)
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        c.lines().forEach { line ->
            val p = c.over(line)
            val total = actual?.let { it.first + it.second }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ProbLine("${Simulator.formatLine(line)} Üst", p) }
                if (total != null) {
                    Spacer(Modifier.width(6.dp))
                    HitIcon(if (p >= 0.5) total > line else total < line, 16.dp)
                }
            }
        }
    }
}

@Composable
private fun RecsCard(a: Analysis) {
    val sim = a.sim
    SectionCard(if (a.preMatch) "Simülasyon Önerileri ve Sonuçları" else "Simülasyon Önerileri") {
        Text(
            "Maç ${String.format(TR, "%,d", sim.runs)} kez simüle edildi (Elo + maç istatistikleri). " +
                "Her bahis türünden gerçekleşme ihtimali en yüksek durum, oranı en az ${dec(Simulator.MIN_ODDS)} olacak şekilde seçildi.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        if (sim.recs.isEmpty()) {
            Text("Uygun öneri bulunamadı.", style = MaterialTheme.typography.bodyMedium)
        }
        sim.best?.let { MainPickPill(it, a.preMatch) }
        Spacer(Modifier.height(8.dp))
        sim.recs.drop(1).forEach { r ->
            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(r.family, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(pct(r.prob), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(oddsText(r), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(Modifier.width(30.dp), contentAlignment = Alignment.CenterEnd) {
                    r.hit?.let { HitIcon(it, 18.dp) }
                }
            }
            HorizontalDivider()
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "\"oran ~\" bahis sitelerinin olası oranının tahminidir (marj dahil); \"oran\" yazanlar ortalama gerçek orandır.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

