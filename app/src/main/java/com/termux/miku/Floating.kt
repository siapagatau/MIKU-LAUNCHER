package com.termux.miku

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.DisplayMetrics
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import com.termux.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Ikon gambar sendiri untuk panel floating (tanpa emoji/glyph font, jadi sama di semua HP). */
private class GlyphView(ctx: Context, var kind: Int) : View(ctx) {
    companion object {
        const val PLAY = 0
        const val STOP = 1
        const val RESTART = 2
        const val OPEN = 3
        const val MIN = 4
        const val CLOSE = 5
        const val GRIP = 6
        const val LOGO = 7
    }

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }

    fun set(k: Int) {
        if (k != kind) { kind = k; invalidate() }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val s = min(w, h) * 0.26f
        stroke.strokeWidth = s * 0.34f
        when (kind) {
            PLAY -> {
                val p = Path()
                p.moveTo(cx - s * 0.7f, cy - s)
                p.lineTo(cx + s * 1.05f, cy)
                p.lineTo(cx - s * 0.7f, cy + s)
                p.close()
                c.drawPath(p, fill)
            }
            STOP -> c.drawRoundRect(RectF(cx - s * 0.9f, cy - s * 0.9f, cx + s * 0.9f, cy + s * 0.9f), s * 0.25f, s * 0.25f, fill)
            RESTART -> {
                val r = s * 1.05f
                c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -50f, 285f, false, stroke)
                val rad = Math.toRadians(235.0)
                val ex = cx + r * cos(rad).toFloat()
                val ey = cy + r * sin(rad).toFloat()
                val tx = -sin(rad).toFloat()
                val ty = cos(rad).toFloat()
                val nx = -ty
                val ny = tx
                val k = s * 0.55f
                val p = Path()
                p.moveTo(ex + tx * k * 1.1f, ey + ty * k * 1.1f)
                p.lineTo(ex + nx * k, ey + ny * k)
                p.lineTo(ex - nx * k, ey - ny * k)
                p.close()
                c.drawPath(p, fill)
            }
            OPEN -> {
                val a = s * 0.95f
                c.drawLine(cx + a, cy - a, cx + a, cy - a * 0.2f, stroke)
                c.drawLine(cx + a, cy - a, cx + a * 0.2f, cy - a, stroke)
                c.drawLine(cx + a, cy - a, cx + a * 0.1f, cy - a * 0.1f, stroke)
                c.drawLine(cx - a, cy + a, cx - a, cy + a * 0.2f, stroke)
                c.drawLine(cx - a, cy + a, cx - a * 0.2f, cy + a, stroke)
                c.drawLine(cx - a, cy + a, cx - a * 0.1f, cy + a * 0.1f, stroke)
            }
            MIN -> c.drawLine(cx - s, cy, cx + s, cy, stroke)
            CLOSE -> {
                c.drawLine(cx - s * 0.85f, cy - s * 0.85f, cx + s * 0.85f, cy + s * 0.85f, stroke)
                c.drawLine(cx + s * 0.85f, cy - s * 0.85f, cx - s * 0.85f, cy + s * 0.85f, stroke)
            }
            LOGO -> {
                // Cincin loading: busur 280 derajat, ekor memudar (sama dengan ikon aplikasi).
                val r = min(w, h) * 0.34f
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeWidth = min(w, h) * 0.13f
                    shader = SweepGradient(
                        cx, cy,
                        intArrayOf(0x33FFFFFF, 0x33FFFFFF, 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt()),
                        floatArrayOf(0f, 0.125f, 0.903f, 1f)
                    )
                }
                c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 45f, 280f, false, p)
            }
            GRIP -> {
                stroke.alpha = 190
                c.drawLine(cx + s, cy - s * 0.2f, cx - s * 0.2f, cy + s, stroke)
                c.drawLine(cx + s, cy + s * 0.55f, cx + s * 0.55f, cy + s, stroke)
                stroke.alpha = 255
            }
        }
    }
}

