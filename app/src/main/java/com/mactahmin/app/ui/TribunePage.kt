package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Names
import com.mactahmin.app.data.Forum

/**
 * Takım tribünü: takıma özel sohbet (kullanıcı isteği). Maç forumuyla aynı yorumlar, kurallar, beğeni, şikâyet,
 * engelleme ve yorum sınırları ([Forum.tribuneKey]); üyeliksiz okunur, yazmak için üyelik gerekir; tahmin paylaşma yok.
 * Takım sayfasındaki tribün kartından, ortak forumdan ve Yorumlarım'dan açılır (site `forum.js` `tribun` sayfası).
 */
@Composable
fun TribunePage(team: String, onLogin: () -> Unit, focus: Long? = null, onTeam: (() -> Unit)? = null) {
    val key = remember(team) { Forum.tribuneKey(team) }
    ForumThread(
        key, null, team, "", onLogin, focus,
        emptyText = "Bu tribünde henüz yorum yok. İlk yorumu sen yaz!",
        topCount = 1,
        head = { item(key = "tribun") { TribuneHeader(team, onTeam) } },
    )
}

/** Tribünün başı: yeşil bant, takım logosu, "TRİBÜN" üst yazısı ve takım adı (dokununca takım sayfası) */
@Composable
internal fun TribuneHeader(team: String, onTeam: (() -> Unit)?) {
    SoftCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().background(BrandGradient)
                .then(if (onTeam != null) Modifier.clickable(onClick = onTeam) else Modifier)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.94f)), contentAlignment = Alignment.Center) {
                TeamLogo(team, 36.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(ThemeIcons.Tribune, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "TRİBÜN",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
                TeamNameText(team, style = TeamType.hero, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, preferFull = true)
            }
            if (onTeam != null) {
                Text("Takım ›", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.9f))
            }
        }
    }
}

/** Takım sayfasında özet kartının altında: tribüne giriş */
@Composable
fun TribuneEntry(team: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    SoftCard(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(ThemeIcons.Tribune, contentDescription = null, tint = cs.primary, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${Names.display(team)} Tribünü",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Taraftarlarla sohbet et",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Icon(
                androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(24.dp).rotate(-90f),
            )
        }
    }
}
