package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mactahmin.app.data.PlayerPhotos
import java.util.concurrent.ConcurrentHashMap

/** Bu oturumda yüklenemeyen fotoğraflar (ör. internet yok): oturum boyunca tekrar istenmez. */
private val failedPhotos: MutableSet<String> = ConcurrentHashMap.newKeySet()

/**
 * Sunucuda bulunmayan oyuncu fotoğrafları telefonda bir yıl hatırlanır: o oyuncu için yıl içinde yeniden istek
 * yapılmaz. Yalnızca "bulunamadı" (4xx) yanıtı kaydedilir; bağlantı hatası kaydedilmez.
 */
object PhotoMisses {
    private const val KEEP_DAYS = 365L
    private val misses: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private var file: java.io.File? = null

    fun load(context: android.content.Context) {
        val f = context.filesDir.resolve("foto_yok.txt").also { file = it }
        Thread {
            runCatching {
                if (!f.exists()) return@runCatching
                val today = java.time.LocalDate.now().toEpochDay()
                val lines = f.readLines()
                val keep = lines.filter { l -> l.substringAfterLast(' ').toLongOrNull()?.let { today - it < KEEP_DAYS } == true }
                keep.forEach { misses += it.substringBeforeLast(' ') }
                if (keep.size != lines.size) synchronized(this) { f.writeText(keep.joinToString("") { "$it\n" }) }
            }
        }.start()
    }

    operator fun contains(url: String) = url in misses

    fun add(url: String) {
        if (!misses.add(url)) return
        val f = file ?: return
        Thread {
            runCatching { synchronized(this) { f.appendText("$url ${java.time.LocalDate.now().toEpochDay()}\n") } }
        }.start()
    }
}

private fun blocked(url: String) = url in failedPhotos || url in PhotoMisses

/** Ad -> baş harfler ("Bukayo Saka" -> "BS") */
fun initialsOf(name: String): String =
    name.split(' ', '-').filter { it.isNotBlank() && it[0].isLetter() }.let { w ->
        when {
            w.isEmpty() -> "–"
            w.size == 1 -> w[0].take(2)
            else -> "${w.first()[0]}${w.last()[0]}"
        }
    }.uppercase()

/**
 * Oyuncu yuvarlağı: fotoğrafı varsa fotoğraf, yoksa (ya da yüklenemezse) [label] (forma numarası / baş harfler).
 * Görsel önbelleği fotoğrafı diskte (bir yıl) ve bellekte tutar, ekrandaki boyutta çözülür (büyük bitmap
 * tutulmaz). Önce küçültülmüş adres, o yanıt vermezse asıl dosya denenir; sunucuda olmayan fotoğraf bir yıl
 * yeniden istenmez.
 */
@Composable
fun PlayerAvatar(
    photo: String?,
    label: String,
    size: Dp,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: Color = MaterialTheme.colorScheme.onSurface,
    ring: Color? = null,
    /** fotoğraf ekrana geldiğinde (rozet / çerçeve fotoğrafa göre değişsin diye) */
    onShown: () -> Unit = {},
) {
    var url by remember(photo) {
        mutableStateOf(
            when {
                !com.mactahmin.app.BuildConfig.PLAYER_PHOTOS -> null // Play sürümü: lisanssız fotoğraf yok
                photo == null || photo in PhotoMisses -> null // sunucuda yok: asıl dosya da denenmez
                !blocked(photo) -> photo
                else -> PlayerPhotos.espnFull(photo)?.takeIf { !blocked(it) }
            },
        )
    }
    var loaded by remember(photo) { mutableStateOf(false) }
    Box(
        modifier
            .size(size)
            .then(if (ring != null) Modifier.border(maxOf(1.5.dp, size / 22), ring, CircleShape) else Modifier)
            .padding(if (ring != null) maxOf(1.5.dp, size / 22) else 0.dp)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Text(
                label,
                color = content,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * if (label.length >= 3) 0.30f else 0.38f).sp,
                maxLines = 1,
            )
        }
        val u = url
        if (u != null) {
            AsyncImage(
                model = u,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { loaded = true; onShown() },
                onError = { st ->
                    val code = (st.result.throwable as? coil.network.HttpException)?.response?.code
                    if (code != null && code in 400..499) {
                        PhotoMisses.add(u)
                        url = null // fotoğraf yok: küçültülmüş adres de asıl dosya da aynı yanıtı verir
                    } else {
                        failedPhotos.add(u)
                        url = PlayerPhotos.espnFull(u)?.takeIf { it != u && !blocked(it) }
                    }
                },
            )
        }
    }
}
