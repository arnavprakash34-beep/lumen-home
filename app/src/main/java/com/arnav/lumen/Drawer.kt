package com.arnav.lumen

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun AppDrawer(
    store: LauncherStore,
    focusSearch: Boolean,
    currentPage: Int,
    onLaunch: Launcher,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    BackHandler { onClose() }

    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            delay(180)
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }

    val filtered = remember(query, store.apps) {
        if (query.isBlank()) store.apps
        else store.apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    val frequent = remember(store.launches, store.byKey) {
        store.launches.entries.sortedByDescending { it.value }
            .mapNotNull { store.byKey[it.key] }.take(GRID_COLS)
    }
    val night = LocalGlass.current.night

    Box(
        Modifier
            .fillMaxSize()
            .blockTouches()
            .background(if (night) Color(0xE60B0D12) else Color(0xB31A1D26))
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            // Grab handle: drag down here to close.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .pointerInput(Unit) {
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = { if (total > 60f) onClose() },
                        ) { _, dy -> total += dy }
                    }
                    .pointerInput(Unit) { detectTapGestures { onClose() } },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.width(38.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.5f)))
            }

            Box(
                Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .height(50.dp)
                    .glass(RoundedCornerShape(25.dp))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        filtered.firstOrNull()?.let { onLaunch(it, Rect.Zero) }
                    }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("Search apps", color = Color.White.copy(alpha = 0.55f), fontSize = 17.sp)
                        inner()
                    },
                )
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(GRID_COLS),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 18.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (query.isBlank() && frequent.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel("Frequently used") }
                    items(frequent, key = { "f:" + it.key }) { app -> DrawerIcon(store, app, currentPage, onLaunch) }
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel("All apps") }
                }
                if (filtered.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("No apps match \"$query\"", style = LabelStyle.copy(fontSize = 14.sp), modifier = Modifier.padding(16.dp))
                    }
                }
                items(filtered, key = { it.key }) { app -> DrawerIcon(store, app, currentPage, onLaunch) }
            }
        }
    }
}

@Composable
private fun DrawerIcon(store: LauncherStore, app: AppInfo, currentPage: Int, onLaunch: Launcher) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AppIcon(app, big = false, showLabel = true, onClick = { r -> onLaunch(app, r) }) { dismiss ->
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
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = Color.White.copy(alpha = 0.6f),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp,
        modifier = Modifier.padding(start = 10.dp, top = 4.dp),
    )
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
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .navigationBarsPadding()
                .padding(12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(Color(0x99101218))
                .glass(RoundedCornerShape(30.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(20.dp)
        ) {
            Text("Customize", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))

            PanelLabel("Glass material")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassStyle.entries.forEach { s ->
                    Pill(s.label, selected = store.glass == s) { store.setGlassStyle(s) }
                }
            }
            Spacer(Modifier.height(10.dp))
            ToggleRow("Darken glass at night", store.adaptiveTint) { store.setAdaptive(it) }
            ToggleRow("Show icon labels", store.showLabels) { store.setLabels(it) }

            Spacer(Modifier.height(10.dp))
            PanelLabel("Stickers: tap to drop on this page. Drag to move, long-press to remove.")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StickerSet.forEach { e ->
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable { store.addSticker(e, page) },
                        contentAlignment = Alignment.Center,
                    ) { Text(e, fontSize = 26.sp) }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Add page") { val p = store.addPage(); onGoToPage(p) }
                val canRemove = store.pages.size > 1 && store.pages.getOrNull(page)?.isEmpty() == true
                if (canRemove) Pill("Remove this page") { store.removePage(page); onGoToPage((page - 1).coerceAtLeast(0)) }
                Pill("Wallpaper") { AppActions.pickWallpaper(ctx) }
            }
        }
    }
}

@Composable
private fun PanelLabel(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun Pill(text: String, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Color.White else Color.White.copy(alpha = 0.12f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(text, color = if (selected) Color(0xFF111318) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ToggleRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF7FB8FF)),
        )
    }
}
