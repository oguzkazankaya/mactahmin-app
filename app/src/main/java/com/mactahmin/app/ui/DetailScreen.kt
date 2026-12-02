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
import com.mactahmin.app.core.Simulator
import com.mactahmin.app.core.RateModel
import com.mactahmin.app.core.FormItem
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.Names
import kotlin.math.roundToInt

@Composable
fun DetailScreen(engine: Engine, a: Analysis) {
    val p = a.prediction
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Header(a) }

        item { RecsCard(a) }

        item { LeagueTableCard(engine, a) }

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
            SectionCard("Gol Tahminleri") {
                ProbLine("1.5 Üst", p.over(1.5))
                ProbLine("2.5 Üst", p.over(2.5))
                ProbLine("3.5 Üst", p.over(3.5))
                ProbLine("Karşılıklı gol var", p.btts)
                ProbLine("Karşılıklı gol yok", 1 - p.btts)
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

        a.corners?.let { c ->
            item { CountCard("Korner Tahmini", "korner", c, a, a.match?.takeIf { it.played }?.let { RateModel.corners(it) }) }
        }
        a.cards?.let { c ->
            item { CountCard("Kart Tahmini (sarı + kırmızı)", "kart", c, a, a.match?.takeIf { it.played }?.let { RateModel.cards(it) }) }
        }

        if (a.markets.any { it.odds != null }) {
            item { OddsCard(a) }
        }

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

@Composable
private fun Header(a: Analysis) {
    val p = a.prediction
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LeagueTag(a.comp)
                a.match?.let {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        it.kickoff.format(DAY_MONTH) + "  " + it.kickoff.format(HOUR_MIN),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            a.stageLabel?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamHead(Names.display(a.home), a.homeRank, Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(
                        "${dec(p.lambdaHome)} - ${dec(p.lambdaAway)}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text("beklenen gol", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TeamHead(Names.display(a.away), a.awayRank, Modifier.weight(1f))
            }
            a.match?.takeIf { it.played }?.let { m ->
                Spacer(Modifier.height(10.dp))
                Text(
                    "Maç sonucu: ${m.homeGoals} - ${m.awayGoals}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Aşağıdaki tahminler yalnızca maçtan önceki verilerle hesaplanmıştır (gerçek maç öncesi tahmin).",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            a.cupNote?.let {
                Spacer(Modifier.height(10.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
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

/** Maçın liginin güncel puan durumu; maçtaki iki takım vurgulanır. */
@Composable
private fun LeagueTableCard(engine: Engine, a: Analysis) {
    data class Line(val rank: Int, val team: String, val played: Int, val gd: Int, val pts: Int)
    val lines: List<Line>
    val elo: (String) -> Double
    if (a.comp.domestic) {
        lines = engine.standings(a.comp).mapIndexed { i, r -> Line(i + 1, r.team, r.played, r.goalDiff, r.points) }
        elo = { engine.leagueElo[it] }
    } else {
        val cup = engine.cups[a.comp] ?: return
        lines = cup.table.map { Line(it.rank, it.team, it.played, it.goalDiff, it.points) }
        elo = { engine.euroElo[it] }
    }
    if (lines.isEmpty()) return
    val highlight = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    SectionCard(if (a.comp.domestic) "${a.comp.title} Puan Durumu" else "${a.comp.title} · Lig Aşaması") {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 4.dp)) {
            Text("#", Modifier.width(26.dp), style = MaterialTheme.typography.labelMedium)
            Text("Takım (Elo)", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text("O", Modifier.width(26.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            Text("AV", Modifier.width(36.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            Text("P", Modifier.width(32.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
        }
        HorizontalDivider()
        lines.forEach { l ->
            val mine = l.team == a.home || l.team == a.away
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (mine) highlight else Color.Transparent, RoundedCornerShape(6.dp))
                    .padding(vertical = 5.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val zone = if (a.comp.domestic) Color.Transparent else when {
                    l.rank <= 8 -> ResultColors.win
                    l.rank <= 24 -> Color(0xFF3F88C5)
                    else -> Color.Transparent
                }
                Row(Modifier.width(26.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(3.dp).height(16.dp).background(zone))
                    Text(" ${l.rank}", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    teamWithRating(Names.display(l.team), elo(l.team)),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (mine) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("${l.played}", Modifier.width(26.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                Text(if (l.gd > 0) "+${l.gd}" else "${l.gd}", Modifier.width(36.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                Text("${l.pts}", Modifier.width(32.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (a.comp.domestic) "Güncel puan durumu. Parantez içindeki sayı lig Elo puanıdır."
            else "UEFA resmi sıralaması. Yeşil: doğrudan Son 16, mavi: play-off. Parantez içi Avrupa Elo puanıdır.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
