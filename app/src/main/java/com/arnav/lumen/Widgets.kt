package com.arnav.lumen

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val CardShape = RoundedCornerShape(30.dp)
private val Dim = Color.White.copy(alpha = 0.68f)
private val NeonText = Brush.linearGradient(listOf(Color.White, Color(0xFFD7C9FF), Color(0xFF8BEFFF)))

@Composable
fun WidgetView(key: String, modifier: Modifier = Modifier, clock: ClockStyle = ClockStyle.BOLD) {
    when (key) {
        Widgets.CLOCK -> GlassClockWidget(modifier, clock)
        Widgets.WEATHER -> WeatherWidget(modifier)
        Widgets.CALENDAR -> CalendarWidget(modifier)
        Widgets.MUSIC -> MusicWidget(modifier)
        Widgets.TOGGLES -> TogglesWidget(modifier)
    }
}

/** Padding inside a grid cell so neighbouring cards have breathing room. */
private val Gap = 6.dp

// ---------------------------------------------------------------------------
@Composable
private fun ClockWidget(modifier: Modifier) {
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
        -0.4f, 1.4f, infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Restart), label = "sheenPos",
    )
    val timeFmt = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm")
    val greeting = when (now.hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Quiet hours"
    }
    GlassBox(modifier.fillMaxSize().padding(Gap), CardShape, tilt = true) {
        Box(
            Modifier.fillMaxSize().drawWithContent {
                drawContent()
                val x = size.width * sheen
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent),
                        start = Offset(x - 160f, 0f), end = Offset(x + 160f, size.height),
                    )
                )
            }.padding(horizontal = 22.dp, vertical = 16.dp)
        ) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(now.format(timeFmt), style = TextStyle(brush = NeonText, fontSize = 78.sp, fontWeight = FontWeight.Thin, lineHeight = 78.sp, letterSpacing = (-2).sp))
                    Text(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), color = Color.White.copy(alpha = 0.88f), fontSize = 15.sp)
                    Text(greeting, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                }
                BatteryRing(battery.first, battery.second)
            }
        }
    }
}

@Composable
private fun BatteryRing(level: Int, charging: Boolean) {
    Box(Modifier.size(78.dp), contentAlignment = Alignment.Center) {
        val accent = when {
            charging -> Color(0xFF7CF0B0)
            level <= 20 -> Color(0xFFFF8A80)
            else -> Color(0xFFE6F3FF)
        }
        Canvas(Modifier.size(78.dp)) {
            val stroke = 7.dp.toPx()
            drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, style = Stroke(stroke))
            if (charging || level <= 20) drawArc(accent, -90f, 360f * level / 100f, false, style = Stroke(stroke, cap = StrokeCap.Round))
            else drawArc(Brush.sweepGradient(listOf(Color(0xFF00E5FF), Color(0xFF7B5CFF), Color(0xFFFF2BD6), Color(0xFF00E5FF))), -90f, 360f * level / 100f, false, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$level%", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (charging) Text("charging", color = Dim, fontSize = 9.sp)
        }
    }
}

private fun readBattery(ctx: Context): Pair<Int, Boolean> {
    val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100) to bm.isCharging
}

