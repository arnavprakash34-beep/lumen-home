package com.arnav.lumen

import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), SensorEventListener {
    private var sensors: SensorManager? = null

    private lateinit var store: LauncherStore
    private val homePresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        preferFastestRefreshRate()
        sensors = getSystemService(SensorManager::class.java)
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
        sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        lifecycleScope.launch { store.refreshApps() }
        lifecycleScope.launch { WeatherHub.refresh(applicationContext) }
        lifecycleScope.launch { CalendarHub.refresh(applicationContext) }
        MusicHub.start(applicationContext)
        TorchHub.start(applicationContext)
    }

    override fun onPause() {
        super.onPause()
        sensors?.unregisterListener(this)
    }

    override fun onSensorChanged(e: SensorEvent) {
        // Low-pass the gravity vector so highlights drift rather than jitter.
        val tx = (-e.values[0] / 9.81f).coerceIn(-1f, 1f)
        val ty = ((e.values[1] / 9.81f) - 0.6f).coerceIn(-1f, 1f)
        val nx = DeviceTilt.x + (tx - DeviceTilt.x) * 0.15f
        val ny = DeviceTilt.y + (ty - DeviceTilt.y) * 0.15f
        // Only redraw for visible changes, so the home screen stays idle when still.
        if (kotlin.math.abs(nx - DeviceTilt.x) > 0.01f || kotlin.math.abs(ny - DeviceTilt.y) > 0.01f) { DeviceTilt.x = nx; DeviceTilt.y = ny }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    /** Ask for the display's highest refresh rate at the current resolution (90/120 Hz panels). */
    private fun preferFastestRefreshRate() {
        if (Build.VERSION.SDK_INT < 30) return
        val d = display ?: return
        val cur = d.mode
        val best = d.supportedModes
            .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.also { it.preferredDisplayModeId = best.modeId }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homePresses.tryEmit(Unit)
    }
}
