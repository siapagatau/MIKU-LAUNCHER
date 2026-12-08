package com.termux.miku

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.system.Os
import android.system.OsConstants
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.termux.R
import com.termux.shared.termux.shell.command.environment.TermuxShellEnvironment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStreamReader

/** Membaca pohon proses lewat /proc (untuk mematikan bot beserta anak-anaknya & mengukur memori). */
object ProcTree {
    fun descendants(root: Int): List<Int> {
        val children = HashMap<Int, MutableList<Int>>()
        File("/proc").listFiles()?.forEach { f ->
            val pid = f.name.toIntOrNull() ?: return@forEach
            try {
                val stat = File(f, "stat").readText()
                val rp = stat.lastIndexOf(')')
                if (rp < 0) return@forEach
                val rest = stat.substring(rp + 2).split(' ')
                val ppid = rest[1].toInt()
                children.getOrPut(ppid) { ArrayList() }.add(pid)
            } catch (_: Throwable) {
            }
        }
        val out = ArrayList<Int>()
        val stack = ArrayList<Int>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val p = stack.removeAt(stack.size - 1)
            out.add(p)
            children[p]?.let { stack.addAll(it) }
        }
        return out
    }

    fun rssKb(pid: Int): Long = try {
        File("/proc/$pid/status").readLines().firstOrNull { it.startsWith("VmRSS:") }
            ?.filter { it.isDigit() }?.toLongOrNull() ?: 0L
    } catch (_: Throwable) { 0L }

    fun signal(pids: List<Int>, sig: Int) {
        for (p in pids.asReversed()) {
            try { Os.kill(p, sig) } catch (_: Throwable) {}
        }
    }
}

/** Menjalankan perintah shell di lingkungan Termux (PREFIX/HOME/PATH yang benar), output -> log. */
object Shell {
    @Volatile private var current: Process? = null
    @Volatile private var pidFile: File? = null

    private fun environment(ctx: Context): Map<String, String> {
        val env = HashMap<String, String>()
        try {
            val e = TermuxShellEnvironment().getEnvironment(ctx.applicationContext, false)
            env.putAll(e)
        } catch (_: Throwable) {
            env["HOME"] = MikuPaths.home.path
            env["PREFIX"] = MikuPaths.prefix.path
            env["PATH"] = File(MikuPaths.prefix, "bin").path
            env["TMPDIR"] = MikuPaths.tmp.path
            env["LANG"] = "en_US.UTF-8"
        }
        env["DEBIAN_FRONTEND"] = "noninteractive"
        env["FORCE_COLOR"] = "0"
        env["NO_COLOR"] = "1"
        env["MIKU_LAUNCHER"] = "1"
        return env
    }

    /** Jalankan [cmd] di [dir]; kembali bila proses selesai. Kode keluar -1 bila gagal start. */
    suspend fun run(ctx: Context, cmd: String, dir: File, id: String): Int = withContext(Dispatchers.IO) {
        val tmp = MikuPaths.tmp
        tmp.mkdirs()
        val pf = File(tmp, "miku-$id.pid")
        pf.delete()
        pidFile = pf
        val script = "echo \$\$ > '" + pf.path + "'\n" + cmd
        val pb = ProcessBuilder(listOf(MikuPaths.bash.path, "-c", script))
        pb.directory(dir)
        pb.redirectErrorStream(true)
        pb.environment().clear()
        pb.environment().putAll(environment(ctx))
        val p = try {
            pb.start()
        } catch (e: Throwable) {
            BotRuntime.info("Gagal memulai proses: ${e.message}")
            return@withContext -1
        }
        current = p
        BotRuntime.stdin = p.outputStream
        try {
            val rd = InputStreamReader(p.inputStream, Charsets.UTF_8)
            val buf = CharArray(4096)
            while (true) {
                val n = rd.read(buf)
                if (n < 0) break
                BotRuntime.log.feed(buf, n)
            }
            p.waitFor()
        } finally {
            BotRuntime.stdin = null
            current = null
        }
    }

    fun readPid(): Int? = try {
        pidFile?.takeIf { it.isFile }?.readText()?.trim()?.toIntOrNull()
    } catch (_: Throwable) { null }

    private fun alive(p: Process): Boolean = try { p.exitValue(); false } catch (_: IllegalThreadStateException) { true }

