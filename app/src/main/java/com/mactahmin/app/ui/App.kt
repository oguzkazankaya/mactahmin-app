package com.mactahmin.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.Competition

/** Tek sayfalık uygulama: maç listesi; maça dokununca analiz ve o ligin puan durumu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MacTahminApp(vm: MainViewModel = viewModel()) {
    var detail by remember { mutableStateOf<Analysis?>(null) }
    var tableComp by rememberSaveable { mutableStateOf<Competition?>(null) }
    var matchDay by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val matchesList = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }

    val msg = vm.message
    LaunchedEffect(msg) {
        if (msg != null) {
            vm.consumeMessage()
            snackbar.showSnackbar(msg)
        }
    }
    BackHandler(enabled = detail != null || tableComp != null) {
        if (detail != null) detail = null else tableComp = null
    }

    UpdateDialog(vm)

    val current = detail
    val table = tableComp
    val sub = current != null || table != null
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            current != null -> "Maç Analizi"
                            table != null -> table.title
                            else -> "Maç Tahmin"
                        }
                    )
                },
                navigationIcon = {
                    if (sub) {
                        IconButton(onClick = { if (detail != null) detail = null else tableComp = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
                        }
                    }
                },
                actions = {
                    if (vm.update != null) {
                        IconButton(onClick = { vm.showUpdateDialog = true }) {
                            Icon(
                                Icons.Filled.Notifications,
                                contentDescription = "Yeni sürüm var",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (vm.refreshing) {
                        CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = { vm.load(force = true) }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Verileri yenile")
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Menü")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Güncellemeleri denetle") },
                                onClick = { menu = false; vm.checkUpdate(manual = true) },
                            )
                            DropdownMenuItem(
                                text = { Text("Sürüm ${vm.currentVersion}", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                enabled = false,
                                onClick = {},
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(pad)
        ) {
            when (val st = vm.state) {
                is UiState.Loading -> Centered {
                    CircularProgressIndicator()
                    Text("Veriler yükleniyor…", style = MaterialTheme.typography.bodyMedium)
                }
                is UiState.Error -> Centered {
                    Text(st.message, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { vm.load(force = true) }) { Text("Tekrar dene") }
                }
                is UiState.Ready -> {
                    val engine = st.engine
                    if (current != null) {
                        DetailScreen(engine, current, vm.live[current.key])
                    } else if (table != null) {
                        StandingsPage(engine, table)
                    } else {
                        MatchesScreen(
                            engine = engine,
                            day = matchDay?.let { java.time.LocalDate.parse(it) } ?: engine.defaultDay(),
                            onDay = { matchDay = it.toString() },
                            collapsed = vm.collapsedLeagues,
                            onToggle = { vm.toggleLeague(it) },
                            onSetAll = { closed, codes -> vm.setAllLeagues(closed, codes) },
                            listState = matchesList,
                            onOpen = { detail = it },
                            live = vm.live,
                            goals = vm.goals,
                            onRefreshLive = { d -> vm.refreshLive(engine, d) },
                            onTable = { tableComp = it },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

@Composable
private fun UpdateDialog(vm: MainViewModel) {
    val upd = vm.update
    if (!vm.showUpdateDialog || upd == null) return
    val progress = vm.downloadProgress
    AlertDialog(
        onDismissRequest = { if (progress == null) vm.showUpdateDialog = false },
        title = { Text("Yeni sürüm: ${upd.versionName}") },
        text = {
            Column {
                Text("Yüklü sürüm: ${vm.currentVersion}", style = MaterialTheme.typography.bodyMedium)
                if (upd.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Yenilikler", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Column(
                        Modifier
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(upd.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (progress != null) {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Text("İndiriliyor… ${pct(progress.toDouble())}", style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = progress == null, onClick = { vm.startUpdate() }) { Text("Güncelle") }
        },
        dismissButton = {
            TextButton(enabled = progress == null, onClick = { vm.showUpdateDialog = false }) { Text("Sonra") }
        },
    )
}
