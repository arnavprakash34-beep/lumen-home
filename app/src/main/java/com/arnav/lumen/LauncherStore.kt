package com.arnav.lumen

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class GlassStyle(val label: String, val fill: Float, val edge: Float) {
    CLEAR("Clear", 0.12f, 0.50f),
    FROSTED("Frosted", 0.22f, 0.32f),
    SOFT("Soft", 0.34f, 0.14f),
}

data class HomeItem(val key: String, val big: Boolean = false)

data class Sticker(val id: Long, val emoji: String, val page: Int, val x: Float, val y: Float)

const val GRID_COLS = 4

fun capacityRows(page: Int) = if (page == 0) 4 else 6

data class Placed(val item: HomeItem, val col: Int, val row: Int, val span: Int)

/** Packs 1x1 and 2x2 items into a 4-column grid, first fit, in order. */
fun pack(items: List<HomeItem>, cols: Int = GRID_COLS): Pair<List<Placed>, Int> {
    val occ = mutableListOf<BooleanArray>()
    fun ensure(r: Int) { while (occ.size <= r) occ.add(BooleanArray(cols)) }
    fun fits(r: Int, c: Int, s: Int): Boolean {
        if (c + s > cols) return false
        for (dr in 0 until s) {
            ensure(r + dr)
            for (dc in 0 until s) if (occ[r + dr][c + dc]) return false
        }
        return true
    }
    val out = mutableListOf<Placed>()
    for (item in items) {
        val s = if (item.big) 2 else 1
        var r = 0
        var placed = false
        while (!placed) {
            for (c in 0 until cols) {
                if (fits(r, c, s)) {
                    for (dr in 0 until s) for (dc in 0 until s) occ[r + dr][c + dc] = true
                    out.add(Placed(item, c, r, s))
                    placed = true
                    break
                }
            }
            r++
        }
    }
    val rows = occ.indexOfLast { row -> row.any { it } } + 1
    return out to rows
}

