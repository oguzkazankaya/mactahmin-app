package com.mactahmin.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Names

@Composable
fun PredictScreen(
    engine: Engine,
    comp: Competition,
    onComp: (Competition) -> Unit,
    home: String?,
    onHome: (String?) -> Unit,
    away: String?,
    onAway: (String?) -> Unit,
    onOpen: (Analysis) -> Unit,
    version: String,
    onCheckUpdate: () -> Unit,
) {
    val teams = remember(engine, comp) { engine.teams(comp) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Bir lig ve iki takım seç, model maçı tahmin etsin.", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Competition.DOMESTIC) { c ->
                FilterChip(
                    selected = c == comp,
                    onClick = {
                        if (c != comp) {
                            onComp(c); onHome(null); onAway(null)
                        }
                    },
                    label = { Text(c.title) },
                )
            }
        }
        TeamPicker("Ev sahibi takımı seç", teams, home) { onHome(it); if (it == away) onAway(null) }
        TeamPicker("Deplasman takımını seç", teams.filter { it != home }, away) { onAway(it) }
        Spacer(Modifier.height(4.dp))
        Button(
            enabled = home != null && away != null && home != away,
            onClick = { if (home != null && away != null) onOpen(engine.analyze(comp, home, away)) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Tahmin Et")
        }
        Text(
            "Model, seçtiğin ligin son 3 sezonundaki maçları kullanır. Yakın tarihli maçlar daha fazla ağırlık taşır.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
        Text(
            "Uygulama sürümü $version",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = onCheckUpdate, modifier = Modifier.fillMaxWidth()) {
            Text("Güncellemeleri denetle")
        }
    }
}

@Composable
private fun TeamPicker(label: String, teams: List<String>, selected: String?, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.let { Names.display(it) } ?: label, Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            teams.forEach { t ->
                DropdownMenuItem(
                    text = { Text(Names.display(t)) },
                    onClick = { onSelect(t); open = false },
                )
            }
        }
    }
}
