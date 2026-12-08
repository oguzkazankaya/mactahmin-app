package com.mactahmin.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Sağdan açılan menü (üst çubuktaki üç çizgi): üstte hesap (giriş / çıkış), altında KISAYOLLAR, AYARLAR,
 * KVKK VE HAKKINDA, DESTEK bölümleri. Sayfanın önünde açılır; arka plana ya da geri tuşuna dokununca kapanır.
 */
@Composable
fun BoxScope.SideMenu(
    open: Boolean,
    onClose: () -> Unit,
    username: String?,
    isAdmin: Boolean,
    notificationsOn: Boolean,
    themeLabel: String,
    version: String,
    onLogin: () -> Unit,
    onAccount: () -> Unit,
    onLogout: () -> Unit,
    onNotifications: () -> Unit,
    onTheme: () -> Unit,
    onAdmin: () -> Unit,
    onPrivacy: () -> Unit,
    onAbout: () -> Unit,
    onBug: () -> Unit,
    onMyComments: () -> Unit = {},
    onForum: () -> Unit = {},
    onSearch: () -> Unit = {},
    onFavoriteTeams: () -> Unit = {},
    onRecord: () -> Unit = {},
    onStandings: () -> Unit = {},
    onShareApp: () -> Unit = {},
    onWebsite: () -> Unit = {},
) {
    BackHandler(enabled = open, onBack = onClose)
    AnimatedVisibility(
        visible = open,
        enter = fadeIn(tween(Motion.SHORT)),
        exit = fadeOut(tween(200)),
        modifier = Modifier.matchParentSize(),
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        )
    }
    AnimatedVisibility(
        visible = open,
        enter = slideInHorizontally(tween(Motion.PAGE_IN, easing = Motion.EmphasizedDecelerate)) { it },
        exit = slideOutHorizontally(tween(Motion.PAGE_OUT, easing = Motion.EmphasizedAccelerate)) { it },
        modifier = Modifier.align(Alignment.CenterEnd),
    ) {
        val dark = isDarkTheme()
        // menü sayfa iskeletinin (Scaffold) dışında çizilir: yazı rengi devralınmaz, temanın yüzey yazı rengi verilir
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        ) {
        Column(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.84f)
                .widthIn(max = 360.dp)
                .background(
                    if (dark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
                    RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                )
                // panelin içine dokunuş arka plana geçip menüyü kapatmasın
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
            // hesap: marka renginde degrade başlık
            Column(
                Modifier.fillMaxWidth()
                    .background(BrandGradient, RoundedCornerShape(topStart = 24.dp))
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Menü",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Menüyü kapat", tint = Color.White) }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(52.dp).background(Color.White.copy(alpha = 0.18f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (username != null) {
                            Text(username.take(1).uppercase(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            username ?: "Misafir",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (username != null) "Oturum açık" else "Yorum yapmak ve bildirim almak için giriş yap",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                val white = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0B4D2C))
                if (username == null) {
                    Button(onClick = onLogin, colors = white, modifier = Modifier.fillMaxWidth().padding(end = 12.dp)) {
                        Text("Giriş yap", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                } else {
                    val account = @Composable { m: Modifier ->
                        Button(onClick = onAccount, colors = white, modifier = m) {
                            Text("Hesabım", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    val logout = @Composable { m: Modifier ->
                        OutlinedButton(
                            onClick = onLogout,
                            modifier = m,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Çıkış yap", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    // büyük yazı boyutunda iki düğme yan yana sığmaz: alt alta, tam genişlikte
                    if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f) {
                        Column(Modifier.fillMaxWidth().padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            account(Modifier.fillMaxWidth())
                            logout(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(Modifier.padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            account(Modifier.weight(1f))
                            logout(Modifier.weight(1f))
                        }
                    }
                }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            ) {
                MenuSection("Kısayollar") {
                    MenuItem(Icons.Filled.Star, "Favorilerim", onClick = onFavoriteTeams)
                    MenuItem(Icons.Filled.Search, "Takım ve oyuncu ara", onClick = onSearch)
                    MenuItem(Icons.AutoMirrored.Filled.List, "Puan durumları", onClick = onStandings)
                    MenuItem(Icons.Filled.CheckCircle, "Tahmin karnesi", onClick = onRecord)
                    MenuItem(ThemeIcons.Forum, "Forum", onClick = onForum)
                    if (username != null) MenuItem(Icons.Filled.Edit, "Yorumlarım", onClick = onMyComments)
                    // sürüm notları (eski "Hakkında"; kullanıcı kararı: Yenilikler, kısayollarda)
                    MenuItem(ThemeIcons.News, "Yenilikler", onClick = onAbout)
                }
                MenuSection("Ayarlar") {
                    MenuItem(
                        Icons.Filled.Notifications, "Bildirim ayarları",
                        if (notificationsOn) "Açık" else "Kapalı",
                        valueColor = if (notificationsOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        onClick = onNotifications,
                    )
                    MenuItem(if (isDarkTheme()) ThemeIcons.Moon else ThemeIcons.Sun, "Tema", themeLabel, onClick = onTheme)
                    // Alternatif renk temaları: yer tutucu, temalar eklenince etkinleştirilir (enabled + onClick)
                    MenuItem(
                        ThemeIcons.Palette, "Renk paleti",
                        enabled = false, badge = "Yakında", swatches = THEME_SWATCHES,
                        onClick = {},
                    )
                    if (isAdmin) MenuItem(Icons.Filled.Settings, "Yönetim paneli", onClick = onAdmin)
                }
                MenuSection("KVKK") {
                    MenuItem(Icons.Filled.Lock, "KVKK, gizlilik ve koşullar", onClick = onPrivacy)
                }
                MenuSection("Destek") {
                    MenuItem(Icons.Filled.Email, "Hata bildir", onClick = onBug)
                    MenuItem(Icons.Filled.Share, "Uygulamayı paylaş", onClick = onShareApp)
                    MenuItem(Icons.Filled.Home, "santralive.com", onClick = onWebsite)
                }
            }
            Text(
                "Santra Live $version",
                Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        }
    }
}

@Composable
private fun MenuSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            title.uppercase(java.util.Locale.forLanguageTag("tr")),
            Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = MaterialTheme.colorScheme.primary,
        )
        content()
        HorizontalDivider(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

@Composable
private fun MenuItem(
    icon: ImageVector,
    title: String,
    /** kısa durum değeri (ör. "Açık", "Koyu"): sağda, okun yanında; açıklama yazısı yok */
    value: String? = null,
    valueColor: Color = Color.Unspecified,
    enabled: Boolean = true,
    badge: String? = null,
    swatches: List<Color> = emptyList(),
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(Modifier.weight(1f).alpha(if (enabled) 1f else 0.5f), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (swatches.isNotEmpty()) Row(
                Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Güneş ... ay: her dairenin sol yarısı açık mod, sağ yarısı koyu mod (her tema iki ayrı tasarımla gelecek)
                val ink = MaterialTheme.colorScheme.onSurfaceVariant
                Icon(ThemeIcons.Sun, contentDescription = "Açık mod", tint = ink, modifier = Modifier.size(13.dp))
                swatches.forEach { c ->
                    val dark = lerp(c, Color(0xFF0E1411), 0.55f)
                    Box(
                        Modifier.size(14.dp).clip(CircleShape).drawBehind {
                            drawRect(c, size = size.copy(width = size.width / 2))
                            drawRect(dark, topLeft = Offset(size.width / 2, 0f), size = size.copy(width = size.width / 2))
                        },
                    )
                }
                Icon(ThemeIcons.Moon, contentDescription = "Koyu mod", tint = ink, modifier = Modifier.size(12.dp))
            }
        }
      }
        if (value != null) Text(
            value,
            Modifier.padding(start = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (valueColor == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else valueColor,
            maxLines = 1,
        )
        if (badge != null) Text(
            badge.uppercase(java.util.Locale.forLanguageTag("tr")),
            Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), RoundedCornerShape(50))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            color = MaterialTheme.colorScheme.primary,
        ) else Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Renk paletleri önizlemesi (açık + koyu mod): şimdilik tek palet, marka yeşili; yeni paletler eklendikçe listeye girer */
private val THEME_SWATCHES = listOf(Color(0xFF13804A))
