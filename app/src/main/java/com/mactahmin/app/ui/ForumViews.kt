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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.data.Comment
import com.mactahmin.app.data.Forum
import com.mactahmin.app.data.ForumException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Maçın forum anahtarı: lig, sezon, ev sahibi, deplasman (Avrupa maçlarında tur da).
 * Tarih anahtara girmez; maç ertelense de forum kaybolmaz. Her maçın forumu ayrıdır.
 */
fun forumKey(a: Analysis): String {
    val m = a.match ?: return "${a.comp.code}|${a.home}|${a.away}"
    val stage = m.cup?.let { "|${it.stage}|${it.leg ?: ""}" }.orEmpty()
    return "${m.comp.code}|${m.season}|${m.home}|${m.away}$stage"
}

private val TIME_FMT = DateTimeFormatter.ofPattern("d MMM HH:mm", TR)

private fun timeText(iso: String): String =
    runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(TIME_FMT) }.getOrDefault("")

/** Detay sayfasındaki Forum sekmesi: yorumlar ve en altta yazma kutusu */
@Composable
fun ForumPane(a: Analysis, onLogin: () -> Unit) {
    val key = remember(a) { forumKey(a) }
    val scope = rememberCoroutineScope()
    var comments by remember(key) { mutableStateOf<List<Comment>?>(null) }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var text by rememberSaveable(key) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    val list = rememberLazyListState()
    val session = Forum.session

    if (!Forum.configured) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
            Text("Forum yakında açılacak.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        return
    }
    // açıkken 15 saniyede bir yenilenir
    LaunchedEffect(key, reload) {
        while (true) {
            try {
                val c = Forum.comments(key)
                val grew = (comments?.size ?: 0) < c.size
                comments = c
                error = null
                if (grew && c.isNotEmpty()) list.animateScrollToItem(c.lastIndex)
            } catch (e: ForumException) {
                error = e.message
            }
            delay(15_000)
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val c = comments
            when {
                c == null && error == null -> item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                c.isNullOrEmpty() -> item {
                    Text(
                        error ?: "Bu maç için henüz yorum yok. İlk yorumu sen yaz!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
                else -> items(c, key = { it.id }) { cm ->
                    CommentBubble(cm, mine = session?.userId == cm.userId) {
                        scope.launch {
                            try {
                                Forum.delete(cm.id)
                                comments = comments?.filter { it.id != cm.id }
                            } catch (e: ForumException) {
                                error = e.message
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        if (session == null) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Yorum yazmak için üye girişi yap.",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = onLogin) { Text("Giriş yap") }
            }
        } else {
            if (error != null && !comments.isNullOrEmpty()) {
                Text(
                    error!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 14.dp, top = 6.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 1000) text = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("${session.username} olarak yorum yaz…") },
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp),
                )
                IconButton(
                    enabled = text.isNotBlank() && !sending,
                    onClick = {
                        sending = true
                        scope.launch {
                            try {
                                Forum.post(key, text)
                                text = ""
                                reload++
                            } catch (e: ForumException) {
                                error = e.message
                            } finally {
                                sending = false
                            }
                        }
                    },
                ) {
                    if (sending) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gönder", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun CommentBubble(c: Comment, mine: Boolean, onDelete: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(24.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            c.username.take(1).uppercase(TR),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    c.username + if (mine) " (sen)" else "",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(timeText(c.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (mine) {
                    IconButton(onClick = { ask = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = "Yorumu sil", modifier = Modifier.size(18.dp))
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(c.body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
        }
    }
    if (ask) {
        AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text("Yorum silinsin mi?") },
            confirmButton = { TextButton(onClick = { ask = false; onDelete() }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { ask = false }) { Text("Vazgeç") } },
        )
    }
}

/**
 * Giriş / kayıt sayfası. Kayıt: kullanıcı adı, e-posta, şifre; "Kayıt ol"a basınca 18 yaş sorusu sorulur,
 * ardından e-postaya onay bağlantısı gider. Giriş: e-posta ve şifre.
 */
@Composable
fun AuthPage(onDone: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var username by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var password2 by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var info by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var askAge by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val session = Forum.session

    fun act(block: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (e: ForumException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }

    if (session != null) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Giriş yapıldı", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(session.username, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(20.dp))
            Button(onClick = { Forum.signOut() }) { Text("Çıkış yap") }
        }
        return
    }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0; error = null }, text = { Text("Giriş yap") })
            Tab(selected = tab == 1, onClick = { tab = 1; error = null; info = null }, text = { Text("Kayıt ol") })
        }
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!Forum.configured) {
                Text("Üyelik sistemi yakında açılacak.", style = MaterialTheme.typography.bodyMedium)
            }
            info?.takeIf { tab == 0 }?.let {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp)) {
                    Text(it, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            if (tab == 1) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.trim().take(20) },
                    label = { Text("Kullanıcı adı") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("3-20 karakter: harf, rakam, nokta, alt çizgi. Yorumlarda görünür.") },
                )
            }
            OutlinedTextField(
                value = email,
                onValueChange = { email = it.trim() },
                label = { Text("E-posta") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
                supportingText = { if (tab == 1) Text("Onay bağlantısı bu adrese gönderilir. Başka üyelere gösterilmez.") },
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Şifre") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
                supportingText = { if (tab == 1) Text("En az 6 karakter") },
            )
            if (tab == 1) {
                OutlinedTextField(
                    value = password2,
                    onValueChange = { password2 = it },
                    label = { Text("Şifre (tekrar)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                enabled = !busy && Forum.configured && email.isNotBlank() && password.isNotEmpty() && (tab == 0 || username.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (tab == 0) {
                        act {
                            Forum.signIn(email, password)
                            onDone()
                        }
                    } else {
                        val bad = Forum.usernameError(username)
                            ?: Forum.emailError(email)
                            ?: if (password.length < 6) "Şifre en az 6 karakter olmalı" else null
                            ?: if (password != password2) "Şifreler aynı değil" else null
                        if (bad != null) error = bad else askAge = true
                    }
                },
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(if (tab == 0) "Giriş yap" else "Kayıt ol")
            }
            // onaylanmamış hesapta onay e-postasını yeniden gönder
            if (tab == 0 && error == Forum.NOT_CONFIRMED) {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        act {
                            Forum.resendConfirmation(email)
                            info = "Onay e-postası $email adresine yeniden gönderildi."
                        }
                    },
                ) { Text("Onay e-postasını tekrar gönder") }
            }
        }
    }

    if (askAge) {
        AlertDialog(
            onDismissRequest = { askAge = false },
            title = { Text("Yaş onayı") },
            text = { Text("18 yaşından büyük müsün?") },
            confirmButton = {
                TextButton(onClick = {
                    askAge = false
                    act {
                        val needsConfirm = Forum.signUp(username, email, password)
                        if (needsConfirm) {
                            info = "Onay bağlantısı $email adresine gönderildi. E-postadaki bağlantıya dokunduktan sonra buradan giriş yap. " +
                                "E-posta gelmezse gereksiz/spam klasörüne bak."
                            password2 = ""
                            tab = 0
                        } else {
                            onDone()
                        }
                    }
                }) { Text("Evet") }
            },
            dismissButton = {
                TextButton(onClick = {
                    askAge = false
                    error = "Üye olmak için 18 yaşından büyük olmalısın."
                }) { Text("Hayır") }
            },
        )
    }
}