    /** Hentikan proses + semua anaknya: SIGTERM dulu, 4 detik kemudian SIGKILL. */
    fun terminate() {
        val p = current ?: return
        val pid = readPid()
        if (pid == null) {
            p.destroy()
            Thread.sleep(1500)
            if (alive(p)) p.destroyForcibly()
            return
        }
        ProcTree.signal(ProcTree.descendants(pid), OsConstants.SIGTERM)
        var waited = 0
        while (alive(p) && waited < 4000) { Thread.sleep(200); waited += 200 }
        if (alive(p)) {
            ProcTree.signal(ProcTree.descendants(pid), OsConstants.SIGKILL)
            p.destroyForcibly()
        }
    }
}

/** Menyiapkan bot: install-cmd.txt lalu `npm i` (di HOME Termux), dengan penanda supaya tidak diulang tanpa perlu. */
object Setup {
    suspend fun ensure(ctx: Context, bot: InstalledBot, force: Boolean): Boolean {
        val root = bot.root
        if (!MikuPaths.bootstrapReady()) {
            BotRuntime.info("Termux belum siap (bootstrap belum terpasang). Buka ulang aplikasi.")
            return false
        }
        val installCmd = File(root, "install-cmd.txt").takeIf { it.isFile }?.readText()?.trim().orEmpty()
        val marker = File(root, ".miku-install.done")
        val h = installCmd.hashCode().toString()
        if (installCmd.isNotEmpty() && (force || !marker.isFile || marker.readText() != h)) {
            BotRuntime.task.value = "Memasang paket sistem (install-cmd.txt)…"
            BotRuntime.info("Menjalankan install-cmd.txt")
            val code = Shell.run(ctx, installCmd, root, bot.id)
            if (code != 0) { BotRuntime.info("install-cmd.txt gagal (kode $code)"); return false }
            marker.writeText(h)
        }
        val pkg = File(root, "package.json")
        if (pkg.isFile) {
            val ph = pkg.readText().hashCode().toString()
            val m2 = File(root, ".miku-npm.done")
            val nm = File(root, "node_modules")
            if (force || !nm.isDirectory || !m2.isFile || m2.readText() != ph) {
                BotRuntime.task.value = "Memasang modul (npm i)…"
                BotRuntime.info("Menjalankan npm i di ${root.path}")
                val code = Shell.run(ctx, "npm i --no-audit --no-fund", root, bot.id)
                if (code != 0) { BotRuntime.info("npm i gagal (kode $code)"); return false }
                m2.writeText(ph)
            }
        }
        BotRuntime.task.value = null
        return true
    }

    fun runCommand(root: File): String {
        val f = File(root, "run-cmd.txt")
        if (f.isFile) {
            val t = f.readText().trim()
            if (t.isNotEmpty()) return t
        }
        val pkg = File(root, "package.json")
        if (pkg.isFile && pkg.readText().contains("\"start\"")) return "npm start"
        for (n in listOf("index.mjs", "index.js", "main.js", "bot.js", "app.js")) {
            if (File(root, n).isFile) return "node $n"
        }
        return "npm start"
    }
}

class BotService : Service() {

