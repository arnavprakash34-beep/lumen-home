package com.arnav.lumen

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.service.notification.NotificationListenerService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** Needed only so the system lets the launcher read which music app is playing. */
class MediaListener : NotificationListenerService()

private fun granted(ctx: Context, perm: String) =
    ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

// ---------------------------------------------------------------------------
// Weather (Open-Meteo, no API key)
// ---------------------------------------------------------------------------
object WeatherHub {
    data class Now(val temp: Int, val hi: Int, val lo: Int, val code: Int, val day: Boolean, val place: String)

    var now by mutableStateOf<Now?>(null); private set
    var status by mutableStateOf("Tap to show local weather"); private set
    private var lastFetch = 0L

    fun hasPermission(ctx: Context) = granted(ctx, Manifest.permission.ACCESS_COARSE_LOCATION)

    suspend fun refresh(ctx: Context, force: Boolean = false) {
        if (!hasPermission(ctx)) { status = "Tap to show local weather"; return }
        if (!force && now != null && System.currentTimeMillis() - lastFetch < 30 * 60_000) return
        if (now == null) status = "Finding you…"
        val loc = location(ctx)
        if (loc == null) { if (now == null) status = "Location unavailable"; return }
        val result = withContext(Dispatchers.IO) { runCatching { fetch(ctx, loc.latitude, loc.longitude) }.getOrNull() }
        if (result != null) { now = result; lastFetch = System.currentTimeMillis(); status = "" }
        else if (now == null) status = "Weather unavailable"
    }

    @SuppressLint("MissingPermission")
    private suspend fun location(ctx: Context): Location? {
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val providers = runCatching { lm.getProviders(true) }.getOrDefault(emptyList())
        val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (last != null) return last
        if (Build.VERSION.SDK_INT < 30) return null
        val provider = when {
            Build.VERSION.SDK_INT >= 31 && LocationManager.FUSED_PROVIDER in providers -> LocationManager.FUSED_PROVIDER
            LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
            else -> providers.firstOrNull() ?: return null
        }
        return withTimeoutOrNull(12_000) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    lm.getCurrentLocation(provider, null, ctx.mainExecutor) { l -> if (cont.isActive) cont.resume(l) }
                }.onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
    }

    private fun fetch(ctx: Context, lat: Double, lon: Double): Now {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1",
            lat, lon,
        )
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val o = JSONObject(body)
        val cur = o.getJSONObject("current")
        val daily = o.getJSONObject("daily")
        @Suppress("DEPRECATION")
        val place = runCatching {
            Geocoder(ctx, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
        }.getOrNull() ?: ""
        return Now(
            temp = cur.getDouble("temperature_2m").roundToInt(),
            hi = daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(),
            lo = daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(),
            code = cur.getInt("weather_code"),
            day = cur.optInt("is_day", 1) == 1,
            place = place,
        )
    }

    fun describe(code: Int) = when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        in 51..57 -> "Drizzle"
        in 61..67 -> "Rain"
        in 71..77 -> "Snow"
        in 80..82 -> "Showers"
        85, 86 -> "Snow showers"
        in 95..99 -> "Thunderstorm"
        else -> "—"
    }
}

// ---------------------------------------------------------------------------
// Calendar
// ---------------------------------------------------------------------------
object CalendarHub {
    data class Ev(val id: Long, val title: String, val begin: Long, val allDay: Boolean, val color: Int)

    var events by mutableStateOf<List<Ev>>(emptyList()); private set
    var allowed by mutableStateOf(false); private set

    fun hasPermission(ctx: Context) = granted(ctx, Manifest.permission.READ_CALENDAR)

    suspend fun refresh(ctx: Context) {
        allowed = hasPermission(ctx)
        if (!allowed) return
        events = withContext(Dispatchers.IO) { runCatching { query(ctx) }.getOrDefault(emptyList()) }
    }

    private fun query(ctx: Context): List<Ev> {
        val begin = System.currentTimeMillis()
        val end = begin + 2L * 24 * 60 * 60 * 1000
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, begin)
            ContentUris.appendId(it, end)
        }.build()
        val proj = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
        )
        val out = mutableListOf<Ev>()
        ctx.contentResolver.query(uri, proj, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext() && out.size < 6) {
                out.add(Ev(c.getLong(0), c.getString(1) ?: "(No title)", c.getLong(2), c.getInt(3) == 1, c.getInt(4)))
            }
        }
        return out
    }
}

// ---------------------------------------------------------------------------
// Music (active media sessions; needs notification access)
// ---------------------------------------------------------------------------
object MusicHub {
    var title by mutableStateOf<String?>(null); private set
    var artist by mutableStateOf(""); private set
    var art by mutableStateOf<ImageBitmap?>(null); private set
    var playing by mutableStateOf(false); private set
    var connected by mutableStateOf(false); private set

    private var controller: MediaController? = null
    private var listening = false
    private val main = Handler(Looper.getMainLooper())

    private val cb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onSessionDestroyed() { controller = null; refresh() }
    }

    fun hasAccess(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    fun start(ctx: Context) {
        connected = hasAccess(ctx)
        if (!connected) return
        val msm = ctx.getSystemService(MediaSessionManager::class.java) ?: return
        val cn = ComponentName(ctx, MediaListener::class.java)
        runCatching {
            pick(msm.getActiveSessions(cn))
            if (!listening) {
                msm.addOnActiveSessionsChangedListener({ list -> pick(list) }, cn, main)
                listening = true
            }
        }
    }

    private fun pick(list: List<MediaController>?) {
        val next = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list?.firstOrNull()
        if (next?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(cb)
            controller = next
            next?.registerCallback(cb, main)
        }
        refresh()
    }

    private fun refresh() {
        val c = controller
        val md = c?.metadata
        title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
        artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
        val bmp: Bitmap? = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        art = bmp?.asImageBitmap()
        playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING
    }

    fun playPause() {
        val t = controller?.transportControls ?: return
        if (playing) t.pause() else t.play()
    }
    fun next() { controller?.transportControls?.skipToNext() }
    fun previous() { controller?.transportControls?.skipToPrevious() }
}

// ---------------------------------------------------------------------------
// Flashlight
// ---------------------------------------------------------------------------
object TorchHub {
    var on by mutableStateOf(false); private set
    var available by mutableStateOf(false); private set
    private var cameraId: String? = null
    private var started = false

    fun start(ctx: Context) {
        if (started) return
        val cm = ctx.getSystemService(CameraManager::class.java) ?: return
        cameraId = runCatching {
            cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        }.getOrNull()
        available = cameraId != null
        runCatching {
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(id: String, enabled: Boolean) { if (id == cameraId) on = enabled }
            }, Handler(Looper.getMainLooper()))
        }
        started = true
    }

    fun toggle(ctx: Context) {
        val id = cameraId ?: return
        val cm = ctx.getSystemService(CameraManager::class.java) ?: return
        runCatching { cm.setTorchMode(id, !on) }
    }
}
