package com.termux.miku

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_EDIT_BYTES = 768 * 1024

enum class FileKind { TEXT, IMAGE, BINARY }

private val IMG_EXT = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif")
private val BIN_EXT = setOf(
    "mp4", "mkv", "webm", "avi", "mov", "3gp", "mp3", "ogg", "opus", "m4a", "aac", "wav", "flac",
    "zip", "gz", "tgz", "7z", "rar", "tar", "so", "apk", "pdf", "ttf", "otf", "woff", "woff2",
    "db", "sqlite", "bin", "dat", "exe", "node", "jar", "wasm"
)

fun kindOf(f: File): FileKind {
    val ext = f.extension.lowercase()
    if (ext in IMG_EXT) return FileKind.IMAGE
    if (ext in BIN_EXT) return FileKind.BINARY
    try {
        f.inputStream().use { ins ->
            val buf = ByteArray(4096)
            val n = ins.read(buf)
            for (i in 0 until n) if (buf[i] == 0.toByte()) return FileKind.BINARY
        }
    } catch (_: Throwable) {
    }
    return FileKind.TEXT
}

private fun sizeText(f: File): String {
    if (f.isDirectory) return "folder"
    val b = f.length()
    return when {
        b < 1024 -> "$b B"
        b < 1024 * 1024 -> "${b / 1024} KB"
        else -> String.format("%.1f MB", b / 1048576.0)
    }
}

private fun decodeSampled(f: File, maxDim: Int): Bitmap? = try {
    val o = BitmapFactory.Options()
    o.inJustDecodeBounds = true
    BitmapFactory.decodeFile(f.path, o)
    var sample = 1
    while (o.outWidth / sample > maxDim || o.outHeight / sample > maxDim) sample *= 2
    val o2 = BitmapFactory.Options()
    o2.inSampleSize = sample
    BitmapFactory.decodeFile(f.path, o2)
} catch (_: Throwable) { null }

@Composable
private fun ViewerHeader(file: File, subtitle: String, subColor: Color, onClose: () -> Unit, right: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Ic.BACK) { onClose() }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(file.name, color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            Text(subtitle, color = subColor, fontSize = 11.sp)
        }
        right()
    }
}

