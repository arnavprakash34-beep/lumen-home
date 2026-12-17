package com.arnav.lumen

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------------------
// Built-in animated wallpapers. Because the launcher draws them itself, glass
// panels can redraw the exact same pixels underneath and blur them for real.
// ---------------------------------------------------------------------------

enum class WallStyle(val label: String, val base: List<Color>, val blobs: List<Color>) {
    SYSTEM("Yours", emptyList(), emptyList()),
    DAWN(
        "Dawn",
        listOf(Color(0xFF26295E), Color(0xFFD9786F)),
        listOf(Color(0xFFFFB36B), Color(0xFFFF6FA3), Color(0xFF7A6CFF), Color(0xFF4FD1FF)),
    ),
    LAGOON(
        "Lagoon",
        listOf(Color(0xFF052A3F), Color(0xFF0C7D7D)),
        listOf(Color(0xFF3FF0C8), Color(0xFF2B7BFF), Color(0xFF9DFF8A), Color(0xFF00C2FF)),
    ),
    EMBER(
        "Ember",
        listOf(Color(0xFF240C1B), Color(0xFF7E2727)),
        listOf(Color(0xFFFF7A3D), Color(0xFFFFC93D), Color(0xFFD13DFF), Color(0xFFFF3D6E)),
    ),
    DUSK(
        "Dusk",
        listOf(Color(0xFF090C24), Color(0xFF261B55)),
        listOf(Color(0xFF6C5CFF), Color(0xFF00D1FF), Color(0xFFFF5CD1), Color(0xFF3D7BFF)),
    ),
}

class WallpaperClock {
    var time by mutableFloatStateOf(0f)
    var parallax by mutableFloatStateOf(0f)
}

data class WallSpec(val style: WallStyle, val night: Boolean, val clock: WallpaperClock, val screen: IntSize)

val LocalWall = compositionLocalOf { WallSpec(WallStyle.DAWN, false, WallpaperClock(), IntSize.Zero) }

/** Draws the wallpaper in screen coordinates, shifted so [origin] (in root px) lands at 0,0. */
fun DrawScope.drawWallpaper(spec: WallSpec, origin: Offset) {
    if (spec.style == WallStyle.SYSTEM) return
    val w = maxOf(spec.screen.width.toFloat(), size.width)
    val h = maxOf(spec.screen.height.toFloat(), size.height)
    val t = spec.clock.time
    val px = spec.clock.parallax
    translate(-origin.x, -origin.y) {
        drawRect(Brush.verticalGradient(spec.style.base, 0f, h), size = Size(w, h))
        spec.style.blobs.forEachIndexed { i, c ->
            val ph = i * 1.7f
            val cx = w * (0.5f + 0.40f * sin(t * 0.11f * (1 + i * 0.3f) + ph)) + px * (0.4f + i * 0.2f)
            val cy = h * (0.5f + 0.38f * cos(t * 0.085f * (1 + i * 0.2f) + ph * 1.3f))
            val r = w * (0.58f + 0.12f * sin(t * 0.13f + i))
            drawCircle(
                Brush.radialGradient(listOf(c.copy(alpha = 0.85f), c.copy(alpha = 0f)), center = Offset(cx, cy), radius = r),
                radius = r,
                center = Offset(cx, cy),
            )
        }
        if (spec.night) drawRect(Color.Black.copy(alpha = 0.38f), size = Size(w, h))
    }
}

// ---------------------------------------------------------------------------
// Glass material
// ---------------------------------------------------------------------------

enum class GlassStyle(val label: String, val fill: Float, val realFill: Float, val edge: Float, val blur: Float) {
    CLEAR("Clear", 0.12f, 0.05f, 0.55f, 0.55f),
    FROSTED("Frosted", 0.22f, 0.13f, 0.34f, 1f),
    SOFT("Soft", 0.34f, 0.24f, 0.16f, 1.5f),
}

data class GlassSpec(val style: GlassStyle, val night: Boolean)

val LocalGlass = compositionLocalOf { GlassSpec(GlassStyle.FROSTED, false) }

val IconShape = RoundedCornerShape(percent = 30)

val LabelStyle = TextStyle(
    color = Color.White,
    fontSize = 12.sp,
    shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1.5f), 6f),
)

/**
 * A glass surface. Over a built-in wallpaper (Android 12+), it redraws the
 * wallpaper region behind itself and blurs it, then adds a tint, a light rim
 * and a soft top highlight. Over the system wallpaper it falls back to tint.
 */
@Composable
fun GlassBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    blur: Dp = 26.dp,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val g = LocalGlass.current
    val wall = LocalWall.current
    val origin = remember { mutableStateOf(Offset.Zero) }
    val blurPx = with(LocalDensity.current) { blur.toPx() } * g.style.blur
    val real = wall.style != WallStyle.SYSTEM
    val base = if (g.night) Color(0xFF121520) else Color.White
    val fill = when {
        g.night -> (if (real) g.style.realFill else g.style.fill) + 0.20f
        real -> g.style.realFill
        else -> g.style.fill
    }.coerceAtMost(0.85f)
    val rim = g.style.edge

    Box(
        modifier
            .onGloballyPositioned { origin.value = it.positionInRoot() }
            .clip(shape)
    ) {
        if (real) {
            Canvas(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        if (Build.VERSION.SDK_INT >= 31 && blurPx > 0f) {
                            renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                        }
                    }
            ) { drawWallpaper(wall, origin.value) }
        }
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(base.copy(alpha = (fill + 0.07f).coerceAtMost(1f)), base.copy(alpha = fill))
                    )
                )
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                            endY = size.height * 0.45f,
                        )
                    )
                }
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = rim),
                            Color.White.copy(alpha = rim * 0.10f),
                            Color.White.copy(alpha = rim * 0.55f),
                        )
                    ),
                    shape,
                )
        )
        content()
    }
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
