package com.termux.miku

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsScreen(host: HostActions) {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        SegmentedTabs(listOf("Pengaturan Bot", "Launcher"), tab, { tab = it }, Modifier.padding(horizontal = 16.dp))
        Spacer(Modifier.height(8.dp))
        if (tab == 0) BotConfigTab() else LauncherTab(host)
    }
}

@Composable
private fun BotConfigTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val bot = BotStore.active()
    val state by BotRuntime.state.collectAsState()
    if (bot == null) {
        Column(Modifier.padding(16.dp)) { GlassCard { Text("Pasang script bot dulu di tab Skrip.", color = InkDim, fontSize = 13.sp) } }
        return
    }
    val files = remember(bot.id, state) { ConfigFiles.list(bot.root) }
    var selected by remember(bot.id) { mutableStateOf<File?>(null) }
    val sel = selected?.takeIf { it in files } ?: files.firstOrNull()
    var codeMode by remember(bot.id) { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }

    if (sel == null) {
        Column(Modifier.padding(16.dp)) {
            GlassCard {
                Text("Tidak ada file pengaturan yang dikenali di folder bot.", color = InkDim, fontSize = 13.sp)
                Text("Buka tab Berkas untuk mengedit file secara manual.", color = InkDim, fontSize = 12.sp)
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (f in files) {
                Chip(
                    f.name,
                    color = if (f == sel) Color.White else Ink,
                    bg = if (f == sel) Ink else Color(0x4DFFFFFF)
                ) { selected = f; codeMode = false }
            }
            Chip(if (codeMode) "Mode formulir" else "Mode kode", bg = Color(0x55FFFFFF)) { codeMode = !codeMode }
        }
        Spacer(Modifier.height(8.dp))

        val text by produceFileText(sel, reload)
        val doc = remember(text, sel) { text?.let { ConfigParser.parse(it, sel.name) } }
        when {
            text == null -> Text("Membuka…", color = InkDim, modifier = Modifier.padding(16.dp))
            codeMode || doc == null || !doc.supported -> {
                if (!codeMode) {
                    Text(
                        "Isi file ini tidak bisa dibuat formulir, jadi ditampilkan sebagai editor kode.",
                        color = InkDim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                CodeEditor(sel, onClose = { codeMode = false; reload++ })
            }
            else -> FormEditor(sel, doc!!, Labels.load(bot.root), onSaved = { reload++ }, running = state == BotState.RUNNING)
        }
    }
}

@Composable
private fun produceFileText(f: File, key: Int): androidx.compose.runtime.State<String?> {
    return androidx.compose.runtime.produceState<String?>(null, f, key) {
        value = withContext(Dispatchers.IO) { try { f.readText() } catch (e: Throwable) { null } }
    }
}

@Composable
private fun FormEditor(file: File, doc: ConfigDoc, labels: LabelSet, onSaved: () -> Unit, running: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val states = remember(doc) { doc.fields.map { FieldState(it) } }
    val dirtyCount = states.count { it.dirty }
    val invalid = states.any { it.dirty && !it.valid }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(states) { i, st ->
                val prevGroup = if (i > 0) states[i - 1].field.group else null
                if (st.field.group != "" && st.field.group != prevGroup) {
                    SectionTitle(Labels.groupTitle(labels, st.field.group), Modifier.padding(top = 8.dp))
                }
                FieldCard(st, labels)
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PillButton(
                if (dirtyCount > 0) "Simpan ($dirtyCount)" else "Simpan",
                icon = Ic.SAVE, primary = true, enabled = dirtyCount > 0 && !invalid
            ) {
                val newText = ConfigParser.applyEdits(doc.text, states)
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { file.writeText(newText) }
                        toast(
                            ctx,
                            if (running && LSettings.autoReload) "Tersimpan — bot dimuat ulang otomatis"
                            else "Tersimpan"
                        )
                        onSaved()
                    } catch (e: Throwable) {
                        toast(ctx, "Gagal menyimpan: ${e.message}")
                    }
                }
            }
            if (running && !LSettings.autoReload) {
                PillButton("Restart bot", icon = Ic.RESTART) { BotService.restart(ctx) }
            }
        }
    }
}

