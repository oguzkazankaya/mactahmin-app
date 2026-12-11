package com.mactahmin.app.ui

import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.Names
import com.mactahmin.app.data.Forum
import com.mactahmin.app.data.ForumException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter

/**
 * Yorumlarım: üyenin bütün yorumları. Her yorum silinebilir ya da
 * "Yerinde gör" ile maçın forumunda (yorum vurgulanarak) açılır.
 */
@Composable
fun MyCommentsPage(engine: Engine, onTribune: (String, Long) -> Unit = { _, _ -> }, onOpen: (Match, Long) -> Unit) {
    val scope = rememberCoroutineScope()
    var comments by remember { mutableStateOf<List<Forum.MyComment>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var askDelete by remember { mutableStateOf<Forum.MyComment?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val session = Forum.session

    LaunchedEffect(session?.userId) {
        if (session == null) return@LaunchedEffect
        try {
            comments = Forum.myComments()
            error = null
        } catch (e: ForumException) {
            error = e.message
        }
    }
    // forum anahtarı -> maç (bu ve geçen sezonun maçları)
    val byKey by produceState<Map<String, Match>>(emptyMap(), engine) {
        value = withContext(Dispatchers.Default) {
            (engine.calendar.values.flatten() + engine.playedDesc).associateBy { forumKeyOf(it) }
        }
    }

    if (session == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
            Text("Yorumlarını görmek için üye girişi yap.", textAlign = TextAlign.Center)
        }
        return
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val list = comments
        when {
            list == null && error == null -> item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            list.isNullOrEmpty() && error == null -> item {
                EmptyState(
                    androidx.compose.material.icons.Icons.Filled.Edit,
                    "Henüz yorum yazmadın",
                    "Maç sayfasının Forum sekmesinden yorum yazabilirsin; yazdıkların burada toplanır.",
                )
            }
            list.isNullOrEmpty() -> item {
                Text(
                    error ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                )
            }
            else -> {
                item {
                    Text(
                        "${list.size} yorum",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                error?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium) } }
                items(list, key = { it.id }) { c ->
                    MyCommentCard(c, byKey[c.matchKey], onOpen = { m -> onOpen(m, c.id) }, onDelete = { askDelete = c }, onTribune = { t -> onTribune(t, c.id) })
                }
            }
        }
    }

    askDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { if (!deleting) askDelete = null },
            title = { Text("Yorumu sil") },
            text = {
                Text(
                    if (c.parentId == null) "Bu yorum ve altındaki yanıtlar kalıcı olarak silinecek." else "Bu yanıt kalıcı olarak silinecek."
                )
            },
            confirmButton = {
                TextButton(enabled = !deleting, onClick = {
                    deleting = true
                    scope.launch {
                        try {
                            Forum.delete(c.id)
                            comments = comments?.filter { it.id != c.id && it.parentId != c.id }
                            error = null
                        } catch (e: ForumException) {
                            error = e.message
                        } finally {
                            deleting = false
                            askDelete = null
                        }
                    }
                }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(enabled = !deleting, onClick = { askDelete = null }) { Text("Vazgeç") } },
        )
    }
}

private val DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", TR)

@Composable
private fun MyCommentCard(c: Forum.MyComment, m: Match?, onOpen: (Match) -> Unit, onDelete: () -> Unit, onTribune: (String) -> Unit) {
    val parts = c.matchKey.split('|')
    val tribune = Forum.tribuneTeam(c.matchKey)
    val comp = m?.comp ?: Competition.entries.firstOrNull { it.code == parts.getOrNull(0) }
    val home = Names.display(m?.home ?: parts.getOrNull(2).orEmpty())
    val away = Names.display(m?.away ?: parts.getOrNull(3).orEmpty())
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 2.dp)) {
            Text(
                if (tribune != null) "${Names.display(tribune)} Tribünü" else "$home – $away",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (tribune != null) "Tribün" else listOfNotNull(comp?.title, m?.kickoff?.format(DAY)).joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.padding(top = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (c.parentId != null) {
                    Text("↪ Yanıt", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                }
                if (c.hidden) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            "Şikâyetler nedeniyle gizlendi",
                            Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Text(timeText(c.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (c.likes > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text("♥ ${c.likes}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // paylaşılan tahmin (forum_v54.sql): başlık
            pickView(
                com.mactahmin.app.data.Comment(c.id, "", "", c.body, c.createdAt, c.parentId, pick = c.pick, pickHit = c.pickHit), m, null,
            )?.let { PickHeader(it, Modifier.padding(top = 6.dp, end = 8.dp)) }
            Text(c.body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, end = 8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (tribune != null) TextButton(onClick = { onTribune(tribune) }) { Text("Yerinde gör") }
                else if (m != null) TextButton(onClick = { onOpen(m) }) { Text("Yerinde gör") }
                TextButton(onClick = onDelete) { Text("Sil", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
