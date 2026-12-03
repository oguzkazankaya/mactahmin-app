package com.mactahmin.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** Gol topu: siyah-beyaz */
val BALL_GOAL = Color(0xFF1B1B1B)
/** Asist topu: yeşil-beyaz */
val BALL_ASSIST = Color(0xFF17A34A)

/** Çizilmiş futbol topu: beyaz zemin, ortada beşgen yama, kenarda yarım yamalar ve dikişler ([patch] renginde). */
@Composable
fun SoccerBall(size: Dp, patch: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(r, r)
        fun pent(center: Offset, rad: Float, rot: Float) = Path().apply {
            for (i in 0 until 5) {
                val a = rot + i * (2 * Math.PI / 5).toFloat()
                val p = Offset(center.x + rad * cos(a), center.y + rad * sin(a))
                if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }
        val up = (-Math.PI / 2).toFloat()
        val step = (2 * Math.PI / 5).toFloat()
        drawCircle(Color.White, r, c)
        clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r * 0.97f)) }) {
            val inner = r * 0.34f
            drawPath(pent(c, inner, up), patch)
            for (i in 0 until 5) {
                val a = up + i * step
                // ortadaki beşgenin köşesinden kenara dikiş
                val v = Offset(c.x + inner * cos(a), c.y + inner * sin(a))
                val e = Offset(c.x + r * 0.72f * cos(a), c.y + r * 0.72f * sin(a))
                drawLine(patch, v, e, strokeWidth = r * 0.10f)
                // kenardaki yamalar: dikişin ucunda, dışa taşan yarım beşgen
                drawPath(pent(Offset(c.x + r * 1.02f * cos(a + step / 2), c.y + r * 1.02f * sin(a + step / 2)), r * 0.30f, a + step / 2 + Math.PI.toFloat()), patch)
                drawLine(patch, e, Offset(c.x + r * 0.86f * cos(a + step * 0.28f), c.y + r * 0.86f * sin(a + step * 0.28f)), strokeWidth = r * 0.09f)
                drawLine(patch, e, Offset(c.x + r * 0.86f * cos(a - step * 0.28f), c.y + r * 0.86f * sin(a - step * 0.28f)), strokeWidth = r * 0.09f)
            }
        }
        drawCircle(patch, r * 0.95f, c, style = Stroke(r * 0.10f))
    }
}

/**
 * Bir maçtaki gol ve asistler: her gol siyah-beyaz, her asist yeşil-beyaz top. Üçe kadar top yan yana çizilir;
 * daha fazlası (ya da [compact]ta birden fazlası) tek top ve yanında sayı.
 */
@Composable
fun GoalAssistMarks(goals: Int, assists: Int, size: Dp = 14.dp, compact: Boolean = false, modifier: Modifier = Modifier) {
    if (goals <= 0 && assists <= 0) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        @Composable
        fun group(n: Int, color: Color) {
            if (n <= 0) return
            if (n > 3 || (compact && n > 1)) {
                SoccerBall(size, color)
                Text(
                    "$n", fontSize = (size.value * 0.78f).sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface, lineHeight = size.value.sp,
                )
            } else repeat(n) { SoccerBall(size, color) }
        }
        group(goals, BALL_GOAL)
        if (goals > 0 && assists > 0) androidx.compose.foundation.layout.Spacer(Modifier.size(if (compact) 1.dp else 3.dp))
        group(assists, BALL_ASSIST)
    }
}
