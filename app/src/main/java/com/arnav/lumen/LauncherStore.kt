package com.arnav.lumen

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class Kind { APP, WIDGET, FOLDER }

data class HomeItem(
    val key: String,
    val kind: Kind = Kind.APP,
    val w: Int = 1,
    val h: Int = 1,
    val children: List<String> = emptyList(),
    val title: String = "",
    val col: Int = -1,
    val row: Int = -1,
)

data class Sticker(val id: Long, val emoji: String, val page: Int, val x: Float, val y: Float)

object Widgets {
    const val CLOCK = "w:clock"
    const val WEATHER = "w:weather"
    const val CALENDAR = "w:calendar"
    const val MUSIC = "w:music"
    const val TOGGLES = "w:toggles"
    val all = listOf(CLOCK, WEATHER, CALENDAR, MUSIC, TOGGLES)
    fun size(k: String): Pair<Int, Int> = when (k) {
        CLOCK -> 4 to 2
        WEATHER -> 2 to 2
        CALENDAR -> 2 to 2
        MUSIC -> 4 to 2
        TOGGLES -> 4 to 1
        else -> 2 to 2
    }
    fun label(k: String) = when (k) {
        CLOCK -> "Clock"
        WEATHER -> "Weather"
        CALENDAR -> "Calendar"
        MUSIC -> "Music"
        TOGGLES -> "Quick toggles"
        else -> "Widget"
    }
    fun item(k: String): HomeItem { val (w, h) = size(k); return HomeItem(k, Kind.WIDGET, w, h) }
}

const val GRID_COLS = 4
const val ROWS = 6

data class Placed(val item: HomeItem, val col: Int, val row: Int)

/** Items with a saved cell keep it; the rest fill the first free space, in order. */
fun pack(items: List<HomeItem>, cols: Int = GRID_COLS): Pair<List<Placed>, Int> {
    val occ = mutableListOf<BooleanArray>()
    fun ensure(r: Int) { while (occ.size <= r) occ.add(BooleanArray(cols)) }
    fun fits(r: Int, c: Int, w: Int, h: Int): Boolean {
        if (c < 0 || r < 0 || c + w > cols) return false
        for (dr in 0 until h) {
            ensure(r + dr)
            for (dc in 0 until w) if (occ[r + dr][c + dc]) return false
        }
        return true
    }
    fun mark(r: Int, c: Int, w: Int, h: Int) { for (dr in 0 until h) for (dc in 0 until w) occ[r + dr][c + dc] = true }
    val out = mutableListOf<Placed>()
    val pending = mutableListOf<HomeItem>()
    for (item in items) {
        val w = item.w.coerceIn(1, cols); val h = item.h.coerceAtLeast(1)
        if (item.col >= 0 && item.row >= 0 && item.row + h <= ROWS && fits(item.row, item.col, w, h)) {
            mark(item.row, item.col, w, h); out.add(Placed(item, item.col, item.row))
        } else pending.add(item)
    }
    for (item in pending) {
        val w = item.w.coerceIn(1, cols); val h = item.h.coerceAtLeast(1)
        var r = 0
        var done = false
        while (!done) {
            for (c in 0 until cols) if (fits(r, c, w, h)) { mark(r, c, w, h); out.add(Placed(item, c, r)); done = true; break }
            r++
        }
    }
    val rows = occ.indexOfLast { row -> row.any { it } } + 1
    return out to rows
}

fun fitsPage(items: List<HomeItem>) = pack(items).second <= ROWS

