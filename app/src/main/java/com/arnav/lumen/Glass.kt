package com.arnav.lumen

import android.os.Build
import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.launch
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
    SYSTEM("System", emptyList(), emptyList()),
    PHOTO("Photo", emptyList(), emptyList()),
    NEON(
        "Neon",
        listOf(Color(0xFF1A0B3D), Color(0xFF3A0F52)),
        listOf(Color(0xFFFF2BD6), Color(0xFF00E5FF), Color(0xFF7B5CFF), Color(0xFFFFB03B)),
    ),
    AURORA(
        "Aurora",
        listOf(Color(0xFF04213A), Color(0xFF0B3B4F)),
        listOf(Color(0xFF00FFA3), Color(0xFF00B3FF), Color(0xFF9D4DFF), Color(0xFF00FFE0)),
    ),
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
    if (spec.style == WallStyle.SYSTEM || spec.style == WallStyle.PHOTO || spec.style.base.isEmpty()) return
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
            val a = 0.9f
            drawCircle(
                Brush.radialGradient(listOf(c.copy(alpha = a), c.copy(alpha = 0f)), center = Offset(cx, cy), radius = r * if (a < 0.8f) 0.8f else 1f),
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

// ---------------------------------------------------------------------------
// Touch light: a soft glow follows the finger and glass rims catch it.
// ---------------------------------------------------------------------------
/** Device tilt in -1..1, smoothed; moves glass highlights as the phone moves. */
object DeviceTilt {
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
}

/** Approximate wallpaper colour at a screen point, so glass can pick up the hue behind it. */
fun wallColorAt(spec: WallSpec, p: Offset): Color {
    if (spec.style.base.isEmpty() || spec.screen.width == 0) return Color.White
    val w = spec.screen.width.toFloat(); val h = spec.screen.height.toFloat()
    val t = spec.clock.time; val px = spec.clock.parallax
    val k = (p.y / h).coerceIn(0f, 1f)
    val a = spec.style.base[0]; val b = spec.style.base[1]
    var r = a.red + (b.red - a.red) * k
    var g = a.green + (b.green - a.green) * k
    var bl = a.blue + (b.blue - a.blue) * k
    spec.style.blobs.forEachIndexed { i, c ->
        val ph = i * 1.7f
        val cx = w * (0.5f + 0.40f * sin(t * 0.11f * (1 + i * 0.3f) + ph)) + px * (0.4f + i * 0.2f)
        val cy = h * (0.5f + 0.38f * cos(t * 0.085f * (1 + i * 0.2f) + ph * 1.3f))
        val rad = w * (0.58f + 0.12f * sin(t * 0.13f + i)) * 0.85f
        val d = ((p - Offset(cx, cy)).getDistance() / rad).coerceIn(0f, 1f)
        val wgt = (1f - d) * 0.6f
        r += (c.red - r) * wgt; g += (c.green - g) * wgt; bl += (c.blue - bl) * wgt
    }
    return Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), bl.coerceIn(0f, 1f))
}

class TouchLight {
    var pos by mutableStateOf(Offset.Unspecified)
    var down by mutableStateOf(false)
    var strength by mutableFloatStateOf(0f)
}

val LocalTouch = compositionLocalOf { TouchLight() }

