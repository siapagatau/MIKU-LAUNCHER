package com.termux.miku

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Aksi yang butuh Activity (izin, intent sistem). */
class HostActions(
    val openTerminal: () -> Unit,
    val toggleFloating: () -> Unit,
    val batteryExempt: () -> Unit,
    val pickBackground: () -> Unit
)

fun toast(ctx: android.content.Context, msg: String) {
    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}

fun statusInfo(s: BotState): Pair<String, Color> = when (s) {
    BotState.IDLE -> "Berhenti" to Color(0x8014263F)
    BotState.PREPARING -> "Menyiapkan" to Amber
    BotState.RUNNING -> "Berjalan" to Good
    BotState.WAITING_RESTART -> "Menunggu restart" to Amber
    BotState.STOPPING -> "Menghentikan" to Bad
}

@Composable
fun GlassProgress(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color(0x40FFFFFF))) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0.02f, 1f)).clip(RoundedCornerShape(50)).background(Ink)
        )
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(label, color = InkDim, fontSize = 11.sp)
    }
}

@Composable
fun PairingCard(code: String) {
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    GlassCard(tint = Color(0x55FFFFFF)) {
        Text("Kode pairing WhatsApp", color = InkDim, fontSize = 12.sp)
        Text(
            code,
            color = Ink,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp,
            modifier = Modifier.padding(vertical = 6.dp)
        )
        Text(
            "WhatsApp > Perangkat tertaut > Tautkan perangkat > Tautkan dengan nomor telepon, lalu masukkan kode ini.",
            color = InkDim,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(8.dp))
        PillButton("Salin kode", icon = Ic.COPY, primary = true) {
            clip.setText(AnnotatedString(code))
            toast(ctx, "Kode disalin")
        }
    }
}

@Composable
fun HomeScreen(host: HostActions, bootReady: Boolean, goto: (Int) -> Unit) {
    val ctx = LocalContext.current
    val state by BotRuntime.state.collectAsState()
    val task by BotRuntime.task.collectAsState()
    val progress by BotRuntime.taskProgress.collectAsState()
    val pairing by BotRuntime.pairing.collectAsState()
    val restarts by BotRuntime.restarts.collectAsState()
    val startedAt by BotRuntime.startedAt.collectAsState()
    val memKb by BotRuntime.memKb.collectAsState()
    val runningId by BotRuntime.runningId.collectAsState()
    val floating by FloatingMonitorService.running.collectAsState()
    val now by produceState(System.currentTimeMillis()) {
        while (true) { delay(1000); value = System.currentTimeMillis() }
    }
    val bot = BotStore.get(runningId) ?: BotStore.active()
    val (statusText, statusColor) = statusInfo(state)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(statusColor))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(bot?.name ?: "Belum ada bot", color = Ink, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text(statusText, color = InkDim, fontSize = 13.sp)
                }
                if (bot != null && bot.version.isNotBlank()) Chip("v${bot.version}")
            }
            if (task != null) {
                Spacer(Modifier.height(10.dp))
                Text(task ?: "", color = Ink, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                if (progress >= 0f) GlassProgress(progress)
            }
            if (state == BotState.RUNNING || state == BotState.WAITING_RESTART) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat("Aktif", if (state == BotState.RUNNING) fmtDuration(now - startedAt) else "—", Modifier.weight(1f))
                    Stat("Memori", if (memKb > 0) "${memKb / 1024} MB" else "—", Modifier.weight(1f))
                    Stat("Restart", restarts.toString(), Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(14.dp))
            if (bot == null) {
                Text("Unduh script bot dari GitHub dulu, lalu tekan Jalankan.", color = InkDim, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                PillButton("Unduh script bot", icon = Ic.DOWNLOAD, primary = true) { goto(1) }
            } else if (state == BotState.IDLE) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Jalankan", Modifier.weight(1f), icon = Ic.PLAY, primary = true, enabled = bootReady && BotRuntime.task.value == null) {
                        LSettings.setActive(ctx, bot.id)
                        BotRuntime.clearLog()
                        BotService.start(ctx, bot.id)
                    }
                    PillButton("Siapkan ulang", Modifier.weight(1f), icon = Ic.BOLT, enabled = bootReady && BotRuntime.task.value == null) {
                        LSettings.setActive(ctx, bot.id)
                        BotRuntime.clearLog()
                        BotService.setupAndStart(ctx, bot.id)
                    }
                }
                if (!bootReady) {
                    Spacer(Modifier.height(6.dp))
                    Text("Menyiapkan Termux (pertama kali, butuh internet)…", color = InkDim, fontSize = 12.sp)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Berhenti", Modifier.weight(1f), icon = Ic.STOP, danger = true, compact = true, enabled = state != BotState.STOPPING) { BotService.stop(ctx) }
                    PillButton("Restart", Modifier.weight(1f), icon = Ic.RESTART, compact = true, enabled = state == BotState.RUNNING || state == BotState.WAITING_RESTART) {
                        BotService.restart(ctx)
                    }
                    PillButton("Konsol", Modifier.weight(1f), icon = Ic.TERM, compact = true) { goto(2) }
                }
            }
        }

        val code = pairing
        if (code != null && state != BotState.IDLE) PairingCard(code)

        GlassCard {
            SwitchRow("Monitor floating", "Panel kecil di atas aplikasi lain untuk memantau bot", floating, icon = Ic.FLOAT) { host.toggleFloating() }
            RowDivider()
            SwitchRow(
                "Mulai ulang otomatis",
                "Bot dijalankan lagi sendiri kalau berhenti atau crash",
                LSettings.autoRestart, icon = Ic.RESTART
            ) { LSettings.setAutoRestart(ctx, it) }
            RowDivider()
            SwitchRow(
                "Restart saat file berubah",
                "Simpan script atau pengaturan, bot langsung dimuat ulang",
                LSettings.autoReload, icon = Ic.CODE
            ) { LSettings.setAutoReload(ctx, it) }
            RowDivider()
            SwitchRow(
                "Anti dimatikan sistem",
                if (SysState.batteryOk) "Aktif: bot tidak dibatasi hemat baterai" else "Belum aktif: ketuk untuk mengizinkan jalan di latar",
                SysState.batteryOk, icon = Ic.BOLT
            ) { host.batteryExempt() }
            Spacer(Modifier.height(8.dp))
            PillButton("Terminal", Modifier.fillMaxWidth(), icon = Ic.TERM) { host.openTerminal() }
        }
        Spacer(Modifier.height(8.dp))
    }
}

