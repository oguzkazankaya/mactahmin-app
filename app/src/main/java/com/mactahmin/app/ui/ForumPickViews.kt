package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.ISTANBUL
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.LiveSim
import com.mactahmin.app.core.Match
import com.mactahmin.app.data.Comment
import com.mactahmin.app.data.ForumPick
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Forumda paylaşılan tahmin (supabase/forum_v54.sql; site forum.js `pickHtml` ile aynı görünüm):
 * yorumun başında başlık; maç bitince yeşil "Tuttu" ya da kırmızı "Tutmadı".
 */
class PickView(val label: String, val hit: Boolean?)

/** Maçın başlama anı (saat belli değilse günün sonu) */
internal fun kickoffInstant(m: Match): Instant =
    if (m.timeTbd) m.date.plusDays(1).atStartOfDay(ISTANBUL).toInstant() else m.kickoff.atZone(ISTANBUL).toInstant()

/** Maçın 90 dakika skoru (bitmediyse null) */
internal fun finalScore(m: Match?, live: LiveScore?): Pair<Int, Int>? = when {
    m?.played == true -> (m.regHomeGoals ?: m.homeGoals!!) to (m.regAwayGoals ?: m.awayGoals!!)
    live?.state == "post" && !live.postponed -> LiveSim.regulationScore(live)
    else -> null
}

/**
 * Yorumun tahmin başlığı: yalnızca ana yorumda ve maç başlamadan yazılmışsa gösterilir (başlama zamanı telefondaki
 * veriden, yoksa sunucunun kaydından; sonradan yazılmış görünen tahmin hiç gösterilmez).
 */
internal fun pickView(c: Comment, m: Match?, live: LiveScore?): PickView? {
    val label = ForumPick.label(c.pick) ?: return null
    if (c.parentId != null) return null
    val written = runCatching { OffsetDateTime.parse(c.createdAt).toInstant() }.getOrNull() ?: return null
    val ko = m?.let(::kickoffInstant) ?: c.pickKo?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() } ?: return null
    if (!written.isBefore(ko)) return null
    val hit = finalScore(m, live)?.let { (h, a) -> ForumPick.judge(c.pick, h, a) }
    return PickView(label, hit)
}

private val HIT = Color(0xFF13774A)
private val MISS = Color(0xFFC0392B)
private val HIT_DARK = Color(0xFF6FD9A0)
private val MISS_DARK = Color(0xFFFF8A7A)

/** Yorumun başındaki tahmin başlığı ("TAHMİN  MS 1 & KG VAR", maç bitince "✓ Tuttu" / "✕ Tutmadı") */
@Composable
fun PickHeader(p: PickView, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = isDarkTheme()
    // koyu temada yazı ve zemin açık tonla (koyu yeşil / kırmızı koyu zeminde okunmuyor); rozet hep dolu renk
    val tone = when (p.hit) {
        true -> if (dark) HIT_DARK else HIT
        false -> if (dark) MISS_DARK else MISS
        null -> cs.primary
    }
    val badge = when (p.hit) { true -> HIT; false -> MISS; null -> cs.primary }
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(tone.copy(alpha = 0.10f)).padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "TAHMİN",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = tone.copy(alpha = 0.8f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            p.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = if (p.hit == null) cs.primary else tone,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (p.hit != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                if (p.hit) "✓ Tuttu" else "✕ Tutmadı",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(badge).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** Yorum kutusunun solundaki + düğmesi (tahmin ekle) */
@Composable
fun PickAddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    IconButton(onClick = onClick, modifier = modifier.size(40.dp)) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Tahmin ekle", tint = cs.primary, modifier = Modifier.size(20.dp))
        }
    }
}

/** Yazılan yoruma eklenen tahmin: yorum kutusunun üstünde, dokununca değiştirilir, ✕ ile kaldırılır */
@Composable
fun PickAttached(label: String, onEdit: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PickHeader(PickView(label, null), Modifier.weight(1f, fill = false).clip(RoundedCornerShape(10.dp)).clickable(onClick = onEdit))
        IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.Close, contentDescription = "Tahmini kaldır", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

/** Tahmin seçme paneli */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickSheet(home: String, away: String, initial: String?, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = MaterialTheme.colorScheme.background) {
        PickPicker(home, away, initial, onPick)
    }
}

/** Panelin içeriği (ekran görüntüsü testinde de bu çizilir) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PickPicker(home: String, away: String, initial: String?, onPick: (String?) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var sel by remember {
        mutableStateOf(
            ForumPick.parts(initial).orEmpty().associate { o -> ForumPick.GROUPS.indexOfFirst { o in it.options } to o.code },
        )
    }
    val chosen = ForumPick.code(sel)
    // seçenekler kaydırılır, önizleme + düğmeler altta sabit ("Ekle" hep görünür; site forum.js pickSheet .fo-pft)
    Column(Modifier.fillMaxWidth()) {
    Column(
        Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text("Tahminini ekle", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "$home - $away",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ForumPick.GROUPS.forEachIndexed { gi, g ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(3.dp).height(14.dp).clip(RoundedCornerShape(2.dp)).background(cs.primary))
                    Spacer(Modifier.width(8.dp))
                    Text(g.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = cs.onSurfaceVariant)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    g.options.forEach { o ->
                        val on = sel[gi] == o.code
                        // İddaa'da açılmayan birleşik (ör. ÇŞ X-2 & 2,5 ALT) ya da birlikte gerçekleşemeyecek seçenek
                        // (ör. 1,5 ALT varken KG VAR) soluk ve seçilemez
                        val others = sel.filterKeys { it != gi }.values.mapNotNull { ForumPick.parts(it)?.first() }
                        val ok = on || (ForumPick.market(others.map { it.code } + o.code) && ForumPick.possible(others + o))
                        Box(Modifier.alpha(if (ok) 1f else 0.35f)) {
                            SoftChip(o.label, onClick = {
                                if (ok) sel = if (on) sel - gi else sel + (gi to o.code)
                            }, selected = on)
                        }
                    }
                }
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().background(cs.background).padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 16.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // önizleme kendi satırında (üç parçalı tahmin de kesilmeden sığar), altında düğmeler
        val label = ForumPick.label(chosen)
        if (label != null) PickHeader(PickView(label, null))
        else Text("Yalnızca İddaa'da açılan tahminler: tek seçenek ya da MS & KG, MS & 1,5 / 2,5 / 3,5 Alt-Üst, 2,5 Alt-Üst & KG", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (chosen != null) TextButton(onClick = { sel = emptyMap() }) { Text("Temizle") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onPick(chosen) }, enabled = chosen != null || initial != null) { Text("Ekle") }
        }
    }
    }
}
