package com.mactahmin.app.ui

import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
private val HISTORY_TIME = DateTimeFormatter.ofPattern("HH:mm")

/** Bölümde ilk açılışta gösterilen tahmin sayısı (kalanı "Tümünü gör" ile) */
private const val SECTION_FIRST = 5

/**
 * Öneri geçmişinde sonucu olmayan öneri tuttu mu: maç canlı skorda bittiyse canlı sonuca göre, telefondaki veri öneri
 * geçmişinden yeniyse (maç oynanmış) motorun kaydından; bitmediyse ya da maç bulunamadıysa null. Önerinin adı motorun
 * kaydıyla aynı olmalı (kilitli tahmin).
 */
suspend fun judgeHistoryLive(engine: com.mactahmin.app.core.Engine, live: Map<String, com.mactahmin.app.core.LiveScore>, kind: TrackKind, h: HistoryItem): Boolean? =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val m = engine.calendar[h.date].orEmpty().firstOrNull {
            it.comp.code == h.comp && com.mactahmin.app.core.Names.display(it.home) == h.home && com.mactahmin.app.core.Names.display(it.away) == h.away
        } ?: return@withContext null
        // veri öneri geçmişinden yeniyse (maç oynanmış görünüyor) sonuç motorun kaydından, değilse canlı skordan
        val l = if (m.played) null else live[m.key]?.takeIf { it.state == "post" && !it.postponed } ?: return@withContext null
        val a = runCatching { engine.analyze(m) }.getOrNull() ?: return@withContext null
        val rec = when (kind) {
            TrackKind.GOLD -> a.sim.recs.firstOrNull { it.sure }
            TrackKind.IDEAL -> a.sim.ideal
            TrackKind.SURPRISE -> a.sim.surprise
            TrackKind.JOKER -> a.sim.joker
        }?.takeIf { it.label == h.label } ?: return@withContext null
        if (l == null) rec.hit else com.mactahmin.app.core.LiveSim.judge(listOf(rec), l).first().hit
    }

/**
 * Bir tahmin türünün sayfası: üstte türün bugüne kadarki isabeti (maç kartları ve karneyle aynı sayı); "Geçmiş tahminler" (sonuçlanmış, yeniden eskiye) ve
 * altında "Gelecek tahminler" (henüz sonuçlanmamış, başlama saatine göre) bölümlerinde ilk 5, kalanı "Tümünü gör" ile. Canlı skorda
 * biten maçın önerisi veri güncellenmeden sonuçlanır ([judgeLive], [liveKey] değişince yeniden bakılır).
 * Bir maça dokununca o maçın sayfası açılır.
 */