// ---------------------------------------------------------------------------------------------------------------------

@Composable
fun ScriptsScreen(bootReady: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var index by remember { mutableStateOf<ScriptRepo.Index?>(null) }
    var loading by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var showRepoDialog by remember { mutableStateOf(false) }
    var manualUrl by remember { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<InstalledBot?>(null) }
    val task by BotRuntime.task.collectAsState()
    val progress by BotRuntime.taskProgress.collectAsState()
    val state by BotRuntime.state.collectAsState()
    val runningId by BotRuntime.runningId.collectAsState()
    val installing = task != null && state == BotState.IDLE

    fun refresh() {
        scope.launch {
            loading = true
            err = null
            try {
                index = withContext(Dispatchers.IO) { ScriptRepo.fetchIndex(ctx) }
            } catch (e: Throwable) {
                err = e.message ?: e.javaClass.simpleName
            } finally {
                loading = false
            }
        }
    }

    fun install(id: String, name: String, version: String, urls: List<String>, source: String) {
        if (installing || BotRuntime.task.value != null) return
        scope.launch {
            try {
                val b = Installer.install(ctx, id, name, version, urls, source)
                if (LSettings.activeBot == null || BotStore.get(LSettings.activeBot) == null) LSettings.setActive(ctx, b.id)
                toast(ctx, "${b.name} terpasang")
            } catch (e: Throwable) {
                toast(ctx, "Gagal: ${e.message}")
            }
        }
    }

    LaunchedEffect(LSettings.repoUrl) { refresh() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (task != null) {
            GlassCard(tint = Color(0x55FFFFFF)) {
                Text(task ?: "", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                if (progress >= 0f) GlassProgress(progress)
            }
        }

        SectionTitle("Terpasang")
        if (BotStore.bots.isEmpty()) {
            GlassCard { Text("Belum ada script bot. Pilih dari daftar repo di bawah.", color = InkDim, fontSize = 13.sp) }
        }
        for (b in BotStore.bots.toList()) {
            val active = LSettings.activeBot == b.id || (LSettings.activeBot == null && BotStore.bots.firstOrNull()?.id == b.id)
            val running = runningId == b.id
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(b.name, color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            (if (b.version.isNotBlank()) "v${b.version} • " else "") + b.id,
                            color = InkDim, fontSize = 12.sp
                        )
                    }
                    if (running) Chip("Berjalan", color = Color.White, bg = Ink)
                    else if (active) Chip("Aktif", color = Color.White, bg = Ink)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!active) PillButton("Pilih", icon = Ic.CHECK) { LSettings.setActive(ctx, b.id) }
                    PillButton("Hapus", icon = Ic.TRASH, enabled = !running) { toDelete = b }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Repo GitHub", Modifier.weight(1f))
            IconBtn(Ic.RESTART, enabled = !loading) { refresh() }
            Spacer(Modifier.width(6.dp))
            IconBtn(Ic.EDIT) { showRepoDialog = true }
        }
        Text(
            ScriptRepo.currentSource(ctx).ifBlank { "(belum diatur)" },
            color = InkDim, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        if (loading) Text("Memuat daftar…", color = InkDim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        val e = err
        if (e != null) {
            GlassCard {
                Text("Gagal memuat daftar repo", color = Bad, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(e, color = InkDim, fontSize = 12.sp)
                Text("Cek koneksi internet atau ubah alamat repo (tombol pensil).", color = InkDim, fontSize = 12.sp)
            }
        }
        val idx = index
        if (idx != null) {
            if (!idx.online) Text("Mode offline — memakai daftar tersimpan.", color = InkDim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
            for (entry in idx.entries) {
                val have = BotStore.get(entry.id)
                val label = when {
                    have == null -> "Unduh"
                    have.version != entry.version && entry.version.isNotBlank() -> "Perbarui"
                    else -> "Pasang ulang"
                }
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.name, color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            val sub = listOf(
                                if (entry.version.isNotBlank()) "v${entry.version}" else "",
                                if (entry.author.isNotBlank()) "oleh ${entry.author}" else ""
                            ).filter { it.isNotEmpty() }.joinToString(" • ")
                            if (sub.isNotEmpty()) Text(sub, color = InkDim, fontSize = 12.sp)
                        }
                        if (have != null) Chip(if (label == "Perbarui") "Ada pembaruan" else "Terpasang")
                    }
                    if (entry.description.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(entry.description, color = Ink, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    PillButton(label, icon = Ic.DOWNLOAD, primary = have == null || label == "Perbarui", enabled = !installing) {
                        install(entry.id, entry.name, entry.version, listOf(entry.zipUrl), entry.zipUrl)
                    }
                }
            }
            if (idx.entries.isEmpty()) GlassCard { Text("Repo ini belum punya script.", color = InkDim, fontSize = 13.sp) }
        }

        SectionTitle("Tambah dari URL")
        GlassCard {
            GField(manualUrl, { manualUrl = it }, label = "URL repo GitHub atau link .zip")
            Spacer(Modifier.height(8.dp))
            PillButton("Pasang", icon = Ic.DOWNLOAD, enabled = manualUrl.isNotBlank() && !installing) {
                val r = ScriptRepo.resolveManual(manualUrl)
                if (r == null) toast(ctx, "URL tidak dikenali") else {
                    install(r.first, r.second, "", r.third, manualUrl.trim())
                    manualUrl = ""
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showRepoDialog) {
        var text by remember { mutableStateOf(LSettings.repoUrl.ifBlank { ScriptRepo.currentSource(ctx) }) }
        AppDialog(
            title = "Alamat repo script",
            onDismiss = { showRepoDialog = false },
            confirmText = "Simpan",
            onConfirm = { LSettings.setRepoUrl(ctx, text); showRepoDialog = false }
        ) {
            Text("Isi URL index.json, atau URL repo GitHub (https://github.com/user/repo).", color = InkDim, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            GField(text, { text = it }, mono = true, singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            PillButton("Pakai alamat bawaan") { LSettings.setRepoUrl(ctx, ""); showRepoDialog = false }
        }
    }

    val del = toDelete
    if (del != null) {
        AppDialog(
            title = "Hapus ${del.name}?",
            onDismiss = { toDelete = null },
            confirmText = "Hapus",
            danger = true,
            onConfirm = {
                toDelete = null
                scope.launch {
                    Installer.remove(del.id)
                    if (LSettings.activeBot == del.id) LSettings.setActive(ctx, BotStore.bots.firstOrNull()?.id)
                }
            }
        ) {
            Text("Semua file bot (termasuk sesi login dan pengaturan) akan dihapus dari HP.", color = Ink, fontSize = 14.sp)
        }
    }
}
