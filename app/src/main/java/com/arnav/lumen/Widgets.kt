package com.arnav.lumen

import android.content.Context
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Glass time card for the first page, with a slow moving light sheen. */
@Composable
fun ClockCard(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val now by produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(((60 - value.second) * 1000L).coerceAtLeast(500L))
        }
    }
    val battery by produceState(initialValue = readBattery(ctx)) {
        while (true) { value = readBattery(ctx); delay(30_000) }
    }
    val sheen by rememberInfiniteTransition(label = "sheen").animateFloat(
        initialValue = -0.4f, targetValue = 1.4f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Restart),
        label = "sheenPos",
    )
    val timeFmt = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm")
    val dateFmt = DateTimeFormatter.ofPattern("EEEE, d MMMM")
    val greeting = when (now.hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Quiet hours"
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(156.dp)
            .glass(RoundedCornerShape(32.dp))
            .drawWithContent {
                drawContent()
                val x = size.width * sheen
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent),
                        start = Offset(x - 160f, 0f),
                        end = Offset(x + 160f, size.height),
                    )
                )
            }
            .padding(horizontal = 22.dp, vertical = 18.dp)
    ) {
        Row(Modifier.fillMaxWidth().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(now.format(timeFmt), color = Color.White, fontSize = 62.sp, fontWeight = FontWeight.Light, lineHeight = 64.sp)
                Text(now.format(dateFmt), color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
                Spacer(Modifier.height(2.dp))
                Text(greeting, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
            }
            BatteryRing(battery.first, battery.second)
        }
    }
}

@Composable
private fun BatteryRing(level: Int, charging: Boolean) {
    Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
        val accent = when {
            charging -> Color(0xFF7CF0B0)
            level <= 20 -> Color(0xFFFF8A80)
            else -> Color(0xFFBFE3FF)
        }
        Canvas(Modifier.size(76.dp)) {
            val stroke = 7.dp.toPx()
            drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, style = Stroke(stroke))
            drawArc(accent, -90f, 360f * level / 100f, false, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("$level%", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (charging) Text("charging", color = Color.White.copy(alpha = 0.7f), fontSize = 9.sp)
        }
    }
}

private fun readBattery(ctx: Context): Pair<Int, Boolean> {
    val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
    return level to bm.isCharging
}