// ---------------------------------------------------------------------------
@Composable
private fun WeatherWidget(modifier: Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) scope.launch { WeatherHub.refresh(ctx, force = true) }
    }
    val w = WeatherHub.now
    GlassBox(
        modifier.fillMaxSize().padding(Gap).clickable {
            if (!WeatherHub.hasPermission(ctx)) ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            else scope.launch { WeatherHub.refresh(ctx, force = true) }
        },
        CardShape,
        tilt = true,
    ) {
        if (w == null) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {
                WeatherGlyph(0, true, Modifier.size(42.dp))
                Spacer(Modifier.height(8.dp))
                Text("Weather", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(WeatherHub.status, color = Dim, fontSize = 12.sp)
            }
        } else {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Text(w.place.ifBlank { "Here" }, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${w.temp}°", style = TextStyle(brush = NeonText, fontSize = 50.sp, fontWeight = FontWeight.Thin))
                    Spacer(Modifier.weight(1f))
                    WeatherGlyph(w.code, w.day, Modifier.size(40.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(WeatherHub.describe(w.code), color = Color.White, fontSize = 13.sp)
                Text("H ${w.hi}°  L ${w.lo}°", color = Dim, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun WeatherGlyph(code: Int, day: Boolean, modifier: Modifier) {
    val sunny = code <= 2
    val cloudy = code >= 2
    val wet = code in 51..67 || code in 80..82 || code >= 95
    val snow = code in 71..77 || code == 85 || code == 86
    Canvas(modifier) {
        val s = size.minDimension
        if (sunny) {
            val c = Offset(s * 0.38f, s * 0.36f)
            if (day) {
                drawCircle(Color(0xFFFFD35C), s * 0.17f, c)
                for (i in 0 until 8) {
                    val a = i * Math.PI / 4
                    val p1 = c + Offset((cos(a) * s * 0.24f).toFloat(), (sin(a) * s * 0.24f).toFloat())
                    val p2 = c + Offset((cos(a) * s * 0.31f).toFloat(), (sin(a) * s * 0.31f).toFloat())
                    drawLine(Color(0xFFFFD35C), p1, p2, s * 0.045f, StrokeCap.Round)
                }
            } else {
                drawCircle(Color(0xFFE8ECFF), s * 0.18f, c)
                drawCircle(Color(0xFF2A2F55), s * 0.15f, c + Offset(s * 0.08f, -s * 0.05f))
            }
        }
        if (cloudy) {
            val y = s * 0.58f
            val col = Color.White.copy(alpha = 0.95f)
            drawCircle(col, s * 0.16f, Offset(s * 0.42f, y - s * 0.06f))
            drawCircle(col, s * 0.20f, Offset(s * 0.62f, y - s * 0.10f))
            drawRoundRect(col, Offset(s * 0.24f, y - s * 0.06f), Size(s * 0.6f, s * 0.2f), androidx.compose.ui.geometry.CornerRadius(s * 0.1f))
        }
        if (wet) for (i in 0 until 3) {
            val x = s * (0.36f + i * 0.16f)
            drawLine(Color(0xFF8FD3FF), Offset(x, s * 0.82f), Offset(x - s * 0.05f, s * 0.95f), s * 0.05f, StrokeCap.Round)
        }
        if (snow) for (i in 0 until 3) drawCircle(Color.White, s * 0.035f, Offset(s * (0.36f + i * 0.16f), s * 0.88f))
    }
}

// ---------------------------------------------------------------------------
@Composable
private fun CalendarWidget(modifier: Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) scope.launch { CalendarHub.refresh(ctx) }
    }
    val today = LocalDate.now()
    GlassBox(
        modifier.fillMaxSize().padding(Gap).clickable {
            if (!CalendarHub.hasPermission(ctx)) ask.launch(Manifest.permission.READ_CALENDAR)
            else open(ctx, Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()))
        },
        CardShape,
        tilt = true,
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Text(today.format(DateTimeFormatter.ofPattern("EEE").withLocale(java.util.Locale.getDefault())).uppercase(),
                color = Color(0xFFFF8A7A), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("${today.dayOfMonth}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Light, lineHeight = 32.sp)
            Spacer(Modifier.height(4.dp))
            when {
                !CalendarHub.allowed -> Text("Tap to show your events", color = Dim, fontSize = 12.sp)
                CalendarHub.events.isEmpty() -> Text("Nothing in the next 2 days", color = Dim, fontSize = 12.sp)
                else -> CalendarHub.events.take(2).forEach { e ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            .clickable { open(ctx, Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(3.dp).height(28.dp).clip(CircleShape).background(Color(e.color or 0xFF000000.toInt())))
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(e.title, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(eventTime(ctx, e), color = Dim, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun eventTime(ctx: Context, e: CalendarHub.Ev): String {
    val zone = if (e.allDay) ZoneId.of("UTC") else ZoneId.systemDefault()
    val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.begin), zone)
    val day = when (t.toLocalDate()) {
        LocalDate.now() -> "Today"
        LocalDate.now().plusDays(1) -> "Tomorrow"
        else -> t.format(DateTimeFormatter.ofPattern("EEE"))
    }
    if (e.allDay) return "$day · All day"
    val f = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm a")
    return "$day · ${t.format(f)}"
}

// ---------------------------------------------------------------------------
@Composable
private fun MusicWidget(modifier: Modifier) {
    val ctx = LocalContext.current
    GlassBox(
        modifier.fillMaxSize().padding(Gap).clickable(enabled = !MusicHub.connected) {
            open(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        },
        CardShape,
        tilt = true,
    ) {
        Row(Modifier.fillMaxSize().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF7A6CFF), Color(0xFFFF6FA3)))),
                contentAlignment = Alignment.Center,
            ) {
                val a = MusicHub.art
                if (a != null) Image(a, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Canvas(Modifier.size(30.dp)) { drawNote() }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                when {
                    !MusicHub.connected -> {
                        Text("Music", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("Tap to allow Lumen Home to see what's playing", color = Dim, fontSize = 12.sp)
                    }
                    MusicHub.title == null -> {
                        Text("Nothing playing", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("Start music in any app", color = Dim, fontSize = 12.sp)
                    }
                    else -> {
                        Text(MusicHub.title ?: "", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(MusicHub.artist, color = Dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (MusicHub.connected) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        RoundButton(34.dp, { MusicHub.previous() }) { drawSkip(false) }
                        RoundButton(44.dp, { MusicHub.playPause() }, filled = true) { if (MusicHub.playing) drawPause() else drawPlay() }
                        RoundButton(34.dp, { MusicHub.next() }) { drawSkip(true) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundButton(size: Dp, onClick: () -> Unit, filled: Boolean = false, glyph: DrawScope.() -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (filled) Color.White else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.42f)) {
            glyphColor = if (filled) Color(0xFF15161C) else Color.White
            glyph()
        }
    }
}

private var glyphColor = Color.White

private fun DrawScope.drawPlay() {
    val p = Path().apply { moveTo(size.width * 0.18f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * 0.18f, size.height); close() }
    drawPath(p, glyphColor)
}
private fun DrawScope.drawPause() {
    val w = size.width * 0.3f
    drawRoundRect(glyphColor, Offset(size.width * 0.08f, 0f), Size(w, size.height), androidx.compose.ui.geometry.CornerRadius(w / 3))
    drawRoundRect(glyphColor, Offset(size.width * 0.62f, 0f), Size(w, size.height), androidx.compose.ui.geometry.CornerRadius(w / 3))
}
private fun DrawScope.drawSkip(forward: Boolean) {
    val w = size.width; val h = size.height
    val p = Path().apply {
        if (forward) { moveTo(0f, 0f); lineTo(w * 0.75f, h / 2); lineTo(0f, h); close() }
        else { moveTo(w, 0f); lineTo(w * 0.25f, h / 2); lineTo(w, h); close() }
    }
    drawPath(p, glyphColor)
    val bx = if (forward) w * 0.78f else 0f
    drawRect(glyphColor, Offset(bx, 0f), Size(w * 0.18f, h))
}
private fun DrawScope.drawNote() {
    val s = size.minDimension
    drawCircle(Color.White, s * 0.18f, Offset(s * 0.3f, s * 0.78f))
    drawLine(Color.White, Offset(s * 0.46f, s * 0.78f), Offset(s * 0.46f, s * 0.12f), s * 0.08f)
    drawLine(Color.White, Offset(s * 0.46f, s * 0.12f), Offset(s * 0.82f, s * 0.24f), s * 0.08f, StrokeCap.Round)
}

// ---------------------------------------------------------------------------
@Composable
private fun TogglesWidget(modifier: Modifier) {
    val ctx = LocalContext.current
    GlassBox(modifier.fillMaxSize().padding(Gap), CardShape, tilt = true) {
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Toggle("Torch", TorchHub.on, { TorchHub.toggle(ctx) }) { c -> drawTorch(c) }
            Toggle("Wi‑Fi", false, {
                open(ctx, Intent(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS))
            }) { c -> drawWifi(c) }
            Toggle("Bluetooth", false, { open(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) { c -> drawBt(c) }
            Toggle("Camera", false, { open(ctx, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }) { c -> drawCamera(c) }
        }
    }
}

@Composable
private fun Toggle(label: String, active: Boolean, onClick: () -> Unit, glyph: DrawScope.(Color) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(22.dp))
            .background(if (active) Color.White else Color.White.copy(alpha = 0.13f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = if (active) Color(0xFF15161C) else Color.White
        Canvas(Modifier.size(20.dp)) { glyph(c) }
    }
}

private fun DrawScope.drawTorch(c: Color) {
    val w = size.width; val h = size.height
    val p = Path().apply { moveTo(w * 0.2f, 0f); lineTo(w * 0.8f, 0f); lineTo(w * 0.66f, h * 0.38f); lineTo(w * 0.34f, h * 0.38f); close() }
    drawPath(p, c)
    drawRoundRect(c, Offset(w * 0.34f, h * 0.4f), Size(w * 0.32f, h * 0.6f), androidx.compose.ui.geometry.CornerRadius(w * 0.08f))
}
private fun DrawScope.drawWifi(c: Color) {
    val s = size.minDimension
    for (i in 1..3) {
        val r = s * 0.17f * i
        drawArc(c, 225f, 90f, false, Offset(s / 2 - r, s * 0.85f - r), Size(r * 2, r * 2), style = Stroke(s * 0.1f, cap = StrokeCap.Round))
    }
    drawCircle(c, s * 0.07f, Offset(s / 2, s * 0.85f))
}
private fun DrawScope.drawBt(c: Color) {
    val w = size.width; val h = size.height
    val p = Path().apply {
        moveTo(w * 0.25f, h * 0.28f); lineTo(w * 0.75f, h * 0.7f); lineTo(w * 0.5f, h * 0.92f); lineTo(w * 0.5f, h * 0.08f)
        lineTo(w * 0.75f, h * 0.3f); lineTo(w * 0.25f, h * 0.72f)
    }
    drawPath(p, c, style = Stroke(w * 0.1f, cap = StrokeCap.Round))
}
private fun DrawScope.drawCamera(c: Color) {
    val w = size.width; val h = size.height
    drawRoundRect(c, Offset(0f, h * 0.22f), Size(w, h * 0.68f), androidx.compose.ui.geometry.CornerRadius(w * 0.16f), style = Stroke(w * 0.09f))
    drawCircle(c, min(w, h) * 0.17f, Offset(w / 2, h * 0.56f), style = Stroke(w * 0.09f))
    drawRect(c, Offset(w * 0.3f, h * 0.1f), Size(w * 0.4f, h * 0.14f))
}

fun open(ctx: Context, intent: Intent) {
    runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
