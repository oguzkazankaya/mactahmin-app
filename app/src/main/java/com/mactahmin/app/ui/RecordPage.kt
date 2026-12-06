package com.mactahmin.app.ui

import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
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
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.LiveSim
import com.mactahmin.app.core.Names
import com.mactahmin.app.core.Rec
import com.mactahmin.app.data.HistoryItem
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
    /** altın tahminler ([com.mactahmin.app.core.Confidence]): motorun kaydından (öneri geçmişi yoksa) */
    val sure = Tally()
    /** sürpriz tahminler ([com.mactahmin.app.core.Surprise]) */
    val surprise = Tally()
    /** jokerler (olasılık %25-30) */
    val joker = Tally()
    /** ideal tahminler ([com.mactahmin.app.core.Ideal]) */
    val ideal = Tally()
    /** canlı skorda biten (veri henüz güncellenmemiş) maçların türleri: öneri geçmişinin sayımına eklenir */
    val liveKinds = mapOf("gold" to Tally(), "ideal" to Tally(), "surprise" to Tally(), "joker" to Tally())
    val best = Tally()
    val result = Tally()
    val goals = Tally()
    val byComp = LinkedHashMap<Competition, Tally>()
}

/** Maçın öneri geçmişindeki anahtarı (record_list.json: yarışma, görünen ev / deplasman adı) */
private fun histKey(comp: String, home: String, away: String) = "$comp|$home|$away"

/**
 * Oynanmış maçın maç öncesi tahmini nasıl çıktı:
 * en güçlü tahmin, en olası maç sonucu (1/X/2, normal süre) ve 2,5 gol Üst/Alt (olasılığı yüksek taraf).
 * Veride henüz oynanmamış ama canlı skorda biten maç ([live]) canlı sonuca göre değerlendirilir; öneri geçmişinde
 * sonucu zaten olan maçın ([judged]) türleri yeniden sayılmaz.
 */
private fun recordOf(day: LocalDate, list: List<Analysis>, live: Map<String, LiveScore>, judged: Set<String>, pending: Set<String>): DayRecord {
    val r = DayRecord(day)
    for (a in list) {
        val m = a.match ?: continue
        if (a.limited) continue
        val l = if (m.played) null else live[a.key]?.takeIf { it.state == "post" && !it.postponed } ?: continue
        val score = if (l == null) (m.regHomeGoals ?: m.homeGoals ?: continue) to (m.regAwayGoals ?: m.awayGoals ?: continue)
            else LiveSim.regulationScore(l)
        fun hit(rec: Rec?): Boolean? = if (rec == null) null else if (l == null) rec.hit else LiveSim.judge(listOf(rec), l).first().hit
        val gold = a.sim.recs.firstOrNull { it.sure }
        val hk = histKey(m.comp.code, Names.display(m.home), Names.display(m.away))
        if (l == null) {
            a.sim.recs.forEach { if (it.sure) r.sure.add(it.hit) }
            a.sim.surprise?.let { r.surprise.add(it.hit) }
            a.sim.joker?.let { r.joker.add(it.hit) }
            a.sim.ideal?.let { r.ideal.add(it.hit) }
            // telefondaki veri öneri geçmişinden yeni: oynanmış maç geçmişte hâlâ bekliyorsa gün sayımında yok, buradan eklenir
            if (hk in pending) {
                r.liveKinds.getValue("gold").add(gold?.hit)
                r.liveKinds.getValue("surprise").add(a.sim.surprise?.hit)
                r.liveKinds.getValue("joker").add(a.sim.joker?.hit)
                r.liveKinds.getValue("ideal").add(a.sim.ideal?.hit)
            }
        } else if (hk !in judged) {
            r.liveKinds.getValue("gold").add(hit(gold))
            r.liveKinds.getValue("surprise").add(hit(a.sim.surprise))
            r.liveKinds.getValue("joker").add(hit(a.sim.joker))
            r.liveKinds.getValue("ideal").add(hit(a.sim.ideal))
        }
        val best = hit(a.sim.best)
        r.best.add(best)
        if (best != null) r.byComp.getOrPut(a.comp) { Tally() }.add(best)
        if (score == null) continue
        val (hg, ag) = score
        // maç kartında gösterilen (simülasyon) oranlarla değerlendirilir
        val p = a.prediction
        val o = a.sim.outcomes
        val ph = o?.home ?: p.home; val pd = o?.draw ?: p.draw; val pa = o?.away ?: p.away
        val pick = when {
            ph >= pd && ph >= pa -> 1
            pa > pd -> 2
            else -> 0
        }
        val actual = when { hg > ag -> 1; hg < ag -> 2; else -> 0 }
        r.result.add(pick == actual)
        r.goals.add(((o?.over25 ?: p.over(2.5)) >= 0.5) == (hg + ag >= 3))
    }
    return r
}

