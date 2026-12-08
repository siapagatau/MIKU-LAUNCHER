package com.termux.miku

import android.content.Context
import com.termux.R
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Latar aplikasi. Bawaan = res/drawable-nodpi/bg_default.jpg (padang rumput + langit). Pengguna bisa menggantinya dari
 * dalam aplikasi (Latar -> Pilih dari galeri); gambar disalin ke penyimpanan app, jadi tetap ada walau berkas aslinya dihapus.
 * [blurred] = versi sangat kabur untuk efek kaca (frosted glass) pada panel.
 */
object BackgroundState {
    private const val PREFS = "bg_prefs"
    private const val KEY_CUSTOM = "custom"
    private const val FILE = "bg_custom.jpg"
    private const val MAX_SIDE = 2400

    var image by mutableStateOf<Bitmap?>(null)
        private set
    var blurred by mutableStateOf<Bitmap?>(null)
        private set
    var isCustom by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val app = context.applicationContext
        scope.launch {
            try {
                val custom = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_CUSTOM, false)
                var bmp: Bitmap? = null
                if (custom) {
                    val f = File(app.filesDir, FILE)
                    if (f.isFile) bmp = BitmapFactory.decodeFile(f.path)
                }
                if (bmp != null) publish(bmp, true) else publish(decodeDefault(app), false)
            } catch (e: Throwable) {
                loaded = false
                error = e.message ?: e.javaClass.simpleName
            }
        }
    }

    /** Ganti latar dengan gambar pilihan pengguna. */
    fun setCustom(context: Context, uri: Uri) {
        val app = context.applicationContext
        busy = true; error = null
        scope.launch {
            try {
                val bmp = decodeUri(app, uri) ?: throw IllegalStateException("Gambar tidak bisa dibaca")
                FileOutputStream(File(app.filesDir, FILE)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_CUSTOM, true).apply()
                publish(bmp, true)
            } catch (e: Throwable) {
                error = e.message ?: e.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    /** Kembali ke latar bawaan. */
    fun resetDefault(context: Context) {
        val app = context.applicationContext
        busy = true; error = null
        scope.launch {
            try {
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_CUSTOM, false).apply()
                File(app.filesDir, FILE).delete()
                publish(decodeDefault(app), false)
            } catch (e: Throwable) {
                error = e.message ?: e.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    private fun publish(bmp: Bitmap, custom: Boolean) {
        val bl = makeBlur(bmp)
        blurred = bl
        image = bmp
        isCustom = custom
    }

    private fun decodeDefault(app: Context): Bitmap =
        BitmapFactory.decodeResource(app.resources, R.drawable.bg_default)
            ?: throw IllegalStateException("bg_default tidak terbaca")

    private fun decodeUri(app: Context, uri: Uri): Bitmap? {
        val cr = app.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val orient = try {
            cr.openInputStream(uri)?.use {
                android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
            } ?: android.media.ExifInterface.ORIENTATION_NORMAL
        } catch (_: Throwable) { android.media.ExifInterface.ORIENTATION_NORMAL }
        val deg = when (orient) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (deg != 0f) {
            val m = Matrix().apply { postRotate(deg) }
            val r = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (r !== bmp) bmp.recycle()
            bmp = r
        }
        return bmp
    }

    /** Kabur halus (frosted ringan): 360 px lebar + box-blur radius 4, 2 kali. Detail besar latar tetap terlihat. */
    private fun makeBlur(src: Bitmap): Bitmap {
        val w = 480
        val h = max(1, (w * src.height.toFloat() / src.width).toInt())
        val small = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        repeat(2) { boxBlur(px, w, h, 2) }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun boxBlur(px: IntArray, w: Int, h: Int, r: Int) {
        val tmp = IntArray(px.size)
        for (y in 0 until h) for (x in 0 until w) {
            var rs = 0; var gs = 0; var bs = 0; var n = 0
            for (k in -r..r) {
                val c = px[y * w + (x + k).coerceIn(0, w - 1)]
                rs += (c shr 16) and 255; gs += (c shr 8) and 255; bs += c and 255; n++
            }
            tmp[y * w + x] = (0xFF shl 24) or ((rs / n) shl 16) or ((gs / n) shl 8) or (bs / n)
        }
        for (y in 0 until h) for (x in 0 until w) {
            var rs = 0; var gs = 0; var bs = 0; var n = 0
            for (k in -r..r) {
                val c = tmp[(y + k).coerceIn(0, h - 1) * w + x]
                rs += (c shr 16) and 255; gs += (c shr 8) and 255; bs += c and 255; n++
            }
            px[y * w + x] = (0xFF shl 24) or ((rs / n) shl 16) or ((gs / n) shl 8) or (bs / n)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Latar + efek kaca

/** Ukuran area latar (px). Panel kaca memakainya untuk menggambar potongan latar kabur yang PAS di belakangnya. */
val LocalBackdropSize = compositionLocalOf { IntSize.Zero }

private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
// latar di dalam kaca: warna sedikit lebih hidup
private val vividPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
    colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(1.3f) })
}

/** Matriks "cover" (isi penuh, dipotong di tengah) untuk area [rw] x [rh]; digeser (-dx, -dy) agar sejajar dengan area induk. */
private fun coverMatrix(bw: Int, bh: Int, rw: Float, rh: Float, dx: Float, dy: Float): Matrix {
    val s = max(rw / bw, rh / bh)
    return Matrix().apply {
        postScale(s, s)
        postTranslate((rw - bw * s) / 2f - dx, (rh - bh * s) / 2f - dy)
    }
}

@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.fillMaxSize().background(SkyFallback).onSizeChanged { size = it }) {
        val img = BackgroundState.image
        if (img != null && size.width > 0) {
            Canvas(Modifier.fillMaxSize()) {
                drawIntoCanvas { c ->
                    c.nativeCanvas.drawBitmap(img, coverMatrix(img.width, img.height, size.width.toFloat(), size.height.toFloat(), 0f, 0f), bmpPaint)
                }
            }
        }
        CompositionLocalProvider(LocalBackdropSize provides size) { content() }
    }
}

/**
 * Panel kaca sederhana: potongan latar yang sudah kabur tepat di belakang panel + lapisan putih tipis + satu garis tepi tipis.
 * Tanpa bayangan, tanpa cincin pembiasan, tanpa kilap berlapis.
 */
@Composable
fun Modifier.glass(
    shape: Shape,
    tint: Color = GlassTint,
    borderColor: Color = GlassBorder,
    borderWidth: Dp = 1.dp
): Modifier {
    val root = LocalBackdropSize.current
    var pos by remember { mutableStateOf(Offset.Zero) }
    val blur = BackgroundState.blurred
    return this
        .onGloballyPositioned { pos = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            val rw = root.width.toFloat(); val rh = root.height.toFloat()
            if (blur != null && rw > 0f) {
                drawIntoCanvas { c ->
                    c.nativeCanvas.drawBitmap(blur, coverMatrix(blur.width, blur.height, rw, rh, pos.x, pos.y), vividPaint)
                }
            }
            drawRect(tint)
        }
        .border(borderWidth, borderColor, shape)
}
