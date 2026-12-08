package com.termux.miku

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.OutputStream

/** Lokasi penting. Semua bot disimpan di HOME Termux (bukan penyimpanan internal HP) supaya `npm i` berhasil. */
object MikuPaths {
    val home: File get() = File(TermuxConstants.TERMUX_HOME_DIR_PATH)
    val prefix: File get() = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH)
    val tmp: File get() = File(TermuxConstants.TERMUX_TMP_PREFIX_DIR_PATH)
    val botsDir: File get() = File(home, "miku-bots")
    val bash: File get() = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "bash")
    fun bootstrapReady(): Boolean = bash.exists()
}

val ID_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")

data class RepoEntry(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val zipUrl: String
)

data class InstalledBot(
    val id: String,
    val name: String,
    val version: String,
    val source: String,
    val rootRel: String,
    val dir: File
) {
    val root: File get() = if (rootRel.isEmpty()) dir else File(dir, rootRel)
}

enum class BotState { IDLE, PREPARING, RUNNING, WAITING_RESTART, STOPPING }

/** Pengaturan launcher (disimpan di SharedPreferences, dipantau Compose). */
object LSettings {
    private const val NAME = "miku_launcher"

    var activeBot by mutableStateOf<String?>(null)
        private set
    var autoRestart by mutableStateOf(true)
        private set
    var autoReload by mutableStateOf(true)
        private set
    var bootStart by mutableStateOf(false)
        private set
    var repoUrl by mutableStateOf("")
        private set
    var fontSp by mutableStateOf(11)
        private set
    var floatX by mutableStateOf(24)
        private set
    var floatY by mutableStateOf(200)
        private set
    var bubbleX by mutableStateOf(-1)
        private set
    var bubbleY by mutableStateOf(-1)
        private set
    var floatW by mutableStateOf(0)
        private set
    var floatBodyH by mutableStateOf(0)
        private set
    var floatMin by mutableStateOf(false)
        private set

    private var loaded = false

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        val p = sp(c)
        activeBot = p.getString("active", null)
        autoRestart = p.getBoolean("autoRestart", true)
        autoReload = p.getBoolean("autoReload", true)
        bootStart = p.getBoolean("bootStart", false)
        repoUrl = p.getString("repoUrl", "") ?: ""
        fontSp = p.getInt("fontSp", 11)
        floatX = p.getInt("floatX", 24)
        floatY = p.getInt("floatY", 200)
        bubbleX = p.getInt("bubbleX", -1)
        bubbleY = p.getInt("bubbleY", -1)
        floatW = p.getInt("floatW", 0)
        floatBodyH = p.getInt("floatBodyH", 0)
        floatMin = p.getBoolean("floatMin", false)
    }

    fun setActive(c: Context, v: String?) { activeBot = v; sp(c).edit().putString("active", v).apply() }
    fun setAutoRestart(c: Context, v: Boolean) { autoRestart = v; sp(c).edit().putBoolean("autoRestart", v).apply() }
    fun setAutoReload(c: Context, v: Boolean) { autoReload = v; sp(c).edit().putBoolean("autoReload", v).apply() }
    fun setBootStart(c: Context, v: Boolean) { bootStart = v; sp(c).edit().putBoolean("bootStart", v).apply() }
    fun setRepoUrl(c: Context, v: String) { repoUrl = v.trim(); sp(c).edit().putString("repoUrl", v.trim()).apply() }
    fun setFontSp(c: Context, v: Int) { fontSp = v.coerceIn(7, 18); sp(c).edit().putInt("fontSp", fontSp).apply() }
    fun setFloatMinimized(c: Context, v: Boolean) {
        floatMin = v
        sp(c).edit().putBoolean("floatMin", v).apply()
    }
    fun setBubblePos(c: Context, x: Int, y: Int) {
        bubbleX = x; bubbleY = y
        sp(c).edit().putInt("bubbleX", x).putInt("bubbleY", y).apply()
    }
    fun setFloatSize(c: Context, w: Int, bodyH: Int) {
        floatW = w; floatBodyH = bodyH
        sp(c).edit().putInt("floatW", w).putInt("floatBodyH", bodyH).apply()
    }
    fun setFloatPos(c: Context, x: Int, y: Int) {
        floatX = x; floatY = y
        sp(c).edit().putInt("floatX", x).putInt("floatY", y).apply()
    }
}

/** Daftar bot terpasang: tiap folder di ~/miku-bots/<id>/ yang punya `.miku.json`. */
object BotStore {
    val bots = mutableStateListOf<InstalledBot>()

    fun reload() {
        val out = ArrayList<InstalledBot>()
        MikuPaths.botsDir.listFiles()?.sortedBy { it.name }?.forEach { d ->
            if (!d.isDirectory) return@forEach
            val m = File(d, ".miku.json")
            if (!m.isFile) return@forEach
            try {
                val j = JSONObject(m.readText())
                out.add(
                    InstalledBot(
                        id = d.name,
                        name = j.optString("name", d.name).ifBlank { d.name },
                        version = j.optString("version", ""),
                        source = j.optString("source", ""),
                        rootRel = j.optString("root", ""),
                        dir = d
                    )
                )
            } catch (_: Throwable) {
            }
        }
        bots.clear()
        bots.addAll(out)
    }

