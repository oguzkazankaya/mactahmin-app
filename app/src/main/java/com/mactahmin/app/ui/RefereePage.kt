package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Competition
import com.mactahmin.app.data.RefGame
import com.mactahmin.app.data.RefUpcoming
import com.mactahmin.app.data.Referee
import com.mactahmin.app.data.RefereeBook
import java.time.LocalDate
import kotlin.math.roundToInt

/** Maç bilgisindeki hakem adına dokununca profil açılır (kaynaktaki ham ad: "Ad Soyad, Ülke"); null ise dokunulamaz */
val LocalOpenReferee = staticCompositionLocalOf<((String) -> Unit)?> { null }

private val REF_DATE = java.time.format.DateTimeFormatter.ofPattern("dd.MM", TR)
private val REF_DAY = java.time.format.DateTimeFormatter.ofPattern("d MMMM EEEE", TR)
private val CARD_Y = Color(0xFFFFD000)
private val CARD_R = Color(0xFFE53935)

private fun dec(x: Double) = "%.1f".format(TR, x)
/** kırmızı kart ve penaltı: maç başına küçük sayılar (0,27) */
private fun dec2(x: Double) = "%.2f".format(TR, x)

/**
 * Hakem profili: bu sezon yönettiği maçların özeti (kart, penaltı, faul, sonuç dağılımı), atandığı yaklaşan maçlar
 * ve yönettiği maçlar lig başlıklarıyla. Veri data/bulletin/referees.json (maç dosyalarından derlenir, ek istek yok).
 */
