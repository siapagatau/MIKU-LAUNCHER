package com.termux.miku

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** HTTP sederhana (ikut redirect GitHub -> codeload). Semua fungsi BLOKING. */
object Http {
    private const val MAX_TEXT = 2 * 1024 * 1024
    private const val MAX_ZIP = 300L * 1024 * 1024

    private fun open(url: String): HttpURLConnection {
        var u = url
        for (i in 0 until 8) {
            val c = URL(u).openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "MikuBotLauncher")
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: throw IOException("Redirect tanpa Location")
                u = URL(URL(u), loc).toString()
                c.disconnect()
                continue
            }
            if (code != 200) {
                c.disconnect()
                throw IOException("HTTP $code untuk $url")
            }
            return c
        }
        throw IOException("Terlalu banyak redirect")
    }

    fun getText(url: String): String {
        val c = open(url)
        try {
            val bytes = c.inputStream.use { it.readBytes() }
            if (bytes.size > MAX_TEXT) throw IOException("Berkas terlalu besar")
            return String(bytes, Charsets.UTF_8)
        } finally {
            c.disconnect()
        }
    }

    fun download(url: String, dest: File, onProgress: (Long, Long) -> Unit) {
        val c = open(url)
        try {
            val total = c.contentLengthLong
            dest.parentFile?.mkdirs()
            var done = 0L
            c.inputStream.use { ins ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done > MAX_ZIP) throw IOException("Unduhan melebihi batas 300 MB")
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 200) { lastReport = now; onProgress(done, total) }
                    }
                }
            }
            onProgress(done, total)
        } finally {
            c.disconnect()
        }
    }
}

object ScriptRepo {
    private const val CONFIG_ASSET = "config/script-repo.json"

    data class Index(val entries: List<RepoEntry>, val online: Boolean, val url: String?)

    private fun cacheFile(ctx: Context) = File(ctx.applicationContext.filesDir, "script-index.json")

    /** Index bawaan dari assets/config/script-repo.json. */
    fun defaultIndexUrl(ctx: Context): String? = try {
        val txt = ctx.assets.open(CONFIG_ASSET).use { it.readBytes().toString(Charsets.UTF_8) }
        JSONObject(txt).optString("indexUrl", "").trim().ifEmpty { null }
    } catch (_: Throwable) { null }

    /** Kandidat URL index.json dari masukan pengguna (URL index langsung, atau URL repo GitHub). */
    fun indexCandidates(input: String): List<String> {
        val s = input.trim().trimEnd('/')
        if (s.isEmpty()) return emptyList()
        if (s.endsWith(".json")) return listOf(s)
        val gh = Regex("^https?://github\\.com/([^/]+)/([^/#?]+?)(?:\\.git)?(?:/tree/([^/#?]+))?$").find(s)
        if (gh != null) {
            val (user, repo, branch) = gh.destructured
            val branches = if (branch.isNotEmpty()) listOf(branch) else listOf("master", "main")
            return branches.map { "https://raw.githubusercontent.com/$user/$repo/$it/index.json" }
        }
        val raw = Regex("^https?://raw\\.githubusercontent\\.com/[^/]+/[^/]+/[^/]+$").find(s)
        if (raw != null) return listOf("$s/index.json")
        return listOf(s)
    }

    fun currentSource(ctx: Context): String =
        LSettings.repoUrl.ifBlank { defaultIndexUrl(ctx) ?: "" }

    /** Ambil index. Gagal jaringan -> pakai cache (online=false). BLOKING. */
    fun fetchIndex(ctx: Context): Index {
        val candidates = indexCandidates(currentSource(ctx))
        var lastErr: Throwable? = null
        for (u in candidates) {
            try {
                val text = Http.getText(u)
                val entries = parseIndex(text, u)
                cacheFile(ctx).writeText(text + "\n/*BASE:$u*/")
                return Index(entries, true, u)
            } catch (e: Throwable) {
                lastErr = e
            }
        }
        val cached = cachedIndex(ctx)
        if (cached != null) return cached
        throw lastErr ?: IOException("Repo belum diatur")
    }

