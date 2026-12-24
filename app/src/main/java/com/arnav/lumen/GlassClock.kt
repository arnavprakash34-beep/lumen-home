package com.arnav.lumen

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Text made of glass: the letters are filled with the softly blurred
 * wallpaper behind them, brightened, with a lit top edge, a thin rim and a
 * soft shadow underneath, so the numbers read as clear glass shapes.
 */
@Composable
fun GlassText(text: String, textSize: TextUnit, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.SemiBold, outline: Boolean = false, squeeze: Float = 1f, family: androidx.compose.ui.text.font.FontFamily? = null) {
    val wall = LocalWall.current
    val density = LocalDensity.current
    val origin = remember { mutableStateOf(Offset.Zero) }
    val imgs = WallEngine.images
    val style = TextStyle(
        fontSize = textSize, fontWeight = weight, fontFamily = family,
        letterSpacing = (-0.02f * textSize.value * squeeze).sp, lineHeight = textSize * 1.18f,
        textGeometricTransform = if (squeeze != 1f) androidx.compose.ui.text.style.TextGeometricTransform(scaleX = squeeze) else null,
    )
    val rimPx = with(density) { 1.6.dp.toPx() }

    Box(modifier.onGloballyPositioned { origin.value = it.positionInRoot() }) {
        // Soft shadow under the glass.
        Text(text, style = style.copy(color = Color.Black.copy(alpha = 0.30f)), modifier = Modifier.offset(y = 4.dp).blur(14.dp))
        // Glass body (an outline clock keeps the body almost clear).
        Text(
            text,
            style = style.copy(color = Color.White.copy(alpha = if (outline) 0.12f else if (imgs == null) 0.10f else 1f)),
            modifier = Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (imgs != null) {
                        val o = origin.value
                        translate(-o.x, -o.y) {
                            drawImage(
                                imgs.softImage,
                                dstSize = IntSize(wall.screen.width, wall.screen.height),
                                blendMode = BlendMode.SrcIn,
                                filterQuality = FilterQuality.Low,
                            )
                        }
                        val behind = WallEngine.colorAt(origin.value + Offset(size.width / 2f, size.height / 2f)) ?: Color.White
                        drawRect(androidx.compose.ui.graphics.lerp(Color.White, behind, 0.3f).copy(alpha = 0.22f), blendMode = BlendMode.SrcAtop)
                        // Thickness: light catches the top of each glyph, the lower part sits in shade.
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.30f), 0.35f to Color.Transparent,
                                0.75f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.22f),
                            ),
                            blendMode = BlendMode.SrcAtop,
                        )
                    }
                    drawRect(
                        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.26f), Color.Transparent),
                            center = Offset(size.width * (0.10f - DeviceTilt.x * 0.45f), size.height * (0f - DeviceTilt.y * 0.35f)),
                            radius = size.maxDimension * 0.55f),
                        blendMode = BlendMode.SrcAtop,
                    )
                },
        )
        // Faint prism fringe and a bright rim.
        Text(text, style = style.copy(color = Color(0xFFFF3B8D).copy(alpha = 0.18f), drawStyle = Stroke(rimPx)), modifier = Modifier.offset(x = 0.8.dp))
        Text(text, style = style.copy(color = Color(0xFF3BD9FF).copy(alpha = 0.18f), drawStyle = Stroke(rimPx)), modifier = Modifier.offset(x = (-0.8).dp))
        // Rim that catches the light; the bright spot travels around the digit as the phone tilts.
        Text(
            text,
            style = style.copy(color = Color.White.copy(alpha = if (imgs == null) 0.75f else 0.35f), drawStyle = Stroke(if (outline) rimPx * 2.2f else rimPx)),
            modifier = Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val lx = size.width * (0.15f - DeviceTilt.x * 0.7f)
                    val ly = size.height * (0.10f - DeviceTilt.y * 0.6f)
                    // Glint where light enters, and a weaker one where it leaves on the far side.
                    drawRect(Brush.radialGradient(listOf(Color.White, Color.Transparent), center = Offset(lx, ly), radius = size.maxDimension * 0.45f), blendMode = BlendMode.SrcAtop)
                    drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                        center = Offset(size.width - lx, size.height - ly), radius = size.maxDimension * 0.30f), blendMode = BlendMode.SrcAtop)
                },
        )
    }
}

