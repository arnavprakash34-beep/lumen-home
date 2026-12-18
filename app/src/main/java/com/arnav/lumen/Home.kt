package com.arnav.lumen

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

typealias Launcher = (AppInfo, Rect) -> Unit
typealias DrawerProgress = Animatable<Float, AnimationVector1D>

private val DrawerSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 380f)

@Composable
fun LauncherRoot(store: LauncherStore, homePresses: SharedFlow<Unit>) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val drawer = remember { Animatable(0f) }
    var searchFirst by remember { mutableStateOf(false) }
    var editOpen by remember { mutableStateOf(false) }
    var folder by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var folderFrom by remember { mutableStateOf(Offset.Unspecified) }
    var dragging by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf(IntSize.Zero) }
    val pager = rememberPagerState(pageCount = { store.pages.size })
    val night = store.adaptiveTint && rememberIsNight()
    val clock = remember { WallpaperClock() }
    val touch = remember { TouchLight() }
    LaunchedEffect(touch) {
        val glow = Animatable(0f)
        snapshotFlow { touch.down }.collect { down ->
            glow.animateTo(if (down) 1f else 0f, tween(if (down) 120 else 600)) { touch.strength = value }
        }
    }

    LaunchedEffect(store.wall, screen) {
        WallEngine.refreshSystem()
        WallEngine.prepare(ctx, store.wall, screen.width, screen.height)
    }
    LaunchedEffect(store.resumeTick) {
        // The phone's wallpaper may have changed while we were away.
        if (store.wall == WallStyle.SYSTEM) { WallEngine.refreshSystem(); WallEngine.prepare(ctx, store.wall, screen.width, screen.height) }
    }

    fun openDrawer(search: Boolean) { searchFirst = search; scope.launch { drawer.animateTo(1f, DrawerSpring) } }
    fun closeDrawer() { searchFirst = false; scope.launch { drawer.animateTo(0f, DrawerSpring) } }
    fun settleDrawer(velocity: Float) {
        val target = when {
            velocity < -900f -> 1f
            velocity > 900f -> 0f
            drawer.value > 0.4f -> 1f
            else -> 0f
        }
        val h = screen.height.coerceAtLeast(1)
        scope.launch { drawer.animateTo(target, DrawerSpring, initialVelocity = -velocity / h) }
    }

    val launch: Launcher = { app, from ->
        store.recordLaunch(app.key)
        AppActions.launch(ctx, view, app, from)
        scope.launch { delay(350); drawer.snapTo(0f); folder = null; searchFirst = false }
    }

    LaunchedEffect(Unit) {
        homePresses.collect {
            if (drawer.value > 0f || editOpen || folder != null) { closeDrawer(); editOpen = false; folder = null }
            else pager.animateScrollToPage(0)
        }
    }
    BackHandler(enabled = true) { if (drawer.value > 0f) closeDrawer(); editOpen = false; folder = null }

    val wallSpec = WallSpec(store.wall, night, clock, screen)
    CompositionLocalProvider(
        LocalGlass provides GlassSpec(store.glass, night),
        LocalWall provides wallSpec,
        LocalTouch provides touch,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { screen = it }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val c = ev.changes.firstOrNull() ?: continue
                            touch.pos = c.position
                            touch.down = c.pressed
                        }
                    }
                }
        ) {
            val imgs = WallEngine.images
            if (store.wall != WallStyle.SYSTEM && imgs != null) {
                Canvas(Modifier.fillMaxSize()) { drawImage(imgs.sharp) }
            }
            // The phone's own wallpaper (picture or video) shows through when "Phone wallpaper" is chosen.
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (night) 0.28f else 0.08f)))

            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = drawer.value
                        val s = 1f - 0.07f * p
                        scaleX = s; scaleY = s
                        alpha = 1f - 0.8f * p
                    }
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .pointerInput(dragging) {
                        if (dragging) return@pointerInput
                        var prog = 0f
                        var pull = 0f
                        var lastDy = 0f
                        detectVerticalDragGestures(
                            onDragStart = { prog = drawer.value; pull = 0f; lastDy = 0f },
                            onDragEnd = {
                                android.util.Log.d("Lumen", "home drag end prog=$prog pull=$pull lastDy=$lastDy")
                                when {
                                    prog > 0f -> scope.launch {
                                        // Open if moving up at the end or past a quarter; otherwise close.
                                        val open = lastDy < -2f || (lastDy <= 2f && prog > 0.25f)
                                        drawer.animateTo(if (open) 1f else 0f, DrawerSpring)
                                    }
                                    pull > 140f -> openDrawer(true)
                                }
                            },
                            onDragCancel = { scope.launch { drawer.animateTo(if (prog > 0.5f) 1f else 0f, DrawerSpring) } },
                        ) { change, dy ->
                            lastDy = dy
                            if (dy < 0f || prog > 0f) {
                                prog = (prog - dy / size.height * 1.4f).coerceIn(0f, 1f)
                                val p = prog
                                scope.launch { drawer.snapTo(p) }
                            } else pull += dy
                            change.consume()
                        }
                    }
            ) {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    beyondViewportPageCount = 1,
                    userScrollEnabled = !dragging,
                ) { page ->
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            val off = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            val a = abs(off).coerceIn(0f, 1f)
                            val s = 1f - 0.10f * a
                            scaleX = s; scaleY = s
                            alpha = 1f - 0.55f * a
                        }
                    ) {
                        HomePage(
                            store = store,
                            page = page,
                            onLaunch = launch,
                            onCustomize = { editOpen = true },
                            onOpenFolder = { key, at -> folderFrom = at; folder = page to key },
                            onDragging = { dragging = it },
                        )
                    }
                }
                PageDots(pager)
                Dock(store, launch)
            }

            val drawerVisible by remember { derivedStateOf { drawer.value > 0.002f } }
            if (drawerVisible) {
                AppDrawer(
                    store = store,
                    progress = drawer,
                    focusSearch = searchFirst,
                    currentPage = pager.currentPage,
                    onLaunch = launch,
                    onClose = { closeDrawer() },
                    onSettle = { v -> settleDrawer(v) },
                )
            }

            folder?.let { (page, key) ->
                FolderOverlay(store, page, key, from = folderFrom, screen = screen, onLaunch = launch, onClose = { folder = null })
            }

            AnimatedVisibility(
                visible = editOpen,
                enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 400f)) { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut(),
            ) {
                CustomizePanel(
                    store = store,
                    page = pager.currentPage,
                    onClose = { editOpen = false },
                    onGoToPage = { p -> scope.launch { pager.animateScrollToPage(p) } },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Home page with drag-to-rearrange and folders
// ---------------------------------------------------------------------------

@Composable
private fun HomePage(
    store: LauncherStore,
    page: Int,
    onLaunch: Launcher,
    onCustomize: () -> Unit,
    onOpenFolder: (String, Offset) -> Unit,
    onDragging: (Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val items = store.pages.getOrNull(page).orEmpty().filter { store.isValid(it) }
    val placed = remember(items) { pack(items).first }
    val placedNow by rememberUpdatedState(placed)
    val itemsNow by rememberUpdatedState(items)

    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    var folderTarget by remember { mutableStateOf<String?>(null) }
    var dropCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var menuKey by remember { mutableStateOf<String?>(null) }
    var gridOrigin by remember { mutableStateOf(Offset.Zero) }

    val settle = remember { Animatable(1f) }
    LaunchedEffect(store.resumeTick) {
        settle.snapTo(0.95f)
        settle.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f))
    }
    val wobbleAnim = remember { Animatable(0f) }
    LaunchedEffect(dragKey != null) {
        if (dragKey != null) while (true) { wobbleAnim.animateTo(1.6f, tween(140)); wobbleAnim.animateTo(-1.6f, tween(140)) }
        else wobbleAnim.snapTo(0f)
    }

    Box(
        Modifier.fillMaxSize().pointerInput(page) {
            detectTapGestures(onLongPress = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onCustomize()
            })
        }
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .onGloballyPositioned { gridOrigin = it.positionInRoot() }
                .graphicsLayer { scaleX = settle.value; scaleY = settle.value }
        ) {
            val cellW = maxWidth / GRID_COLS
            val cellH = maxHeight / ROWS
            val cwPx = constraints.maxWidth / GRID_COLS.toFloat()
            val chPx = constraints.maxHeight / ROWS.toFloat()

            fun onMove() {
                val k = dragKey ?: return
                val dragged = itemsNow.firstOrNull { it.key == k } ?: return
                // Folder: finger held over the middle of another app.
                val col = (dragPos.x / cwPx).toInt().coerceIn(0, GRID_COLS - 1)
                val row = (dragPos.y / chPx).toInt().coerceIn(0, ROWS - 1)
                val hover = placedNow.firstOrNull {
                    it.item.key != k && col in it.col until it.col + it.item.w && row in it.row until it.row + it.item.h
                }
                if (hover != null && dragged.kind == Kind.APP && hover.item.w == 1 &&
                    (hover.item.kind == Kind.APP || hover.item.kind == Kind.FOLDER)
                ) {
                    val center = Offset((hover.col + 0.5f) * cwPx, (hover.row + 0.42f) * chPx)
                    if ((dragPos - center).getDistance() < min(cwPx, chPx) * 0.24f) {
                        if (folderTarget != hover.item.key) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        folderTarget = hover.item.key
                        return
                    }
                }
                folderTarget = null
                // Landing cell follows the item's top-left corner, snapped to the grid.
                val tl = dragPos - grab
                val tc = (tl.x / cwPx).roundToInt().coerceIn(0, GRID_COLS - dragged.w.coerceAtMost(GRID_COLS))
                val tr = (tl.y / chPx).roundToInt().coerceIn(0, (ROWS - dragged.h).coerceAtLeast(0))
                if (dropCell != tc to tr) { dropCell = tc to tr; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            }

            fun onDrop() {
                val k = dragKey ?: return
                val ft = folderTarget
                if (ft != null) store.mergeIntoFolder(page, k, ft)
                else dropCell?.let { (c, r) -> store.placeAt(page, k, c, r) }
                dragKey = null; folderTarget = null; dropCell = null
                onDragging(false)
            }

            // Rest over another item briefly and the page reflows to make room (like before), but calmly.
            LaunchedEffect(dropCell, folderTarget) {
                val k = dragKey ?: return@LaunchedEffect
                val cell = dropCell ?: return@LaunchedEffect
                if (folderTarget != null) return@LaunchedEffect
                kotlinx.coroutines.delay(280)
                val me = itemsNow.firstOrNull { it.key == k } ?: return@LaunchedEffect
                val (c, r) = cell
                val hit = placedNow.firstOrNull { o ->
                    o.item.key != k && o.col < c + me.w && c < o.col + o.item.w && o.row < r + me.h && r < o.row + o.item.h
                }
                if (hit != null && !(hit.item.w == me.w && hit.item.h == me.h && me.w > 1)) store.reflowTo(page, k, hit.item.key)
            }

            // Where the item will land.
            val landing = dropCell
            val draggedItem = dragKey?.let { k -> items.firstOrNull { it.key == k } }
            if (landing != null && draggedItem != null && folderTarget == null) {
                Box(
                    Modifier
                        .offset(cellW * landing.first, cellH * landing.second)
                        .size(cellW * draggedItem.w, cellH * draggedItem.h)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                )
            }

            placed.forEach { p ->
                key(p.item.key) {
                    val item = p.item
                    val x by animateDpAsState(cellW * p.col, spring(dampingRatio = 0.72f, stiffness = 420f), label = "x")
                    val y by animateDpAsState(cellH * p.row, spring(dampingRatio = 0.72f, stiffness = 420f), label = "y")
                    val rootPos = remember { mutableStateOf(Offset.Zero) }
                    var pressed by remember { mutableStateOf(false) }
                    var bounds by remember { mutableStateOf(Rect.Zero) }
                    val isDragged = dragKey == item.key
                    val press by animateFloatAsState(
                        if (pressed) 0.9f else if (folderTarget == item.key) 1.12f else 1f,
                        spring(dampingRatio = 0.45f, stiffness = 420f), label = "press",
                    )
                    Box(
                        Modifier
                            .offset(x, y)
                            .size(cellW * item.w, cellH * item.h)
                            .onGloballyPositioned { rootPos.value = it.positionInRoot(); bounds = it.boundsInWindow() }
                            .graphicsLayer {
                                alpha = if (isDragged) 0f else 1f
                                scaleX = press; scaleY = press
                                rotationZ = if (dragKey != null && !isDragged && item.kind != Kind.WIDGET) wobbleAnim.value * (if (p.col % 2 == 0) 1f else -1f) else 0f
                            }
                            .itemGestures(
                                key = item.key,
                                onPress = { pressed = it },
                                onTap = {
                                    when (item.kind) {
                                        Kind.APP -> store.byKey[item.key]?.let { onLaunch(it, bounds) }
                                        Kind.FOLDER -> onOpenFolder(item.key, bounds.center)
                                        Kind.WIDGET -> Unit
                                    }
                                },
                                onLift = { local ->
                                    menuKey = null
                                    dragKey = item.key
                                    grab = local
                                    dragPos = rootPos.value + local - gridOrigin
                                    dropCell = p.col to p.row
                                    onDragging(true)
                                },
                                onDrag = { local ->
                                    dragPos = rootPos.value + local - gridOrigin
                                    onMove()
                                },
                                onRelease = { moved ->
                                    if (moved) onDrop()
                                    else {
                                        dragKey = null; folderTarget = null; dropCell = null; onDragging(false)
                                        menuKey = item.key
                                    }
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        ItemContent(store, item, cellW, cellH)
                        LumenMenu(expanded = menuKey == item.key, onDismiss = { menuKey = null }, title = itemTitle(store, item)) { dismiss ->
                            when (item.kind) {
                                Kind.APP -> {
                                    val app = store.byKey[item.key]
                                    MenuRow(if (item.w > 1) "Make small" else "Make large") { store.toggleBig(page, item.key); dismiss() }
                                    if (item.key !in store.dock) MenuRow("Pin to dock") { store.addToDock(item.key); dismiss() }
                                    MenuRow("Move to next page") { store.moveToPage(page, item.key, page + 1); dismiss() }
                                    MenuRow("Remove from home") { store.remove(page, item.key); dismiss() }
                                    if (app != null) {
                                        MenuRow("App info") { AppActions.appInfo(ctx, app.pkg); dismiss() }
                                        MenuRow("Uninstall") { AppActions.uninstall(ctx, app.pkg); dismiss() }
                                    }
                                }
                                Kind.FOLDER -> {
                                    MenuRow("Open") { onOpenFolder(item.key, bounds.center); dismiss() }
                                    MenuRow("Move to next page") { store.moveToPage(page, item.key, page + 1); dismiss() }
                                    MenuRow("Remove folder") { store.remove(page, item.key); dismiss() }
                                }
                                Kind.WIDGET -> {
                                    MenuRow("Move to next page") { store.moveToPage(page, item.key, page + 1); dismiss() }
                                    MenuRow("Remove widget") { store.remove(page, item.key); dismiss() }
                                }
                            }
                        }
                    }
                }
            }

            // The lifted item follows the finger.
            dragKey?.let { k ->
                val item = items.firstOrNull { it.key == k }
                if (item != null) {
                    Box(
                        Modifier
                            .offset { IntOffset((dragPos.x - grab.x).roundToInt(), (dragPos.y - grab.y).roundToInt()) }
                            .size(cellW * item.w, cellH * item.h)
                            .graphicsLayer { scaleX = 1.1f; scaleY = 1.1f; alpha = 0.95f },
                        contentAlignment = Alignment.Center,
                    ) { ItemContent(store, item, cellW, cellH) }
                }
            }

            if (placed.isEmpty()) {
                Text(
                    "Empty page. Long-press an app in the drawer to add it here.",
                    style = LabelStyle.copy(fontSize = 13.sp),
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
            }
        }
        StickerLayer(store, page)
    }
}

private fun itemTitle(store: LauncherStore, item: HomeItem) = when (item.kind) {
    Kind.APP -> store.byKey[item.key]?.label ?: ""
    Kind.FOLDER -> item.title.ifBlank { "Folder" }
    Kind.WIDGET -> Widgets.label(item.key)
}

@Composable
private fun ItemContent(store: LauncherStore, item: HomeItem, cellW: Dp, cellH: Dp) {
    val unit = min(cellW.value, cellH.value * 0.8f)
    val small = (unit * 0.64f).coerceAtMost(64f).dp
    when (item.kind) {
        Kind.WIDGET -> WidgetView(item.key, clock = store.clockStyle)
        Kind.APP -> {
            val app = store.byKey[item.key]
            if (app != null) {
                val size = if (item.w > 1) (unit * 2f * 0.70f).dp else small
                AppGlyph(app.label, store.showLabels, size) {
                    Image(app.icon, app.label, Modifier.fillMaxSize())
                }
            }
        }
        Kind.FOLDER -> {
            AppGlyph(item.title.ifBlank { "Folder" }, store.showLabels, small, glass = true) {
                val kids = item.children.mapNotNull { store.byKey[it] }.take(4)
                Column(Modifier.fillMaxSize().padding(small * 0.14f), verticalArrangement = Arrangement.SpaceBetween) {
                    for (r in 0 until 2) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (c in 0 until 2) {
                            val a = kids.getOrNull(r * 2 + c)
                            Box(Modifier.size(small * 0.33f).clip(RoundedCornerShape(30)).background(Color.White.copy(alpha = 0.08f))) {
                                if (a != null) Image(a.icon, null, Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppGlyph(label: String, showLabel: Boolean, size: Dp, glass: Boolean = false, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (glass) {
            GlassBox(Modifier.size(size), IconShape, blur = 6.dp, refract = true) { content() }
        } else {
            Box(Modifier.size(size).shadow(if (size > 80.dp) 14.dp else 8.dp, IconShape).clip(IconShape)) { content() }
        }
        if (showLabel) {
            Text(
                label,
                style = LabelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 5.dp).widthIn(max = size + 22.dp),
            )
        }
    }
}

/**
 * Tap, or long-press to lift. After lifting, moving drags the item; letting go
 * without moving opens its menu instead.
 */
@Composable
fun Modifier.itemGestures(
    key: Any,
    onPress: (Boolean) -> Unit,
    onTap: () -> Unit,
    onLift: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onRelease: (moved: Boolean) -> Unit,
): Modifier {
    val press by rememberUpdatedState(onPress)
    val tap by rememberUpdatedState(onTap)
    val lift by rememberUpdatedState(onLift)
    val move by rememberUpdatedState(onDrag)
    val release by rememberUpdatedState(onRelease)
    val haptic = LocalHapticFeedback.current
    return pointerInput(key) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            press(true)
            var result = 0 // 0 cancelled, 1 tap, 2 long press
            try {
                withTimeout(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (c.changedToUp()) {
                            if (!c.isConsumed) { result = 1; c.consume() }
                            break
                        }
                        if (c.isConsumed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                    }
                }
            } catch (_: PointerEventTimeoutCancellationException) {
                result = 2
            }
            press(false)
            when (result) {
                1 -> tap()
                2 -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    lift(down.position)
                    var moved = false
                    var travel = 0f
                    drag(down.id) { c ->
                        travel += c.positionChange().getDistance()
                        if (travel > viewConfiguration.touchSlop) moved = true
                        move(c.position)
                        c.consume()
                    }
                    release(moved)
                }
            }
        }
    }
}

@Composable
fun LumenMenu(expanded: Boolean, onDismiss: () -> Unit, title: String, content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = Color(0xF0262A33),
    ) {
        Text(title, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        this.content(onDismiss)
    }
}

@Composable
fun MenuRow(text: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text, color = Color.White, fontSize = 15.sp) }, onClick = onClick)
}

/** A plain app icon with press bounce, tap and a long-press menu (dock, drawer, folders). */
@Composable
fun AppIcon(
    app: AppInfo,
    showLabel: Boolean,
    onClick: (Rect) -> Unit,
    size: Dp = 58.dp,
    menu: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val scale by animateFloatAsState(
        if (pressed || menuOpen) 0.86f else 1f, spring(dampingRatio = 0.45f, stiffness = 420f), label = "press",
    )
    Box(
        Modifier
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .itemGestures(
                key = app.key,
                onPress = { pressed = it },
                onTap = { onClick(bounds) },
                onLift = { },
                onDrag = { },
                onRelease = { menuOpen = true },
            )
    ) {
        AppGlyph(app.label, showLabel, size) { Image(app.icon, app.label, Modifier.fillMaxSize()) }
        LumenMenu(menuOpen, { menuOpen = false }, app.label) { dismiss -> menu(dismiss) }
    }
}

@Composable
private fun PageDots(pager: PagerState) {
    if (pager.pageCount <= 1) { Box(Modifier.height(14.dp)); return }
    val density = LocalDensity.current
    val step = 14.dp
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.width(step * pager.pageCount).height(14.dp)) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                repeat(pager.pageCount) {
                    Box(Modifier.width(step), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.45f)))
                    }
                }
            }
            // The lens glides continuously with the swipe and stretches while moving.
            GlassBox(
                Modifier
                    .offset {
                        val pos = pager.currentPage + pager.currentPageOffsetFraction
                        IntOffset((with(density) { step.toPx() } * pos - with(density) { 4.dp.toPx() }).roundToInt(), 0)
                    }
                    .graphicsLayer {
                        val f = abs(pager.currentPageOffsetFraction)
                        scaleX = 1f + f * 0.9f
                        scaleY = 1f - f * 0.25f
                    }
                    .width(step + 8.dp)
                    .height(14.dp),
                CircleShape,
                blur = 0.dp,
                refract = true,
                corner = 7.dp,
            )
        }
    }
}

