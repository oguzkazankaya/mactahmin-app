package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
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
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = MaterialTheme.colorScheme.background) {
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
    val dark = isDarkTheme()
    // üst kart: maç kartındaki gibi marka renginin açık tonuyla başlayan degrade
    val heroTint = androidx.compose.ui.graphics.Brush.verticalGradient(
        listOf(MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.2f else 0.11f), Color.Transparent),
    )
    SoftCard(Modifier.fillMaxWidth()) {
        Row(Modifier.background(heroTint).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PlayerAvatar(p.photo, p.jersey.ifBlank { initialsOf(p.name) }, 60.dp, ring = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamLogo(team, 16.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        listOfNotNull(positionLabel(st?.position ?: p.position), p.jersey.takeIf { it.isNotBlank() }?.let { "#$it" }).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (st != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(if (st.substitute) "Yedekten girdi" else "İlk 11", MaterialTheme.colorScheme.primary)
                    if (st.captain) Pill("Kaptan", Color(0xFFE08A00))
                }
            }
            if (r != null) {
                Spacer(Modifier.width(8.dp))
                RatingRing(r)
            }
        }
    }
    if (st == null) {
        Text("Bu maç için oyuncu istatistiği yok.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    // öne çıkanlar
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile("Dakika", st.minutes?.let { "$it'" } ?: "–", Modifier.weight(1f), "⏱")
        Tile("Gol", (st.goals ?: 0).toString(), Modifier.weight(1f), "⚽", strong = (st.goals ?: 0) > 0)
        Tile("Asist", (st.assists ?: 0).toString(), Modifier.weight(1f), "👟", strong = (st.assists ?: 0) > 0)
        Tile("Şut", (st.shots ?: 0).toString(), Modifier.weight(1f), "🎯", "${st.shotsOn ?: 0} isabetli")
    }
    val keeper = (st.position ?: p.position).uppercase().startsWith("G")
    if (keeper) Group(
        "Kalecilik", GK_PURPLE,
        listOf(Stat("Kurtarış", st.saves), Stat("Yenilen gol", st.conceded), Stat("Kurtarılan penaltı", st.penaltySaved)),
    )
    Group(
        "Pas", PASS_BLUE,
        listOf(
            Stat("Pas", st.passes),
            st.passesAccurate?.let { acc ->
                val pct = st.passes?.takeIf { it > 0 }?.let { (acc * 100 + it / 2) / it }
                Stat("İsabetli pas", acc.toString() + (pct?.let { " (%$it)" } ?: ""), pct?.let { it / 100f })
            } ?: Stat("İsabetli pas", null as String?),
            Stat("Kilit pas", st.keyPasses),
        ),
    )
    Group(
        "Hücum", ATTACK_ORANGE,
        listOf(
            ratioStat("Başarılı çalım", st.dribblesWon, st.dribbles),
            Stat("Maruz kaldığı faul", st.foulsDrawn),
            Stat("Ofsayt", st.offsides),
        ),
    )
    Group(
        "Savunma", DEFENCE_TEAL,
        listOf(
            Stat("Top kapma", st.tackles),
            Stat("Pas arası", st.interceptions),
            Stat("Şut engelleme", st.blocks),
            ratioStat("Kazanılan ikili", st.duelsWon, st.duels),
            Stat("Çalımla geçildi", st.dribbledPast),
        ),
    )
    Group(
        "Disiplin", DISCIPLINE_AMBER,
        listOf(Stat("Yaptığı faul", st.foulsCommitted), Stat("Sarı kart", st.yellow), Stat("Kırmızı kart", st.red)),
    )
    val pens = listOf(
        "Kazandırdığı penaltı" to st.penaltyWon, "Yaptırdığı penaltı" to st.penaltyCommitted,
        "Penaltı golü" to st.penaltyScored, "Kaçırdığı penaltı" to st.penaltyMissed,
    ).filter { (it.second ?: 0) > 0 }
    if (pens.isNotEmpty()) Group("Penaltı", OUT_RED, pens.map { Stat(it.first, it.second) })
}

private val PASS_BLUE = Color(0xFF3D7DD8)
private val ATTACK_ORANGE = Color(0xFFE0782A)
private val DEFENCE_TEAL = Color(0xFF1E9C8C)
private val DISCIPLINE_AMBER = Color(0xFFD9A400)
private val GK_PURPLE = Color(0xFF7E57C2)

/** istatistik satırı; frac doluysa (oran) altında ince çubuk çizilir */
private class Stat(val label: String, val value: String?, val frac: Float? = null) {
    constructor(label: String, v: Int?) : this(label, v?.toString())
}

private fun ratioStat(label: String, a: Int?, b: Int?): Stat =
    if (b == null) Stat(label, null as String?)
    else Stat(label, "${a ?: 0} / $b", if (b > 0) (a ?: 0).toFloat() / b else 0f)

@Composable
private fun Pill(text: String, color: Color) {
    Box(Modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = color)
    }
}

