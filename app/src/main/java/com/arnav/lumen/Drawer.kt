package com.arnav.lumen

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.offset
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

// ---------------------------------------------------------------------------
// App drawer: follows the finger, staggered icon entrance
// ---------------------------------------------------------------------------

@Composable
fun AppDrawer(
    store: LauncherStore,
    progress: DrawerProgress,
    focusSearch: Boolean,
    currentPage: Int,
    onLaunch: Launcher,
    onClose: () -> Unit,
    onSettle: (Float) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val scrolled by remember { androidx.compose.runtime.derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 24 } }
    val shrink by androidx.compose.animation.core.animateFloatAsState(if (scrolled) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 380f), label = "shrink")
    BackHandler { onClose() }

    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            delay(200)
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }

    val filtered = remember(query, store.apps) {
        if (query.isBlank()) store.apps else store.apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    val frequent = remember(store.launches, store.byKey) {
        store.launches.entries.sortedByDescending { it.value }.mapNotNull { store.byKey[it.key] }.take(GRID_COLS)
    }
    val night = LocalGlass.current.night
    
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = progress.value
                alpha = (p * 1.5f).coerceAtMost(1f)
                translationY = (1f - p) * size.height * 0.18f
            }
            .blockTouches()
    ) {
        // Frosted backdrop from the pre-blurred wallpaper: cheap, no live blur.
        val imgs = WallEngine.images
        val wall = LocalWall.current
        if (imgs != null) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                drawImage(imgs.frostImage, dstSize = androidx.compose.ui.unit.IntSize(wall.screen.width, wall.screen.height),
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
            }
        }
        Box(Modifier.matchParentSize().background(if (night) Color(0xB30A0C12) else if (imgs != null) Color(0x55000000) else Color(0xB3141821)))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            // Header: drag down here to pull the drawer away.
            Column(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    var prog = 1f
                    var lastDy = 0f
                    detectVerticalDragGestures(
                        onDragStart = { prog = progress.value; lastDy = 0f },
                        onDragEnd = { onSettle(if (lastDy > 2f || prog < 0.6f) 2000f else -2000f) },
                        onDragCancel = { onSettle(0f) },
                    ) { change, dy ->
                        lastDy = dy
                        prog = (prog - dy / 900f).coerceIn(0f, 1f)
                        val p = prog
                        scope.launch { progress.snapTo(p) }
                        change.consume()
                    }
                }
            ) {
                Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(38.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.55f)))
                }
                GlassBox(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .graphicsLayer { val k = 1f - 0.14f * shrink; scaleX = k; scaleY = k; translationY = -shrink * 6f }
                        .fillMaxWidth().height(52.dp),
                    RoundedCornerShape(26.dp),
                    blur = 8.dp,
                    refract = true,
                    corner = 26.dp,
                ) {
                    Box(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { filtered.firstOrNull()?.let { onLaunch(it, Rect.Zero) } }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            decorationBox = { inner ->
                                if (query.isEmpty()) Text("Search apps", color = Color.White.copy(alpha = 0.6f), fontSize = 17.sp)
                                inner()
                            },
                        )
                    }
                }
            }

            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(GRID_COLS),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 18.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        // Soft fade at the edges instead of a hard cut.
                        drawRect(
                            Brush.verticalGradient(0f to Color.Transparent, 0.05f to Color.Black, 0.92f to Color.Black, 1f to Color.Transparent),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                        )
                    },
            ) {
                if (query.isBlank() && frequent.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel("Frequently used") }
                    itemsIndexed(frequent, key = { _, a -> "f:" + a.key }) { i, app ->
                        Stagger(progress, i / GRID_COLS) { DrawerIcon(store, app, currentPage, onLaunch) }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel("All apps") }
                }
                if (filtered.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("No apps match \"$query\"", style = LabelStyle.copy(fontSize = 14.sp), modifier = Modifier.padding(16.dp))
                    }
                }
                itemsIndexed(filtered, key = { _, a -> a.key }) { i, app ->
                    Stagger(progress, 1 + i / GRID_COLS) { DrawerIcon(store, app, currentPage, onLaunch) }
                }
            }
        }
    }
}