@Composable
fun RecordHistoryPage(
    kind: TrackKind,
    load: suspend () -> Map<String, List<HistoryItem>>?,
    liveKey: Any? = null,
    judgeLive: suspend (HistoryItem) -> Boolean? = { null },
    /** başta daraltılmış bölümler ("rec" / "up"; ekran görüntüsü testi) */
    initialFold: Set<String> = emptySet(),
    onMatch: (HistoryItem) -> Unit,
) {
    val data by produceState<Map<String, List<HistoryItem>>?>(null, kind) { value = load() ?: emptyMap() }
    val raw = data?.get(kind.key).orEmpty()
    // canlı skorda biten maçlar: başlamış (saatine göre) ve sonucu henüz gelmemiş öneriler
    val liveHits by produceState<Map<HistoryItem, Boolean>>(emptyMap(), raw, liveKey) {
        val now = java.time.LocalDateTime.now(java.time.ZoneId.of("Europe/Istanbul"))
        val out = HashMap<HistoryItem, Boolean>()
        for (h in raw) {
            if (h.hit != null || (h.kickoff ?: h.date.atStartOfDay()).isAfter(now)) continue
            runCatching { judgeLive(h) }.getOrNull()?.let { out[h] = it }
        }
        value = out
    }
    val list = raw.map { h -> liveHits[h]?.let { h.copy(hit = it) } ?: h }
    val upcoming = list.filter { it.hit == null }.sortedWith(compareBy({ it.kickoff ?: it.date.atStartOfDay() }, { it.comp }, { it.home }))
    val recent = list.filter { it.hit != null }.sortedWith(compareByDescending<HistoryItem> { it.kickoff ?: it.date.atStartOfDay() }.thenBy { it.comp }.thenBy { it.home })
    var allUpcoming by rememberSaveable(kind) { mutableStateOf(false) }
    var allRecent by rememberSaveable(kind) { mutableStateOf(false) }
    // başlıktaki − / + ile daraltılan bölümler (kullanıcı isteği)
    var foldUpcoming by rememberSaveable(kind) { mutableStateOf("up" in initialFold) }
    var foldRecent by rememberSaveable(kind) { mutableStateOf("rec" in initialFold) }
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
                    // maç kartlarındaki ve karnedeki yüzdeyle aynı sayı (1 Ocak 2026'dan bu yana; kullanıcı kuralı)
                    val t = TrackRecordState.stats?.let { trackTally(it, kind) }
                    Text(trackPercent(t, kind), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = s.ink)
                    Text(
                        sinceText(TrackRecordState.stats?.since) + " itibaren" + trackCount(t).let { if (it.isEmpty()) "." else " $it." },
                        style = MaterialTheme.typography.bodyMedium, color = s.ink.copy(alpha = 0.9f),
                    )
                }
            }
        }
        if (data == null) item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        else if (list.isEmpty()) item(key = "empty") {
            InfoCard(if (data.isNullOrEmpty()) "Öneri geçmişi yüklenemedi. İnternet bağlantısını kontrol edip sayfayı yeniden açabilirsin." else "Son 7 günde ve önümüzdeki günlerde bu türde öneri yok.")
        }
        // iki bölüm: önce son (yeniden eskiye), sonra sıradaki (başlama saatine göre); her birinde ilk 5, kalanı "Tümünü gör"
        for ((sec, items, all) in listOf(
            Triple("rec", recent, allRecent),
            Triple("up", upcoming, allUpcoming),
        )) {
            if (items.isEmpty()) continue
            val folded = if (sec == "up") foldUpcoming else foldRecent
            item(key = "$sec-title") {
                HistorySectionTitle(if (sec == "up") "Gelecek tahminler" else "Geçmiş tahminler", "${items.size}", folded) {
                    if (sec == "up") foldUpcoming = !foldUpcoming else foldRecent = !foldRecent
                }
            }
            if (folded) continue
            val visible = if (all) items else items.take(SECTION_FIRST)
            itemsIndexed(visible, key = { i, _ -> "$sec-$i" }) { i, h ->
                if (i == 0 || visible[i - 1].date != h.date) {
                    Text(
                        h.date.format(HISTORY_DAY),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 4.dp, top = if (i == 0) 2.dp else 8.dp, bottom = 2.dp),
                    )
                }
                HistoryRow(h) { onMatch(h) }
            }
            // her bölümün kendi düğmesi: bölümün altında, adıyla (marka yeşili zeminli tam genişlik düğme)
            if (items.size > SECTION_FIRST) item(key = "$sec-more") {
                SectionMoreButton(
                    if (all) "Daha az göster" else "Tüm ${if (sec == "up") "gelecek" else "geçmiş"} tahminleri gör (${items.size})",
                    expanded = all,
                ) { if (sec == "up") allUpcoming = !allUpcoming else allRecent = !allRecent }
            }
        }
    }
}

/** Bölümün "tümünü gör / daha az göster" düğmesi: marka yeşilinin açık tonunda, tam genişlik, sağda ok */
@Composable
private fun SectionMoreButton(text: String, expanded: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(cs.primary.copy(alpha = 0.12f))
            .border(1.dp, cs.primary.copy(alpha = 0.35f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = cs.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(6.dp))
        androidx.compose.material3.Icon(
            if (expanded) androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp else androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown,
            contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp),
        )
    }
}

/** Bölüm başlığı: renkli çizgi + büyük harf (ThemedSection başlığı), sağda sayı */
@Composable
private fun HistorySectionTitle(title: String, trailing: String, folded: Boolean, onToggle: () -> Unit) {
    // başlığın tamamına dokununca bölüm daralır / açılır; soldaki çizgi açıkken "−", kapalıyken dikey çizgisiyle "+"
    val plus by androidx.compose.animation.core.animateFloatAsState(if (folded) 1f else 0f, androidx.compose.animation.core.tween(Motion.SHORT), label = "arti")
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = if (folded) "Aç" else "Daralt", onClick = onToggle)
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.width(22.dp).height(4.dp).background(cs.primary, RoundedCornerShape(2.dp)))
            Box(Modifier.width(4.dp).height(22.dp).graphicsLayer { scaleY = plus }.background(cs.primary, RoundedCornerShape(2.dp)))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            title.uppercase(Locale.forLanguageTag("tr")), Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.primary, maxLines = 1,
        )
        Text(trailing, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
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
            val started = (h.kickoff ?: h.date.atStartOfDay()).let { !it.isAfter(java.time.LocalDateTime.now(java.time.ZoneId.of("Europe/Istanbul"))) }
            if (h.hit != null) HitIcon(h.hit, 22.dp)
            // başlamamış maçta saati, başlamışta sonucu bekliyor
            else Text(
                if (!started && h.kickoff != null) h.kickoff.format(HISTORY_TIME) else "Bekliyor",
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, maxLines = 1,
            )
        }
    }
}
