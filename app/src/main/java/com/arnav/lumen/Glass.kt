package com.arnav.lumen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalTime

data class GlassSpec(val style: GlassStyle, val night: Boolean)

val LocalGlass = compositionLocalOf { GlassSpec(GlassStyle.FROSTED, false) }

val IconShape = RoundedCornerShape(percent = 30)

val LabelStyle = TextStyle(
    color = Color.White,
    fontSize = 12.sp,
    shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1.5f), 6f),
)

/**
 * Translucent "glass" surface: a tinted fill that is brighter at the top,
 * plus a light rim that fades around the edge. Night mode darkens the tint.
 */
@Composable
fun Modifier.glass(shape: Shape): Modifier {
    val g = LocalGlass.current
    val base = if (g.night) Color(0xFF151821) else Color.White
    val fill = if (g.night) (g.style.fill + 0.22f).coerceAtMost(0.85f) else g.style.fill
    val rim = g.style.edge
    return this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(base.copy(alpha = (fill + 0.08f).coerceAtMost(1f)), base.copy(alpha = fill))
            )
        )
        .border(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = rim),
                    Color.White.copy(alpha = rim * 0.12f),
                    Color.White.copy(alpha = rim * 0.55f),
                )
            ),
            shape,
        )
}

/** Stops touches from falling through an overlay to the home screen beneath. */
fun Modifier.blockTouches(): Modifier = pointerInput(Unit) { detectTapGestures { } }

@Composable
fun rememberIsNight(): Boolean {
    val night by produceState(initialValue = isNightNow()) {
        while (true) {
            value = isNightNow()
            delay(60_000)
        }
    }
    return night
}

private fun isNightNow(): Boolean {
    val h = LocalTime.now().hour
    return h >= 19 || h < 6
}