/** maç puanı halkası: 10 üzerinden dolu yay, puanın renginde */
@Composable
private fun RatingRing(r: Double) {
    val c = ratingColor(r)
    val track = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.size(58.dp)) {
                val w = 5.dp.toPx()
                val inset = w / 2
                val arcSize = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
                val tl = androidx.compose.ui.geometry.Offset(inset, inset)
                drawArc(track, -90f, 360f, false, tl, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                drawArc(
                    c, -90f, 360f * (r / 10.0).toFloat().coerceIn(0f, 1f), false, tl, arcSize,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
            }
            Text(fmtRating(r), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = c)
        }
        Text("maç puanı", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier, icon: String, hint: String? = null, strong: Boolean = false) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier
            .fillMaxHeight()
            .background(if (strong) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(icon, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, maxLines = 1, color = if (strong) accent else Color.Unspecified)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        if (hint != null) Text(hint, style = MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.85f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** istatistik grubu: kendi renginde başlık çizgisi; oranlarda ince dolum çubuğu */
@Composable
private fun Group(title: String, color: Color, rows: List<Stat>) {
    val shown = rows.filter { it.value != null }
    if (shown.isEmpty()) return
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 4.dp, height = 16.dp).background(color, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            shown.forEachIndexed { i, s ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        val zero = s.value == "0" || s.value == "0 / 0"
                        Text(
                            s.value!!,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (zero) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else Color.Unspecified,
                        )
                    }
                    if (s.frac != null) {
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(5.dp).background(color.copy(alpha = 0.15f), RoundedCornerShape(50))) {
                            Box(Modifier.fillMaxWidth(s.frac.coerceIn(0f, 1f)).height(5.dp).background(color, RoundedCornerShape(50)))
                        }
                    }
                }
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

/** Kadrolar sekmesinde seçilen takımın eksikleri (sakat / cezalı / şüpheli), nedenleriyle */
@Composable
fun TeamAbsencesCard(teamId: String?, list: List<Absence>, played: Boolean) {
    val open = LocalOpenPlayer.current
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp)) {
            // takım seçiciden belli: başlıkta takım adı yok
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (played) "Maçta olmayanlar" else "Eksikler", Modifier.weight(1f), style = TeamType.title)
                if (list.isNotEmpty()) {
                    Text(
                        "${list.count { !it.doubtful }} eksik" + list.count { it.doubtful }.takeIf { it > 0 }?.let { " · $it şüpheli" }.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            if (list.isEmpty()) {
                Text(
                    "Bilinen sakat ya da cezalı oyuncu yok.",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // önce kesin eksikler, sonra şüpheliler
            list.sortedBy { it.doubtful }.forEach { ab ->
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (open != null) Modifier.clickable { open(ab.id, teamId, ab.name) } else Modifier)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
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
            Text(
                "Kaynak: kulüplerin ve ligin açıkladığı sakatlık / ceza listeleri. Maç gününe kadar değişebilir.",
                Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** eksik türünün kısa adı ve rengi (Şüpheli turuncu, Cezalı mor, Yok kırmızı) */
fun absenceStyle(ab: Absence): Pair<String, Color> = when {
    ab.doubtful -> "Şüpheli" to DOUBT_ORANGE
    ab.suspended -> "Cezalı" to BAN_PURPLE
    else -> "Yok" to OUT_RED
}

/** eksik olma nedeni, her zaman kırmızı (şüpheli / cezalı olduğu yanındaki etiketten anlaşılır) */
@Composable
fun AbsenceReason(ab: Absence) {
    Text(
        ab.reasonTr,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = OUT_RED,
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
