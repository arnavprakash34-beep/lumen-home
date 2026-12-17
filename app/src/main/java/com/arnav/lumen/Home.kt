@file:OptIn(ExperimentalFoundationApi::class)

package com.arnav.lumen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

typealias Launcher = (AppInfo, Rect) -> Unit

@Composable
fun LauncherRoot(store: LauncherStore, homePresses: SharedFlow<Unit>) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var drawerOpen by remember { mutableStateOf(false) }
    var searchFirst by remember { mutableStateOf(false) }
    var editOpen by remember { mutableStateOf(false) }
    val pager = rememberPagerState(pageCount = { store.pages.size })
    val night = store.adaptiveTint && rememberIsNight()

    val launch: Launcher = { app, from ->
        store.recordLaunch(app.key)
        AppActions.launch(ctx, view, app, from)
        drawerOpen = false
        searchFirst = false
    }

    LaunchedEffect(Unit) {
        homePresses.collect {
            if (drawerOpen || editOpen) { drawerOpen = false; editOpen = false; searchFirst = false }
            else pager.animateScrollToPage(0)
        }
    }
    // A launcher never closes itself on Back; overlays register their own handlers.
    BackHandler(enabled = true) { }

    CompositionLocalProvider(LocalGlass provides GlassSpec(store.glass, night)) {
        Box(Modifier.fillMaxSize()) {
            val scrim by animateColorAsState(
                if (night) Color.Black.copy(alpha = 0.32f) else Color.Black.copy(alpha = 0.06f), label = "scrim"
            )
            Box(Modifier.fillMaxSize().background(scrim))

            val dimmed = drawerOpen || editOpen
            val scale by animateFloatAsState(
                if (dimmed) 0.92f else 1f,
                spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow), label = "homeScale"
            )
            val alpha by animateFloatAsState(if (drawerOpen) 0f else 1f, tween(220), label = "homeAlpha")

            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha }
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .pointerInput(Unit) {
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = {
                                if (total < -120f) { searchFirst = false; drawerOpen = true }
                                else if (total > 120f) { searchFirst = true; drawerOpen = true }
                            },
                        ) { _, dy -> total += dy }
                    }
            ) {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    beyondViewportPageCount = 1,
                ) { page ->
                    HomePage(store, page, onLaunch = launch, onCustomize = { editOpen = true })
                }
                PageDots(pager)
                Dock(store, launch)
            }

            AnimatedVisibility(
                visible = drawerOpen,
                enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { it / 3 } + fadeIn(),
                exit = slideOutVertically { it / 3 } + fadeOut(),
            ) {
                AppDrawer(
                    store = store,
                    focusSearch = searchFirst,
                    currentPage = pager.currentPage,
                    onLaunch = launch,
                    onClose = { drawerOpen = false; searchFirst = false },
                )
            }

            AnimatedVisibility(
                visible = editOpen,
                enter = slideInVertically { it / 2 } + fadeIn(),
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

@Composable
private fun HomePage(store: LauncherStore, page: Int, onLaunch: Launcher, onCustomize: () -> Unit) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val items = store.pages.getOrNull(page).orEmpty().filter { store.byKey.containsKey(it.key) }
    val (placed, _) = remember(items) { pack(items) }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(page) {
                detectTapGestures(onLongPress = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCustomize()
                })
            }
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            if (page == 0) ClockCard(Modifier.padding(top = 14.dp, bottom = 10.dp))
            else Box(Modifier.height(18.dp))
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val cellW = maxWidth / GRID_COLS
                val cellH = 104.dp
                placed.forEach { p ->
                    key(p.item.key) {
                        val x by animateDpAsState(cellW * p.col, spring(dampingRatio = 0.7f), label = "x")
                        val y by animateDpAsState(cellH * p.row, spring(dampingRatio = 0.7f), label = "y")
                        val app = store.byKey[p.item.key]
                        if (app != null) Box(
                            Modifier.offset(x, y).size(cellW * p.span, cellH * p.span),
                            contentAlignment = Alignment.Center,
                        ) {
                            AppIcon(
                                app = app,
                                big = p.item.big,
                                showLabel = store.showLabels,
                                onClick = { r -> onLaunch(app, r) },
                            ) { dismiss ->
                                MenuRow(if (p.item.big) "Make small" else "Make large") { store.toggleBig(page, app.key); dismiss() }
                                MenuRow("Move earlier") { store.move(page, app.key, -1); dismiss() }
                                MenuRow("Move later") { store.move(page, app.key, 1); dismiss() }
                                if (page > 0) MenuRow("Move to previous page") { store.moveToPage(page, app.key, page - 1); dismiss() }
                                MenuRow("Move to next page") { store.moveToPage(page, app.key, page + 1); dismiss() }
                                if (app.key !in store.dock) MenuRow("Pin to dock") { store.addToDock(app.key); dismiss() }
                                MenuRow("Remove from home") { store.removeFromHome(page, app.key); dismiss() }
                                MenuRow("App info") { AppActions.appInfo(ctx, app.pkg); dismiss() }
                                MenuRow("Uninstall") { AppActions.uninstall(ctx, app.pkg); dismiss() }
                            }
                        }
                    }
                }
                if (placed.isEmpty() && page > 0) {
                    Text(
                        "Empty page. Long-press an app in the drawer to add it here.",
                        style = LabelStyle.copy(fontSize = 13.sp),
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    )
                }
            }
        }
        StickerLayer(store, page)
    }
}

