package com.termux.miku

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Amber = Color(0xFFF5A524)
val ConsoleBg = Color(0xF2111113)
val ConsoleFg = Color(0xFFE6EDF3)

enum class Ic {
    HOME, BOX, TERM, FOLDER, SLIDERS, PLAY, STOP, RESTART, FLOAT, COPY, SAVE, TRASH, PLUS, BACK, CLOSE,
    SEND, DOWNLOAD, CODE, CHECK, FILE, BOLT, EDIT, IMAGE
}

/** Ikon digambar sendiri (tanpa pustaka ikon) pada kotak 24 x 24, gaya sama dengan proyek VTUBER-FLOAT. */
@Composable
fun Ico(kind: Ic, tint: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val st = Stroke(width = 1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(tint, p(x1, y1), p(x2, y2), strokeWidth = 1.9f * u, cap = StrokeCap.Round)
        fun poly(close: Boolean, fill: Boolean, vararg pts: Float) {
            val path = Path()
            path.moveTo(pts[0] * u, pts[1] * u)
            var i = 2
            while (i + 1 < pts.size) { path.lineTo(pts[i] * u, pts[i + 1] * u); i += 2 }
            if (close) path.close()
            drawPath(path, tint, style = if (fill) Fill else st)
        }
        when (kind) {
            Ic.HOME -> {
                poly(false, false, 3f, 11f, 12f, 3f, 21f, 11f)
                poly(false, false, 5f, 10f, 5f, 21f, 19f, 21f, 19f, 10f)
            }
            Ic.BOX -> {
                poly(true, false, 12f, 3f, 20f, 7.5f, 20f, 16.5f, 12f, 21f, 4f, 16.5f, 4f, 7.5f)
                poly(false, false, 4f, 7.5f, 12f, 12f, 20f, 7.5f)
                line(12f, 12f, 12f, 21f)
            }
            Ic.TERM -> {
                drawRoundRect(tint, p(3f, 4f), Size(18f * u, 16f * u), CornerRadius(3f * u), style = st)
                poly(false, false, 7f, 9f, 10f, 12f, 7f, 15f)
                line(12f, 15f, 17f, 15f)
            }
            Ic.FOLDER -> poly(true, false, 3f, 6f, 9f, 6f, 11f, 9f, 21f, 9f, 21f, 19f, 3f, 19f)
            Ic.SLIDERS -> {
                line(4f, 7f, 20f, 7f)
                line(4f, 17f, 20f, 17f)
                drawCircle(tint, 2.6f * u, p(9f, 7f))
                drawCircle(tint, 2.6f * u, p(15f, 17f))
            }
            Ic.PLAY -> poly(true, true, 7f, 4f, 20f, 12f, 7f, 20f)
            Ic.STOP -> drawRoundRect(tint, p(6f, 6f), Size(12f * u, 12f * u), CornerRadius(2f * u))
            Ic.RESTART -> {
                val cx = 12f
                val cy = 12f
                val r = 7.2f
                drawArc(tint, -50f, 285f, false, p(cx - r, cy - r), Size(2f * r * u, 2f * r * u), style = st)
                val rad = Math.toRadians((-50f + 285f).toDouble())
                val ex = cx + r * cos(rad).toFloat()
                val ey = cy + r * sin(rad).toFloat()
                val tx = -sin(rad).toFloat()
                val ty = cos(rad).toFloat()
                val nx = -ty
                val ny = tx
                val head = Path()
                head.moveTo((ex + tx * 3.6f) * u, (ey + ty * 3.6f) * u)
                head.lineTo((ex + nx * 3.3f) * u, (ey + ny * 3.3f) * u)
                head.lineTo((ex - nx * 3.3f) * u, (ey - ny * 3.3f) * u)
                head.close()
                drawPath(head, tint, style = Fill)
            }
            Ic.FLOAT -> {
                drawRoundRect(tint, p(3f, 5f), Size(18f * u, 14f * u), CornerRadius(3f * u), style = st)
                drawRoundRect(tint, p(11.5f, 11.5f), Size(7f * u, 5.5f * u), CornerRadius(1.5f * u))
            }
            Ic.COPY -> {
                drawRoundRect(tint, p(9f, 9f), Size(11f * u, 11f * u), CornerRadius(2.5f * u), style = st)
                poly(false, false, 15f, 9f, 15f, 5f, 5f, 5f, 5f, 15f, 9f, 15f)
            }
            Ic.SAVE -> {
                poly(true, false, 5f, 4f, 16f, 4f, 20f, 8f, 20f, 20f, 5f, 20f)
                poly(false, false, 8f, 4f, 8f, 9f, 15f, 9f, 15f, 4f)
                poly(false, false, 8f, 20f, 8f, 14f, 16f, 14f, 16f, 20f)
            }
            Ic.TRASH -> {
                line(4f, 7f, 20f, 7f)
                poly(false, false, 6f, 7f, 7f, 20f, 17f, 20f, 18f, 7f)
                poly(false, false, 9f, 7f, 9f, 4f, 15f, 4f, 15f, 7f)
            }
            Ic.PLUS -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            Ic.BACK -> poly(false, false, 14f, 5f, 7f, 12f, 14f, 19f)
            Ic.CLOSE -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            Ic.SEND -> poly(true, false, 3f, 11f, 21f, 3f, 14f, 21f, 11f, 13f)
            Ic.DOWNLOAD -> {
                line(12f, 4f, 12f, 15f)
                poly(false, false, 7f, 10f, 12f, 15f, 17f, 10f)
                line(5f, 20f, 19f, 20f)
            }
            Ic.CODE -> {
                poly(false, false, 9f, 7f, 4f, 12f, 9f, 17f)
                poly(false, false, 15f, 7f, 20f, 12f, 15f, 17f)
            }
            Ic.CHECK -> poly(false, false, 5f, 12.5f, 10f, 17.5f, 19f, 7f)
            Ic.FILE -> {
                poly(true, false, 6f, 3f, 14f, 3f, 19f, 8f, 19f, 21f, 6f, 21f)
                poly(false, false, 14f, 3f, 14f, 8f, 19f, 8f)
            }
            Ic.BOLT -> poly(true, true, 13f, 3f, 5f, 13f, 11f, 13f, 10f, 21f, 19f, 10f, 13f, 10f)
            Ic.IMAGE -> {
                drawRoundRect(tint, p(3f, 4f), Size(18f * u, 16f * u), CornerRadius(3f * u), style = st)
                drawCircle(tint, 1.8f * u, p(9f, 10f))
                poly(false, false, 4f, 19f, 10f, 13.5f, 14f, 17f, 16.5f, 14.5f, 20f, 18f)
            }
            Ic.EDIT -> {
                poly(true, false, 4f, 20f, 5f, 15f, 16f, 4f, 20f, 8f, 9f, 19f)
                line(14f, 6f, 18f, 10f)
            }
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    tint: Color = GlassTint,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(radius), tint = tint)
            .padding(14.dp),
        content = content
    )
}

