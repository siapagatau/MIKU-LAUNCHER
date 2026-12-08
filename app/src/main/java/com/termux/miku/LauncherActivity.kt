package com.termux.miku

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.termux.app.TermuxActivity
import com.termux.app.TermuxInstaller

class LauncherActivity : ComponentActivity() {

    private val bootReady = mutableStateOf(false)

    private val pickBg = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) BackgroundState.setCustom(this, uri)
    }

    private val overlayLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.canDrawOverlays(this)) FloatingMonitorService.start(this)
    }

    private fun toggleFloating() {
        if (FloatingMonitorService.running.value) {
            FloatingMonitorService.stop(this)
        } else if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) {
            FloatingMonitorService.start(this)
        } else {
            toast(this, "Izinkan \"Tampil di atas aplikasi lain\" dulu")
            overlayLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
    }

    private fun batteryExempt() {
        if (SysState.batteryOk) {
            toast(this, "Sudah aktif. Daftar pengecualian dibuka kalau mau mengubah.")
            try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (_: Throwable) {}
            return
        }
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (e: Throwable) {
            try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (_: Throwable) {}
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        LSettings.load(this)
        BackgroundState.load(this)
        BotService.ensureChannel(this)
        BotStore.reload()
        bootReady.value = MikuPaths.bootstrapReady()
        SysState.refresh(this)

        val host = HostActions(
            openTerminal = { startActivity(Intent(this, TermuxActivity::class.java)) },
            toggleFloating = { toggleFloating() },
            batteryExempt = { batteryExempt() },
            pickBackground = { pickBg.launch("image/*") }
        )

        setContent {
            var tab by rememberSaveable { mutableStateOf(0) }
            val selColors = TextSelectionColors(handleColor = Ink, backgroundColor = Ink.copy(alpha = 0.3f))
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Ink, onPrimary = Color.White, secondary = Ink,
                    surface = Color(0xFFEEF7FF), onSurface = Ink, background = Color(0xFFEEF7FF)
                )
            ) {
            CompositionLocalProvider(LocalTextSelectionColors provides selColors) {
            AppBackground {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                        Text("Miku Bot Launcher", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (tab) {
                            0 -> HomeScreen(host, bootReady.value) { tab = it }
                            1 -> ScriptsScreen(bootReady.value)
                            2 -> ConsoleScreen(host)
                            3 -> FilesScreen()
                            else -> SettingsScreen(host)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                            .glass(RoundedCornerShape(26.dp)).padding(6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        DockItem(Ic.HOME, "Beranda", tab == 0) { tab = 0 }
                        DockItem(Ic.BOX, "Skrip", tab == 1) { tab = 1 }
                        DockItem(Ic.TERM, "Konsol", tab == 2) { tab = 2 }
                        DockItem(Ic.FOLDER, "Berkas", tab == 3) { tab = 3 }
                        DockItem(Ic.SLIDERS, "Setelan", tab == 4) { tab = 4 }
                    }
                }
                DialogHost()
            }
            }
            }
        }

        // Pasang bootstrap Termux (pertama kali saja; butuh internet? tidak - sudah dibundel di APK).
        if (!bootReady.value) {
            TermuxInstaller.setupBootstrapIfNeeded(this) {
                bootReady.value = MikuPaths.bootstrapReady()
            }
        }
    }

    override fun onPause() {
        BotRuntime.appForeground.value = false
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        BotRuntime.appForeground.value = true
        BotStore.reload()
        SysState.refresh(this)
        if (!bootReady.value) bootReady.value = MikuPaths.bootstrapReady()
    }
}