private val Soft = TextStyle(color = Color.White.copy(alpha = 0.9f), shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), 8f))

/** Lumen's own clock designs, each built from the same glass material. */
enum class ClockStyle(val label: String, val tall: Boolean = false) { TALL("Tall", true), TALL_STACK("Tall stack", true), BOLD("Bold"), STACKED("Stacked"), THIN("Thin"), OUTLINE("Outline"), DEPTH("Depth"), RINGS("Rings"), DIAL("Dial"), CAPSULE("Capsule") }

/** The home screen's headline clock in the chosen style. */
@Composable
fun GlassClockWidget(modifier: Modifier = Modifier, style: ClockStyle = ClockStyle.BOLD) {
    val ctx = LocalContext.current
    val tick = if (style == ClockStyle.DIAL) 1000L else 60_000L
    val now by produceState(initialValue = LocalDateTime.now(), style) {
        while (true) {
            value = LocalDateTime.now()
            delay(if (tick == 1000L) 1000L - (System.currentTimeMillis() % 1000) else ((60 - value.second) * 1000L).coerceAtLeast(500L))
        }
    }
    val h24 = DateFormat.is24HourFormat(ctx)
    val hh = now.format(DateTimeFormatter.ofPattern(if (h24) "HH" else "h"))
    val mm = now.format(DateTimeFormatter.ofPattern("mm"))
    val w = WeatherHub.now
    val dateLine: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")).uppercase(), style = Soft.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp))
            if (w != null) {
                Spacer(Modifier.width(10.dp))
                WeatherGlyph(w.code, w.day, Modifier.padding(end = 4.dp).size(18.dp))
                Text("${w.temp}°", style = Soft.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
            }
        }
    }
    Box(modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 4.dp), contentAlignment = Alignment.CenterStart) {
        when (style) {
            ClockStyle.TALL, ClockStyle.TALL_STACK -> TallGlassClock(hh.padStart(2, '0'), mm, stacked = style == ClockStyle.TALL_STACK, dateLine = dateLine)
            ClockStyle.BOLD -> Column { dateLine(); RollingGlassTime("$hh:$mm", 118.sp, FontWeight.Bold) }
            ClockStyle.THIN -> Column { dateLine(); RollingGlassTime("$hh:$mm", 124.sp, FontWeight.Thin) }
            ClockStyle.OUTLINE -> Column { dateLine(); RollingGlassTime("$hh:$mm", 120.sp, FontWeight.Black, outline = true) }
            ClockStyle.DEPTH -> Column { dateLine(); RollingGlassTime("$hh:$mm", 124.sp, FontWeight.Black, depth = true) }
            ClockStyle.RINGS -> Row(verticalAlignment = Alignment.CenterVertically) {
                GlassRings(now, "$hh:$mm", Modifier.size(180.dp))
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(now.format(DateTimeFormatter.ofPattern("EEEE")), style = Soft.copy(fontSize = 22.sp, fontWeight = FontWeight.SemiBold))
                    Text(now.format(DateTimeFormatter.ofPattern("d MMMM")), style = Soft.copy(fontSize = 16.sp))
                    if (w != null) Text("${w.temp}° ${WeatherHub.describe(w.code)}", style = Soft.copy(fontSize = 14.sp))
                }
            }
            ClockStyle.STACKED -> Row(verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy((-26).dp)) {
                    RollingGlassTime(hh.padStart(2, '0'), 96.sp, FontWeight.Black, depth = true)
                    RollingGlassTime(mm, 96.sp, FontWeight.Black, depth = true)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(now.format(DateTimeFormatter.ofPattern("EEEE")), style = Soft.copy(fontSize = 22.sp, fontWeight = FontWeight.SemiBold))
                    Text(now.format(DateTimeFormatter.ofPattern("d MMMM")), style = Soft.copy(fontSize = 16.sp))
                    if (w != null) Text("${w.temp}° ${WeatherHub.describe(w.code)}", style = Soft.copy(fontSize = 14.sp))
                }
            }
            ClockStyle.DIAL -> Row(verticalAlignment = Alignment.CenterVertically) {
                GlassDial(now, Modifier.size(176.dp))
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(now.format(DateTimeFormatter.ofPattern("EEEE")), style = Soft.copy(fontSize = 22.sp, fontWeight = FontWeight.SemiBold))
                    Text(now.format(DateTimeFormatter.ofPattern("d MMMM")), style = Soft.copy(fontSize = 16.sp))
                    if (w != null) Text("${w.temp}° ${WeatherHub.describe(w.code)}", style = Soft.copy(fontSize = 14.sp))
                }
            }
            ClockStyle.CAPSULE -> Column(Modifier.fillMaxSize(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally) {
                GlassBox(
                    Modifier.padding(horizontal = 4.dp).height(150.dp).fillMaxWidth(),
                    androidx.compose.foundation.shape.RoundedCornerShape(75.dp), blur = 4.dp, refract = true, corner = 75.dp,
                ) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$hh:$mm", style = TextStyle(fontSize = 84.sp, fontWeight = FontWeight.Light, letterSpacing = (-3).sp,
                            brush = Brush.linearGradient(listOf(Color.White, Color(0xFFD7C9FF), Color(0xFF8BEFFF)))))
                        Text(now.format(DateTimeFormatter.ofPattern("EEE d MMM")).uppercase(), style = Soft.copy(fontSize = 12.sp, letterSpacing = 1.6.sp))
                    }
                }
            }
        }
    }
}