@Composable
private fun FieldCard(st: FieldState, labels: LabelSet) {
    val f = st.field
    val title = Labels.title(labels, f)
    val hint = Labels.hint(labels, f)
    GlassCard(radius = 18.dp) {
        when (st.kind) {
            FKind.BOOL -> SwitchRow(title, hint, st.flag) { st.flag = it }
            FKind.STR -> {
                val multi = st.text.length > 45 || st.text.contains('\n')
                GField(
                    st.text, { st.text = it }, label = title, singleLine = !multi, minLines = if (multi) 3 else 1,
                    keyboard = if (f.key.contains("phone", true) || f.key.contains("nomor", true)) KeyboardType.Phone else KeyboardType.Text
                )
                if (hint != null) Text(hint, color = InkDim, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
            }
            FKind.NUM -> {
                GField(st.text, { st.text = it }, label = title, keyboard = KeyboardType.Number)
                if (!st.valid) Text("Harus berupa angka", color = Bad, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                else if (hint != null) Text(hint, color = InkDim, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
            }
            FKind.LIST -> {
                Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                val h = hint ?: if (st.suffixText.isNotEmpty()) "Cukup tulis nomor (628xxx); akhiran ${st.suffixText} ditambahkan otomatis." else null
                if (h != null) Text(h, color = InkDim, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                for (i in st.items.indices) {
                    Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        GField(st.items[i], { v -> if (i < st.items.size) st.items[i] = v }, Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        IconBtn(Ic.TRASH) { if (i < st.items.size) st.items.removeAt(i) }
                    }
                }
                PillButton("Tambah", icon = Ic.PLUS) { st.items.add("") }
            }
            FKind.READONLY -> {
                Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Nilai berupa kode — ubah lewat Mode kode.", color = InkDim, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun LauncherTab(host: HostActions) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard {
            SwitchRow("Mulai ulang otomatis", "Jalankan lagi bila bot berhenti (jeda bertahap dari 3 sampai 60 detik)", LSettings.autoRestart, icon = Ic.RESTART) { LSettings.setAutoRestart(ctx, it) }
            RowDivider()
            SwitchRow("Restart saat file berubah", "Memantau file .mjs/.js dan settings/config (temp, session, database diabaikan)", LSettings.autoReload, icon = Ic.CODE) { LSettings.setAutoReload(ctx, it) }
            RowDivider()
            SwitchRow("Jalankan saat HP menyala", "Bot aktif otomatis setelah reboot", LSettings.bootStart, icon = Ic.PLAY) { LSettings.setBootStart(ctx, it) }
        }
        GlassCard {
            SectionTitle("Tampilan", Modifier.padding(bottom = 6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Ganti latar", Modifier.weight(1f), icon = Ic.IMAGE) { host.pickBackground() }
                PillButton("Latar bawaan", Modifier.weight(1f)) { BackgroundState.resetDefault(ctx) }
            }
            Spacer(Modifier.height(8.dp))
            Text("Ukuran teks konsol: ${LSettings.fontSp} (atur di tab Konsol)", color = InkDim, fontSize = 12.sp)
        }
        GlassCard {
            SectionTitle("Sistem", Modifier.padding(bottom = 4.dp))
            SwitchRow(
                "Anti dimatikan sistem",
                if (SysState.batteryOk) "Aktif: bot tidak dibatasi hemat baterai" else "Belum aktif: ketuk untuk mengizinkan jalan di latar",
                SysState.batteryOk, icon = Ic.BOLT
            ) { host.batteryExempt() }
            Spacer(Modifier.height(8.dp))
            PillButton("Terminal Termux", Modifier.fillMaxWidth(), icon = Ic.TERM) { host.openTerminal() }
            Spacer(Modifier.height(8.dp))
            Text("Bot disimpan di: ${MikuPaths.botsDir.path}", color = InkDim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        Text("Miku Bot Launcher • berbasis Termux (GPLv3)", color = InkDim, fontSize = 11.sp, modifier = Modifier.padding(4.dp))
        Spacer(Modifier.height(8.dp))
    }
}
