package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.data.Forum
import com.mactahmin.app.data.Levels
import com.mactahmin.app.data.MemberStats

/*
 * Üyelik seviyeleri (site core.js M.levels / levelBadge / memberCard, account.js seviye kartı ile aynı):
 * forumda kullanıcı adının yanında seviye rozeti, ada dokununca üye kartı, Hesabım'da "Seviyem" kartı.
 */

private fun Levels.Tier.brush(): Brush = if (from == to) androidx.compose.ui.graphics.SolidColor(Color(from))
else Brush.horizontalGradient(listOf(Color(from), Color(to)))

/** Seviye rozeti: rozetin (her 10 seviyede bir) renginde hap; solda koyu bölmede seviye numarası, sağda rozet adı ("34 Kaptan") */
@Composable
fun LevelBadge(level: Int, modifier: Modifier = Modifier, large: Boolean = false) {
    val t = Levels.tier(level)
    Row(
        modifier.clip(RoundedCornerShape(50)).background(t.brush()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$level",
            Modifier.background(Color.Black.copy(alpha = 0.2f)).padding(start = if (large) 8.dp else 6.dp, end = if (large) 6.dp else 4.dp, top = if (large) 2.dp else 1.dp, bottom = if (large) 2.dp else 1.dp),
            fontSize = if (large) 12.sp else 10.sp,
            lineHeight = if (large) 16.sp else 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(t.ink),
            maxLines = 1,
        )
        TierName(t, large)
    }
}

/**
 * Üye fotoğrafı (site core.js M.avatar ile aynı): fotoğraf yoksa baş harf. Seviyesi biliniyorsa çerçeve rozetin renginde
 * ve çerçevenin altında seviye numarası (kullanıcı kararı: seviye profil fotoğrafının çerçevesinde görünür).
 */
@Composable
fun MemberAvatar(username: String, stats: MemberStats?, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val tier = stats?.let { Levels.tier(it.level) }
    val ring = (size.value * 0.07f).coerceIn(2f, 4f).dp
    // numara çerçevenin alt kenarına biner: kutu, numaranın yarısı kadar aşağı uzar
    val chip = (size.value * 0.3f).coerceIn(9f, 16f)
    Box(modifier.size(width = size, height = if (tier != null) size + (chip * 0.45f).dp else size), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier.size(size).clip(CircleShape)
                .background(tier?.brush() ?: androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primaryContainer)),
            contentAlignment = Alignment.Center,
        ) {
            val inner = if (tier != null) size - ring * 2 else size
            Box(
                Modifier.size(inner).clip(CircleShape)
                    .background(if (tier != null) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    username.take(1).uppercase(TR),
                    fontSize = (inner.value * 0.42f).sp,
                    fontWeight = FontWeight.Bold,
                    color = if (tier != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimaryContainer,
                )
                stats?.avatarUrl?.let { url ->
                    coil.compose.AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
        }
        if (tier != null && stats != null) {
            Text(
                "${stats.level}",
                Modifier.align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(50))
                    .background(tier.brush())
                    .border(1.dp, MaterialTheme.colorScheme.surface, RoundedCornerShape(50))
                    .padding(horizontal = (chip * 0.3f).dp),
                fontSize = (chip * 0.72f).sp,
                lineHeight = (chip * 0.9f).sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(tier.ink),
                maxLines = 1,
            )
        }
    }
}

/** Yalnızca rozet adı (forumda adın yanında; numara fotoğrafın çerçevesinde) */
@Composable
fun TierBadge(t: Levels.Tier) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(t.brush())) { TierName(t, false) }
}

@Composable
private fun TierName(t: Levels.Tier, large: Boolean) {
    Text(
        t.name,
        Modifier.padding(start = if (large) 6.dp else 4.dp, end = if (large) 8.dp else 6.dp, top = if (large) 2.dp else 1.dp, bottom = if (large) 2.dp else 1.dp),
        fontSize = if (large) 12.sp else 10.sp,
        lineHeight = if (large) 16.sp else 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.2.sp,
        color = Color(t.ink),
        maxLines = 1,
    )
}

private fun fmt(n: Long): String = java.text.NumberFormat.getIntegerInstance(TR).format(n)
private fun fmt(n: Int): String = fmt(n.toLong())

private val MONTH_YEAR = java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", TR)

/** Üye kartının içeriği: ad, rozet, sonraki seviyeye ilerleme, puan / yorum / beğeni, üyelik başlangıcı */
@Composable
fun MemberSummary(username: String, s: MemberStats, modifier: Modifier = Modifier) {
    val level = s.level
    val tier = Levels.tier(level)
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MemberAvatar(username, s, 56.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    username,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LevelBadge(level, large = true)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Seviye $level / ${Levels.MAX}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        val lo = Levels.minPoints(level)
        val hi = Levels.minPoints(level + 1)
        val top = level >= Levels.MAX
        val frac = if (top) 1f else ((s.points - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
            if (frac > 0f) Box(Modifier.fillMaxWidth(frac).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.primary))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (top) "En yüksek seviye" else "Sonraki seviyeye ${fmt(hi - s.points)} puan",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("PUAN", s.points, Modifier.weight(1f))
            StatTile("YORUM", s.comments, Modifier.weight(1f))
            StatTile("BEĞENİ", s.likes, Modifier.weight(1f))
        }
        s.since?.let { iso ->
            runCatching { java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault()).format(MONTH_YEAR) }.getOrNull()
        }?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                "Üyelik: $it",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatTile(label: String, value: Int, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            fmt(value),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** Forumda bir üyenin adına dokununca açılan kart */
@Composable
fun MemberCardDialog(username: String, stats: MemberStats, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { MemberSummary(username, stats) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
    )
}

/** Hesabım > Seviyem: kendi seviyesi, nasıl puan kazanılır, bütün seviyeler. Sayılar alınamazsa hiç çizilmez ([preview]: ekran görüntüsü testi). */
@Composable
fun MyLevelCard(userId: String, username: String, preview: MemberStats? = null, showAll: Boolean = false) {
    var stats by remember(userId) { mutableStateOf(preview) }
    var all by rememberSaveable { mutableStateOf(showAll) }
    LaunchedEffect(userId) { if (preview == null) stats = Forum.memberStats(listOf(userId), fresh = true)[userId] }
    val s = stats ?: return
    ThemedSection("Seviyem") {
        Column(Modifier.padding(horizontal = 16.dp)) {
            MemberSummary(username, s)
            Spacer(Modifier.height(12.dp))
            Text(
                "Yorum yaparak ve beğeni toplayarak seviye atlayabilirsin. Rozetin her ${Levels.PER_TIER} seviyede " +
                    "değişir; seviyeni forumda bütün üyeler görür.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { all = !all }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) {
                Text(if (all) "Rozetleri gizle" else "Bütün rozetler")
            }
            if (all) {
                val mine = Levels.tier(s.level).index
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Levels.TIERS.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(96.dp)) { TierBadge(t) }
                            Text(
                                "Seviye ${t.first}–${t.last}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (t.index == mine) {
                                Spacer(Modifier.width(8.dp))
                                Text("Sen", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${fmt(Levels.minPoints(t.first))} puan",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
