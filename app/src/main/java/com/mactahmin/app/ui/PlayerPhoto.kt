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

/** Bu oturumda yüklenemeyen fotoğraflar: tekrar tekrar istenmez (liste kaydırılırken ağ trafiği olmasın). */
private val failedPhotos: MutableSet<String> = ConcurrentHashMap.newKeySet()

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
 * Fotoğraf yalnızca adresi bilinen oyuncu için istenir; görsel önbelleği diskte ve bellekte tutar, ekrandaki
 * boyutta çözülür (büyük bitmap tutulmaz). Önce küçültülmüş adres, o olmazsa asıl dosya denenir.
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
) {
    var url by remember(photo) {
        mutableStateOf(
            photo?.takeIf { it !in failedPhotos }
                ?: photo?.let { PlayerPhotos.espnFull(it) }?.takeIf { it !in failedPhotos },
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
                onSuccess = { loaded = true },
                onError = {
                    failedPhotos.add(u)
                    url = PlayerPhotos.espnFull(u)?.takeIf { it != u && it !in failedPhotos }
                },
            )
        }
    }
}