/**
 * Tahmin karnesi: son 7 / 14 günde oynanmış maçlarda maç öncesi tahminlerin isabeti
 * (en güçlü tahmin, maç sonucu, 2,5 gol), liglere ve günlere göre. Bir güne dokununca o günün maç listesi açılır.
 * Altın / ideal / sürpriz / joker sayıları öneri geçmişiyle ve isabet sayacıyla aynı kayıttan (record_list.json,
 * [loadKarne]); canlı skorda biten maçlar veri güncellenmeden hemen sayılır, sayfa maç bittikçe kendini yeniler.
 */
@Composable
fun RecordPage(
    engine: Engine,
    live: Map<String, LiveScore> = emptyMap(),
    loadKarne: suspend () -> Pair<Map<LocalDate, Map<String, IntArray>>?, Map<String, List<HistoryItem>>?> = { null to null },
    onKind: (TrackKind) -> Unit = {},
    onDay: (LocalDate) -> Unit,
) {
    var span by rememberSaveable { mutableIntStateOf(7) }
    // hesabı biten dönem (yükleme çubuğu bunun için)
    var doneSpan by androidx.compose.runtime.remember { mutableIntStateOf(0) }
    // türlerin gün gün sayımı + öneri geçmişi (veri her yenilendiğinde yeniden bakılır; dosya 15 dakikada bir indirilir)
    val karne by produceState<Pair<Map<LocalDate, Map<String, IntArray>>?, Map<String, List<HistoryItem>>?>?>(null, engine) { value = loadKarne() }
    // dönemdeki günlerde canlı skorda biten, veride henüz oynanmamış maçlar: biri bitince karne yeniden hesaplanır
    val spanFrom = engine.today.minusDays(span.toLong() - 1)
    val liveDone = androidx.compose.runtime.remember(engine, live, span) {
        live.filter { (k, l) -> l.state == "post" && !l.postponed }.keys.filter { k ->
            var d = engine.today
            var found = false
            while (!found && !d.isBefore(spanFrom) && !d.isBefore(engine.today.minusDays(2))) {
                found = engine.calendar[d].orEmpty().any { it.key == k && !it.played }
                d = d.minusDays(1)
            }
            found
        }.toSortedSet()
    }
    val judged = androidx.compose.runtime.remember(karne) {
        karne?.second?.values?.flatten()?.filter { it.hit != null }?.map { histKey(it.comp, it.home, it.away) }?.toSet()
    }
    // öneri geçmişinde sonucu beklenen maçlar (oynanmış görünüyorsa türleri gün sayımına eklenir)
    val pendingHist = androidx.compose.runtime.remember(karne) {
        karne?.second?.values?.flatten()?.filter { it.hit == null }?.map { histKey(it.comp, it.home, it.away) }?.toSet()
    }
    // günler hesaplandıkça eklenir (bir günün hesabı maç sayısına göre birkaç yüz milisaniye sürebilir)
    val days by produceState<List<DayRecord>?>(null, engine, span, liveDone, judged, pendingHist) {
        val liveNow = live
        val judgedNow = judged.orEmpty()
        // öneri geçmişinin gün sayımı yoksa (eski dosya) motorun kaydı zaten sayılır: ek yok
        val pendingNow = if (karne?.first == null) emptySet() else pendingHist.orEmpty()
        val job = coroutineContext[kotlinx.coroutines.Job]
        val cancelled = { job?.isActive == false }
        val acc = ArrayList<DayRecord>()
        var d = engine.today
        val from = engine.today.minusDays(span.toLong() - 1)
        // yeniden hesapta (maç bitti) eski liste ekranda kalır, yükleme çubuğu yalnızca ilk hesapta
        val first = value == null || doneSpan != span
        if (first) value = emptyList()
        while (!d.isBefore(from)) {
            val day = d
            if (engine.calendar[day].orEmpty().any { it.played || it.key in liveDone }) {
                val rec = withContext(Dispatchers.Default) { recordOf(day, engine.dayAnalyses(day, cancelled), liveNow, judgedNow, pendingNow) }
                if (rec.best.total + rec.result.total + rec.sure.total + rec.surprise.total + rec.joker.total + rec.ideal.total +
                    rec.liveKinds.values.sumOf { it.total } > 0) {
                    acc += rec
                    if (first) value = acc.toList()
                }
            }
            d = d.minusDays(1)
        }
        value = acc.toList()
        doneSpan = span
    }
    val list = days.orEmpty()
    val done = doneSpan == span && days != null
    val best = Tally(); val result = Tally(); val goals = Tally(); val sure = Tally(); val surprise = Tally(); val joker = Tally(); val ideal = Tally()
    val comps = LinkedHashMap<Competition, Tally>()
    val kindDays = karne?.first
    list.forEach { r ->
        best += r.best; result += r.result; goals += r.goals
        if (kindDays == null) { sure += r.sure; surprise += r.surprise; joker += r.joker; ideal += r.ideal }
        sure += r.liveKinds.getValue("gold"); surprise += r.liveKinds.getValue("surprise")
        joker += r.liveKinds.getValue("joker"); ideal += r.liveKinds.getValue("ideal")
        r.byComp.forEach { (c, t) -> comps.getOrPut(c) { Tally() } += t }
    }
    // türler: öneri geçmişiyle aynı kayıt (kilitli kayıtta tür işareti olmayan günler de yeniden değerlendirilmiş hâliyle)
    kindDays?.forEach { (d, m) ->
        if (d.isBefore(spanFrom) || d.isAfter(engine.today)) return@forEach
        fun t(k: String) = Tally().apply { m[k]?.let { hit = it[0]; total = it[1] } }
        sure += t("gold"); ideal += t("ideal"); surprise += t("surprise"); joker += t("joker")
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "span") {
            // dönem seçimi: uygulamanın diğer sekmeleri gibi hap seçici
            val spans = listOf(7, 14)
            PillTabRow(spans.indexOf(span).coerceAtLeast(0), spans.map { "Son $it gün" }, { span = spans[it] }, scrollable = false)
        }
        if (!done) item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        // ana ölçü: motorun emin olduğu tahminler (yalnızca bunlar "öneri"; kalanlar olasılık)
        // sıra: altın, ideal, sürpriz, joker; karta dokununca türün bütün öneri geçmişi
        for ((kind, t) in listOf(TrackKind.GOLD to sure, TrackKind.IDEAL to ideal, TrackKind.SURPRISE to surprise, TrackKind.JOKER to joker)) {
            item(key = kind.key) { TallyCard(kind, t) { onKind(kind) } }
        }
        item(key = "sum") {
            SoftCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    // ana ölçü: her maçın en güçlü tahmini
                    Text("En güçlü tahmin", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            share(best),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (best.total == 0) "Henüz sonuç yok" else "${best.total} maçın ${best.hit}'${suffix(best.hit)} tuttu",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    HitBar(best, 10.dp)
                    // sayılmayan maçlar açıkça (paydalar farklı görünüp hata sanılmasın)
                    val skipped = result.total - best.total
                    if (skipped > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "$skipped maç sayılmadı: korner / kart verisi henüz gelmedi ya da yeterince güçlü tahmin çıkmadı.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item(key = "pair") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniTally("Maç sonucu", "En olası 1 / X / 2", result, Modifier.weight(1f))
                MiniTally("2,5 gol", "Üst mü alt mı", goals, Modifier.weight(1f))
            }
        }
        if (comps.isNotEmpty()) item(key = "comps") {
            SectionCard("Liglere göre en güçlü tahmin") {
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
                        Text("${t.hit}/${t.total}", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text(share(t), Modifier.widthIn(min = 44.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
            }
        }
        if (list.isNotEmpty()) item(key = "days-title") {
            Text("Günlere göre", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        }
        items(list, key = { it.day.toString() }) { r ->
            SoftCard(Modifier.fillMaxWidth(), onClick = { onDay(r.day) }) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(dayTitle(engine, r.day), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${r.result.total} maç",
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
            EmptyState(
                androidx.compose.material.icons.Icons.Filled.CheckCircle,
                "Henüz sonuç yok",
                "Bu dönemde sonucu belli olan maç yok. Maçlar oynandıkça tahminlerin tutup tutmadığı burada görünür.",
            )
        }
        item(key = "note") {
            Text(
                "Tahmin motorumuzun yalnızca maç öncesi verilerle yaptığı tahminler. Tahmin yapılmayan kupa maçları (alt lig takımları) dahil değildir.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }
}

private fun share(t: Tally): String = if (t.total == 0) "" else "%${Math.round(100.0 * t.hit / t.total)}"

private fun dayTitle(engine: Engine, d: LocalDate): String = when (d) {
    engine.today -> "Bugün"
    engine.today.minusDays(1) -> "Dün"
    else -> d.format(REC_DAY).replaceFirstChar { it.titlecase(Locale.forLanguageTag("tr")) }
}

/** "77'si" / "64'ü": Türkçe iyelik eki (sayının okunuşuna göre) */
private fun suffix(n: Int): String {
    val last = when {
        n == 0 -> "sıfır"
        n % 10 != 0 -> listOf("", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz")[n % 10]
        n % 100 != 0 -> listOf("", "on", "yirmi", "otuz", "kırk", "elli", "altmış", "yetmiş", "seksen", "doksan")[(n / 10) % 10]
        n % 1000 != 0 -> "yüz"
        else -> "bin"
    }
    val v = last.last { it in "aeıioöuü" }
    val i = when (v) { 'a', 'ı' -> "ı"; 'e', 'i' -> "i"; 'o', 'u' -> "u"; else -> "ü" }
    // ünlüyle biten sayıda araya "s" girer (yedi → 7'sinde, altı → 6'sında); bulunma eki de uyar
    return (if (last.last() in "aeıioöuü") "s" else "") + i + (if (i == "ı" || i == "u") "nda" else "nde")
}

/** Tutma çubuğu: yeşil kısım tutan, gri kısım tutmayan */
@Composable
private fun HitBar(t: Tally, height: androidx.compose.ui.unit.Dp) {
    val f = if (t.total == 0) 0f else t.hit.toFloat() / t.total
    val anim by androidx.compose.animation.core.animateFloatAsState(f, androidx.compose.animation.core.tween(Motion.PAGE_IN), label = "karne")
    Box(
        Modifier.fillMaxWidth().height(height)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            Modifier.fillMaxWidth(anim).height(height)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

/** Küçük karne kutusu: başlık, yüzde, "x/y tuttu" ve çubuk */
@Composable
private fun MiniTally(title: String, sub: String, t: Tally, modifier: Modifier = Modifier) {
    SoftCard(modifier) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Text(share(t), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("${t.hit}/${t.total} tuttu", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            HitBar(t, 6.dp)
        }
    }
}

/** Altın / ideal / sürpriz / joker karnesi: kendi kart renginde (temadan bağımsız); dokununca öneri geçmişi */
@Composable
private fun TallyCard(kind: TrackKind, t: Tally, onClick: () -> Unit) {
    val style = kind.style
    val white = style.ink
    PredictionCardFrame(style, onClick = onClick) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).background(style.accent, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) { kind.Icon(13.dp) }
                Spacer(Modifier.width(8.dp))
                Text(
                    kind.title.uppercase(Locale.forLanguageTag("tr")), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold,
                    letterSpacing = androidx.compose.ui.unit.TextUnit(1.2f, androidx.compose.ui.unit.TextUnitType.Sp), color = style.accent,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text("Geçmiş ›", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = style.accent, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(share(t), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = white)
                Spacer(Modifier.width(10.dp))
                Text(
                    if (t.total == 0) "Henüz sonuç yok" else "${t.total} tahminin ${t.hit}'${suffix(t.hit)} tuttu",
                    style = MaterialTheme.typography.bodyMedium,
                    color = white.copy(alpha = 0.9f),
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Text(
                "Seçili dönemde. Son ve sıradaki tahminler için dokun.",
                style = MaterialTheme.typography.labelSmall,
                color = white.copy(alpha = 0.75f),
            )
        }
    }
}