@Composable
fun PillButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: Ic? = null,
    primary: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    // Seperti VTUBER-FLOAT: tombol utama = navy (Ink) + teks putih; tombol biasa = kaca putih tipis + teks navy.
    val strong = primary || danger
    val bg = when {
        !enabled -> Color(0x2614263F)
        strong -> Ink
        else -> Color(0x4DFFFFFF)
    }
    val fg = when {
        !enabled -> Color(0x6614263F)
        strong -> Color.White
        else -> Ink
    }
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Ico(icon, fg, Modifier.size(if (compact) 15.dp else 17.dp))
            Spacer(Modifier.width(if (compact) 5.dp else 7.dp))
        }
        Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

@Composable
fun IconBtn(icon: Ic, modifier: Modifier = Modifier, tint: Color = Ink, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0x4DFFFFFF))
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Ico(icon, if (enabled) tint else tint.copy(alpha = 0.35f), Modifier.size(18.dp))
    }
}

@Composable
fun Chip(
    text: String,
    color: Color = Ink,
    bg: Color = Color(0x4DFFFFFF),
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(50)
    var m = modifier.clip(shape).background(bg).border(1.dp, if (bg == Ink) Ink else CardStroke, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Text(
        text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = m.padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), color = InkDim, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp)
    )
}