class LauncherStore(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("lumen_state", Context.MODE_PRIVATE)
    private var seeded = false

    var apps by mutableStateOf<List<AppInfo>>(emptyList()); private set
    var byKey by mutableStateOf<Map<String, AppInfo>>(emptyMap()); private set
    var pages by mutableStateOf<List<List<HomeItem>>>(listOf(emptyList())); private set
    var dock by mutableStateOf<List<String>>(emptyList()); private set
    var stickers by mutableStateOf<List<Sticker>>(emptyList()); private set
    var glass by mutableStateOf(GlassStyle.FROSTED); private set
    var adaptiveTint by mutableStateOf(true); private set
    var showLabels by mutableStateOf(true); private set
    var launches by mutableStateOf<Map<String, Int>>(emptyMap()); private set

    init { restore() }

    suspend fun refreshApps() {
        val list = withContext(Dispatchers.IO) { AppLoader.load(ctx) }
        apps = list
        byKey = list.associateBy { it.key }
        if (!seeded && list.isNotEmpty()) seed(list)
    }

    private fun seed(list: List<AppInfo>) {
        val wanted = listOf("phone|dialer|call", "messag|sms", "chrome|browser|internet", "camera")
        val dockKeys = mutableListOf<String>()
        for (pat in wanted) {
            val re = Regex(pat, RegexOption.IGNORE_CASE)
            list.firstOrNull { (re.containsMatchIn(it.label) || re.containsMatchIn(it.pkg)) && it.key !in dockKeys }
                ?.let { dockKeys.add(it.key) }
        }
        for (a in list) if (dockKeys.size < 4 && a.key !in dockKeys) dockKeys.add(a.key)
        val rest = list.filter { it.key !in dockKeys }
        val p0 = rest.take(12).mapIndexed { i, a -> HomeItem(a.key, big = i == 0) }
        val p1 = rest.drop(12).take(20).mapIndexed { i, a -> HomeItem(a.key, big = i == 0) }
        pages = listOf(p0, p1).filter { it.isNotEmpty() }.ifEmpty { listOf(emptyList()) }
        dock = dockKeys
        seeded = true
        save()
    }

    // ---------- home edits ----------
    private fun updatePage(page: Int, f: (List<HomeItem>) -> List<HomeItem>) {
        if (page !in pages.indices) return
        pages = pages.mapIndexed { i, p -> if (i == page) f(p) else p }
        save()
    }

    private fun fits(page: Int, items: List<HomeItem>) = pack(items).second <= capacityRows(page)

    fun toggleBig(page: Int, key: String) {
        val p = pages.getOrNull(page) ?: return
        val next = p.map { if (it.key == key) it.copy(big = !it.big) else it }
        if (fits(page, next)) updatePage(page) { next }
    }

    fun move(page: Int, key: String, delta: Int) = updatePage(page) { p ->
        val i = p.indexOfFirst { it.key == key }
        val j = i + delta
        if (i < 0 || j !in p.indices) p else p.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
    }

    fun moveToPage(page: Int, key: String, target: Int) {
        val item = pages.getOrNull(page)?.firstOrNull { it.key == key } ?: return
        val without = pages.mapIndexed { i, p -> if (i == page) p.filter { it.key != key } else p }
        pages = without
        placeFrom(target.coerceAtLeast(0), item)
    }

    fun removeFromHome(page: Int, key: String) = updatePage(page) { p -> p.filter { it.key != key } }

    fun isOnHome(key: String) = pages.any { p -> p.any { it.key == key } }

    /** Adds to [page], spilling onto later pages (or a new page) if full. Returns the page used. */
    fun addToHome(page: Int, key: String): Int {
        if (isOnHome(key)) return pages.indexOfFirst { p -> p.any { it.key == key } }
        return placeFrom(page.coerceIn(0, pages.size - 1), HomeItem(key))
    }

    private fun placeFrom(start: Int, item: HomeItem): Int {
        var target = start
        while (target < pages.size && !fits(target, pages[target] + item)) target++
        pages = if (target >= pages.size) pages + listOf(listOf(item))
        else pages.mapIndexed { i, p -> if (i == target) p + item else p }
        save()
        return target
    }

    fun addPage(): Int { pages = pages + listOf(emptyList()); save(); return pages.size - 1 }

    fun removePage(page: Int) {
        if (pages.size <= 1 || page !in pages.indices || pages[page].isNotEmpty()) return
        pages = pages.filterIndexed { i, _ -> i != page }
        stickers = stickers.filter { it.page != page }.map { if (it.page > page) it.copy(page = it.page - 1) else it }
        save()
    }

    // ---------- dock ----------
    fun addToDock(key: String): Boolean {
        if (key in dock || dock.size >= 4) return false
        dock = dock + key; save(); return true
    }
    fun removeFromDock(key: String) { dock = dock - key; save() }

    // ---------- stickers ----------
    fun addSticker(emoji: String, page: Int) {
        val n = stickers.count { it.page == page }
        stickers = stickers + Sticker(System.currentTimeMillis(), emoji, page, 0.35f + (n % 3) * 0.1f, 0.45f + (n % 4) * 0.06f)
        save()
    }
    fun moveSticker(id: Long, x: Float, y: Float) {
        stickers = stickers.map { if (it.id == id) it.copy(x = x, y = y) else it }; save()
    }
    fun removeSticker(id: Long) { stickers = stickers.filter { it.id != id }; save() }

    // ---------- settings ----------
    fun setGlassStyle(s: GlassStyle) { glass = s; save() }
    fun setAdaptive(v: Boolean) { adaptiveTint = v; save() }
    fun setLabels(v: Boolean) { showLabels = v; save() }

    fun recordLaunch(key: String) {
        launches = launches + (key to ((launches[key] ?: 0) + 1)); save()
    }

    // ---------- persistence ----------
    private fun save() {
        val o = JSONObject()
        o.put("seeded", seeded)
        o.put("pages", JSONArray().apply {
            pages.forEach { p ->
                put(JSONArray().apply { p.forEach { h -> put(JSONObject().put("k", h.key).put("b", h.big)) } })
            }
        })
        o.put("dock", JSONArray().apply { dock.forEach { put(it) } })
        o.put("stickers", JSONArray().apply {
            stickers.forEach {
                put(JSONObject().put("id", it.id).put("e", it.emoji).put("p", it.page)
                    .put("x", it.x.toDouble()).put("y", it.y.toDouble()))
            }
        })
        o.put("glass", glass.name)
        o.put("adaptive", adaptiveTint)
        o.put("labels", showLabels)
        o.put("launches", JSONObject().apply { launches.forEach { (k, v) -> put(k, v) } })
        prefs.edit().putString("state", o.toString()).apply()
    }

    private fun restore() {
        val raw = prefs.getString("state", null) ?: return
        try {
            val o = JSONObject(raw)
            seeded = o.optBoolean("seeded", false)
            o.optJSONArray("pages")?.let { arr ->
                pages = (0 until arr.length()).map { i ->
                    val p = arr.getJSONArray(i)
                    (0 until p.length()).map { j ->
                        val h = p.getJSONObject(j); HomeItem(h.getString("k"), h.optBoolean("b"))
                    }
                }.ifEmpty { listOf(emptyList()) }
            }
            o.optJSONArray("dock")?.let { arr -> dock = (0 until arr.length()).map { arr.getString(it) } }
            o.optJSONArray("stickers")?.let { arr ->
                stickers = (0 until arr.length()).map { i ->
                    val s = arr.getJSONObject(i)
                    Sticker(s.getLong("id"), s.getString("e"), s.getInt("p"),
                        s.getDouble("x").toFloat(), s.getDouble("y").toFloat())
                }
            }
            glass = runCatching { GlassStyle.valueOf(o.optString("glass")) }.getOrDefault(GlassStyle.FROSTED)
            adaptiveTint = o.optBoolean("adaptive", true)
            showLabels = o.optBoolean("labels", true)
            o.optJSONObject("launches")?.let { l ->
                launches = l.keys().asSequence().associateWith { l.getInt(it) }
            }
        } catch (_: Exception) {
            seeded = false
        }
    }
}