/** Analog clock: a clear glass disc with lit tick marks and soft-shadowed hands. */
@Composable
private fun GlassDial(now: LocalDateTime, modifier: Modifier) {
    Box(modifier) {
        GlassBox(Modifier.fillMaxSize(), androidx.compose.foundation.shape.CircleShape, blur = 4.dp, refract = true)
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val c = center; val r = size.minDimension / 2f
            for (i in 0 until 60) {
                val a = Math.toRadians(i * 6.0 - 90)
                val major = i % 5 == 0
                val r1 = r * (if (major) 0.80f else 0.86f); val r2 = r * 0.90f
                drawLine(Color.White.copy(alpha = if (major) 0.9f else 0.35f),
                    c + Offset((kotlin.math.cos(a) * r1).toFloat(), (kotlin.math.sin(a) * r1).toFloat()),
                    c + Offset((kotlin.math.cos(a) * r2).toFloat(), (kotlin.math.sin(a) * r2).toFloat()),
                    if (major) r * 0.025f else r * 0.012f, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            fun hand(deg: Double, len: Float, width: Float, color: Color) {
                val a = Math.toRadians(deg - 90)
                val tip = c + Offset((kotlin.math.cos(a) * len).toFloat(), (kotlin.math.sin(a) * len).toFloat())
                drawLine(Color.Black.copy(alpha = 0.25f), c + Offset(3f, 5f), tip + Offset(3f, 5f), width, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color, c, tip, width, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            val sec = now.second; val min = now.minute + sec / 60.0; val hr = (now.hour % 12) + min / 60.0
            hand(hr * 30, r * 0.48f, r * 0.07f, Color.White)
            hand(min * 6, r * 0.70f, r * 0.045f, Color.White.copy(alpha = 0.95f))
            hand(sec * 6.0, r * 0.78f, r * 0.016f, Color(0xFFFF4FB0))
            drawCircle(Color.White, r * 0.05f, c)
        }
    }
}

/**
 * Time where each digit rolls in with a spring when it changes. With [depth],
 * a second, fainter glass layer sits behind and shifts as the phone tilts,
 * so the numbers look like thick layered glass.
 */
@Composable
fun RollingGlassTime(text: String, textSize: TextUnit, weight: FontWeight, outline: Boolean = false, depth: Boolean = false) {
    Box {
        if (depth) {
            Text(
                text,
                style = TextStyle(fontSize = textSize, fontWeight = weight, letterSpacing = (-0.04f * textSize.value).sp, lineHeight = textSize,
                    brush = Brush.linearGradient(listOf(Color(0xFF8B7BFF).copy(alpha = 0.55f), Color(0xFF3BD9FF).copy(alpha = 0.45f)))),
                modifier = Modifier.graphicsLayer {
                    translationX = -DeviceTilt.x * 14.dp.toPx() + 6.dp.toPx()
                    translationY = -DeviceTilt.y * 10.dp.toPx() + 6.dp.toPx()
                }.blur(2.dp),
            )
        }
        Row {
            text.forEachIndexed { i, ch ->
                androidx.compose.animation.AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 260f)) { -it } +
                            androidx.compose.animation.fadeIn()) togetherWith
                            (androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.spring(stiffness = 260f)) { it } +
                                androidx.compose.animation.fadeOut()) using androidx.compose.animation.SizeTransform(clip = false)
                    },
                    label = "digit$i",
                ) { c -> GlassText(c.toString(), textSize, weight = weight, outline = outline) }
            }
        }
    }
}