@Composable
private fun Dock(store: LauncherStore, onLaunch: Launcher) {
    val ctx = LocalContext.current
    val apps = store.dock.mapNotNull { store.byKey[it] }
    GlassBox(
        Modifier.padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth().height(94.dp),
        RoundedCornerShape(34.dp),
        blur = 8.dp,
        refract = true,
        corner = 34.dp,
    ) {
        if (apps.isEmpty()) {
            Text("Long-press an app in the drawer to pin it here", style = LabelStyle, modifier = Modifier.align(Alignment.Center))
        } else {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                apps.forEach { app ->
                    key(app.key) {
                        AppIcon(app, showLabel = false, onClick = { r -> onLaunch(app, r) }) { dismiss ->
                            MenuRow("Remove from dock") { store.removeFromDock(app.key); dismiss() }
                            MenuRow("App info") { AppActions.appInfo(ctx, app.pkg); dismiss() }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Stickers
// ---------------------------------------------------------------------------

@Composable
private fun StickerLayer(store: LauncherStore, page: Int) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        store.stickers.filter { it.page == page }.forEach { s -> key(s.id) { StickerView(s, w, h, store) } }
    }
}

@Composable
private fun StickerView(s: Sticker, w: Float, h: Float, store: LauncherStore) {
    var pos by remember(s.id) { mutableStateOf(Offset(s.x * w, s.y * h)) }
    var popped by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val sway by rememberInfiniteTransition(label = "sway").animateFloat(
        -5f, 5f, infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "swayAngle",
    )
    val pop by animateFloatAsState(
        if (popped) 1.35f else 1f, spring(dampingRatio = 0.3f, stiffness = 500f),
        finishedListener = { popped = false }, label = "pop",
    )
    Text(
        s.emoji,
        fontSize = 46.sp,
        modifier = Modifier
            .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }
            .graphicsLayer { rotationZ = sway; scaleX = pop; scaleY = pop }
            .pointerInput(s.id) {
                detectDragGestures(onDragEnd = {
                    store.moveSticker(s.id, (pos.x / w).coerceIn(0f, 0.88f), (pos.y / h).coerceIn(0f, 0.9f))
                }) { change, drag -> change.consume(); pos += drag }
            }
            .pointerInput(s.id) {
                detectTapGestures(
                    onTap = { popped = true },
                    onLongPress = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.removeSticker(s.id) },
                )
            },
    )
}