@Composable
private fun Stagger(progress: DrawerProgress, row: Int, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth().graphicsLayer {
            val p = progress.value
            val lag = (row.coerceAtMost(8) * 0.06f)
            val local = ((p - lag) / (1f - lag)).coerceIn(0f, 1f)
            translationY = (1f - local) * (80f + row.coerceAtMost(8) * 24f)
            alpha = local
        },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun DrawerIcon(store: LauncherStore, app: AppInfo, currentPage: Int, onLaunch: Launcher) {
    val ctx = LocalContext.current
    AppIcon(app, showLabel = true, onClick = { r -> onLaunch(app, r) }) { dismiss ->
        if (!store.isOnHome(app.key)) MenuRow("Add to home screen") {
            val p = store.addToHome(currentPage, app.key)
            Toast.makeText(ctx, "Added to page ${p + 1}", Toast.LENGTH_SHORT).show()
            dismiss()
        }
        if (app.key !in store.dock) MenuRow("Pin to dock") {
            if (!store.addToDock(app.key)) Toast.makeText(ctx, "Dock is full", Toast.LENGTH_SHORT).show()
            dismiss()
        }
        MenuRow("App info") { AppActions.appInfo(ctx, app.pkg); dismiss() }
        MenuRow("Uninstall") { AppActions.uninstall(ctx, app.pkg); dismiss() }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = Color.White.copy(alpha = 0.65f),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp,
        modifier = Modifier.padding(start = 10.dp, top = 4.dp),
    )
}

// ---------------------------------------------------------------------------
// Folder overlay
// ---------------------------------------------------------------------------

@Composable
fun FolderOverlay(store: LauncherStore, page: Int, folderKey: String, from: Offset, screen: androidx.compose.ui.unit.IntSize, onLaunch: Launcher, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val folder = store.pages.getOrNull(page)?.firstOrNull { it.key == folderKey && it.kind == Kind.FOLDER }
    if (folder == null) { LaunchedEffect(Unit) { onClose() }; return }
    val apps = folder.children.mapNotNull { store.byKey[it] }
    var name by remember(folderKey) { mutableStateOf(folder.title.ifBlank { "Folder" }) }
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 300f)) }
    val origin = if (from.isSpecified && screen.width > 0)
        androidx.compose.ui.graphics.TransformOrigin(from.x / screen.width, from.y / screen.height)
    else androidx.compose.ui.graphics.TransformOrigin.Center
    BackHandler { onClose() }

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = pop.value.coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = 0.25f))
            .pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.Center,
    ) {
        GlassBox(
            Modifier
                .graphicsLayer { val s = 0.15f + 0.85f * pop.value; scaleX = s; scaleY = s; transformOrigin = origin }
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures { } },
            RoundedCornerShape(36.dp),
            blur = 36.dp,
        ) {
            Column(Modifier.padding(22.dp)) {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it; store.renameFolder(page, folderKey, it) },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(18.dp))
                apps.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { app ->
                            key(app.key) {
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    AppIcon(app, store.showLabels, onClick = { r -> onLaunch(app, r) }) { dismiss ->
                                        MenuRow("Remove from folder") { store.removeFromFolder(page, folderKey, app.key); dismiss() }
                                        MenuRow("App info") { AppActions.appInfo(ctx, app.pkg); dismiss() }
                                    }
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Customize panel (long-press empty space on the home screen)
// ---------------------------------------------------------------------------

private val StickerSet = listOf("🌿", "🪐", "☁️", "🌙", "✨", "🍊", "🐾", "🎧", "🌊", "🫧", "🌸", "⚡", "🍵", "🦋")

@Composable
fun CustomizePanel(store: LauncherStore, page: Int, onClose: () -> Unit, onGoToPage: (Int) -> Unit) {
    val ctx = LocalContext.current
    BackHandler { onClose() }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.BottomCenter,
    ) {
        GlassBox(
            Modifier
                .navigationBarsPadding()
                .padding(12.dp)
                .fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures { } },
            RoundedCornerShape(32.dp),
            blur = 40.dp,
        ) {
            Column(Modifier.background(Color(0xFF0D1020).copy(alpha = 0.62f)).padding(20.dp)) {
                Text("Customize", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(14.dp))

                PanelLabel("Wallpaper")
                val scope = rememberCoroutineScope()
                val wallCtx = LocalWall.current
                val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) scope.launch {
                        if (WallEngine.importPhoto(ctx, uri, wallCtx.screen.width, wallCtx.screen.height)) {
                            store.setWallStyle(WallStyle.PHOTO)
                            WallEngine.prepare(ctx, WallStyle.PHOTO, wallCtx.screen.width, wallCtx.screen.height)
                        }
                    }
                }
                val askRead = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                ) { scope.launch { WallEngine.refreshSystem(); WallEngine.prepare(ctx, WallStyle.SYSTEM, wallCtx.screen.width, wallCtx.screen.height) } }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WallStyle.entries.forEach { w ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (w) {
                                            WallStyle.SYSTEM -> Brush.linearGradient(listOf(WallEngine.systemTint ?: Color(0xFF555A66), Color(0xFF22252C)))
                                            WallStyle.PHOTO -> Brush.linearGradient(listOf(Color(0xFF8A8F9C), Color(0xFF3A3F4A)))
                                            else -> Brush.linearGradient(listOf(w.blobs[0], w.blobs[2], w.base[0]))
                                        }
                                    )
                                    .border(if (store.wall == w) 3.dp else 1.dp, Color.White.copy(alpha = if (store.wall == w) 1f else 0.3f), CircleShape)
                                    .clickable {
                                        if (w == WallStyle.PHOTO) pickPhoto.launch(
                                            androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        ) else store.setWallStyle(w)
                                    }
                            )
                            Text(if (w == WallStyle.SYSTEM) "Phone" else w.label, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                if (store.wall == WallStyle.SYSTEM) {
                    Text(
                        when {
                            WallEngine.systemIsLive -> "Your video wallpaper plays behind everything. Glass is tinted to match it."
                            WallEngine.images != null -> "Using your phone's wallpaper with true frosted glass."
                            else -> "Using your phone's wallpaper. Allow access to let glass blur it for real."
                        },
                        color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                    )
                    if (!WallEngine.systemIsLive && WallEngine.images == null) Pill("Allow access") {
                        if (android.os.Build.VERSION.SDK_INT >= 30) {
                            // Android only hands the wallpaper to apps with "All files access".
                            open(ctx, android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                android.net.Uri.parse("package:" + ctx.packageName)))
                        } else askRead.launch(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                }

                PanelLabel("Clock style")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClockStyle.entries.forEach { c -> Pill(c.label, selected = store.clockStyle == c) { store.chooseClock(c) } }
                }

                PanelLabel("Glass")
                Text(WallEngine.glassStatus(store.wall), color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                LiquidSegments(GlassStyle.entries.map { it.label }, store.glass.ordinal) { store.setGlassStyle(GlassStyle.entries[it]) }
                ToggleRow("Darker at night", store.adaptiveTint) { store.setAdaptive(it) }
                ToggleRow("Icon labels", store.showLabels) { store.setLabels(it) }

                val missing = Widgets.all.filter { !store.widgetPlaced(it) }
                if (missing.isNotEmpty()) {
                    PanelLabel("Add widget to this page")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        missing.forEach { w ->
                            Pill("+ " + Widgets.label(w)) {
                                val p = store.addWidget(page, w)
                                if (p != page) onGoToPage(p)
                                onClose()
                            }
                        }
                    }
                }

                PanelLabel("Stickers: tap to add. Drag to move, long-press to remove.")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StickerSet.forEach { e ->
                        Box(
                            Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
                                .clickable { store.addSticker(e, page) },
                            contentAlignment = Alignment.Center,
                        ) { Text(e, fontSize = 24.sp) }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Add page") { val p = store.addPage(); onGoToPage(p) }
                    val canRemove = store.pages.size > 1 && store.pages.getOrNull(page)?.isEmpty() == true
                    if (canRemove) Pill("Remove this page") { store.removePage(page); onGoToPage((page - 1).coerceAtLeast(0)) }
                }
            }
        }
    }
}

