package com.mactahmin.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.ISTANBUL
import com.mactahmin.app.data.ReleaseNote
import java.time.format.DateTimeFormatter

private val NOTE_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", TR)
private val MENU_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", TR)

/**
 * Yenilikler (sürüm geçmişi): bir seferde tek sürüm. Üstteki seçiciyle (oklar ya da listeden) en yeniden eskiye
 * sürümler arasında gezilir; açılışta yüklü sürüm (yoksa en yenisi) gösterilir.
 */
@Composable
fun ChangelogPage(currentVersion: String, startup: String? = null, load: suspend () -> List<ReleaseNote>) {
    val notes by produceState<List<ReleaseNote>?>(null) { value = runCatching { load() }.getOrDefault(emptyList()) }
    val list = notes
    if (list == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val idx = list.indexOfFirst { it.version == selected }.takeIf { it >= 0 }
        ?: list.indexOfFirst { it.version == currentVersion }.takeIf { it >= 0 } ?: 0
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (list.isEmpty()) {
            item { InfoCard("Yenilikler yüklenemedi. İnternet bağlantını kontrol et.") }
        } else {
            item(key = "picker") {
                VersionPicker(list, idx, currentVersion) { selected = list[it].version }
            }
            item(key = "note") {
                AnimatedContent(
                    targetState = list[idx],
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "surum",
                ) { n -> NoteCard(n, n.version == currentVersion) }
            }
        }
        // kullanılan seslerin lisans bilgisi (CC BY 4.0 kaynak gösterilmesini ister)
        item(key = "credits") {
            Text(
                "Bildirim sesleri: gol sevinci \"Crowd Cheering Sounds\" – Gregor Quendel (CC BY 4.0, OpenGameArt), " +
                    "bitiş düdüğü – splicesound (CC0, Freesound). Seslerin kısaltılmış hâlleri kullanılmaktadır.\n" +
                    "Yazı tipi: Plus Jakarta Sans – The Plus Jakarta Sans Project Authors (SIL Open Font License 1.1).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
            )
        }
        // son açılışın süreleri (açılış yavaşlığını incelemek için)
        if (startup != null) item(key = "startup") {
            Text(
                startup,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }
}

/** Seçici: ‹ daha yeni · Sürüm x.y.z ▾ (listeden seç) · daha eski › */
@Composable
private fun VersionPicker(list: List<ReleaseNote>, idx: Int, currentVersion: String, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val n = list[idx]
    SoftCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onPick(idx - 1) }, enabled = idx > 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Daha yeni sürüm")
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Column(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClickLabel = "Sürüm seç") { open = true }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Sürüm ${n.version}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                    }
                    Text(
                        listOfNotNull(
                            if (idx == 0) "en yeni" else null,
                            if (n.version == currentVersion) "yüklü" else null,
                            "${idx + 1} / ${list.size}",
                        ).joinToString("  ·  "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 420.dp)) {
                    list.forEachIndexed { i, r ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        "Sürüm ${r.version}" + if (r.version == currentVersion) "  ·  yüklü" else "",
                                        fontWeight = if (i == idx) FontWeight.Bold else FontWeight.Normal,
                                    )
                                    r.date?.let {
                                        Text(
                                            it.atZone(ISTANBUL).format(MENU_DATE),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            },
                            onClick = { open = false; onPick(i) },
                        )
                    }
                }
            }
            IconButton(onClick = { onPick(idx + 1) }, enabled = idx < list.lastIndex) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Daha eski sürüm")
            }
        }
    }
}

@Composable
private fun NoteCard(n: ReleaseNote, installed: Boolean) {
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sürüm ${n.version}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (installed) {
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(
                            "yüklü",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            n.date?.let {
                Text(
                    it.atZone(ISTANBUL).format(NOTE_DATE),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (n.title.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(n.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(6.dp))
            n.items.forEachIndexed { i, item ->
                if (item.heading) {
                    Text(
                        item.text,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = if (i == 0) 2.dp else 10.dp, bottom = 2.dp),
                    )
                } else {
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text("•  ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(item.text, style = MaterialTheme.typography.bodyMedium)
                            item.detail?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