class LauncherStore(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("lumen_state", Context.MODE_PRIVATE)
    private var seeded = false

    var apps by mutableStateOf<List<AppInfo>>(emptyList()); private set
    var byKey by mutableStateOf<Map<String, AppInfo>>(emptyMap()); private set
    var pages by mutableStateOf<List<List<HomeItem>>>(listOf(emptyList())); private set
    var dock by mutableStateOf<List<String>>(emptyList()); private set
    var stickers by mutableStateOf<List<Sticker>>(emptyList()); private set
    var glass by mutableStateOf(GlassStyle.FROSTED); private set
    var wall by mutableStateOf(WallStyle.SYSTEM); private set
    var motion by mutableStateOf(false); private set
    var adaptiveTint by mutableStateOf(true); private set
    var showLabels by mutableStateOf(true); private set
    var clockStyle by mutableStateOf(ClockStyle.TALL); private set
    var launches by mutableStateOf<Map<String, Int>>(emptyMap()); private set
    var resumeTick by mutableIntStateOf(0)

    private var pendingTallClock = false

    init { restore() }

    suspend fun refreshApps() {
        val list = withContext(Dispatchers.IO) { AppLoader.load(ctx) }
        apps = list
        byKey = list.associateBy { it.key }
        if (!seeded && list.isNotEmpty()) seed(list)
        if (pendingTallClock) { pendingTallClock = false; clockStyle = ClockStyle.TALL; resizeWidget(Widgets.CLOCK, 4, ROWS) }
    }

    fun isValid(item: HomeItem) = when (item.kind) {
        Kind.APP -> byKey.containsKey(item.key)
        Kind.WIDGET -> true
        Kind.FOLDER -> item.children.any { byKey.containsKey(it) }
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
        val rest = list.filter { it.key !in dockKeys }.map { HomeItem(it.key) }
        val p0 = listOf(Widgets.item(Widgets.CLOCK).copy(h = ROWS))
        val p1 = listOf(Widgets.item(Widgets.WEATHER), Widgets.item(Widgets.CALENDAR), Widgets.item(Widgets.MUSIC)) + rest.take(8)
        val r2 = rest.drop(8).take(21)
        val p2 = r2.mapIndexed { i, h -> if (i == 0) h.copy(w = 2, h = 2) else h }
        pages = listOf(p0, p1, p2).filter { it.isNotEmpty() }
        dock = dockKeys
        seeded = true
        save()
    }

    // ---------- page edits ----------
    private fun setPage(page: Int, items: List<HomeItem>) {
        pages = pages.mapIndexed { i, p -> if (i == page) items else p }
        save()
    }

    fun toggleBig(page: Int, key: String) {
        val p = pages.getOrNull(page) ?: return
        val next = p.map { if (it.key == key && it.kind == Kind.APP) (if (it.w > 1) it.copy(w = 1, h = 1) else it.copy(w = 2, h = 2)) else it }
        if (fitsPage(next)) setPage(page, next)
    }

    /** Moves [key] to [index] within the page, if the result still fits. */
    fun moveTo(page: Int, key: String, index: Int): Boolean {
        val p = pages.getOrNull(page) ?: return false
        val from = p.indexOfFirst { it.key == key }
        if (from < 0) return false
        val list = p.toMutableList()
        val item = list.removeAt(from)
        list.add(index.coerceIn(0, list.size), item)
        if (!fitsPage(list)) return false
        setPage(page, list)
        return true
    }

    fun moveToPage(page: Int, key: String, target: Int) {
        val item = pages.getOrNull(page)?.firstOrNull { it.key == key } ?: return
        pages = pages.mapIndexed { i, p -> if (i == page) p.filter { it.key != key } else p }
        placeFrom(target.coerceAtLeast(0), item.copy(col = -1, row = -1))
    }

    fun remove(page: Int, key: String) {
        val p = pages.getOrNull(page) ?: return
        setPage(page, p.filter { it.key != key })
    }

    fun isOnHome(key: String) = pages.any { p -> p.any { it.key == key || key in it.children } }

    fun widgetPlaced(key: String) = pages.any { p -> p.any { it.key == key } }

    fun addToHome(page: Int, key: String): Int {
        if (isOnHome(key)) return pages.indexOfFirst { p -> p.any { it.key == key || key in it.children } }
        return placeFrom(page.coerceIn(0, pages.size - 1), HomeItem(key))
    }

    fun addWidget(page: Int, key: String): Int {
        if (widgetPlaced(key)) return pages.indexOfFirst { p -> p.any { it.key == key } }
        return placeFrom(page.coerceIn(0, pages.size - 1), Widgets.item(key))
    }

    private fun placeFrom(start: Int, item: HomeItem): Int {
        var target = start
        while (target < pages.size && !fitsPage(pages[target] + item)) target++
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

    /** Pins every item on the page to the cell it currently shows in. */
    private fun frozen(page: Int): List<HomeItem> {
        val p = pages.getOrNull(page) ?: return emptyList()
        val placed = pack(p.filter { isValid(it) }).first.associateBy { it.item.key }
        return p.map { it -> placed[it.key]?.let { pl -> it.copy(col = pl.col, row = pl.row) } ?: it }
    }

    /** Drops [key] at a cell: empty space places it, a same-size item swaps with it. */
    fun placeAt(page: Int, key: String, col: Int, row: Int): Boolean {
        val items = frozen(page)
        val me = items.firstOrNull { it.key == key } ?: return false
        if (col < 0 || row < 0 || col + me.w > GRID_COLS || row + me.h > ROWS) return false
        fun overlaps(o: HomeItem) = o.key != key && o.col < col + me.w && col < o.col + o.w && o.row < row + me.h && row < o.row + o.h
        val hits = items.filter { overlaps(it) }
        val next = when {
            hits.isEmpty() -> items.map { if (it.key == key) it.copy(col = col, row = row) else it }
            hits.size == 1 && hits[0].w == me.w && hits[0].h == me.h ->
                items.map { when (it.key) { key -> it.copy(col = col, row = row); hits[0].key -> it.copy(col = me.col, row = me.row); else -> it } }
            else -> return false
        }
        setPage(page, next)
        return true
    }

    /** Moves [key] into [targetKey]'s place; everything after it shifts along to make room. */
    fun reflowTo(page: Int, key: String, targetKey: String) {
        val ordered = pack(frozen(page)).first.sortedWith(compareBy({ it.row }, { it.col })).map { it.item }
        val me = ordered.firstOrNull { it.key == key } ?: return
        val rest = ordered.filter { it.key != key }.toMutableList()
        val idx = rest.indexOfFirst { it.key == targetKey }.takeIf { it >= 0 } ?: return
        rest.add(idx, me)
        val next = rest.map { it.copy(col = -1, row = -1) }
        if (fitsPage(next)) setPage(page, next)
    }

    /** Resizes a widget; anything that no longer fits moves to the next page. */
    fun resizeWidget(key: String, w: Int, h: Int) {
        val page = pages.indexOfFirst { p -> p.any { it.key == key } }
        if (page < 0) return
        var list = pages[page].map { if (it.key == key) it.copy(w = w, h = h, col = 0, row = 0) else it.copy(col = -1, row = -1) }
        val spill = mutableListOf<HomeItem>()
        while (!fitsPage(list)) {
            val victim = list.lastOrNull { it.key != key } ?: break
            list = list - victim; spill.add(0, victim)
        }
        setPage(page, list)
        spill.forEach { placeFrom(page + 1, it) }
    }

    // ---------- folders ----------
    fun mergeIntoFolder(page: Int, draggedKey: String, targetKey: String) {
        val p = pages.getOrNull(page) ?: return
        val dragged = p.firstOrNull { it.key == draggedKey && it.kind == Kind.APP } ?: return
        val target = p.firstOrNull { it.key == targetKey } ?: return
        val replacement = when (target.kind) {
            Kind.APP -> HomeItem("f:" + System.currentTimeMillis(), Kind.FOLDER, 1, 1, listOf(target.key, dragged.key), "Folder", target.col, target.row)
            Kind.FOLDER -> target.copy(children = target.children + dragged.key)
            Kind.WIDGET -> return
        }
        setPage(page, p.mapNotNull { when (it.key) { draggedKey -> null; targetKey -> replacement; else -> it } })
    }

    fun removeFromFolder(page: Int, folderKey: String, child: String) {
        val p = pages.getOrNull(page) ?: return
        val folder = p.firstOrNull { it.key == folderKey } ?: return
        val left = folder.children - child
        val next = p.map {
            if (it.key != folderKey) it
            else if (left.size == 1) HomeItem(left.first(), col = it.col, row = it.row) else it.copy(children = left)
        }
        pages = pages.mapIndexed { i, pg -> if (i == page) next else pg }
        placeFrom(page, HomeItem(child))
    }

    fun renameFolder(page: Int, folderKey: String, title: String) {
        val p = pages.getOrNull(page) ?: return
        setPage(page, p.map { if (it.key == folderKey) it.copy(title = title) else it })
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
    fun setWallStyle(s: WallStyle) { wall = s; save() }
    fun updateMotion(v: Boolean) { motion = v; save() }
    fun setAdaptive(v: Boolean) { adaptiveTint = v; save() }
    fun setLabels(v: Boolean) { showLabels = v; save() }
    fun chooseClock(s: ClockStyle) {
        clockStyle = s
        resizeWidget(Widgets.CLOCK, 4, if (s.tall) ROWS else 2)
        save()
    }

    fun recordLaunch(key: String) {
        launches = launches + (key to ((launches[key] ?: 0) + 1)); save()
    }

    // ---------- persistence ----------
    private fun itemJson(h: HomeItem) = JSONObject()
        .put("k", h.key).put("t", h.kind.name).put("w", h.w).put("h", h.h)
        .put("c", JSONArray().apply { h.children.forEach { put(it) } }).put("n", h.title).put("x", h.col).put("y", h.row)

    private fun save() {
        val o = JSONObject()
        o.put("seeded", seeded)
        o.put("v", 6)
        o.put("pages", JSONArray().apply { pages.forEach { p -> put(JSONArray().apply { p.forEach { put(itemJson(it)) } }) } })
        o.put("dock", JSONArray().apply { dock.forEach { put(it) } })
        o.put("stickers", JSONArray().apply {
            stickers.forEach {
                put(JSONObject().put("id", it.id).put("e", it.emoji).put("p", it.page)
                    .put("x", it.x.toDouble()).put("y", it.y.toDouble()))
            }
        })
        o.put("glass", glass.name)
        o.put("wall", wall.name)
        o.put("motion", motion)
        o.put("adaptive", adaptiveTint)
        o.put("labels", showLabels)
        o.put("clock", clockStyle.name)
        o.put("launches", JSONObject().apply { launches.forEach { (k, v) -> put(k, v) } })
        prefs.edit().putString("state_v2", o.toString()).apply()
    }

    private fun restore() {
        val raw = prefs.getString("state_v2", null) ?: return
        try {
            val o = JSONObject(raw)
            seeded = o.optBoolean("seeded", false)
            o.optJSONArray("pages")?.let { arr ->
                pages = (0 until arr.length()).map { i ->
                    val p = arr.getJSONArray(i)
                    (0 until p.length()).map { j ->
                        val h = p.getJSONObject(j)
                        val c = h.optJSONArray("c")
                        HomeItem(
                            key = h.getString("k"),
                            kind = runCatching { Kind.valueOf(h.optString("t")) }.getOrDefault(Kind.APP),
                            w = h.optInt("w", 1),
                            h = h.optInt("h", 1),
                            children = if (c == null) emptyList() else (0 until c.length()).map { c.getString(it) },
                            title = h.optString("n", ""),
                            col = h.optInt("x", -1),
                            row = h.optInt("y", -1),
                        )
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
            wall = runCatching { WallStyle.valueOf(o.optString("wall")) }.getOrDefault(WallStyle.SYSTEM)
            motion = o.optBoolean("motion", false)
            if (o.optInt("v", 2) < 4) { wall = WallStyle.SYSTEM; motion = false }
            if (o.optInt("v", 2) < 6) pendingTallClock = true
            adaptiveTint = o.optBoolean("adaptive", true)
            showLabels = o.optBoolean("labels", true)
            clockStyle = runCatching { ClockStyle.valueOf(o.optString("clock")) }.getOrDefault(ClockStyle.TALL)
            o.optJSONObject("launches")?.let { l -> launches = l.keys().asSequence().associateWith { l.getInt(it) } }
        } catch (_: Exception) {
            seeded = false
        }
    }
}
