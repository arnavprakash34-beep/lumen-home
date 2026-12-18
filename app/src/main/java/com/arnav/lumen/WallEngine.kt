package com.arnav.lumen

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Renders the wallpaper ONCE per change, plus two pre-blurred copies.
 * Glass then just draws a slice of a ready-made frosted image, which is
 * far cheaper than blurring live every frame.
 */
object WallEngine {
    class Images(
        val key: String,
        val sharp: ImageBitmap,
        val soft: Bitmap,      // half size, light blur (glass lenses, glass text)
        val frost: Bitmap,     // quarter size, heavy blur (cards, drawer)
    ) {
        val sharpAndroid: Bitmap = sharp.asAndroidBitmap()
        val softImage = soft.asImageBitmap()
        val frostImage = frost.asImageBitmap()
    }

    var images by mutableStateOf<Images?>(null); private set
    /** Main colour of the phone's wallpaper (works for pictures and videos, no permission needed). */
    var systemTint by mutableStateOf<androidx.compose.ui.graphics.Color?>(null); private set
    /** True when the phone's wallpaper is a live/video wallpaper (shown through, glass is tinted). */
    var systemIsLive by mutableStateOf(false); private set

    /** Plain-language reason shown in Customize so it's clear whether real glass is on. */
    fun glassStatus(style: WallStyle): String = when {
        Build.VERSION.SDK_INT < 33 -> "Real glass needs Android 13 or newer; using frosted glass."
        images != null -> "Real glass is ON: panels bend and split the wallpaper at their edges."
        style == WallStyle.SYSTEM && systemIsLive -> "Real glass is OFF: video wallpapers can't be read by other apps. Pick Photo for real glass."
        style == WallStyle.SYSTEM -> "Real glass is OFF: tap Allow access below so glass can bend your wallpaper."
        else -> "Preparing wallpaper…"
    }

    fun colorAt(p: Offset): androidx.compose.ui.graphics.Color? {
        val f = images?.frost ?: return null
        val x = (p.x / 4f).toInt().coerceIn(0, f.width - 1)
        val y = (p.y / 4f).toInt().coerceIn(0, f.height - 1)
        return androidx.compose.ui.graphics.Color(f.getPixel(x, y))
    }

    /** Reads the phone's current wallpaper. Live/video wallpapers can't be read, only shown through. */
    @android.annotation.SuppressLint("MissingPermission")
    private fun systemBitmap(ctx: Context): Bitmap? {
        val wm = android.app.WallpaperManager.getInstance(ctx)
        systemIsLive = wm.wallpaperInfo != null
        if (Build.VERSION.SDK_INT >= 27) {
            wm.getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)?.primaryColor?.let {
                systemTint = androidx.compose.ui.graphics.Color(it.toArgb())
            }
        }
        if (systemIsLive) return null
        val d = runCatching { wm.drawable }.getOrNull() ?: return null
        return runCatching {
            val b = Bitmap.createBitmap(d.intrinsicWidth.coerceAtLeast(1), d.intrinsicHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            d.setBounds(0, 0, b.width, b.height)
            d.draw(c)
            b
        }.getOrNull()
    }

    fun photoFile(ctx: Context) = File(ctx.filesDir, "wallpaper.jpg")

    private var systemStamp = 0L
    fun refreshSystem() { systemStamp = System.currentTimeMillis() }

    private fun keyFor(ctx: Context, style: WallStyle, w: Int, h: Int) =
        "$style-$w-$h-" + when (style) {
            WallStyle.PHOTO -> photoFile(ctx).lastModified()
            WallStyle.SYSTEM -> systemStamp
            else -> 0L
        }

    suspend fun prepare(ctx: Context, style: WallStyle, w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val key = keyFor(ctx, style, w, h)
        if (images?.key == key) return
        val built = withContext(Dispatchers.Default) { build(ctx, style, w, h, key) }
        images = built ?: if (style == WallStyle.SYSTEM) null else images
    }

