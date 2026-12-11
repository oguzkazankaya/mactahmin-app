package com.mactahmin.app.ui

import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Engine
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
}

/**
 * Tahmin karnesi: dört türün (altın, ideal, sürpriz, joker) isabeti, maç kartlarındaki halkayla aynı sayı (kullanıcı kuralı:
 * bir türün yüzdesi her yerde aynı): [TrackRecordState] (record.json, 1 Aralık 2026'dan bu yana biten bütün maçlar).
 * Altında tahminlerin başladığı günden bu yana gün gün tür sayımı (record_list.json "days", yüzdesiz "tutan / sayılan"); canlı skorda biten,
 * veride henüz sonucu olmayan öneriler o güne hemen eklenir ([judgeLive], [liveKey] değişince yeniden bakılır).
 * Bir türe dokununca öneri geçmişi, bir güne dokununca o günün maç listesi açılır.
 */
@Composable
fun RecordPage(
    engine: Engine,
    loadKarne: suspend () -> Pair<Map<LocalDate, Map<String, IntArray>>?, Map<String, List<HistoryItem>>?> = { null to null },
    liveKey: Any? = null,
    judgeLive: suspend (TrackKind, HistoryItem) -> Boolean? = { _, _ -> null },
    onKind: (TrackKind) -> Unit = {},
    onDay: (LocalDate) -> Unit,
) {
    val karne by produceState<Pair<Map<LocalDate, Map<String, IntArray>>?, Map<String, List<HistoryItem>>?>?>(null, engine) { value = loadKarne() }
    // canlı skorda biten maçların önerileri: gün -> tür -> sayaç
    val liveDays by produceState<Map<LocalDate, Map<TrackKind, Tally>>>(emptyMap(), karne, liveKey) {
        val hist = karne?.second ?: return@produceState
        val now = java.time.LocalDateTime.now(java.time.ZoneId.of("Europe/Istanbul"))
        val out = HashMap<LocalDate, HashMap<TrackKind, Tally>>()
        for (k in TrackKind.entries) for (h in hist[k.key].orEmpty()) {
            if (h.hit != null || (h.kickoff ?: h.date.atStartOfDay()).isAfter(now)) continue
            val v = runCatching { judgeLive(k, h) }.getOrNull() ?: continue
            out.getOrPut(h.date) { HashMap() }.getOrPut(k) { Tally() }.add(v)
        }
        value = out
    }
    val stats = TrackRecordState.stats
    // 1 Aralık 2026'dan bu yana bütün günler (kullanıcı kuralı: "son 7 / 14 gün" gibi dönem yok)
    val from = com.mactahmin.app.core.Engine.PREDICTIONS_SINCE.toLocalDate()
    val days = (karne?.first?.keys.orEmpty() + liveDays.keys).filter { !it.isBefore(from) && !it.isAfter(engine.today) }.toSortedSet(compareByDescending { it }).map { d ->
        d to TrackKind.entries.associateWith { k ->
            Tally().apply {
                karne?.first?.get(d)?.get(k.key)?.let { hit = it[0]; total = it[1] }
                liveDays[d]?.get(k)?.let { hit += it.hit; total += it.total }
            }
        }
    }.filter { (_, m) -> m.values.any { it.total > 0 } }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // sıra: altın, ideal, sürpriz, joker; karta dokununca türün öneri geçmişi
        for (kind in TrackKind.entries) {
            item(key = kind.key) { TallyCard(kind, stats?.let { trackTally(it, kind) }, stats?.since) { onKind(kind) } }
        }
        if (karne == null) item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (days.isNotEmpty()) item(key = "days-title") {
            Text("Günlere göre", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        }
        items(days, key = { it.first.toString() }) { (d, m) -> DayCard(dayTitle(engine, d), m) { onDay(d) } }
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

/** Türün bugüne kadarki sayacı (maç kartındaki halkayla aynı) */
fun trackTally(s: com.mactahmin.app.core.TrackStats, kind: TrackKind): com.mactahmin.app.core.TrackTally? = when (kind) {
    TrackKind.GOLD -> s.gold
    TrackKind.IDEAL -> s.ideal
    TrackKind.SURPRISE -> s.surprise
    TrackKind.JOKER -> s.joker
}

/** Sayaç henüz gelmediyse maç kartlarının kullandığı ilk sayım ([com.mactahmin.app.core.TrackRecord]) */
fun trackFallback(kind: TrackKind): Double = when (kind) {
    TrackKind.GOLD -> com.mactahmin.app.core.TrackRecord.GOLD
    TrackKind.IDEAL -> com.mactahmin.app.core.TrackRecord.IDEAL
    TrackKind.SURPRISE -> com.mactahmin.app.core.TrackRecord.SURPRISE
    TrackKind.JOKER -> com.mactahmin.app.core.TrackRecord.JOKER
}

/** Bir türün yüzdesi: maç kartındaki halkayla aynı hesap (sayaç yoksa ilk sayım) */
fun trackPercent(t: com.mactahmin.app.core.TrackTally?, kind: TrackKind): String =
    "%" + Math.round(100 * (t?.rate ?: trackFallback(kind)))

/** "102 tahminin 71'inde tuttu" (sayaç yoksa boş) */
fun trackCount(t: com.mactahmin.app.core.TrackTally?): String =
    if (t == null || t.n == 0) "" else "${t.n} tahminin ${t.hit}'${suffix(t.hit)} tuttu"

/** Bir günün kartı: gün adı ve her türün "tutan / sayılan" sayısı (türün simgesiyle; yüzde yok) */
@Composable
private fun DayCard(title: String, m: Map<TrackKind, Tally>, onClick: () -> Unit) {
    SoftCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                    Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                for (k in TrackKind.entries) {
                    val t = m[k]
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        if (t != null && t.total > 0) {
                            Box(Modifier.size(20.dp).background(k.style.accent, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) { k.Icon(12.dp) }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${t.hit}/${t.total}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                                maxLines = 1, softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}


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

/** Altın / ideal / sürpriz / joker karnesi: kendi kart renginde (temadan bağımsız); yüzde maç kartlarıyla aynı, dokununca öneri geçmişi */
@Composable
private fun TallyCard(kind: TrackKind, t: com.mactahmin.app.core.TrackTally?, since: LocalDate?, onClick: () -> Unit) {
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
                Text(trackPercent(t, kind), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = white)
                Spacer(Modifier.width(10.dp))
                Text(
                    trackCount(t),
                    style = MaterialTheme.typography.bodyMedium,
                    color = white.copy(alpha = 0.9f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Text(
                "${sinceText(since)} itibaren.",
                style = MaterialTheme.typography.labelSmall,
                color = white.copy(alpha = 0.75f),
            )
        }
    }
}