    private fun cachedIndex(ctx: Context): Index? = try {
        val f = cacheFile(ctx)
        if (!f.isFile) null else {
            val all = f.readText()
            val marker = all.lastIndexOf("\n/*BASE:")
            val text = if (marker >= 0) all.substring(0, marker) else all
            val base = if (marker >= 0) all.substring(marker + 8).removeSuffix("*/") else ""
            Index(parseIndex(text, base), false, base)
        }
    } catch (_: Throwable) { null }

    /** Format index.json: {"scripts":[{"id","name","version","author","description","zip"}]} atau array langsung. */
    fun parseIndex(text: String, baseUrl: String): List<RepoEntry> {
        val trimmed = text.trim()
        val arr: JSONArray = if (trimmed.startsWith("[")) JSONArray(trimmed) else {
            val o = JSONObject(trimmed)
            o.optJSONArray("scripts") ?: o.optJSONArray("bots") ?: JSONArray()
        }
        val base = baseUrl.substringBeforeLast('/', "")
        val out = ArrayList<RepoEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "")
            if (!ID_REGEX.matches(id)) continue
            var zip = o.optString("zip", o.optString("url", "")).trim()
            if (zip.isEmpty()) continue
            if (!zip.startsWith("http://") && !zip.startsWith("https://")) {
                zip = if (base.isNotEmpty()) "$base/${zip.trimStart('/')}" else continue
            }
            out.add(
                RepoEntry(
                    id = id,
                    name = o.optString("name", id).ifBlank { id },
                    version = o.optString("version", ""),
                    author = o.optString("author", ""),
                    description = o.optString("description", ""),
                    zipUrl = zip
                )
            )
        }
        return out
    }

    /** Masukan manual: URL repo GitHub atau URL .zip -> (id, daftar URL zip yang dicoba berurutan). */
    fun resolveManual(input: String): Triple<String, String, List<String>>? {
        val s = input.trim().trimEnd('/')
        if (!s.startsWith("http://") && !s.startsWith("https://")) return null
        val gh = Regex("^https?://github\\.com/([^/]+)/([^/#?]+?)(?:\\.git)?(?:/tree/([^/#?]+))?$").find(s)
        if (gh != null) {
            val (user, repo, branch) = gh.destructured
            val id = repo.replace(Regex("[^A-Za-z0-9_-]"), "-").take(64)
            val branches = if (branch.isNotEmpty()) listOf(branch) else listOf("master", "main")
            val urls = branches.map { "https://codeload.github.com/$user/$repo/zip/refs/heads/$it" }
            return Triple(id, repo, urls)
        }
        if (s.substringBefore('?').endsWith(".zip")) {
            val file = s.substringBefore('?').substringAfterLast('/').removeSuffix(".zip")
            val id = file.replace(Regex("[^A-Za-z0-9_-]"), "-").trim('-').take(64)
            if (id.isEmpty()) return null
            return Triple(id, file, listOf(s))
        }
        return null
    }
}

object Zip {
    fun extract(zip: File, dest: File) {
        dest.mkdirs()
        val base = dest.canonicalPath + File.separator
        ZipInputStream(BufferedInputStream(FileInputStream(zip))).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                val out = File(dest, e.name)
                if (!out.canonicalPath.startsWith(base)) throw IOException("Entri zip tidak aman: ${e.name}")
                if (e.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { zin.copyTo(it) }
                }
                zin.closeEntry()
                e = zin.nextEntry
            }
        }
    }
}

object Installer {
    /** Dilindungi saat pembaruan: data/ setelan pengguna tidak ditimpa. */
    private val PRESERVE = setOf(
        "node_modules", "jadibot-session", "session", "sessions", "auth", "auth_info_baileys",
        "temp", "database", "settings.mjs", "settings.js", "settings.json", "config.json", "config.js", ".env"
    )