@Composable
fun RowDivider(start: Dp = 50.dp) {
    Box(Modifier.fillMaxWidth().padding(start = start).height(1.dp).background(HairlineInk))
}

@Composable
fun IconChip(icon: Ic, active: Boolean, size: Dp = 38.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(if (active) Ink else ChipOff),
        contentAlignment = Alignment.Center
    ) { Ico(icon, if (active) Color.White else Ink, Modifier.size(size * 0.55f)) }
}

/** Tab segmen: yang terpilih navy + teks putih (sama dengan Setelan VTUBER-FLOAT). */
@Composable
fun SegmentedTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(modifier.fillMaxWidth().clip(shape).background(Color(0x33FFFFFF)).border(1.dp, CardStroke, shape).padding(4.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).clip(shape).background(if (on) Ink else Color.Transparent)
                    .clickable { onSelect(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = if (on) Color.White else Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
fun GField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    mono: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboard: KeyboardType = KeyboardType.Text
) {
    Column(modifier) {
        if (label != null) {
            Text(label, color = InkDim, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
        }
        val shape = RoundedCornerShape(16.dp)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else minLines,
            textStyle = TextStyle(
                color = Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
            ),
            cursorBrush = SolidColor(Ink),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(CardFill)
                .border(1.dp, CardStroke, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}

/** Baris saklar: seluruh baris bisa diketuk; ikon-bulat (menyala = navy), judul tebal, keterangan kecil. */
@Composable
fun SwitchRow(title: String, desc: String?, checked: Boolean, icon: Ic? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            IconChip(icon, checked)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (desc != null) Text(desc, color = InkDim, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 1.dp))
        }
        Spacer(Modifier.width(14.dp))
        GlassSwitch(checked, onChange)
    }
}

/** Item dock: yang aktif = pil navy + ikon/teks putih (selaras dengan tab segmen). */
@Composable
fun RowScope.DockItem(icon: Ic, label: String, active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .weight(1f)
            .clip(shape)
            .background(if (active) Ink else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Ico(icon, if (active) Color.White else Ink, Modifier.size(22.dp))
        Text(label, color = if (active) Color.White else InkDim, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

fun fmtDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, sec) else String.format("%02d:%02d", m, sec)
}

@Composable
fun GlassSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    // 52 x 32, bulatan 24: jarak ke tepi 4 dp di semua sisi. Warna = Ink (sama dengan Switch di VTUBER-FLOAT).
    val x by animateDpAsState(if (checked) 24.dp else 4.dp, label = "switch")
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .size(width = 52.dp, height = 32.dp)
            .clip(shape)
            .background(if (checked) Ink else Color(0x4D14263F))
            .clickable { onChange(!checked) }
    ) {
        Box(Modifier.offset(x = x, y = 4.dp).size(24.dp).clip(CircleShape).background(Color.White))
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Dialog kaca. Digambar di dalam pohon komposisi utama (lewat DialogHost di akar layar) supaya efek kaca bisa
// mengambil latar aplikasi, persis seperti BottomSheet di VTUBER-FLOAT. Ketuk area luar / Kembali = tutup.

class DialogSpec(
    val title: String,
    val onDismiss: () -> Unit,
    val confirmText: String?,
    val onConfirm: (() -> Unit)?,
    val dismissText: String,
    val content: @Composable ColumnScope.() -> Unit
)

object DialogLayer {
    var spec by mutableStateOf<DialogSpec?>(null)
}

@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    dismissText: String = "Batal",
    @Suppress("UNUSED_PARAMETER") danger: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val spec = DialogSpec(title, onDismiss, confirmText, onConfirm, dismissText, content)
    SideEffect { DialogLayer.spec = spec }
    DisposableEffect(Unit) { onDispose { DialogLayer.spec = null } }
}

/** Taruh SATU kali di akar layar (di dalam AppBackground), di atas semua konten. */
@Composable
fun DialogHost() {
    val spec = DialogLayer.spec ?: return
    androidx.activity.compose.BackHandler(onBack = spec.onDismiss)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(180), label = "dialog")
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.22f * a))
            .pointerInput(Unit) { detectTapGestures { spec.onDismiss() } }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .alpha(a)
                .glass(RoundedCornerShape(28.dp), tint = Color(0x73FFFFFF))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Text(spec.title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
            Spacer(Modifier.height(12.dp))
            spec.content(this)
            Spacer(Modifier.height(18.dp))
            // Tombol selalu simetris: lebar sama kiri-kanan.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(spec.dismissText, Modifier.weight(1f)) { spec.onDismiss() }
                if (spec.confirmText != null && spec.onConfirm != null) {
                    PillButton(spec.confirmText, Modifier.weight(1f), primary = true) { spec.onConfirm.invoke() }
                }
            }
        }
    }
}