@Composable
private fun ImageViewer(file: File, onClose: () -> Unit, modifier: Modifier) {
    val bmp by produceState<Bitmap?>(null, file) { value = withContext(Dispatchers.IO) { decodeSampled(file, 2048) } }
    val b = bmp
    Column(modifier.fillMaxSize()) {
        ViewerHeader(file, (if (b != null) "${b.width} x ${b.height} • " else "") + sizeText(file), InkDim, onClose)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(16.dp)).background(ConsoleBg),
            contentAlignment = Alignment.Center
        ) {
            if (b == null) Text("Memuat gambar…", color = ConsoleFg, fontSize = 13.sp)
            else Image(b.asImageBitmap(), file.name, Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun BinaryInfo(file: File, reason: String, onClose: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxSize()) {
        ViewerHeader(file, sizeText(file), InkDim, onClose)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.padding(horizontal = 12.dp)) {
            GlassCard {
                Ico(Ic.FILE, Ink, Modifier.size(32.dp))
                Spacer(Modifier.height(8.dp))
                Text("Tidak bisa ditampilkan di editor", color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(reason, color = InkDim, fontSize = 13.sp)
            }
        }
    }
}

/** Pembuka file: gambar -> pratinjau, biner -> info, teks -> editor kode. */
@Composable
fun CodeEditor(file: File, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val kind = remember(file) { kindOf(file) }
    when {
        kind == FileKind.IMAGE -> ImageViewer(file, onClose, modifier)
        kind == FileKind.BINARY -> BinaryInfo(file, "File ini berisi data biner (video, audio, arsip, dll), bukan teks.", onClose, modifier)
        file.length() > MAX_EDIT_BYTES -> BinaryInfo(file, "Ukuran file terlalu besar untuk editor (maks 768 KB).", onClose, modifier)
        else -> TextEditor(file, onClose, modifier)
    }
}

@Composable
private fun TextEditor(file: File, onClose: () -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember(file) { mutableStateOf<String?>(null) }
    var orig by remember(file) { mutableStateOf("") }
    var confirmClose by remember { mutableStateOf(false) }
    val state by BotRuntime.state.collectAsState()
    val scroll = rememberScrollState()

    LaunchedEffect(file) {
        val t = withContext(Dispatchers.IO) { try { file.readText() } catch (e: Throwable) { "" } }
        orig = t
        text = t
    }
    val cur = text
    val dirty = cur != null && cur != orig

    fun save() {
        val t = text ?: return
        scope.launch {
            try {
                withContext(Dispatchers.IO) { file.writeText(t) }
                orig = t
                toast(ctx, if (state == BotState.RUNNING && LSettings.autoReload) "Tersimpan, bot dimuat ulang otomatis" else "Tersimpan")
            } catch (e: Throwable) {
                toast(ctx, "Gagal menyimpan: ${e.message}")
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        ViewerHeader(
            file, if (dirty) "belum disimpan" else "tersimpan", if (dirty) Bad else InkDim,
            { if (dirty) confirmClose = true else onClose() },
            right = { IconBtn(Ic.SAVE, enabled = dirty) { save() } }
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(16.dp)).background(ConsoleBg)
        ) {
            if (cur == null) {
                Text("Membuka…", color = ConsoleFg, modifier = Modifier.padding(14.dp))
            } else {
                BasicTextField(
                    value = cur,
                    onValueChange = { text = it },
                    textStyle = TextStyle(color = ConsoleFg, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(12.dp)
                )
                ScrollStateBar(scroll)
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (confirmClose) {
        AppDialog(
            title = "Perubahan belum disimpan",
            onDismiss = { confirmClose = false },
            confirmText = "Tutup tanpa simpan",
            danger = true,
            onConfirm = { confirmClose = false; onClose() }
        ) { Text("Tutup editor tanpa menyimpan perubahan?", color = Ink, fontSize = 14.sp) }
    }
}

@Composable
fun FilesScreen() {
    val ctx = LocalContext.current
    val bot = BotStore.active()
    val home = MikuPaths.home
    var dir by remember(bot?.id) { mutableStateOf(bot?.root ?: home) }
    var editing by remember { mutableStateOf<File?>(null) }
    var version by remember { mutableStateOf(0) }
    var prompt by remember { mutableStateOf<String?>(null) } // "file" | "folder" | "rename"
    var target by remember { mutableStateOf<File?>(null) }
    var menuTarget by remember { mutableStateOf<File?>(null) }
    var delTarget by remember { mutableStateOf<File?>(null) }
    val listState = rememberLazyListState()

    val ed = editing
    if (ed != null) {
        CodeEditor(ed, onClose = { editing = null; version++ })
        return
    }

    val files = remember(dir, version) {
        (dir.listFiles()?.toList() ?: emptyList()).sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    }
    val canUp = try { dir.canonicalPath != home.canonicalPath && dir.canonicalPath.startsWith(home.canonicalPath) } catch (e: Throwable) { false }
    val rel = try { dir.path.removePrefix(home.path).ifEmpty { "/" } } catch (e: Throwable) { dir.path }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ic.BACK, enabled = canUp) { dir.parentFile?.let { dir = it } }
            Spacer(Modifier.width(8.dp))
            Text("~$rel", color = Ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 2, modifier = Modifier.weight(1f))
            IconBtn(Ic.FILE) { prompt = "file" }
            Spacer(Modifier.width(6.dp))
            IconBtn(Ic.FOLDER) { prompt = "folder" }
        }
        Spacer(Modifier.height(8.dp))
        if (bot != null && dir != bot.root) {
            Chip("Ke folder bot ${bot.name}") { dir = bot.root }
            Spacer(Modifier.height(6.dp))
        }
        GlassCard(Modifier.weight(1f), radius = 20.dp) {
            if (files.isEmpty()) Text("Folder kosong", color = InkDim, fontSize = 13.sp)
            Box(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    items(files, key = { it.path }) { f ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (f.isDirectory) dir = f else editing = f
                            }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val ik = when {
                                f.isDirectory -> Ic.FOLDER
                                f.extension.lowercase() in IMG_EXT -> Ic.IMAGE
                                else -> Ic.FILE
                            }
                            Ico(ik, if (f.isDirectory) Ink else Ink, Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f.name, color = Ink, fontSize = 14.sp, maxLines = 1, fontWeight = if (f.isDirectory) FontWeight.SemiBold else FontWeight.Normal)
                                Text(sizeText(f), color = InkDim, fontSize = 11.sp)
                            }
                            Text("⋮", color = Ink, fontSize = 22.sp, modifier = Modifier.clickable { menuTarget = f }.padding(horizontal = 10.dp))
                        }
                    }
                }
                LazyScrollbar(listState, color = Color(0x9914263F))
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    val mt = menuTarget
    if (mt != null) {
        AppDialog(title = mt.name, onDismiss = { menuTarget = null }, dismissText = "Tutup") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Ubah nama", Modifier.weight(1f), icon = Ic.EDIT, primary = true) { target = mt; prompt = "rename"; menuTarget = null }
                PillButton("Hapus", Modifier.weight(1f), icon = Ic.TRASH, primary = true) { delTarget = mt; menuTarget = null }
            }
        }
    }

    val p = prompt
    if (p != null) {
        val title = when (p) { "file" -> "File baru"; "folder" -> "Folder baru"; else -> "Ubah nama" }
        var v by remember(p, target) { mutableStateOf(if (p == "rename") target?.name ?: "" else "") }
        AppDialog(
            title = title,
            onDismiss = { prompt = null },
            confirmText = "OK",
            onConfirm = {
                val name = v.trim()
                prompt = null
                if (name.isNotEmpty() && !name.contains('/')) {
                    try {
                        when (p) {
                            "file" -> File(dir, name).createNewFile()
                            "folder" -> File(dir, name).mkdirs()
                            else -> target?.let { it.renameTo(File(it.parentFile, name)) }
                        }
                    } catch (e: Throwable) {
                        toast(ctx, "Gagal: ${e.message}")
                    }
                    version++
                }
            }
        ) { GField(v, { v = it }) }
    }

    val dt = delTarget
    if (dt != null) {
        AppDialog(
            title = "Hapus ${dt.name}?",
            onDismiss = { delTarget = null },
            confirmText = "Hapus",
            danger = true,
            onConfirm = { dt.deleteRecursively(); delTarget = null; version++ }
        ) { Text(if (dt.isDirectory) "Folder beserta isinya akan dihapus." else "File akan dihapus.", color = Ink, fontSize = 14.sp) }
    }
}
