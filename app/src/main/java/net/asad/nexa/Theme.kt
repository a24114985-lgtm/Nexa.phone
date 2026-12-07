package net.asad.nexa

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

val NxBg = Color(0xFF070B14)
val NxSurface = Color(0xFF0F1626)
val NxSurface2 = Color(0xFF172036)
val NxCyan = Color(0xFF22D3EE)
val NxViolet = Color(0xFF8B5CF6)
val NxText = Color(0xFFE6EDF7)
val NxMuted = Color(0xFF9FB0C8)

val NxBgBrush = Brush.verticalGradient(listOf(Color(0xFF0D1530), NxBg))
val NxAccentBrush = Brush.linearGradient(listOf(NxCyan, NxViolet))

@Composable
fun NexaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = NxCyan,
            onPrimary = Color(0xFF00131A),
            secondary = NxViolet,
            background = NxBg,
            onBackground = NxText,
            surface = NxSurface,
            onSurface = NxText,
            surfaceVariant = NxSurface2,
            onSurfaceVariant = NxMuted
        ),
        content = content
    )
}

/** The real Nexa app logo (your 3D "N" tile). */
@Composable
fun NexaLogo(size: Dp, pulse: Boolean = true) {
    val t = rememberInfiniteTransition(label = "logo")
    val s by t.animateFloat(
        initialValue = 1f,
        targetValue = if (pulse) 1.05f else 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "logoScale"
    )
    Image(
        painter = painterResource(R.drawable.nexa_logo),
        contentDescription = "Nexa",
        modifier = Modifier.size(size).scale(s)
    )
}

/** Futuristic animated core: logo + rotating rings + orbiting dot + glow. */
@Composable
fun NexaCore(diameter: Dp, active: Boolean = false) {
    val t = rememberInfiniteTransition(label = "core")
    val speed = if (active) 1000 else 3600
    val r1 by t.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(speed, easing = LinearEasing)),
        label = "r1"
    )
    val r2 by t.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(speed * 2, easing = LinearEasing)),
        label = "r2"
    )
    val glow by t.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(if (active) 600 else 1800), RepeatMode.Reverse),
        label = "glow"
    )
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.minDimension
            val c = Offset(w / 2f, w / 2f)
            val sw = w * 0.02f

            drawCircle(
                brush = Brush.radialGradient(listOf(NxCyan.copy(alpha = glow * 0.35f), Color.Transparent)),
                radius = w / 2f
            )

            val outerInset = sw * 1.5f
            rotate(degrees = r1) {
                drawArc(
                    color = NxCyan, startAngle = 0f, sweepAngle = 80f, useCenter = false,
                    topLeft = Offset(outerInset, outerInset),
                    size = Size(w - 2 * outerInset, w - 2 * outerInset),
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
                drawArc(
                    color = NxCyan.copy(alpha = 0.6f), startAngle = 150f, sweepAngle = 40f, useCenter = false,
                    topLeft = Offset(outerInset, outerInset),
                    size = Size(w - 2 * outerInset, w - 2 * outerInset),
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
                drawArc(
                    color = NxCyan, startAngle = 220f, sweepAngle = 30f, useCenter = false,
                    topLeft = Offset(outerInset, outerInset),
                    size = Size(w - 2 * outerInset, w - 2 * outerInset),
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
            }

            val innerInset = w * 0.09f
            rotate(degrees = r2) {
                drawArc(
                    color = NxViolet, startAngle = 20f, sweepAngle = 70f, useCenter = false,
                    topLeft = Offset(innerInset, innerInset),
                    size = Size(w - 2 * innerInset, w - 2 * innerInset),
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
                drawArc(
                    color = NxViolet.copy(alpha = 0.6f), startAngle = 200f, sweepAngle = 90f, useCenter = false,
                    topLeft = Offset(innerInset, innerInset),
                    size = Size(w - 2 * innerInset, w - 2 * innerInset),
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
            }

            val ang = Math.toRadians((r1 * 1.0).toDouble())
            val rad = w / 2f - outerInset
            drawCircle(
                color = Color.White,
                radius = sw * 1.3f,
                center = Offset(c.x + (cos(ang) * rad).toFloat(), c.y + (sin(ang) * rad).toFloat())
            )
        }
        Image(
            painter = painterResource(R.drawable.nexa_logo),
            contentDescription = "Nexa",
            modifier = Modifier.size(diameter * 0.62f).clip(RoundedCornerShape(diameter * 0.14f))
        )
    }
}

/** Dark background with a faint grid and a slow scanning line. */
@Composable
fun Modifier.nexaHudBackground(): Modifier {
    val t = rememberInfiniteTransition(label = "hud")
    val p by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)),
        label = "scan"
    )
    return this
        .background(NxBgBrush)
        .drawBehind {
            val step = 48.dp.toPx()
            val lineColor = Color(0x0F22D3EE)
            var x = 0f
            while (x < size.width) {
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 1f)
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1f)
                y += step
            }
            val sy = size.height * p
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0x2222D3EE), Color.Transparent),
                    startY = sy - 140f,
                    endY = sy + 140f
                )
            )
        }
}
