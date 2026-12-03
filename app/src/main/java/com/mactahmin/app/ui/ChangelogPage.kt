package com.mactahmin.app.ui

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
import androidx.compose.foundation.lazy.items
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

/** Sürüm geçmişi: her sürümde yapılan iyileştirmeler, en yeniden eskiye. */
@Composable
fun ChangelogPage(currentVersion: String, startup: String? = null, load: suspend () -> List<ReleaseNote>) {
    val notes by produceState<List<ReleaseNote>?>(null) { value = runCatching { load() }.getOrDefault(emptyList()) }
    val list = notes
    if (list == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (list.isEmpty()) {
            item { InfoCard("Sürüm geçmişi yüklenemedi. İnternet bağlantını kontrol et.") }
        }
        items(list, key = { it.version }) { n ->
            Card(Modifier.fillMaxWidth(), border = cardBorder()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Sürüm ${n.version}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (n.version == currentVersion) {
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
                    Spacer(Modifier.height(8.dp))
                    Text(n.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    n.items.forEach { item ->
                        Row(Modifier.padding(vertical = 2.dp)) {
                            Text("•  ", style = MaterialTheme.typography.bodyMedium)
                            Text(item, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        // kullanılan seslerin lisans bilgisi (CC BY 4.0 kaynak gösterilmesini ister)
        item(key = "credits") {
            Text(
                "Bildirim sesleri: gol sevinci \"Crowd Cheering Sounds\" – Gregor Quendel (CC BY 4.0, OpenGameArt), " +
                    "bitiş düdüğü – splicesound (CC0, Freesound). Seslerin kısaltılmış hâlleri kullanılmaktadır.",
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
