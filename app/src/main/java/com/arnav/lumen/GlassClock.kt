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
fun GlassText(text: String, textSize: TextUnit, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.SemiBold, outline: Boolean = false) {
    val wall = LocalWall.current
    val density = LocalDensity.current
    val origin = remember { mutableStateOf(Offset.Zero) }
    val imgs = WallEngine.images
    val style = TextStyle(fontSize = textSize, fontWeight = weight, letterSpacing = (-0.04f * textSize.value).sp, lineHeight = textSize * 1.0f)
    val rimPx = with(density) { 1.6.dp.toPx() }

    Box(modifier.onGloballyPositioned { origin.value = it.positionInRoot() }) {
        // Soft shadow under the glass.
        Text(text, style = style.copy(color = Color.Black.copy(alpha = 0.30f)), modifier = Modifier.offset(y = 4.dp).blur(14.dp))
        // Glass body (an outline clock keeps the body almost clear).
        Text(
            text,
            style = style.copy(color = Color.White.copy(alpha = if (outline) 0.12f else if (imgs == null) 0.35f else 1f)),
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
                        drawRect(Color.White.copy(alpha = 0.20f), blendMode = BlendMode.SrcAtop)
                    }
                    drawRect(
                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.Transparent), endY = size.height * 0.55f),
                        blendMode = BlendMode.SrcAtop,
                    )
                },
        )
        // Faint prism fringe and a bright rim.
        Text(text, style = style.copy(color = Color(0xFFFF4F9A).copy(alpha = 0.35f), drawStyle = Stroke(rimPx)), modifier = Modifier.offset(x = 0.8.dp))
        Text(text, style = style.copy(color = Color(0xFF4FDBFF).copy(alpha = 0.35f), drawStyle = Stroke(rimPx)), modifier = Modifier.offset(x = (-0.8).dp))
        Text(
            text,
            style = style.copy(
                brush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.55f))),
                drawStyle = Stroke(if (outline) rimPx * 2.2f else rimPx),
            ),
        )
    }
}

private val Soft = TextStyle(color = Color.White.copy(alpha = 0.9f), shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), 8f))

/** Lumen's own clock designs, each built from the same glass material. */
enum class ClockStyle(val label: String) { BOLD("Bold"), STACKED("Stacked"), THIN("Thin"), OUTLINE("Outline"), DIAL("Dial"), CAPSULE("Capsule") }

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
            ClockStyle.BOLD -> Column { dateLine(); GlassText("$hh:$mm", 118.sp, weight = FontWeight.Bold) }
            ClockStyle.THIN -> Column { dateLine(); GlassText("$hh:$mm", 124.sp, weight = FontWeight.Thin) }
            ClockStyle.OUTLINE -> Column { dateLine(); GlassText("$hh:$mm", 120.sp, weight = FontWeight.Black, outline = true) }
            ClockStyle.STACKED -> Row(verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy((-26).dp)) {
                    GlassText(hh.padStart(2, '0'), 96.sp, weight = FontWeight.Black)
                    GlassText(mm, 96.sp, weight = FontWeight.Black)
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
