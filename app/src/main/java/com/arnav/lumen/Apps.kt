package com.arnav.lumen

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

data class AppInfo(
    val key: String,
    val label: String,
    val pkg: String,
    val component: ComponentName,
    val icon: ImageBitmap,
)

object AppLoader {
    fun load(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val size = (ctx.resources.displayMetrics.density * 72).toInt().coerceIn(96, 256)
        @Suppress("DEPRECATION")
        val activities = pm.queryIntentActivities(intent, 0)
        return activities
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { ri ->
                val cn = ComponentName(ri.activityInfo.packageName, ri.activityInfo.name)
                AppInfo(
                    key = cn.flattenToShortString(),
                    label = ri.loadLabel(pm).toString(),
                    pkg = cn.packageName,
                    component = cn,
                    icon = IconFactory.render(ri.loadIcon(pm), size).asImageBitmap(),
                )
            }
            .distinctBy { it.key }
            .sortedBy { it.label.lowercase() }
    }
}

/**
 * Renders every icon onto a full square so the launcher can apply its own
 * rounded "pebble" mask. Adaptive icons get their full layers; legacy icons
 * sit on a soft light plate.
 */
object IconFactory {
    fun render(d: Drawable, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (d is AdaptiveIconDrawable) {
            val inset = size / 4 // layers are 108dp, visible area is 72dp
            d.background?.apply { setBounds(-inset, -inset, size + inset, size + inset); draw(c) }
            d.foreground?.apply { setBounds(-inset, -inset, size + inset, size + inset); draw(c) }
        } else {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF3F5F9.toInt() }
            c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
            val pad = (size * 0.16f).toInt()
            d.setBounds(pad, pad, size - pad, size - pad)
            d.draw(c)
        }
        return bmp
    }
}

object AppActions {
    fun launch(ctx: Context, view: View, app: AppInfo, from: Rect) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val opts = if (from.width > 0f) {
            ActivityOptions.makeScaleUpAnimation(
                view, from.left.toInt(), from.top.toInt(), from.width.toInt(), from.height.toInt()
            ).toBundle()
        } else null
        try {
            ctx.startActivity(intent, opts)
        } catch (e: Exception) {
            Toast.makeText(ctx, "Can't open ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    fun appInfo(ctx: Context, pkg: String) {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
    }

    fun uninstall(ctx: Context, pkg: String) {
        val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
    }

    fun pickWallpaper(ctx: Context) {
        val i = Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Choose wallpaper")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
    }
}