    /** Used by the live wallpaper, which runs without the launcher's UI. */
    fun buildBlocking(ctx: Context, w: Int, h: Int): Images? {
        val style = savedStyle(ctx).let { if (it == WallStyle.SYSTEM) WallStyle.NEON else it }
        return build(ctx, style, w, h, keyFor(ctx, style, w, h))
    }

    fun savedStyle(ctx: Context): WallStyle = runCatching {
        val raw = ctx.getSharedPreferences("lumen_state", Context.MODE_PRIVATE).getString("state_v2", null)
        WallStyle.valueOf(JSONObject(raw ?: "{}").optString("wall", "NEON"))
    }.getOrDefault(WallStyle.NEON)

    private fun build(ctx: Context, style: WallStyle, w: Int, h: Int, key: String): Images? {
        val sharp: Bitmap = if (style == WallStyle.PHOTO) {
            loadPhoto(ctx, w, h) ?: return null
        } else if (style == WallStyle.SYSTEM) {
            coverCrop(systemBitmap(ctx) ?: return null, w, h)
        } else {
            val img = ImageBitmap(w, h)
            val canvas = androidx.compose.ui.graphics.Canvas(img)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
                drawWallpaper(WallSpec(style, false, WallpaperClock(), IntSize(w, h)), Offset.Zero)
            }
            img.asAndroidBitmap()
        }
        val soft = blurred(sharp, 2, 3)
        val frost = blurred(sharp, 4, 12)
        return Images(key, sharp.asImageBitmap(), soft, frost)
    }

    private fun loadPhoto(ctx: Context, w: Int, h: Int): Bitmap? {
        val f = photoFile(ctx)
        if (!f.exists()) return null
        val src = BitmapFactory.decodeFile(f.absolutePath) ?: return null
        return coverCrop(src, w, h)
    }

    /** Copies a picked photo into the app, cropped to the screen shape. */
    suspend fun importPhoto(ctx: Context, uri: Uri, w: Int, h: Int): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bmp: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, info, _ ->
                    dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val s = max(w.toFloat() / info.size.width, h.toFloat() / info.size.height).coerceAtMost(1f)
                    dec.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
                }
            } else {
                ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) } ?: return@runCatching false
            }
            val out = coverCrop(bmp, w, h)
            FileOutputStream(photoFile(ctx)).use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            true
        }.getOrDefault(false)
    }

    private fun coverCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        val s = max(w.toFloat() / src.width, h.toFloat() / src.height)
        val sw = (w / s).toInt().coerceIn(1, src.width)
        val sh = (h / s).toInt().coerceIn(1, src.height)
        val x = ((src.width - sw) / 2).coerceAtLeast(0)
        val y = ((src.height - sh) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(src, x, y, sw, sh)
        return Bitmap.createScaledBitmap(cropped, w, h, true).copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun blurred(src: Bitmap, factor: Int, radius: Int): Bitmap {
        val w = (src.width / factor).coerceAtLeast(1)
        val h = (src.height / factor).coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(px.size)
        repeat(2) {
            pass(px, tmp, w, h, radius)
            pass(tmp, px, h, w, radius)
        }
        small.setPixels(px, 0, w, 0, 0, w, h)
        return small
    }

    /** One box-blur pass along rows; writes the result transposed. */
    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (y in 0 until h) {
            val row = y * w
            var ta = 0; var tr = 0; var tg = 0; var tb = 0
            for (i in -r..r) {
                val p = src[row + i.coerceIn(0, w - 1)]
                ta += p ushr 24; tr += (p shr 16) and 255; tg += (p shr 8) and 255; tb += p and 255
            }
            for (x in 0 until w) {
                dst[x * h + y] = ((ta / div) shl 24) or ((tr / div) shl 16) or ((tg / div) shl 8) or (tb / div)
                val pin = src[row + (x + r + 1).coerceAtMost(w - 1)]
                val pout = src[row + (x - r).coerceAtLeast(0)]
                ta += (pin ushr 24) - (pout ushr 24)
                tr += ((pin shr 16) and 255) - ((pout shr 16) and 255)
                tg += ((pin shr 8) and 255) - ((pout shr 8) and 255)
                tb += (pin and 255) - (pout and 255)
            }
        }
    }
}
