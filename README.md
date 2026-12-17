# Lumen Home

An original Android home-screen launcher with a translucent glass style, mixed-size icons
and playful home-screen stickers. Kotlin + Jetpack Compose, minSdk 26 (Android 8.0), targetSdk 35.

## Build and install
1. Open this folder in Android Studio (Ladybug or newer). Let it sync; accept any suggested AGP/Gradle updates.
2. Plug in your phone with USB debugging on and press Run, or build from a terminal:
   `./gradlew assembleDebug` then `adb install app/build/outputs/apk/debug/app-debug.apk`
3. Press Home and choose **Lumen Home**, then **Always**. (Or Settings > Apps > Default apps > Home app.)
   On vivo/iQOO phones: Settings > Apps > Default apps > Desktop.

## Using it
- Swipe up: app drawer with search and "Frequently used"
- Swipe down: drawer with the search box focused; keyboard Go opens the top match
- Tap an icon: opens with a scale-up animation
- Long-press an icon: make large/small (2x2), reorder, move between pages, pin to dock, remove, app info, uninstall
- Long-press an app in the drawer: add to home screen or pin to dock
- Long-press empty space: Customize (glass material Clear/Frosted/Soft, night tint, labels, stickers, pages, wallpaper)
- Stickers: drag to move, tap to bounce, long-press to remove
- Home button while already home: closes overlays, then returns to page 1

## Files
- `Apps.kt` app loading, icon rendering, launching
- `LauncherStore.kt` state, grid packing, persistence (SharedPreferences JSON)
- `Home.kt` home pages, icons, dock, page dots, stickers
- `Drawer.kt` app drawer and Customize panel
- `Widgets.kt` clock and battery card
- `Glass.kt` glass surface, night detection
