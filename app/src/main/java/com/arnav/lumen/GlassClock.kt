package com.arnav.lumen

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
fun GlassText(text: String, textSize: TextUnit, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.SemiBold) {
    val wall = LocalWall.current
    val density = LocalDensity.current
    val origin = remember { mutableStateOf(Offset.Zero) }
    val imgs = WallEngine.images
    val style = TextStyle(fontSize = textSize, fontWeight = weight, letterSpacing = (-0.04f * textSize.value).sp, lineHeight = textSize * 1.0f)
    val rimPx = with(density) { 1.6.dp.toPx() }

    Box(modifier.onGloballyPositioned { origin.value = it.positionInRoot() }) {
        // Soft shadow under the glass.
        Text(text, style = style.copy(color = Color.Black.copy(alpha = 0.30f)), modifier = Modifier.offset(y = 4.dp).blur(14.dp))
        // Glass body.
        Text(
            text,
            style = style.copy(color = Color.White.copy(alpha = if (imgs == null) 0.35f else 1f)),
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
                drawStyle = Stroke(rimPx),
            ),
        )
    }
}

private val Soft = TextStyle(color = Color.White.copy(alpha = 0.9f), shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), 8f))

/** The home screen's headline clock: date line, then big glass digits. */
@Composable
fun GlassClockWidget(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val now by produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(((60 - value.second) * 1000L).coerceAtLeast(500L))
        }
    }
    val fmt = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm")
    val w = WeatherHub.now
    Column(modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 4.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")).uppercase(), style = Soft.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp))
            if (w != null) {
                Spacer(Modifier.width(10.dp))
                WeatherGlyph(w.code, w.day, Modifier.padding(end = 4.dp).size(18.dp))
                Text("${w.temp}°", style = Soft.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
            }
        }
        GlassText(now.format(fmt), 118.sp, weight = FontWeight.Bold)
    }
}