@Composable
private fun rememberBarAlpha(active: Boolean, dragging: Boolean): Float {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(active, dragging) {
        if (active || dragging) show = true else { delay(900); show = false }
    }
    val a by animateFloatAsState(if (show) 1f else 0f, tween(if (show) 120 else 450), label = "bar")
    return a
}

/**
 * Batang scroll. Seretan bersifat RELATIF: jari boleh memegang bagian mana pun (tengah/ujung) tanpa lompatan,
 * batang bergerak sejauh jari bergerak. [onScrollTo] menerima posisi 0..1 sepanjang lintasan batang.
 */
@Composable
private fun BoxScope.BarThumb(
    alpha: Float, fraction: Float, pos: Float, color: Color,
    onScrollTo: (Float) -> Unit, onDragging: (Boolean) -> Unit
) {
    val curPos by rememberUpdatedState(pos)
    val curFraction by rememberUpdatedState(fraction)
    var base by remember { mutableStateOf(0f) }
    BoxWithConstraints(
        Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .width(22.dp)
            .then(
                if (alpha > 0.3f) Modifier.pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { base = curPos; onDragging(true) },
                        onDragEnd = { onDragging(false) },
                        onDragCancel = { onDragging(false) }
                    ) { change, dragAmount ->
                        change.consume()
                        val track = (size.height * (1f - curFraction)).coerceAtLeast(1f)
                        base = (base + dragAmount / track).coerceIn(0f, 1f)
                        onScrollTo(base)
                    }
                } else Modifier
            )
    ) {
        val th = maxHeight * fraction
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(y = (maxHeight - th) * pos)
                .padding(end = 3.dp)
                .width(4.dp)
                .height(th)
                .alpha(alpha)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
    }
}

/** Scrollbar untuk LazyColumn: hanya tampil saat menggulung / diseret, lalu memudar. */
@Composable
fun BoxScope.LazyScrollbar(state: LazyListState, color: Color = Color(0xB3FFFFFF)) {
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    val alpha = rememberBarAlpha(state.isScrollInProgress, dragging)
    val info = state.layoutInfo
    val total = info.totalItemsCount
    val visible = info.visibleItemsInfo.size
    if (alpha <= 0.01f || total == 0 || visible == 0 || visible >= total) return
    val fraction = (visible.toFloat() / total).coerceIn(0.07f, 1f)
    val pos = (state.firstVisibleItemIndex.toFloat() / (total - visible).coerceAtLeast(1)).coerceIn(0f, 1f)
    BarThumb(alpha, fraction, pos, color, { f -> scope.launch { state.scrollToItem((f * (total - visible)).toInt()) } }, { dragging = it })
}

/** Scrollbar untuk konten verticalScroll(ScrollState): hanya tampil saat menggulung / diseret. */
@Composable
fun BoxScope.ScrollStateBar(state: ScrollState, color: Color = Color(0xB3FFFFFF)) {
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    val alpha = rememberBarAlpha(state.isScrollInProgress, dragging)
    if (alpha <= 0.01f || state.maxValue <= 0 || state.maxValue == Int.MAX_VALUE) return
    BoxWithConstraints(Modifier.matchParentSize()) {
        val viewport = constraints.maxHeight.toFloat()
        val fraction = (viewport / (viewport + state.maxValue)).coerceIn(0.07f, 1f)
        val pos = state.value.toFloat() / state.maxValue
        BarThumb(alpha, fraction, pos, color, { f -> scope.launch { state.scrollTo((f * state.maxValue).toInt()) } }, { dragging = it })
    }
}