    /** Cari folder script sebenarnya (yang berisi package.json / run-cmd.txt / install-cmd.txt), maks 4 tingkat. */
    fun findRoot(base: File): File {
        var level = listOf(base)
        for (depth in 0 until 4) {
            for (d in level) {
                if (File(d, "run-cmd.txt").isFile || File(d, "install-cmd.txt").isFile || File(d, "package.json").isFile) return d
            }
            level = level.flatMap { d ->
                d.listFiles { f -> f.isDirectory && f.name != "node_modules" && !f.name.startsWith(".") }?.toList() ?: emptyList()
            }
            if (level.isEmpty()) break
        }
        return base
    }

    private val BAD_NAME = Regex("#L[0-9a-fA-F]{4,6}|#U[0-9a-fA-F]{4}")

    /** Hapus sisa file bernama rusak (mis. "[#L01f4c2] x.mjs") hasil zip lama yang salah ekstrak emoji. */
    private fun cleanBadNames(d: File) {
        d.listFiles()?.forEach { f ->
            if (f.name == "node_modules") return@forEach
            if (BAD_NAME.containsMatchIn(f.name)) f.deleteRecursively()
            else if (f.isDirectory) cleanBadNames(f)
        }
    }

    private fun copyMerge(src: File, dst: File, top: Boolean) {
        dst.mkdirs()
        val kids = src.listFiles() ?: return
        for (k in kids) {
            val t = File(dst, k.name)
            if (top && k.name in PRESERVE && t.exists()) continue
            if (k.isDirectory) copyMerge(k, t, false)
            else {
                t.parentFile?.mkdirs()
                k.inputStream().use { i -> FileOutputStream(t).use { o -> i.copyTo(o) } }
            }
        }
    }

    suspend fun install(
        ctx: Context, id: String, name: String, version: String, urls: List<String>, source: String
    ): InstalledBot {
        val bot = withContext(Dispatchers.IO) {
            if (!ID_REGEX.matches(id)) throw IOException("ID tidak valid: $id")
            val botsDir = MikuPaths.botsDir
            botsDir.mkdirs()
            val work = File(botsDir, ".tmp-$id")
            work.deleteRecursively()
            work.mkdirs()
            try {
                val zip = File(work, "src.zip")
                var last: Throwable? = null
                var ok = false
                for (u in urls) {
                    try {
                        BotRuntime.task.value = "Mengunduh $name…"
                        BotRuntime.taskProgress.value = -1f
                        Http.download(u, zip) { d, t -> BotRuntime.taskProgress.value = if (t > 0) d.toFloat() / t else -1f }
                        ok = true
                        break
                    } catch (e: Throwable) {
                        last = e
                    }
                }
                if (!ok) throw (last ?: IOException("Unduhan gagal"))

                BotRuntime.task.value = "Mengekstrak…"
                BotRuntime.taskProgress.value = -1f
                val ex = File(work, "x")
                Zip.extract(zip, ex)
                val newRoot = findRoot(ex)
                val relNew = newRoot.relativeTo(ex).path

                val target = File(botsDir, id)
                val metaFile = File(target, ".miku.json")
                val rootRel: String
                if (metaFile.isFile) {
                    // Pembaruan: timpa kode, pertahankan setelan/sesi/node_modules.
                    rootRel = try { JSONObject(metaFile.readText()).optString("root", relNew) } catch (_: Throwable) { relNew }
                    val oldRoot = if (rootRel.isEmpty()) target else File(target, rootRel)
                    cleanBadNames(oldRoot)
                    copyMerge(newRoot, oldRoot, true)
                } else {
                    target.deleteRecursively()
                    if (!ex.renameTo(target)) {
                        copyMerge(ex, target, false)
                    }
                    rootRel = relNew
                }
                val b = InstalledBot(id, name, version, source, rootRel, target)
                BotStore.writeMeta(b)
                b
            } finally {
                work.deleteRecursively()
                BotRuntime.task.value = null
                BotRuntime.taskProgress.value = -1f
            }
        }
        withContext(Dispatchers.Main) { BotStore.reload() }
        return bot
    }

    suspend fun remove(id: String) {
        withContext(Dispatchers.IO) { File(MikuPaths.botsDir, id).deleteRecursively() }
        withContext(Dispatchers.Main) { BotStore.reload() }
    }
}
