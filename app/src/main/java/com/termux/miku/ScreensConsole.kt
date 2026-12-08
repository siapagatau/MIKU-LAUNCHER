package com.termux.miku

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val qrChars = "█▀▄▌▐ ▒░▓"

private fun looksLikeQr(line: String): Boolean {
    if (line.length < 12) return false
    var hit = 0
    for (c in line) if (qrChars.indexOf(c) >= 0) hit++
    return hit * 10 >= line.length * 9 && line.any { it == '█' || it == '▀' || it == '▄' }
}

@Composable
fun ConsoleScreen(host: HostActions) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val lines by BotRuntime.lines.collectAsState()
    val pairing by BotRuntime.pairing.collectAsState()
    val state by BotRuntime.state.collectAsState()
    val listState = rememberLazyListState()
    var follow by remember { mutableStateOf(true) }
    var input by remember { mutableStateOf("") }
    val fs = LSettings.fontSp

    LaunchedEffect(lines.size, lines.lastOrNull(), follow) {
        if (follow && lines.isNotEmpty()) listState.scrollToItem(lines.size - 1)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val code = pairing
        if (code != null && state != BotState.IDLE) PairingCard(code)

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Chip(
                if (follow) "Ikuti log: ON" else "Ikuti log: OFF",
                color = if (follow) Color.White else Ink,
                bg = if (follow) Ink else Color(0x4DFFFFFF)
            ) { follow = !follow }
            Chip("Salin semua") {
                clip.setText(AnnotatedString(lines.joinToString("\n")))
                toast(ctx, "Semua log disalin")
            }
            Chip("Salin 40 baris") {
                clip.setText(AnnotatedString(lines.takeLast(40).joinToString("\n")))
                toast(ctx, "40 baris terakhir disalin")
            }
            Chip("Teks −") { LSettings.setFontSp(ctx, fs - 1) }
            Chip("Ukuran $fs")
            Chip("Teks +") { LSettings.setFontSp(ctx, fs + 1) }
            Chip("Bersihkan") { BotRuntime.clearLog() }
            Chip("Terminal penuh") { host.openTerminal() }
        }

        Box2(Modifier.weight(1f)) {
            if (lines.isEmpty()) {
                Text(
                    "Belum ada output. Jalankan bot dari Beranda — log, kode pairing, dan QR akan tampil di sini.",
                    color = ConsoleFg.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.padding(14.dp)
                )
            } else {
                Box(Modifier.fillMaxSize()) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp)) {
                    items(lines.size) { i ->
                        val l = lines[i]
                        val qr = looksLikeQr(l)
                        Text(
                            l,
                            color = lineColor(l),
                            fontFamily = FontFamily.Monospace,
                            fontSize = fs.sp,
                            lineHeight = (fs + 3).sp,
                            softWrap = !qr,
                            maxLines = if (qr) 1 else Int.MAX_VALUE,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
                LazyScrollbar(listState)
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
            GField(input, { input = it }, Modifier.weight(1f), mono = true)
            Spacer(Modifier.width(8.dp))
            IconBtn(Ic.SEND, enabled = state != BotState.IDLE && input.isNotEmpty()) {
                if (!BotRuntime.sendInput(input)) toast(ctx, "Proses tidak menerima input")
                input = ""
            }
        }
    }
}

private fun lineColor(l: String): Color = when {
    l.startsWith("▌") -> Color(0xFF7DD3FC)
    l.contains("error", true) || l.contains("gagal", true) || l.contains("❌") -> Color(0xFFFF8A8A)
    l.contains("warn", true) -> Color(0xFFF5C26B)
    l.startsWith("›") -> Color(0xFF9AE6B4)
    else -> ConsoleFg
}

@Composable
private fun Box2(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ConsoleBg)
    ) { content() }
}