@Composable
private fun PanelLabel(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
}

@Composable
private fun Pill(text: String, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Color.White else Color.White.copy(alpha = 0.14f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(text, color = if (selected) Color(0xFF111318) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ToggleRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF7FB8FF)))
    }
}

/**
 * Segmented control whose selection is a clear glass lens that glides between
 * options with spring overshoot and stretches while it travels. The lens is
 * its own layer, a sibling of the track rather than nested inside it.
 */
@Composable
fun LiquidSegments(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val density = LocalDensity.current
    var width by remember { mutableStateOf(0) }
    val seg = if (options.isEmpty()) 0f else width / options.size.toFloat()
    val pos by androidx.compose.animation.core.animateFloatAsState(
        selected.toFloat(), spring(dampingRatio = 0.55f, stiffness = 320f), label = "lens",
    )
    val stretch = abs(pos - selected).coerceAtMost(1f)
    Box(
        Modifier.fillMaxWidth().height(44.dp).onSizeChanged { width = it.width }
    ) {
        Box(
            Modifier.matchParentSize().clip(RoundedCornerShape(22.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
        )
        if (seg > 0f) {
            GlassBox(
                Modifier
                    .offset { IntOffset((seg * pos).roundToInt(), 0) }
                    .graphicsLayer { scaleX = 1f + stretch * 0.35f; scaleY = 1f - stretch * 0.12f }
                    .width(with(density) { seg.toDp() })
                    .height(44.dp),
                RoundedCornerShape(22.dp),
                blur = 0.dp,
                refract = true,
                corner = 22.dp,
            )
        }
        Row(Modifier.matchParentSize()) {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier.weight(1f).fillMaxSize()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = Color.White.copy(alpha = if (i == selected) 1f else 0.65f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
