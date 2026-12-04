package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.LineupPlayer
import com.mactahmin.app.core.Media
import com.mactahmin.app.core.PlayerMatchStats
import com.mactahmin.app.data.Absence

// ---------------------------------------------------------------------------------------------
// Oyuncunun maç kartı (kadroda oyuncuya dokununca)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerMatchSheet(
    p: LineupPlayer,
    st: PlayerMatchStats?,
    rating: Double?,
    team: String,
    onDismiss: () -> Unit,
    onProfile: (() -> Unit)?,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PlayerMatchContent(p, st, rating, team)
            if (onProfile != null) {
                FilledTonalButton(onClick = onProfile, modifier = Modifier.fillMaxWidth()) { Text("Oyuncu sayfasını aç") }
            }
        }
    }
}

/** Kartın içeriği (ekran görüntüsü testleri de kullanır) */
@Composable
fun PlayerMatchContent(p: LineupPlayer, st: PlayerMatchStats?, rating: Double?, team: String) {
    val r = rating ?: st?.rating
    Row(verticalAlignment = Alignment.CenterVertically) {
        PlayerAvatar(p.photo, p.jersey.ifBlank { initialsOf(p.name) }, 56.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamLogo(team, 16.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    listOfNotNull(
                        positionLabel(st?.position ?: p.position),
                        p.jersey.takeIf { it.isNotBlank() }?.let { "#$it" },
                        if (st?.captain == true) "Kaptan" else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (r != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.background(ratingColor(r), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                ) { Text(fmtRating(r), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                Text("maç puanı", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (st == null) {
        Text("Bu maç için oyuncu istatistiği yok.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    // öne çıkanlar
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile("Dakika", st.minutes?.let { "$it'" } ?: "–", Modifier.weight(1f))
        Tile("Gol", (st.goals ?: 0).toString(), Modifier.weight(1f))
        Tile("Asist", (st.assists ?: 0).toString(), Modifier.weight(1f))
        Tile("Şut", (st.shots ?: 0).toString(), Modifier.weight(1f), "${st.shotsOn ?: 0} isabetli")
    }
    val keeper = (st.position ?: p.position).uppercase().startsWith("G")
    if (keeper) Group(
        "Kalecilik",
        listOf("Kurtarış" to st.saves?.toString(), "Yenilen gol" to st.conceded?.toString(), "Kurtarılan penaltı" to st.penaltySaved?.toString()),
    )
    Group(
        "Pas",
        listOf(
            "Pas" to st.passes?.toString(),
            "İsabetli pas" to st.passesAccurate?.let { acc -> acc.toString() + (st.passes?.takeIf { it > 0 }?.let { " (%${(acc * 100 + it / 2) / it})" } ?: "") },
            "Kilit pas" to st.keyPasses?.toString(),
        ),
    )
    Group(
        "Hücum",
        listOf(
            "Başarılı çalım" to ratio(st.dribblesWon, st.dribbles).takeIf { st.dribbles != null },
            "Maruz kaldığı faul" to st.foulsDrawn?.toString(),
            "Ofsayt" to st.offsides?.toString(),
        ),
    )
    Group(
        "Savunma",
        listOf(
            "Top kapma" to st.tackles?.toString(),
            "Pas arası" to st.interceptions?.toString(),
            "Şut engelleme" to st.blocks?.toString(),
            "Kazanılan ikili" to ratio(st.duelsWon, st.duels).takeIf { st.duels != null },
            "Çalımla geçildi" to st.dribbledPast?.toString(),
        ),
    )
    Group(
        "Disiplin",
        listOf(
            "Yaptığı faul" to st.foulsCommitted?.toString(),
            "Sarı kart" to st.yellow?.toString(),
            "Kırmızı kart" to st.red?.toString(),
        ),
    )
    val pens = listOf(
        "Kazandırdığı penaltı" to st.penaltyWon, "Yaptırdığı penaltı" to st.penaltyCommitted,
        "Penaltı golü" to st.penaltyScored, "Kaçırdığı penaltı" to st.penaltyMissed,
    ).filter { (it.second ?: 0) > 0 }
    if (pens.isNotEmpty()) Group("Penaltı", pens.map { it.first to it.second.toString() })
    Text(
        if (st.substitute) "Yedek kulübesinden oyuna girdi." else "İlk 11'de başladı.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun ratio(a: Int?, b: Int?): String = when {
    a == null && b == null -> "–"
    else -> "${a ?: 0} / ${b ?: 0}"
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier, hint: String? = null) {
    Column(
        modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        if (hint != null) Text(hint, style = MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.85f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun Group(title: String, rows: List<Pair<String, String?>>) {
    val shown = rows.filter { it.second != null }
    if (shown.isEmpty()) return
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        shown.forEachIndexed { i, (k, v) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(v!!, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Eksikler (sakat / cezalı / şüpheli)

private val OUT_RED = Color(0xFFD65151)
private val DOUBT_ORANGE = Color(0xFFE08A00)
private val BAN_PURPLE = Color(0xFF7E57C2)

@Composable
fun AbsencesCard(
    homeName: String,
    awayName: String,
    homeTeamId: String?,
    awayTeamId: String?,
    home: List<Absence>,
    away: List<Absence>,
    played: Boolean,
) {
    if (home.isEmpty() && away.isEmpty()) return
    val open = LocalOpenPlayer.current
    SectionCard(if (played) "Maçta olmayanlar" else "Sakat ve cezalı oyuncular") {
        for ((team, tid, list) in listOf(Triple(homeName, homeTeamId, home), Triple(awayName, awayTeamId, away))) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)) {
                TeamLogo(team, 18.dp)
                Spacer(Modifier.width(8.dp))
                TeamNameText(team, Modifier.weight(1f), style = TeamType.row)
                Text(
                    if (list.isEmpty()) "eksik yok" else "${list.count { !it.doubtful }} eksik" +
                        list.count { it.doubtful }.takeIf { it > 0 }?.let { " · $it şüpheli" }.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            list.forEach { ab ->
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (open != null) Modifier.clickable { open(ab.id, tid, ab.name) } else Modifier)
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerAvatar(ab.id.toIntOrNull()?.let { Media.player(it) }, initialsOf(ab.name), 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ab.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        AbsenceReason(ab)
                    }
                    AbsenceChip(ab)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        Text(
            "Kaynak: kulüplerin ve ligin açıkladığı sakatlık / ceza listeleri. Maç gününe kadar değişebilir.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** eksik türünün kısa adı ve rengi (Şüpheli turuncu, Cezalı mor, Yok kırmızı) */
fun absenceStyle(ab: Absence): Pair<String, Color> = when {
    ab.doubtful -> "Şüpheli" to DOUBT_ORANGE
    ab.suspended -> "Cezalı" to BAN_PURPLE
    else -> "Yok" to OUT_RED
}

/** eksik olma nedeni, eksik türünün renginde (kesin eksik kırmızı, cezalı mor, şüpheli turuncu) */
@Composable
fun AbsenceReason(ab: Absence) {
    Text(
        ab.reasonTr,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = absenceStyle(ab).second,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Şüpheli / Cezalı etiketi; kesin eksikte ("Yok") etiket yok, nedeni kırmızı yazılır */
@Composable
fun AbsenceChip(ab: Absence) {
    if (!ab.doubtful && !ab.suspended) return
    val (text, color) = absenceStyle(ab)
    Box(Modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 3.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = color)
    }
}

// ---------------------------------------------------------------------------------------------
// Maç bilgileri: stadyum, hakem, teknik direktörler

@Composable
fun MatchInfoCard(
    venue: String?,
    city: String?,
    referee: String?,
    homeName: String,
    awayName: String,
    homeCoach: String?,
    awayCoach: String?,
) {
    val rows = listOfNotNull(
        venue?.let { Triple("🏟", "Stadyum", it + (city?.takeIf { c -> !it.contains(c, true) }?.let { c -> ", $c" } ?: "")) },
        referee?.let { Triple("🟨", "Hakem", refereeName(it)) },
    )
    if (rows.isEmpty() && homeCoach == null && awayCoach == null) return
    SectionCard("Maç bilgileri") {
        rows.forEach { (icon, label, value) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(icon, Modifier.width(28.dp), style = MaterialTheme.typography.titleMedium)
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (homeCoach != null || awayCoach != null) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("📋", Modifier.width(28.dp), style = MaterialTheme.typography.titleMedium)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Teknik direktörler", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    for ((t, c) in listOf(homeName to homeCoach, awayName to awayCoach)) if (c != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TeamLogo(t, 16.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(c, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

/** "Paul Tierney, England" -> "Paul Tierney (İngiltere)" — kaynak hakem adına ülkeyi ekleyebiliyor */
private fun refereeName(s: String): String {
    val name = s.substringBefore(',').trim()
    val country = s.substringAfter(',', "").trim()
    return if (country.isEmpty()) name else "$name (${nationTr(country) ?: country})"
}