// Liquid-glass refraction (Android 13+): samples are pulled inward near the
// rounded edge, with the red and blue channels split for a prism fringe.
private const val REFRACT_AGSL = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float depth;
uniform float chroma;
uniform float magnify;
uniform float2 light;
float sdRound(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}
half4 main(float2 coord) {
    float2 c = size * 0.5;
    float2 p = coord - c;
    float d = sdRound(p, c, radius);
    float band = depth * 2.4;
    float t = clamp(-d / band, 0.0, 1.0);
    float bend = pow(1.0 - t, 3.0);
    float2 e = float2(1.0, 0.0);
    float2 n = float2(sdRound(p + e.xy, c, radius) - sdRound(p - e.xy, c, radius),
                      sdRound(p + e.yx, c, radius) - sdRound(p - e.yx, c, radius));
    n = n / max(length(n), 0.0001);
    float2 off = -n * bend * depth;
    float2 q = c + p * (1.0 - magnify) + off;
    half4 g = content.eval(q);
    half4 r = content.eval(q + off * chroma);
    half4 b = content.eval(q - off * chroma);
    half3 col = half3(r.r, g.g, b.b);
    // Light bending: a bright glint where the rim faces the light, a softer one where
    // the light leaves through the opposite rim, and a faint caustic just inside that edge.
    float2 L = normalize(light);
    float rim = pow(1.0 - t, 7.0);
    float facing = dot(n, L);
    float glint = pow(max(facing, 0.0), 5.0) * rim;
    float exitGlint = pow(max(-facing, 0.0), 6.0) * rim * 0.45;
    float inner = smoothstep(0.05, 0.25, t) * (1.0 - smoothstep(0.25, 0.6, t));
    float caustic = pow(max(-facing, 0.0), 2.0) * inner * 0.14;
    col += half3(rim * 0.06 + glint * 0.7 + exitGlint + caustic);
    return half4(col, 1.0);
}
"""

/**
 * A glass surface. Over a Lumen wallpaper it redraws the wallpaper behind
 * itself, blurs it and (when [refract] is on, Android 13+) bends it at the
 * rounded edge like a lens. On top: a clear tint, a bright top-left specular,
 * a thin bright rim with a faint colour fringe, and the touch light. With
 * [tilt], the panel leans toward a finger pressing on it.
 */
@Composable
fun GlassBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    blur: Dp = 26.dp,
    refract: Boolean = false,
    corner: Dp? = null,
    tilt: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val g = LocalGlass.current
    val wall = LocalWall.current
    val touch = LocalTouch.current
    val density = LocalDensity.current
    val origin = remember { mutableStateOf(Offset.Zero) }
    val boxSize = remember { mutableStateOf(IntSize.Zero) }
    val blurPx = with(density) { blur.toPx() } * g.style.blur
    val cornerPx = corner?.let { with(density) { it.toPx() } }
    val real = WallEngine.images != null
    val base = if (g.night) Color(0xFF0E1230) else Color.White
    val fill = when {
        real -> g.style.realFill + if (g.night) 0.06f else 0f
        else -> g.style.fill + if (g.night) 0.14f else 0f
    }.coerceAtMost(0.7f) * 0.4f
    val rim = g.style.edge
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) RuntimeShader(REFRACT_AGSL) else null }

    val tiltX = remember { Animatable(0f) }
    val tiltY = remember { Animatable(0f) }
    if (tilt) {
        LaunchedEffect(Unit) {
            snapshotFlow {
                val sz = boxSize.value
                val local = if (touch.pos.isSpecified) touch.pos - origin.value else Offset(-1f, -1f)
                val inside = touch.down && sz.width > 0 && local.x in 0f..sz.width.toFloat() && local.y in 0f..sz.height.toFloat()
                if (!inside) 0f to 0f
                else ((local.y / sz.height - 0.5f) * -7f) to ((local.x / sz.width - 0.5f) * 7f)
            }.collect { (tx, ty) ->
                launch { tiltX.animateTo(tx, spring(dampingRatio = 0.5f, stiffness = 260f)) }
                launch { tiltY.animateTo(ty, spring(dampingRatio = 0.5f, stiffness = 260f)) }
            }
        }
    }

    Box(
        modifier
            .onGloballyPositioned { origin.value = it.positionInRoot(); boxSize.value = it.size }
            .graphicsLayer {
                if (tilt) {
                    rotationX = tiltX.value
                    rotationY = tiltY.value
                    cameraDistance = 16f * density.density
                }
            }
            .clip(shape)
    ) {
        val imgs = WallEngine.images
        if (real && imgs != null) {
            Canvas(Modifier.matchParentSize()) {
                val o = origin.value
                val sw = wall.screen.width; val sh = wall.screen.height
                if (shader != null && Build.VERSION.SDK_INT >= 33) {
                    val w = size.width; val h = size.height
                    // Lenses see a crisp wallpaper; cards and panels see the frosted one.
                    // Same material for every glass element.
                    val src = imgs.soft
                    val k = 2f
                    val m = android.graphics.Matrix().apply { setScale(k, k); postTranslate(-o.x, -o.y) }
                    val bs = android.graphics.BitmapShader(src, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                    bs.setLocalMatrix(m)
                    shader.setInputShader("content", bs)
                    shader.setFloatUniform("size", w, h)
                    shader.setFloatUniform("radius", (cornerPx ?: (minOf(w, h) * 0.3f)).coerceAtMost(minOf(w, h) / 2f))
                    shader.setFloatUniform("depth", minOf(minOf(w, h) * 0.06f, 9.dp.toPx()))
                    shader.setFloatUniform("chroma", 0.12f)
                    shader.setFloatUniform("magnify", 0f)
                    shader.setFloatUniform("light", -0.55f - DeviceTilt.x * 0.8f, -0.85f - DeviceTilt.y * 0.6f)
                    drawRect(androidx.compose.ui.graphics.ShaderBrush(shader))
                } else {
                    val image = imgs.softImage
                    translate(-o.x, -o.y) {
                        drawImage(image, dstSize = IntSize(sw, sh), filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
                    }
                }
            }
        }
        Box(
            Modifier
                .matchParentSize()
                .drawWithContent {
                    // Clear tint that borrows the hue of whatever sits behind the glass.
                    val center = origin.value + Offset(size.width / 2f, size.height / 2f)
                    val behind = WallEngine.colorAt(center) ?: WallEngine.systemTint ?: wallColorAt(wall, center)
                    val tint = androidx.compose.ui.graphics.lerp(base, behind, if (real) 0.35f else 0.25f)
                    drawRect(Brush.verticalGradient(listOf(tint.copy(alpha = (fill + 0.06f).coerceAtMost(1f)), tint.copy(alpha = fill))))
                    drawContent()
                    val outline = shape.createOutline(size, layoutDirection, this)
                    val hair = 1.dp.toPx()
                    // Bright top-left specular.
                    val lx = (0.10f - DeviceTilt.x * 0.45f).coerceIn(-0.2f, 1.2f)
                    val ly = (0.0f - DeviceTilt.y * 0.35f).coerceIn(-0.3f, 0.8f)
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.26f), Color.Transparent),
                            center = Offset(size.width * lx, size.height * ly),
                            radius = size.maxDimension * 0.55f,
                        )
                    )
                    // Faint prism fringe on the rim.
                    translate(hair * 0.8f, 0f) { drawOutline(outline, Color(0xFFFF3B8D).copy(alpha = rim * 0.55f), style = Stroke(hair)) }
                    translate(-hair * 0.8f, 0f) { drawOutline(outline, Color(0xFF3BD9FF).copy(alpha = rim * 0.55f), style = Stroke(hair)) }
                    // Thin bright rim, brightest top-left.
                    drawOutline(
                        outline,
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.95f * rim + 0.2f), Color.White.copy(alpha = rim * 0.12f), Color.White.copy(alpha = rim * 0.5f)),
                            start = Offset(size.width * lx, size.height * ly), end = Offset(size.width * (1f - lx), size.height * (1f - ly)),
                        ),
                        style = Stroke(hair),
                    )
                    // Touch light.
                    val t = touch.strength
                    if (t > 0.01f && touch.pos.isSpecified) {
                        val local = touch.pos - origin.value
                        val rad = 240.dp.toPx()
                        drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.14f * t), Color.Transparent), center = local, radius = rad))
                        drawOutline(
                            outline,
                            Brush.radialGradient(listOf(Color.White.copy(alpha = t), Color.Transparent), center = local, radius = rad * 0.8f),
                            style = Stroke(hair * 1.6f),
                        )
                    }
                }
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
