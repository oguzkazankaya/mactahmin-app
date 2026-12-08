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
import com.mactahmin.app.data.NameFrame
import com.mactahmin.app.data.NameFrames
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.isSpecified

/*
 * Üyelik seviyeleri (site core.js M.levels / M.avatar / memberCard, account.js seviye kartı ile aynı):
 * profil fotoğrafının çerçevesinde seviye numarası (rozet adları şimdilik yok), ada dokununca üye kartı, Hesabım'da "Seviyem" kartı.
 */

private fun Levels.Tier.brush(): Brush = if (from == to) androidx.compose.ui.graphics.SolidColor(Color(from))
else Brush.horizontalGradient(listOf(Color(from), Color(to)))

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

private fun fmt(n: Long): String = java.text.NumberFormat.getIntegerInstance(TR).format(n)
private fun fmt(n: Int): String = fmt(n.toLong())

private val MONTH_YEAR = java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", TR)

/** Üye kartının içeriği: ad, rozet, sonraki seviyeye ilerleme, puan / yorum / beğeni, üyelik başlangıcı */
@Composable
fun MemberSummary(username: String, s: MemberStats, modifier: Modifier = Modifier) {
    val level = s.level
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MemberAvatar(username, s, 56.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                MemberName(username, s.shownFrame, s.supervisor, MaterialTheme.typography.titleMedium, FontWeight.Bold)
                if (s.shownFrame != null) Spacer(Modifier.height(4.dp))
                // yöneticinin rol adı (yetkileri görünmez)
                Text(
                    listOfNotNull(s.shownRole, "Seviye $level / ${Levels.MAX}").joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
        // solda toplam puan, sağda sonraki seviyeye kalan (puan ayrı kutucukta tekrar edilmez)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${fmt(s.points)} puan",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.width(8.dp).weight(1f))
            Text(
                if (top) "En yüksek seviye" else "Sonraki seviyeye ${fmt(hi - s.points)} puan",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

/**
 * Üye adı; Supervisor'ın ve yöneticilerin adı renkli, parlak rozet içinde (supabase/roles_v51.sql, kullanıcı kararı):
 * Supervisor taçlı Altın, yönetici rolünün renginde kalkanlı (site core.js M.memberName, .np). [frame] null ise düz ad.
 * Satırda daralabilsin diye [modifier] dışarıdan (ör. weight(1f, fill = false)).
 */
@Composable
fun MemberName(
    name: String,
    frame: String?,
    crown: Boolean,
    style: androidx.compose.ui.text.TextStyle,
    weight: FontWeight,
    modifier: Modifier = Modifier,
) {
    val f = NameFrames.of(frame)
    if (f == null) {
        Text(name, modifier, style = style, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    NamePlate(name, f, crown, style, modifier)
}

/** Ad rozeti: iki tonlu degrade, üstte parlama, ince açık kenar, renkli gölge; solda taç / kalkan */
@Composable
fun NamePlate(name: String, f: NameFrame, crown: Boolean, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    val light = Color(f.light)
    val dark = Color(f.dark)
    val ink = Color(f.text)
    val shape = RoundedCornerShape(50)
    val fs = if (style.fontSize.isSpecified) style.fontSize else 14.sp
    val icon = with(androidx.compose.ui.platform.LocalDensity.current) { (fs * 0.95f).toDp() }
    Row(
        modifier
            .shadow(2.dp, shape, ambientColor = dark, spotColor = dark)
            .clip(shape)
            .background(Brush.linearGradient(listOf(light, dark)))
            .drawBehind {
                drawRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent), endY = size.height / 2),
                    size = size.copy(height = size.height / 2),
                )
            }
            .border(1.dp, Color.White.copy(alpha = 0.28f), shape)
            .padding(start = 6.dp, end = 9.dp, top = 1.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(
            if (crown) ThemeIcons.Crown else ThemeIcons.Shield,
            contentDescription = if (crown) "Admin" else "Yetkili",
            tint = ink,
            modifier = Modifier.size(icon),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            name,
            Modifier.weight(1f, fill = false),
            style = style,
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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

/** Hesabım > Seviyem: kendi seviyesi ve nasıl puan kazanılır. Sayılar alınamazsa hiç çizilmez ([preview]: ekran görüntüsü testi). */
@Composable
fun MyLevelCard(userId: String, username: String, preview: MemberStats? = null) {
    var stats by remember(userId) { mutableStateOf(preview) }
    LaunchedEffect(userId) { if (preview == null) stats = Forum.memberStats(listOf(userId), fresh = true)[userId] }
    val s = stats ?: return
    ThemedSection("Seviyem") {
        Column(Modifier.padding(horizontal = 16.dp)) {
            MemberSummary(username, s)
            Spacer(Modifier.height(12.dp))
            Text(
                "Yorum yaparak ve beğeni toplayarak seviye atlayabilirsin. Çerçevenin rengi her ${Levels.PER_TIER} seviyede " +
                    "değişir; seviyeni forumda bütün üyeler görür.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}
