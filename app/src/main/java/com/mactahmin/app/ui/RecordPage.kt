package com.mactahmin.app.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.Engine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val REC_DAY = DateTimeFormatter.ofPattern("d MMMM EEEE", Locale.forLanguageTag("tr"))

/** Tutan / değerlendirilen sayacı */
private class Tally {
    var hit = 0
    var total = 0
    fun add(h: Boolean?) {
        if (h == null) return
        total++
        if (h) hit++
    }
    operator fun plusAssign(o: Tally) { hit += o.hit; total += o.total }
}

/** Bir günün tahmin karnesi */
private class DayRecord(val day: LocalDate) {
    val best = Tally()
    val result = Tally()
    val goals = Tally()
    val quick = Tally()
    val byComp = LinkedHashMap<Competition, Tally>()
}

/**
 * Oynanmış maçın maç öncesi tahmini nasıl çıktı:
 * en güçlü tahmin, en olası maç sonucu (1/X/2, normal süre) ve 2,5 gol Üst/Alt (olasılığı yüksek taraf).
 */
private fun recordOf(day: LocalDate, list: List<Analysis>): DayRecord {
    val r = DayRecord(day)
    for (a in list) {
        val m = a.match ?: continue
        if (!m.played || a.limited) continue
        val hg = m.regHomeGoals ?: m.homeGoals!!
        val ag = m.regAwayGoals ?: m.awayGoals!!
        val best = a.sim.best?.hit
        r.best.add(best)
        if (best != null) r.byComp.getOrPut(a.comp) { Tally() }.add(best)
        val p = a.prediction
        val pick = when {
            p.home >= p.draw && p.home >= p.away -> 1
            p.away > p.draw -> 2
            else -> 0
        }
        val actual = when { hg > ag -> 1; hg < ag -> 2; else -> 0 }
        r.result.add(pick == actual)
        r.goals.add((p.over(2.5) >= 0.5) == (hg + ag >= 3))
        // maç listesinde "v" altında gösterilen kısa öneri
        r.quick.add(
            when (quickPick(p).first) {
                "MS 1" -> hg > ag
                "MS X" -> hg == ag
                "MS 2" -> hg < ag
                "2,5 Üst" -> hg + ag >= 3
                else -> hg + ag <= 2
            },
        )
    }
    return r
}

/**
 * Tahmin karnesi: son 7 / 14 günde oynanmış maçlarda maç öncesi tahminlerin isabeti
 * (en güçlü tahmin, maç sonucu, 2,5 gol), liglere ve günlere göre. Bir güne dokununca o günün maç listesi açılır.
 */
@Composable
fun RecordPage(engine: Engine, onDay: (LocalDate) -> Unit) {
    var span by rememberSaveable { mutableIntStateOf(7) }
    // hesabı biten dönem (yükleme çubuğu bunun için)
    var doneSpan by androidx.compose.runtime.remember { mutableIntStateOf(0) }
    // günler hesaplandıkça eklenir (bir günün hesabı maç sayısına göre birkaç yüz milisaniye sürebilir)
    val days by produceState<List<DayRecord>?>(null, engine, span) {
        value = emptyList()
        val job = coroutineContext[kotlinx.coroutines.Job]
        val cancelled = { job?.isActive == false }
        val acc = ArrayList<DayRecord>()
        var d = engine.today
        val from = engine.today.minusDays(span.toLong() - 1)
        while (!d.isBefore(from)) {
            val day = d
            if (engine.calendar[day].orEmpty().any { it.played }) {
                val rec = withContext(Dispatchers.Default) { recordOf(day, engine.dayAnalyses(day, cancelled)) }
                if (rec.best.total + rec.result.total > 0) {
                    acc += rec
                    value = acc.toList()
                }
            }
            d = d.minusDays(1)
        }
        value = acc.toList()
        doneSpan = span
    }
    val list = days.orEmpty()
    val done = doneSpan == span && days != null
    val best = Tally(); val result = Tally(); val goals = Tally(); val quick = Tally()
    val comps = LinkedHashMap<Competition, Tally>()
    list.forEach { r ->
        best += r.best; result += r.result; goals += r.goals; quick += r.quick
        r.byComp.forEach { (c, t) -> comps.getOrPut(c) { Tally() } += t }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "span") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(7, 14).forEach { n ->
                    FilterChip(selected = span == n, onClick = { span = n }, label = { Text("Son $n gün") })
                }
            }
        }
        if (!done) item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        item(key = "sum") {
            Card(Modifier.fillMaxWidth(), border = cardBorder()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Maç öncesi tahminler nasıl çıktı", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    TallyRow("En güçlü tahmin", "Her maçın en olası bulduğumuz tahmini", best, big = true)
                    TallyRow("Listedeki kısa öneri", "Maç listesinde \"v\" altında gösterilen", quick)
                    TallyRow("Maç sonucu", "En olası 1 / X / 2 (normal süre)", result)
                    TallyRow("2,5 gol Üst / Alt", "Olasılığı yüksek olan taraf", goals)
                }
            }
        }
        if (comps.isNotEmpty()) item(key = "comps") {
            SectionCard("Liglere göre (en güçlü tahmin)") {
                comps.entries.sortedByDescending { it.value.total }.forEachIndexed { i, (c, t) ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            c.label.substringBefore(" ("),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text("${t.hit}/${t.total}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text(share(t), Modifier.width(44.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
            }
        }
        if (list.isNotEmpty()) item(key = "days-title") {
            Text("Günlere göre", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        }
        items(list, key = { it.day.toString() }) { r ->
            Card(Modifier.fillMaxWidth().clickable { onDay(r.day) }, border = cardBorder()) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(dayTitle(engine, r.day), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Maç sonucu ${r.result.hit}/${r.result.total} · 2,5 gol ${r.goals.hit}/${r.goals.total}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(share(r.best), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text("${r.best.hit}/${r.best.total} tuttu", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (done && list.isEmpty()) item(key = "empty") {
            Text(
                "Bu dönemde sonucu belli olan maç yok.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp),
            )
        }
        item(key = "note") {
            Text(
                "Tahminler yalnızca maç öncesi verilerle yeniden hesaplanır; sonradan gelen sonuçlar tahmini etkilemez. " +
                    "Korner ve kart tahminleri, maçın korner / kart verisi geldiğinde sayılır. Tahmin yapılmayan kupa maçları (alt lig takımları) dahil değildir.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }
}

private fun share(t: Tally): String = if (t.total == 0) "–" else "%${Math.round(100.0 * t.hit / t.total)}"

private fun dayTitle(engine: Engine, d: LocalDate): String = when (d) {
    engine.today -> "Bugün"
    engine.today.minusDays(1) -> "Dün"
    else -> d.format(REC_DAY).replaceFirstChar { it.titlecase(Locale.forLanguageTag("tr")) }
}

@Composable
private fun TallyRow(title: String, sub: String, t: Tally, big: Boolean = false) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    share(t),
                    style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text("${t.hit}/${t.total} tuttu", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        val f = if (t.total == 0) 0f else t.hit.toFloat() / t.total
        Box(Modifier.fillMaxWidth()) {
            ProbBar(f.toDouble(), 0.0, (1 - f).toDouble(), height = if (big) 8.dp else 6.dp)
        }
    }
}
