package com.arnav.lumen

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var store: LauncherStore
    private val homePresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        store = LauncherStore(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                LauncherRoot(store, homePresses)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Picks up installs and uninstalls whenever the home screen comes back.
        store.resumeTick++
        lifecycleScope.launch { store.refreshApps() }
        lifecycleScope.launch { WeatherHub.refresh(applicationContext) }
        lifecycleScope.launch { CalendarHub.refresh(applicationContext) }
        MusicHub.start(applicationContext)
        TorchHub.start(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homePresses.tryEmit(Unit)
    }
}