    companion object {
        const val ACTION_START = "com.termux.miku.START"
        const val ACTION_STOP = "com.termux.miku.STOP"
        const val ACTION_RESTART = "com.termux.miku.RESTART"
        const val ACTION_SETUP = "com.termux.miku.SETUP"
        const val EXTRA_ID = "id"
        const val CHANNEL = "miku_bot"
        const val NOTIF_ID = 7101

        fun start(ctx: Context, id: String?) {
            val i = Intent(ctx, BotService::class.java).setAction(ACTION_START).putExtra(EXTRA_ID, id)
            ContextCompat.startForegroundService(ctx, i)
        }

        /** Instal ulang paket + npm i secara paksa, lalu jalankan. */
        fun setupAndStart(ctx: Context, id: String?) {
            val i = Intent(ctx, BotService::class.java).setAction(ACTION_SETUP).putExtra(EXTRA_ID, id)
            ContextCompat.startForegroundService(ctx, i)
        }

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, BotService::class.java).setAction(ACTION_STOP))
        }

        fun restart(ctx: Context) {
            ctx.startService(Intent(ctx, BotService::class.java).setAction(ACTION_RESTART))
        }

        fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel(CHANNEL) == null) {
                    val ch = NotificationChannel(CHANNEL, "Miku Bot", NotificationManager.IMPORTANCE_LOW)
                    ch.description = "Status bot yang sedang berjalan"
                    nm.createNotificationChannel(ch)
                }
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var notifJob: Job? = null
    @Volatile private var stopRequested = false
    @Volatile private var reloadRequested = false
    @Volatile private var skipWait = false
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        notifJob = scope.launch {
            var last: BotState? = null
            while (true) {
                val s = BotRuntime.state.value
                if (s != last) { last = s; notify(s) }
                delay(500)
            }
        }
    }

    private fun contentIntent(): PendingIntent {
        val i = Intent(this, LauncherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun actionIntent(action: String, code: Int): PendingIntent {
        val i = Intent(this, BotService::class.java).setAction(action)
        return PendingIntent.getService(this, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun buildNotification(s: BotState): Notification {
        val bot = BotStore.get(BotRuntime.runningId.value)?.name ?: "Miku Bot"
        val text = when (s) {
            BotState.IDLE -> "Berhenti"
            BotState.PREPARING -> BotRuntime.task.value ?: "Menyiapkan…"
            BotState.RUNNING -> "Berjalan"
            BotState.WAITING_RESTART -> "Menunggu mulai ulang otomatis…"
            BotState.STOPPING -> "Menghentikan…"
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_service_notification)
            .setContentTitle(bot)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent())
            .addAction(0, "Stop", actionIntent(ACTION_STOP, 1))
            .addAction(0, "Restart", actionIntent(ACTION_RESTART, 2))
            .build()
    }

    private fun notify(s: BotState) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, buildNotification(s))
        } catch (_: Throwable) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_START || action == ACTION_SETUP) {
            startForeground(NOTIF_ID, buildNotification(BotState.PREPARING))
            if (job?.isActive == true) return START_NOT_STICKY
            BotStore.reload()
            val id = intent?.getStringExtra(EXTRA_ID)
            val bot = BotStore.get(id) ?: BotStore.active()
            if (bot == null) {
                BotRuntime.info("Belum ada script bot terpasang.")
                stopForeground(true)
                stopSelf()
                return START_NOT_STICKY
            }
            begin(bot, action == ACTION_SETUP)
        } else if (action == ACTION_STOP) {
            if (job?.isActive == true) requestStop() else { stopForeground(true); stopSelf() }
        } else if (action == ACTION_RESTART) {
            if (job?.isActive == true) {
                when (BotRuntime.state.value) {
                    BotState.RUNNING -> requestReload("diminta pengguna")
                    BotState.WAITING_RESTART -> skipWait = true
                    else -> {}
                }
            } else { stopForeground(true); stopSelf() }
        } else {
            stopForeground(true)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun requestStop() {
        stopRequested = true
        BotRuntime.state.value = BotState.STOPPING
        job?.cancel()
        scope.launch { Shell.terminate() }
    }

    private fun requestReload(why: String) {
        BotRuntime.info("Memulai ulang bot ($why)")
        reloadRequested = true
        scope.launch { Shell.terminate() }
    }

    private fun begin(bot: InstalledBot, forceSetup: Boolean) {
        stopRequested = false
        reloadRequested = false
        BotRuntime.runningId.value = bot.id
        BotRuntime.restarts.value = 0
        BotRuntime.pairing.value = null
        BotRuntime.state.value = BotState.PREPARING
        acquireLocks()
        job = scope.launch {
            try {
                supervise(bot, forceSetup)
            } catch (_: CancellationException) {
            } catch (e: Throwable) {
                BotRuntime.info("Error: ${e.message}")
            } finally {
                cleanup()
            }
        }
    }

    private suspend fun supervise(bot: InstalledBot, forceSetup: Boolean) {
        BotRuntime.info("=== ${bot.name} ===")
        if (!Setup.ensure(this, bot, forceSetup)) {
            if (!stopRequested) BotRuntime.info("Persiapan gagal. Cek log di atas lalu coba lagi.")
            return
        }
        var backoff = 3000L
        while (!stopRequested) {
            val cmd = Setup.runCommand(bot.root)
            BotRuntime.info("Menjalankan: $cmd")
            BotRuntime.state.value = BotState.RUNNING
            BotRuntime.startedAt.value = System.currentTimeMillis()
            val t0 = System.currentTimeMillis()
            val mon = scope.launch { monitor(bot.root) }
            val code = try {
                Shell.run(this, cmd, bot.root, bot.id)
            } finally {
                mon.cancel()
                BotRuntime.memKb.value = 0
            }
            if (stopRequested) break
            if (reloadRequested) {
                reloadRequested = false
                backoff = 3000L
                continue
            }
            BotRuntime.info("Bot berhenti (kode $code)")
            if (!LSettings.autoRestart) break
            BotRuntime.restarts.value = BotRuntime.restarts.value + 1
            if (System.currentTimeMillis() - t0 > 60_000) backoff = 3000L
            BotRuntime.state.value = BotState.WAITING_RESTART
            BotRuntime.info("Mulai ulang otomatis dalam ${backoff / 1000} detik…")
            skipWait = false
            var waited = 0L
            while (waited < backoff && !skipWait) { delay(250); waited += 250 }
            skipWait = false
            backoff = (backoff * 2).coerceAtMost(60_000L)
            BotRuntime.pairing.value = null
        }
    }

    /** Memantau memori + perubahan berkas (restart otomatis). */
    private suspend fun monitor(root: File) {
        var prev = snapshot(root)
        var tick = 0
        while (true) {
            delay(2000)
            tick++
            if (tick % 2 == 0) {
                val pid = Shell.readPid()
                if (pid != null) {
                    var sum = 0L
                    for (p in ProcTree.descendants(pid)) sum += ProcTree.rssKb(p)
                    BotRuntime.memKb.value = sum
                }
            }
            val cur = snapshot(root)
            if (!LSettings.autoReload) { prev = cur; continue }
            if (cur != prev) {
                val changed = cur.entries.firstOrNull { prev[it.key] != it.value }?.key
                    ?: prev.keys.firstOrNull { !cur.containsKey(it) } ?: "?"
                delay(1200) // tunggu penyimpanan selesai
                prev = snapshot(root)
                BotRuntime.info("Perubahan terdeteksi: ${changed.removePrefix(root.path + "/")}")
                requestReload("berkas berubah")
                return
            }
        }
    }

    private val ignoreDirs = setOf(
        "node_modules", "temp", "tmp", "database", "backup", "logs", "cache", ".git", ".cache", ".npm"
    )
    private val watchExt = setOf("mjs", "js", "cjs", "ts")

    private fun snapshot(root: File): Map<String, Long> {
        val out = HashMap<String, Long>()
        fun walk(d: File, depth: Int) {
            if (depth > 8) return
            val kids = d.listFiles() ?: return
            for (k in kids) {
                if (k.isDirectory) {
                    val n = k.name.lowercase()
                    if (n in ignoreDirs || n.contains("session") || n.contains("auth")) continue
                    walk(k, depth + 1)
                } else {
                    val n = k.name
                    if (n == "package-lock.json" || n == ".miku.json") continue
                    val ext = n.substringAfterLast('.', "")
                    val low = n.lowercase()
                    val isCfg = (ext == "json" && (low.startsWith("settings") || low.startsWith("config"))) || n == ".env"
                    if (ext in watchExt || isCfg) out[k.path] = k.lastModified() xor k.length()
                }
            }
        }
        walk(root, 0)
        return out
    }

    private fun acquireLocks() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MikuBot::wake").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Throwable) {
        }
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            wifi = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "MikuBot::wifi").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Throwable) {
        }
    }

    private fun releaseLocks() {
        try { wake?.takeIf { it.isHeld }?.release() } catch (_: Throwable) {}
        try { wifi?.takeIf { it.isHeld }?.release() } catch (_: Throwable) {}
        wake = null
        wifi = null
    }

    private fun cleanup() {
        BotRuntime.state.value = BotState.IDLE
        BotRuntime.runningId.value = null
        BotRuntime.task.value = null
        BotRuntime.memKb.value = 0
        BotRuntime.info("Bot berhenti.")
        releaseLocks()
        stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        notifJob?.cancel()
        if (job?.isActive == true) {
            stopRequested = true
            try { Shell.terminate() } catch (_: Throwable) {}
        }
        releaseLocks()
        scope.coroutineContext[Job]?.cancel()
        super.onDestroy()
    }
}

/** Jalankan bot otomatis setelah HP menyala (bila diaktifkan di Setelan). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        LSettings.load(context)
        if (!LSettings.bootStart) return
        BotStore.reload()
        val bot = BotStore.active() ?: return
        if (!MikuPaths.bootstrapReady()) return
        BotService.start(context, bot.id)
    }
}