/** Glass disc with neon progress rings for the hour and minute, time in the middle. */
@Composable
private fun GlassRings(now: LocalDateTime, time: String, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        GlassBox(Modifier.fillMaxSize(), androidx.compose.foundation.shape.CircleShape, blur = 4.dp, refract = true)
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.055f
            val minuteFrac = (now.minute + now.second / 60f) / 60f
            val hourFrac = ((now.hour % 12) + now.minute / 60f) / 12f
            fun ring(inset: Float, frac: Float, colors: List<Color>) {
                val tl = Offset(inset, inset)
                val sz = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(Color.White.copy(alpha = 0.12f), 0f, 360f, false, tl, sz, style = Stroke(stroke))
                drawArc(Brush.sweepGradient(colors), -90f, 360f * frac, false, tl, sz,
                    style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
            ring(stroke * 1.4f, minuteFrac, listOf(Color(0xFF00E5FF), Color(0xFF7B5CFF), Color(0xFFFF2BD6), Color(0xFF00E5FF)))
            ring(stroke * 3.2f, hourFrac, listOf(Color(0xFFFFB03B), Color(0xFFFF2BD6), Color(0xFFFFB03B)))
        }
        GlassText(time, 36.sp, weight = FontWeight.Bold)
    }
}

private val Condensed = androidx.compose.ui.text.font.FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL))

/**
 * Lumen's tall clock: narrow glass numerals sized to fill the space they're
 * given, the wallpaper showing through them, digits rolling on change.
 */
@Composable
private fun TallGlassClock(hh: String, mm: String, stacked: Boolean, dateLine: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        dateLine()
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val density = LocalDensity.current
            val lines = if (stacked) 2 else 1
            val chars = if (stacked) 2 else 5
            // Size from the space available, leaving room so nothing is cut off.
            val fsDp = (maxHeight.value / lines) / 1.22f
            val fs = with(density) { fsDp.dp.toSp() }
            val glyphWidth = if (stacked) 0.58f * 2 else 0.58f * 4 + 0.3f
            val squeeze = (maxWidth.value * 0.92f / (fsDp * glyphWidth)).coerceIn(0.3f, 1f)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (stacked) {
                    TallRow(hh, fs, squeeze); TallRow(mm, fs, squeeze)
                } else TallRow("$hh:$mm", fs, squeeze)
            }
        }
    }
}

@Composable
private fun TallRow(text: String, fs: TextUnit, squeeze: Float) {
    Row {
        text.forEachIndexed { i, ch ->
            androidx.compose.animation.AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    (androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 220f)) { -it / 3 } +
                        androidx.compose.animation.fadeIn()) togetherWith
                        (androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.spring(stiffness = 220f)) { it / 3 } +
                            androidx.compose.animation.fadeOut()) using androidx.compose.animation.SizeTransform(clip = false)
                },
                label = "tall$i",
            ) { c -> GlassText(c.toString(), fs, weight = FontWeight.Normal, squeeze = squeeze, family = Condensed) }
        }
    }
}
