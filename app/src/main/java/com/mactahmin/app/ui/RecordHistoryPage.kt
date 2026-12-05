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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Competition
import com.mactahmin.app.data.HistoryItem
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Karnedeki tahmin türleri: anahtar (record_list.json), başlık, görünüm */
enum class TrackKind(val key: String, val title: String) {
    GOLD("gold", "Altın tahminler"),
    IDEAL("ideal", "İdeal tahminler"),
    SURPRISE("surprise", "Sürpriz tahminler"),
    JOKER("joker", "Jokerler");

    val style: PredictionStyle get() = when (this) {
        GOLD -> PredictionStyle.GOLD
        IDEAL -> PredictionStyle.IDEAL
        SURPRISE -> PredictionStyle.SURPRISE
        JOKER -> PredictionStyle.JOKER
    }

    @Composable
    fun Icon(size: androidx.compose.ui.unit.Dp) = when (this) {
        GOLD -> SealIcon(style.onAccent, size)
        IDEAL -> TargetIcon(style.onAccent, size)
        SURPRISE -> BoltIcon(style.onAccent, size)
        JOKER -> SparkleIcon(style.onAccent, size)
    }

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: GOLD
    }
}

private val HISTORY_DAY = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", Locale.forLanguageTag("tr"))

/**
 * Bir tahmin türünün son 7 günlük öneri geçmişi: hangi maçta neyi önerdi, tuttu mu; bugünün henüz bitmemiş maçları
 * da (sonuç bekleniyor). Yeniden eskiye, günlere göre. Bir maça dokununca o maçın sayfası açılır.
 */
@Composable
fun RecordHistoryPage(
    kind: TrackKind,
    load: suspend () -> Map<String, List<HistoryItem>>?,
    onMatch: (HistoryItem) -> Unit,
) {
    val data by produceState<Map<String, List<HistoryItem>>?>(null, kind) { value = load() ?: emptyMap() }
    val list = data?.get(kind.key).orEmpty()
    val judged = list.count { it.hit != null }
    val hits = list.count { it.hit == true }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "head") {
            val s = kind.style
            PredictionCardFrame(s) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).background(s.accent, CircleShape), contentAlignment = Alignment.Center) { kind.Icon(13.dp) }
                        Spacer(Modifier.width(8.dp))
                        Text(kind.title.uppercase(Locale.forLanguageTag("tr")), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp, color = s.accent)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (judged == 0) "–" else "%${Math.round(100.0 * hits / judged)}",
                        style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = s.ink,
                    )
                    Text(
                        if (judged == 0) "Son 7 günde henüz sonuç yok" else "Son 7 günde $judged tahminin $hits tanesi tuttu.",
                        style = MaterialTheme.typography.bodyMedium, color = s.ink.copy(alpha = 0.9f),
                    )
                }
            }
        }
        if (data == null) item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        else if (list.isEmpty()) item(key = "empty") {
            InfoCard(if (data.isNullOrEmpty()) "Öneri geçmişi yüklenemedi. İnternet bağlantısını kontrol edip sayfayı yeniden açabilirsin." else "Son 7 günde bu türde öneri yok.")
        }
        val visible = list
        itemsIndexed(visible, key = { i, _ -> i }) { i, h ->
            if (i == 0 || visible[i - 1].date != h.date) {
                Text(
                    h.date.format(HISTORY_DAY),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = if (i == 0) 4.dp else 10.dp, bottom = 6.dp),
                )
            }
            HistoryRow(h) { onMatch(h) }
        }
    }
}

/** Geçmişteki bir öneri: yarışma, maç, önerilen seçenek ve tuttu / tutmadı işareti */
@Composable
private fun HistoryRow(h: HistoryItem, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    SoftCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    Competition.entries.firstOrNull { it.code == h.comp }?.label?.substringBefore(" (") ?: h.comp,
                    style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${h.home} - ${h.away}",
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    h.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary,
                    modifier = Modifier
                        .background(cs.primary.copy(alpha = 0.10f), RoundedCornerShape(50))
                        .padding(horizontal = 9.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            if (h.hit != null) HitIcon(h.hit, 22.dp)
            else Text("Bekliyor", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, maxLines = 1)
        }
    }
}