/**
 * Monitor floating, mengikuti rancangan VTUBER-FLOAT: panel dan bulatan adalah DUA jendela terpisah dengan ukuran
 * piksel tetap (tidak ada ukuran yang berubah saat buka/tutup, jadi tidak patah). Panel bisa digeser, diubah ukurannya,
 * dan selalu ditahan di dalam layar; bulatan 64 dp diam di tempat kamu melepasnya. Posisi panel dan bulatan diingat terpisah.
 */
class FloatingMonitorService : Service() {

    companion object {
        val running = MutableStateFlow(false)
        private const val ACTION_CLOSE = "com.termux.miku.FLOAT_CLOSE"
        private const val NOTIF_ID = 7102
        private const val BUBBLE_DP = 64
        private const val MIN_W_DP = 230
        private const val MIN_H_DP = 150
        private const val DEF_W_DP = 300
        private const val DEF_H_DP = 230
        private const val EDGE_MARGIN_DP = 6

        fun start(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, FloatingMonitorService::class.java))
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, FloatingMonitorService::class.java))
        }
    }

    private lateinit var wm: WindowManager
    private var panelView: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var bubbleView: FrameLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var snapAnimator: ValueAnimator? = null
    private val ui = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val panelJobs = mutableListOf<Job>()
    private var bubbleJob: Job? = null
    private var lastLines: List<String> = emptyList()

    // bagian panel yang diperbarui oleh pengumpul status
    private var pDot: View? = null
    private var pTitle: TextView? = null
    private var pBody: TextView? = null
    private var pFoot: TextView? = null
    private var pToggle: GlyphView? = null
    private var pOpen: GlyphView? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private val overlayFlags: Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

    @Suppress("DEPRECATION")
    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        LSettings.load(this)
    }

    private fun notification(): Notification {
        BotService.ensureChannel(this)
        val open = PendingIntent.getActivity(
            this, 10, Intent(this, LauncherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val close = PendingIntent.getService(
            this, 11, Intent(this, FloatingMonitorService::class.java).setAction(ACTION_CLOSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, BotService.CHANNEL)
            .setSmallIcon(R.drawable.ic_service_notification)
            .setContentTitle("Monitor floating aktif")
            .setContentText("Ketuk untuk membuka Miku Bot Launcher")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Tutup", close)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIF_ID, notification())
        if (intent?.action == ACTION_CLOSE) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (panelView == null && bubbleView == null) {
            if (LSettings.floatMin) showBubble() else showPanel()
            running.value = true
        }
        return START_NOT_STICKY
    }

    /** Layar diputar: tahan kedua jendela tetap di dalam layar. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        panelView?.post {
            val v = panelView ?: return@post
            val p = panelParams ?: return@post
            val a = usableArea()
            p.width = p.width.coerceAtMost(a.width())
            p.height = p.height.coerceAtMost(a.height())
            clampToScreen(p, p.width, p.height)
            try { wm.updateViewLayout(v, p) } catch (_: Throwable) {}
        }
        bubbleView?.post {
            val v = bubbleView ?: return@post
            val p = bubbleParams ?: return@post
            clampToScreen(p, p.width, p.height)
            try { wm.updateViewLayout(v, p) } catch (_: Throwable) {}
        }
    }

    override fun onDestroy() {
        snapAnimator?.cancel()
        ui.cancel()
        removePanel(false)
        removeBubble()
        running.value = false
        super.onDestroy()
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Batas layar

    private fun usableArea(): Rect {
        val margin = dp(EDGE_MARGIN_DP)
        val full: Rect
        var top = 0; var bottom = 0; var left = 0; var right = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = wm.maximumWindowMetrics
            full = Rect(metrics.bounds)
            try {
                val ins = metrics.windowInsets.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                left = ins.left; top = ins.top; right = ins.right; bottom = ins.bottom
            } catch (_: Throwable) {}
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            full = Rect(0, 0, dm.widthPixels, dm.heightPixels)
            val id = resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) top = resources.getDimensionPixelSize(id)
            val nid = resources.getIdentifier("navigation_bar_height", "dimen", "android")
            if (nid > 0) bottom = resources.getDimensionPixelSize(nid)
        }
        if (top == 0) {
            val id = resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) top = resources.getDimensionPixelSize(id)
        }
        return Rect(full.left + left + margin, full.top + top + margin, full.right - right - margin, full.bottom - bottom - margin)
    }

    private fun clampToScreen(p: WindowManager.LayoutParams, w: Int, h: Int) {
        val a = usableArea()
        p.x = p.x.coerceIn(a.left, max(a.left, a.right - w))
        p.y = p.y.coerceIn(a.top, max(a.top, a.bottom - h))
    }

    private fun excludeFromSystemGestures(v: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        v.addOnLayoutChangeListener { view, l, t, r, b, _, _, _, _ ->
            try { view.systemGestureExclusionRects = listOf(Rect(0, 0, r - l, b - t)) } catch (_: Throwable) {}
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Panel

    private fun panelBg(): GradientDrawable = GradientDrawable().apply {
        setColor(FloatBgDark.toArgb())
        cornerRadius = dp(20).toFloat()
        setStroke(dp(1), PadLineColor.toArgb())
    }

    private fun glyph(kind: Int, onClick: () -> Unit): GlyphView = GlyphView(this, kind).apply {
        layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
        setOnClickListener { onClick() }
    }

    private fun showPanel() {
        val area = usableArea()
        val minW = min(dp(MIN_W_DP), area.width())
        val minH = min(dp(MIN_H_DP), area.height())
        val w = (if (LSettings.floatW > 0) LSettings.floatW else dp(DEF_W_DP)).coerceIn(minW, area.width())
        val h = (if (LSettings.floatBodyH > 0) LSettings.floatBodyH else dp(DEF_H_DP)).coerceIn(minH, area.height())

        val dot = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { rightMargin = dp(8); leftMargin = dp(2) } }
        val title = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 13f; setTypeface(typeface, Typeface.BOLD); maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val toggle = glyph(GlyphView.PLAY) {
            if (BotRuntime.state.value == BotState.IDLE) BotService.start(this, LSettings.activeBot) else BotService.stop(this)
        }
        val restart = glyph(GlyphView.RESTART) { BotService.restart(this) }
        val open = glyph(GlyphView.OPEN) {
            startActivity(Intent(this, LauncherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        val minimize = glyph(GlyphView.MIN) { minimizeToBubble() }
        val close = glyph(GlyphView.CLOSE) { savePanelGeometry(); stopSelf() }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(dot); addView(title); addView(toggle); addView(restart); addView(open); addView(minimize); addView(close)
        }
        val body = TextView(this).apply {
            setTextColor(0xFFE6EDF3.toInt()); textSize = 9.5f; typeface = Typeface.MONOSPACE
            gravity = Gravity.BOTTOM
            setPadding(dp(4), dp(4), dp(4), dp(2))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val foot = TextView(this).apply {
            setTextColor(0xB3FFFFFF.toInt()); textSize = 10f; maxLines = 1
            setPadding(dp(4), 0, dp(4), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val grip = GlyphView(this, GlyphView.GRIP).apply { layoutParams = LinearLayout.LayoutParams(dp(30), dp(26)) }
        val footRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(foot); addView(grip)
        }
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = panelBg()
            setPadding(dp(10), dp(6), dp(6), dp(4))
            addView(header); addView(body); addView(footRow)
        }

        val p = WindowManager.LayoutParams(w, h, overlayType(), overlayFlags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = LSettings.floatX
            y = LSettings.floatY
        }
        clampToScreen(p, w, h)
        pDot = dot; pTitle = title; pBody = body; pFoot = foot; pToggle = toggle; pOpen = open
        panelView = view
        panelParams = p
        body.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> renderBody() }

        // transparan dulu supaya tidak berkedip sebelum animasi masuk
        view.alpha = 0f
        wm.addView(view, p)

        setupDrag(header, view, p, null) { savePanelGeometry() }
        setupDrag(title, view, p, null) { savePanelGeometry() }
        setupDrag(dot, view, p, null) { savePanelGeometry() }
        setupResize(grip, p, view)
        excludeFromSystemGestures(header)
        excludeFromSystemGestures(grip)

        panelJobs += ui.launch { BotRuntime.state.collect { refreshStatus(it) } }
        panelJobs += ui.launch { BotRuntime.lines.collect { lastLines = it; renderBody() } }
        panelJobs += ui.launch { BotRuntime.appForeground.collect { open.visibility = if (it) View.GONE else View.VISIBLE } }
        panelJobs += ui.launch {
            while (true) {
                val s = BotRuntime.state.value
                val up = if (s == BotState.RUNNING) fmtDuration(System.currentTimeMillis() - BotRuntime.startedAt.value) else "-"
                val mem = BotRuntime.memKb.value
                foot.text = "aktif $up | ${if (mem > 0) "${mem / 1024} MB" else "- MB"} | restart ${BotRuntime.restarts.value}"
                delay(1000)
            }
        }
        LSettings.setFloatMinimized(this, false)
        animateIn(view, view.width.takeIf { it > 0 } ?: w, h)
    }

    /** Masuk: memudar + membesar dari 92% ke 100% (jendela sudah berukuran final, jadi tidak ada relayout). */
    private fun animateIn(v: View, w: Int, h: Int) {
        v.pivotX = w / 2f
        v.pivotY = h / 2f
        v.scaleX = 0.92f
        v.scaleY = 0.92f
        v.alpha = 0f
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun removePanel(animated: Boolean) {
        panelJobs.forEach { it.cancel() }
        panelJobs.clear()
        val v = panelView
        panelView = null
        panelParams = null
        pDot = null; pTitle = null; pBody = null; pFoot = null; pToggle = null; pOpen = null
        if (v == null) return
        if (animated) {
            v.animate().alpha(0f).scaleX(0.92f).scaleY(0.92f).setDuration(110)
                .withEndAction { try { wm.removeView(v) } catch (_: Throwable) {} }.start()
        } else {
            try { wm.removeView(v) } catch (_: Throwable) {}
        }
    }

    private fun renderBody() {
        val body = pBody ?: return
        val lh = body.lineHeight.coerceAtLeast(1)
        val n = if (body.height > 0) ((body.height - dp(6)) / lh).coerceAtLeast(1) else 6
        body.text = lastLines.takeLast(n).joinToString("\n") { it.take(120) }
    }

    private fun refreshStatus(s: BotState) {
        val (name, _) = statusInfo(s)
        val col = statusColor(s)
        pDot?.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col) }
        pTitle?.text = (BotStore.get(BotRuntime.runningId.value) ?: BotStore.active())?.name?.let { "$it | $name" } ?: name
        pToggle?.set(if (s == BotState.IDLE) GlyphView.PLAY else GlyphView.STOP)
    }

    private fun statusColor(s: BotState): Int = when (s) {
        BotState.IDLE -> 0xFF8A8F98.toInt()
        BotState.RUNNING -> Good.toArgb()
        BotState.STOPPING -> Bad.toArgb()
        else -> 0xFFFFC857.toInt()
    }

    private fun savePanelGeometry() {
        val p = panelParams ?: return
        LSettings.setFloatPos(this, p.x, p.y)
        LSettings.setFloatSize(this, p.width, p.height)
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Bulatan (minimize)

    private fun showBubble() {
        val size = dp(BUBBLE_DP)
        val logo = GlyphView(this, GlyphView.LOGO).apply { layoutParams = FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER) }
        val dot = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(13), dp(13), Gravity.BOTTOM or Gravity.END).apply { rightMargin = dp(8); bottomMargin = dp(8) }
        }
        val view = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xF2111113.toInt())
                setStroke(dp(2), 0x66FFFFFF)
            }
            addView(logo); addView(dot)
        }
        val area = usableArea()
        val p = WindowManager.LayoutParams(size, size, overlayType(), overlayFlags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            if (LSettings.bubbleX >= 0 && LSettings.bubbleY >= 0) { x = LSettings.bubbleX; y = LSettings.bubbleY }
            else { x = area.right - size; y = LSettings.floatY }
        }
        clampToScreen(p, size, size)
        bubbleView = view
        bubbleParams = p
        view.alpha = 0f
        wm.addView(view, p)
        setupDrag(view, view, p, { restorePanelFromBubble() }) { LSettings.setBubblePos(this, p.x, p.y) }
        excludeFromSystemGestures(view)
        bubbleJob = ui.launch {
            BotRuntime.state.collect { s ->
                dot.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(statusColor(s)); setStroke(dp(2), 0xFF111113.toInt()) }
            }
        }
        LSettings.setFloatMinimized(this, true)
        animateIn(view, size, size)
    }

    private fun removeBubble() {
        snapAnimator?.cancel()
        bubbleJob?.cancel()
        bubbleJob = null
        bubbleView?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
        bubbleView = null
        bubbleParams = null
    }

    /** Minimize: bulatan kembali PERSIS ke posisi terakhirnya; belum pernah ada -> pojok panel. */
    private fun minimizeToBubble() {
        val p = panelParams ?: return
        savePanelGeometry()
        val size = dp(BUBBLE_DP)
        val bp = WindowManager.LayoutParams()
        if (LSettings.bubbleX >= 0 && LSettings.bubbleY >= 0) {
            bp.x = LSettings.bubbleX; bp.y = LSettings.bubbleY
        } else {
            val a = usableArea()
            val onRight = p.x + p.width / 2 >= (a.left + a.right) / 2
            val onBottom = p.y + p.height / 2 >= (a.top + a.bottom) / 2
            bp.x = if (onRight) p.x + p.width - size else p.x
            bp.y = if (onBottom) p.y + p.height - size else p.y
        }
        clampToScreen(bp, size, size)
        LSettings.setBubblePos(this, bp.x, bp.y)
        removePanel(true)
        showBubble()
    }

    /** Buka lagi: panel muncul di sekitar bulatan (pojok yang sama), lalu dijaga tetap di dalam layar. */
    private fun restorePanelFromBubble() {
        val bp = bubbleParams ?: return
        val a = usableArea()
        val size = dp(BUBBLE_DP)
        val w = (if (LSettings.floatW > 0) LSettings.floatW else dp(DEF_W_DP)).coerceIn(min(dp(MIN_W_DP), a.width()), a.width())
        val h = (if (LSettings.floatBodyH > 0) LSettings.floatBodyH else dp(DEF_H_DP)).coerceIn(min(dp(MIN_H_DP), a.height()), a.height())
        val onRight = bp.x + size / 2 >= (a.left + a.right) / 2
        val onBottom = bp.y + size / 2 >= (a.top + a.bottom) / 2
        LSettings.setFloatPos(this, if (onRight) bp.x + size - w else bp.x, if (onBottom) bp.y + size - h else bp.y)
        LSettings.setBubblePos(this, bp.x, bp.y)
        removeBubble()
        showPanel()
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Sentuhan: geser (ambang touch slop) dan ubah ukuran

    private fun setupDrag(
        handle: View, target: View, params: WindowManager.LayoutParams,
        onTap: (() -> Unit)?, onRelease: () -> Unit
    ) {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var dragging = false
        handle.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    ix = params.x; iy = params.y; tx = e.rawX; ty = e.rawY; dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - tx
                    val dy = e.rawY - ty
                    if (!dragging && hypot(dx.toDouble(), dy.toDouble()) > slop) dragging = true
                    if (dragging) {
                        params.x = ix + dx.toInt()
                        params.y = iy + dy.toInt()
                        clampToScreen(params, params.width, params.height)
                        try { wm.updateViewLayout(target, params) } catch (_: Throwable) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) onRelease() else onTap?.invoke()
                    v.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (dragging) onRelease()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupResize(handle: View, params: WindowManager.LayoutParams, target: View) {
        var iw = 0; var ih = 0; var tx = 0f; var ty = 0f
        val minW = dp(MIN_W_DP)
        val minH = dp(MIN_H_DP)
        handle.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    iw = params.width; ih = params.height; tx = e.rawX; ty = e.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val a = usableArea()
                    val maxW = max(minW, a.right - params.x)
                    val maxH = max(minH, a.bottom - params.y)
                    params.width = (iw + (e.rawX - tx).toInt()).coerceIn(minW, maxW)
                    params.height = (ih + (e.rawY - ty).toInt()).coerceIn(minH, maxH)
                    try { wm.updateViewLayout(target, params) } catch (_: Throwable) {}
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    savePanelGeometry()
                    v.performClick()
                    true
                }
                else -> false
            }
        }
    }
}