@Composable
fun AppIcon(
    app: AppInfo,
    big: Boolean,
    showLabel: Boolean,
    onClick: (Rect) -> Unit,
    menu: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        if (pressed || menuOpen) 0.86f else 1f,
        spring(dampingRatio = 0.45f, stiffness = 420f), label = "press"
    )
    val size = if (big) 128.dp else 58.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box {
            Image(
                bitmap = app.icon,
                contentDescription = app.label,
                modifier = Modifier
                    .size(size)
                    .onGloballyPositioned { bounds = it.boundsInWindow() }
                    .shadow(if (big) 14.dp else 8.dp, IconShape)
                    .clip(IconShape)
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = { onClick(bounds) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuOpen = true
                        },
                    ),
            )
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                shape = RoundedCornerShape(22.dp),
                containerColor = Color(0xF0262A33),
            ) {
                Text(
                    app.label,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                this.menu { menuOpen = false }
            }
        }
        if (showLabel) {
            Text(
                app.label,
                style = LabelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp).widthIn(max = size + 18.dp),
            )
        }
    }
}

@Composable
fun MenuRow(text: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text, color = Color.White, fontSize = 15.sp) }, onClick = onClick)
}

@Composable
private fun PageDots(pager: PagerState) {
    if (pager.pageCount <= 1) { Box(Modifier.height(10.dp)); return }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        repeat(pager.pageCount) { i ->
            val active = i == pager.currentPage
            val w by animateDpAsState(if (active) 18.dp else 6.dp, spring(dampingRatio = 0.6f), label = "dot")
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .height(6.dp)
                    .width(w)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (active) 0.95f else 0.45f))
            )
        }
    }
}

@Composable
private fun Dock(store: LauncherStore, onLaunch: Launcher) {
    val ctx = LocalContext.current
    val apps = store.dock.mapNotNull { store.byKey[it] }
    Box(
        Modifier
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .fillMaxWidth()
            .height(92.dp)
            .glass(RoundedCornerShape(34.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (apps.isEmpty()) {
            Text("Long-press an app in the drawer to pin it here", style = LabelStyle)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                apps.forEach { app ->
                    key(app.key) {
                        AppIcon(app, big = false, showLabel = false, onClick = { r -> onLaunch(app, r) }) { dismiss ->
                            MenuRow("Remove from dock") { store.removeFromDock(app.key); dismiss() }
                            MenuRow("App info") { AppActions.appInfo(ctx, app.pkg); dismiss() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StickerLayer(store: LauncherStore, page: Int) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        store.stickers.filter { it.page == page }.forEach { s ->
            key(s.id) { StickerView(s, w, h, store) }
        }
    }
}

@Composable
private fun StickerView(s: Sticker, w: Float, h: Float, store: LauncherStore) {
    var pos by remember(s.id) { mutableStateOf(Offset(s.x * w, s.y * h)) }
    var popped by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val sway by rememberInfiniteTransition(label = "sway").animateFloat(
        initialValue = -5f, targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "swayAngle",
    )
    val pop by animateFloatAsState(
        if (popped) 1.35f else 1f, spring(dampingRatio = 0.3f, stiffness = 500f),
        finishedListener = { popped = false }, label = "pop"
    )
    Text(
        s.emoji,
        fontSize = 46.sp,
        modifier = Modifier
            .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }
            .graphicsLayer { rotationZ = sway; scaleX = pop; scaleY = pop }
            .pointerInput(s.id) {
                detectDragGestures(
                    onDragEnd = {
                        store.moveSticker(s.id, (pos.x / w).coerceIn(0f, 0.88f), (pos.y / h).coerceIn(0f, 0.9f))
                    }
                ) { change, drag -> change.consume(); pos += drag }
            }
            .pointerInput(s.id) {
                detectTapGestures(
                    onTap = { popped = true },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        store.removeSticker(s.id)
                    },
                )
            },
    )
}