    fun get(id: String?): InstalledBot? = if (id == null) null else bots.firstOrNull { it.id == id }

    /** Bot yang sedang dipilih; kalau belum ada, ambil yang pertama. */
    fun active(): InstalledBot? = get(LSettings.activeBot) ?: bots.firstOrNull()

    fun writeMeta(bot: InstalledBot) {
        val j = JSONObject()
        j.put("id", bot.id); j.put("name", bot.name); j.put("version", bot.version)
        j.put("source", bot.source); j.put("root", bot.rootRel)
        File(bot.dir, ".miku.json").writeText(j.toString(2))
    }
}

/** Penampung log: karakter mentah dari proses -> baris (mendukung \r seperti bar progres npm). */
class LogBuffer(private val max: Int = 3000) {
    private val lock = Any()
    private val q = ArrayDeque<String>()
    private val cur = StringBuilder()
    private var cr = false
    @Volatile var dirty = false

    fun feed(chunk: CharArray, n: Int) {
        synchronized(lock) {
            for (i in 0 until n) {
                val c = chunk[i]
                when (c) {
                    '\n' -> commit()
                    '\r' -> cr = true
                    else -> {
                        if (cr) { cur.setLength(0); cr = false }
                        cur.append(c)
                    }
                }
            }
            dirty = true
        }
    }

    private fun commit() {
        q.addLast(stripAnsi(cur.toString()))
        cur.setLength(0)
        cr = false
        while (q.size > max) q.removeFirst()
    }

    fun appendLine(s: String) {
        synchronized(lock) {
            if (cur.isNotEmpty()) commit()
            q.addLast(s)
            while (q.size > max) q.removeFirst()
            dirty = true
        }
    }

    fun clear() {
        synchronized(lock) { q.clear(); cur.setLength(0); cr = false; dirty = true }
    }

    fun snapshot(): List<String> = synchronized(lock) {
        val l = ArrayList<String>(q.size + 1)
        l.addAll(q)
        if (cur.isNotEmpty()) l.add(stripAnsi(cur.toString()))
        l
    }

    companion object {
        private val ANSI = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]|\u001B\\][^\u0007]*\u0007|\u001B[()][A-Za-z0-9]")
        fun stripAnsi(s: String): String = ANSI.replace(s, "")
    }
}

/** Keadaan bersama (UI, service, floating) di dalam satu proses. */
object BotRuntime {
    val state = MutableStateFlow(BotState.IDLE)
    val runningId = MutableStateFlow<String?>(null)
    val lines = MutableStateFlow<List<String>>(emptyList())
    val task = MutableStateFlow<String?>(null)          // teks tugas (menyiapkan / mengunduh)
    val taskProgress = MutableStateFlow(-1f)            // 0..1, -1 = tak tentu
    val restarts = MutableStateFlow(0)
    val startedAt = MutableStateFlow(0L)
    val memKb = MutableStateFlow(0L)
    val pairing = MutableStateFlow<String?>(null)
    val appForeground = MutableStateFlow(false)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    internal val log = LogBuffer()
    @Volatile internal var stdin: OutputStream? = null

    private val PAIR = Regex("(?i)(pairing|kode|code)[^A-Za-z0-9]{0,12}([A-Z0-9]{4}-?[A-Z0-9]{4})\\b")

    init {
        scope.launch {
            while (true) {
                delay(150)
                if (log.dirty) {
                    log.dirty = false
                    val snap = log.snapshot()
                    lines.value = snap
                    detectPairing(snap)
                }
            }
        }
    }

    private fun detectPairing(snap: List<String>) {
        var i = snap.size - 1
        val stop = (snap.size - 60).coerceAtLeast(0)
        while (i >= stop) {
            val m = PAIR.find(snap[i])
            if (m != null) {
                val code = m.groupValues[2]
                if (code.any { it.isDigit() } || code.contains('-')) { pairing.value = code; return }
            }
            i--
        }
    }

    fun info(msg: String) = log.appendLine("▌ $msg")

    fun clearLog() { log.clear(); pairing.value = null }

    fun sendInput(text: String): Boolean {
        val o = stdin ?: return false
        return try {
            o.write((text + "\n").toByteArray())
            o.flush()
            log.appendLine("› $text")
            true
        } catch (_: Throwable) { false }
    }

    val isBusy: Boolean get() = state.value != BotState.IDLE
}


/** Status sistem yang perlu terlihat jelas di UI. */
object SysState {
    var batteryOk by mutableStateOf(false)
        private set

    fun refresh(ctx: Context) {
        batteryOk = try {
            if (Build.VERSION.SDK_INT < 23) true else {
                val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
                pm.isIgnoringBatteryOptimizations(ctx.packageName)
            }
        } catch (_: Throwable) { false }
    }
}