@Composable
fun RefereePage(
    /** kaynaktaki ham ad ("Daniele Chiffi, Italy") */
    raw: String,
    load: suspend () -> RefereeBook?,
    onMatch: (date: LocalDate, home: String, away: String) -> Unit,
) {
    val state by produceState<Pair<Boolean, RefereeBook?>>(false to null, raw) { value = true to load() }
    val (done, book) = state
    val ref = remember(book, raw) { book?.find(raw) }
    val shownName = ref?.name ?: raw.substringBefore(',').trim()
    val country = ref?.country ?: raw.substringAfter(',', "").trim().takeIf { it.isNotEmpty() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "head") { RefereeHeader(shownName, country, ref) }
        if (!done) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            return@LazyColumn
        }
        if (ref == null || (ref.games.isEmpty() && ref.upcoming.isEmpty())) {
            item(key = "empty") {
                InfoCard(
                    if (book == null) "Hakem bilgisi alınamadı (internet bağlantısını kontrol et)."
                    else "Bu hakemin bu sezon kayıtlı maçı yok.",
                )
            }
            return@LazyColumn
        }
        if (ref.games.isNotEmpty()) item(key = "season") { RefereeSeasonCard(book!!.season, ref, book) }
        if (ref.upcoming.isNotEmpty()) item(key = "next") {
            ThemedSection("Atandığı maçlar", padding = 14.dp) {
                ref.upcoming.forEachIndexed { i, u ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    UpcomingRow(u) { onMatch(u.date, u.home, u.away) }
                }
            }
        }
        // yönettiği maçlar: turnuva başlıklarıyla (en çok yönettiği turnuva başta), her turnuvada en yeni maç üstte
        val groups = ref.games.groupBy { it.comp }.entries
            .sortedWith(compareByDescending<Map.Entry<String, List<RefGame>>> { it.value.size }.thenBy { Competition.of(it.key)?.ordinal ?: 999 })
        if (groups.isNotEmpty()) item(key = "games-title") {
            Row(Modifier.padding(start = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(18.dp).height(3.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(8.dp))
                Text(
                    "YÖNETTİĞİ MAÇLAR",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text("${ref.games.size} maç", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        groups.forEach { (code, games) ->
            item(key = "comp:$code") {
                SoftCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 10.dp)) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            val comp = Competition.of(code)
                            if (comp != null) CompTitle(comp, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, showLogo = false)
                            else Text(code, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${games.size} maç", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(4.dp))
                        games.sortedByDescending { it.date }.forEachIndexed { i, g ->
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            GameRow(g) { onMatch(g.date, g.home, g.away) }
                        }
                    }
                }
            }
        }
        item(key = "note") {
            Text(
                "Veriler resmi veri sağlayıcımızın (API-Football) maç kayıtlarından derlenir; kart, penaltı ve VAR kararları maç olaylarından sayılır.",
                Modifier.padding(horizontal = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Baş harfler: "Daniele Chiffi" -> "DC" */
private fun refInitials(name: String): String {
    val parts = name.split(Regex("[\\s.]+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> ""
        parts.size == 1 -> parts[0].take(2).uppercase(TR)
        else -> (parts.first().take(1) + parts.last().take(1)).uppercase(TR)
    }
}

@Composable
private fun RefereeHeader(name: String, country: String?, ref: Referee?) {
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().background(BrandGradient).padding(horizontal = 16.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(refInitials(name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "HAKEM",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                    Text(
                        name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val sub = listOfNotNull(
                        nationTr(country),
                        ref?.games?.size?.takeIf { it > 0 }?.let { "bu sezon $it maç" },
                    ).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}

@Composable
private fun RefereeSeasonCard(season: String, ref: Referee, book: RefereeBook) {
    val games = ref.games
    val ys = games.mapNotNull { it.yellow }
    val rs = games.mapNotNull { it.red }
    val ps = games.mapNotNull { it.penalties }
    val fs = games.mapNotNull { it.fouls }
    ThemedSection("${seasonLabel(season)} sezonu", padding = 14.dp, trailing = "${games.size} maç") {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // bilinmeyen değerin kutucuğu hiç çizilmez
                if (ys.isNotEmpty()) TeamStat("Sarı / maç", dec(ys.average()), Modifier.weight(1f))
                if (rs.isNotEmpty()) TeamStat("Kırmızı / maç", dec2(rs.average()), Modifier.weight(1f))
                if (ps.isNotEmpty()) TeamStat("Penaltı / maç", dec2(ps.average()), Modifier.weight(1f))
                if (fs.isNotEmpty()) TeamStat("Faul / maç", dec(fs.average()), Modifier.weight(1f))
            }
            // sarı kart: yönettiği turnuvaların ortalamasıyla (aynı turnuvalardaki bütün hakemler, maç ağırlıklı)
            val base = games.filter { it.yellow != null }.mapNotNull { book.yellowAvg[it.comp] }
            if (ys.size >= 3 && base.size == ys.size) {
                val mine = ys.average()
                val avg = base.average()
                // yalnızca sayılar (kişi hakkında yorum yok)
                val text = "Maç başına ${dec(mine)} sarı kart; yönettiği liglerin ortalaması ${dec(avg)}."
                Spacer(Modifier.height(10.dp))
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // VAR kararları (yalnızca VAR kullanılan turnuvalardaki maçlar), maç başına
            val vs = games.mapNotNull { it.var_ }
            if (vs.size >= 3) {
                fun per(i: Int) = dec2(vs.sumOf { it[i] }.toDouble() / vs.size)
                Spacer(Modifier.height(10.dp))
                Text(
                    "VAR kararları: maç başına ${per(0)} (gol iptali ${per(1)} · penaltı ${per(2)} · kart ${per(3)})",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // sonuç dağılımı: ev sahibi / beraberlik / deplasman
            val scored = games.filter { it.homeGoals != null && it.awayGoals != null }
            if (scored.isNotEmpty()) {
                val h = scored.count { it.homeGoals!! > it.awayGoals!! }
                val d = scored.count { it.homeGoals == it.awayGoals }
                val a = scored.size - h - d
                Spacer(Modifier.height(12.dp))
                ResultSplit(h, d, a)
            }
        }
    }
}

/** Ev sahibi galibiyeti / beraberlik / deplasman galibiyeti çubuğu */
@Composable
internal fun ResultSplit(h: Int, d: Int, a: Int) {
    val n = (h + d + a).coerceAtLeast(1)
    val primary = MaterialTheme.colorScheme.primary
    val parts = listOf(
        Triple("Ev sahibi", h, primary),
        Triple("Beraberlik", d, MaterialTheme.colorScheme.outline),
        Triple("Deplasman", a, MaterialTheme.colorScheme.tertiary),
    )
    Text("Maç sonuçları", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        parts.filter { it.second > 0 }.forEach { (_, c, col) -> Box(Modifier.weight(c.toFloat()).height(8.dp).background(col)) }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        parts.forEachIndexed { i, (label, c, col) ->
            Row(
                Modifier.weight(1f),
                horizontalArrangement = when (i) { 0 -> Arrangement.Start; 1 -> Arrangement.Center; else -> Arrangement.End },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).background(col, CircleShape))
                Spacer(Modifier.width(4.dp))
                Text("$label %${(100.0 * c / n).roundToInt()}", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun UpcomingRow(u: RefUpcoming, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(u.date.format(REF_DAY), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamLogo(u.home, 16.dp)
                Spacer(Modifier.width(6.dp))
                TeamNameText(u.home, Modifier.weight(1f, fill = false), style = TeamType.row, fontWeight = TeamType.emphasis)
                Text("  -  ", style = TeamType.row, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TeamLogo(u.away, 16.dp)
                Spacer(Modifier.width(6.dp))
                TeamNameText(u.away, Modifier.weight(1f, fill = false), style = TeamType.row, fontWeight = TeamType.emphasis)
            }
        }
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/** Yönettiği maç: tarih, ev - skor - deplasman, gösterdiği kartlar */
@Composable
private fun GameRow(g: RefGame, onClick: () -> Unit) {
    val fsc = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            g.date.format(REF_DATE),
            Modifier.width((38f * fsc).dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TeamNameText(g.home, Modifier.weight(1f), style = TeamType.compact, textAlign = TextAlign.End)
        Spacer(Modifier.width(4.dp))
        TeamLogo(g.home, 14.dp)
        Text(
            if (g.homeGoals != null && g.awayGoals != null) "${g.homeGoals}-${g.awayGoals}" else "",
            Modifier.width((40f * fsc).dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        TeamLogo(g.away, 14.dp)
        Spacer(Modifier.width(4.dp))
        TeamNameText(g.away, Modifier.weight(1f), style = TeamType.compact)
        // gösterdiği kartlar (iki takımın toplamı)
        Row(Modifier.width((46f * fsc).dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            g.yellow?.let { CardCount(CARD_Y, it) }
            g.red?.takeIf { it > 0 }?.let { Spacer(Modifier.width(5.dp)); CardCount(CARD_R, it) }
        }
    }
}

@Composable
private fun CardCount(color: Color, n: Int) {
    Box(Modifier.width(8.dp).height(11.dp).background(color, RoundedCornerShape(1.5.dp)))
    Spacer(Modifier.width(2.dp))
    Text("$n", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
}
