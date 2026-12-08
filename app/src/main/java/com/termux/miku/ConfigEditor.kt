package com.termux.miku

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.util.regex.Pattern

// ---------------------------------------------------------------------------------------------------------------------
// Parser nilai JavaScript/JSON yang mencatat posisi (start..end) tiap nilai, supaya penyuntingan mengganti HANYA nilainya
// dan menjaga komentar, urutan, serta format berkas.

sealed class JNode {
    abstract val start: Int
    abstract val end: Int
}

class JStr(val value: String, val quote: Char, override val start: Int, override val end: Int) : JNode()
class JNum(val raw: String, override val start: Int, override val end: Int) : JNode()
class JBool(val value: Boolean, override val start: Int, override val end: Int) : JNode()
class JNull(override val start: Int, override val end: Int) : JNode()
class JArr(val items: List<JNode>, override val start: Int, override val end: Int) : JNode()
class JProp(val key: String, val value: JNode)
class JObj(val props: List<JProp>, override val start: Int, override val end: Int) : JNode()
class JRaw(override val start: Int, override val end: Int) : JNode()

class JParseException(msg: String) : Exception(msg)

class JParser(private val s: String, var pos: Int = 0) {

    private val numPattern = Pattern.compile("[-+]?(?:0[xX][0-9a-fA-F]+|(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?)")

    private fun fail(m: String): Nothing = throw JParseException("$m @$pos")

    private fun isIdent(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

    fun skipWs() {
        while (pos < s.length) {
            val c = s[pos]
            if (c.isWhitespace()) {
                pos++
            } else if (c == '/' && pos + 1 < s.length && s[pos + 1] == '/') {
                while (pos < s.length && s[pos] != '\n') pos++
            } else if (c == '/' && pos + 1 < s.length && s[pos + 1] == '*') {
                val e = s.indexOf("*/", pos + 2)
                pos = if (e < 0) s.length else e + 2
            } else {
                break
            }
        }
    }

    fun parseValue(): JNode {
        skipWs()
        val st = pos
        val n = parseAtom()
        if (n is JStr || n is JNum || n is JBool || n is JNull) {
            val save = pos
            skipWs()
            if (pos < s.length && "*/%+-<>?:|&=.(".indexOf(s[pos]) >= 0) {
                pos = st
                return parseRaw()
            }
            pos = save
        }
        return n
    }

    private fun keyword(k: String): Boolean =
        s.startsWith(k, pos) && (pos + k.length >= s.length || !isIdent(s[pos + k.length]))

    private fun parseAtom(): JNode {
        if (pos >= s.length) fail("akhir berkas")
        val c = s[pos]
        if (c == '"' || c == '\'') return parseString(c)
        if (c == '`') return parseTemplate()
        if (c == '[') return parseArray()
        if (c == '{') return parseObject()
        if (c == '-' || c == '+' || c == '.' || c.isDigit()) {
            val m = numPattern.matcher(s)
            m.region(pos, s.length)
            if (m.lookingAt()) {
                val e = m.end()
                if (e >= s.length || !isIdent(s[e])) {
                    val st = pos
                    pos = e
                    return JNum(s.substring(st, e), st, e)
                }
            }
            return parseRaw()
        }
        if (keyword("true")) { val st = pos; pos += 4; return JBool(true, st, pos) }
        if (keyword("false")) { val st = pos; pos += 5; return JBool(false, st, pos) }
        if (keyword("null")) { val st = pos; pos += 4; return JNull(st, pos) }
        return parseRaw()
    }

    private fun readEscape(sb: StringBuilder) {
        pos++ // lewati backslash
        if (pos >= s.length) fail("escape")
        val e = s[pos]
        pos++
        when (e) {
            'n' -> sb.append('\n')
            't' -> sb.append('\t')
            'r' -> sb.append('\r')
            'b' -> sb.append('\b')
            'f' -> sb.append('\u000C')
            'v' -> sb.append('\u000B')
            '0' -> sb.append('\u0000')
            'x' -> {
                sb.append(s.substring(pos, pos + 2).toInt(16).toChar())
                pos += 2
            }
            'u' -> {
                if (s[pos] == '{') {
                    val close = s.indexOf('}', pos)
                    sb.appendCodePoint(s.substring(pos + 1, close).toInt(16))
                    pos = close + 1
                } else {
                    sb.append(s.substring(pos, pos + 4).toInt(16).toChar())
                    pos += 4
                }
            }
            '\r' -> { if (pos < s.length && s[pos] == '\n') pos++ }
            '\n' -> {}
            else -> sb.append(e)
        }
    }

    private fun parseString(q: Char): JNode {
        val st = pos
        pos++
        val sb = StringBuilder()
        while (true) {
            if (pos >= s.length) fail("string tidak ditutup")
            val c = s[pos]
            if (c == q) { pos++; break }
            if (c == '\n') fail("baris baru di dalam string")
            if (c == '\\') { readEscape(sb); continue }
            sb.append(c)
            pos++
        }
        return JStr(sb.toString(), q, st, pos)
    }

    private fun parseTemplate(): JNode {
        val st = pos
        pos++
        val sb = StringBuilder()
        var hasExpr = false
        while (true) {
            if (pos >= s.length) fail("template tidak ditutup")
            val c = s[pos]
            if (c == '`') { pos++; break }
            if (c == '\\') { readEscape(sb); continue }
            if (c == '$' && pos + 1 < s.length && s[pos + 1] == '{') {
                hasExpr = true
                var depth = 0
                while (pos < s.length) {
                    val d = s[pos]
                    if (d == '{') {
                        depth++
                    } else if (d == '}') {
                        depth--
                        if (depth == 0) { pos++; break }
                    }
                    pos++
                }
                continue
            }
            sb.append(c)
            pos++
        }
        return if (hasExpr) JRaw(st, pos) else JStr(sb.toString(), '`', st, pos)
    }

    private fun parseArray(): JNode {
        val st = pos
        pos++
        val items = ArrayList<JNode>()
        while (true) {
            skipWs()
            if (pos >= s.length) fail("array tidak ditutup")
            if (s[pos] == ']') { pos++; break }
            items.add(parseValue())
            skipWs()
            if (pos < s.length && s[pos] == ',') { pos++; continue }
            if (pos < s.length && s[pos] == ']') { pos++; break }
            fail("butuh ',' atau ']'")
        }
        return JArr(items, st, pos)
    }

    private fun parseObject(): JNode {
        val st = pos
        pos++
        val props = ArrayList<JProp>()
        while (true) {
            skipWs()
            if (pos >= s.length) fail("objek tidak ditutup")
            if (s[pos] == '}') { pos++; break }
            val c = s[pos]
            val key: String
            if (c == '"' || c == '\'') {
                key = (parseString(c) as JStr).value
            } else if (isIdent(c)) {
                val k0 = pos
                while (pos < s.length && isIdent(s[pos])) pos++
                key = s.substring(k0, pos)
            } else {
                fail("kunci tidak didukung")
            }
            skipWs()
            if (pos >= s.length || s[pos] != ':') fail("butuh ':'")
            pos++
            val v = parseValue()
            props.add(JProp(key, v))
            skipWs()
            if (pos < s.length && s[pos] == ',') { pos++; continue }
            if (pos < s.length && s[pos] == '}') { pos++; break }
            fail("butuh ',' atau '}'")
        }
        return JObj(props, st, pos)
    }

    private fun skipQuoted(q: Char) {
        pos++
        while (pos < s.length) {
            val ch = s[pos]
            if (ch == '\\') { pos += 2; continue }
            pos++
            if (ch == q) return
        }
    }

    /** Ekspresi yang tidak dikenali (pemanggilan fungsi, variabel, dll): dibaca utuh, hanya ditampilkan. */
    private fun parseRaw(): JNode {
        val st = pos
        var depth = 0
        loop@ while (pos < s.length) {
            val c = s[pos]
            if (c == '"' || c == '\'' || c == '`') { skipQuoted(c); continue }
            if (c == '(' || c == '[' || c == '{') {
                depth++
            } else if (c == ')' || c == ']' || c == '}') {
                if (depth == 0) break@loop
                depth--
            } else if (depth == 0 && (c == ',' || c == ';' || c == '\n')) {
                break@loop
            }
            pos++
        }
        var e = pos
        while (e > st && s[e - 1].isWhitespace()) e--
        if (e == st) fail("ekspresi kosong")
        return JRaw(st, e)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Dokumen konfigurasi

class CfgField(val path: List<String>, val node: JNode, val comment: String?) {
    val key: String get() = path.last()
    val group: String get() = if (path.size > 1) path.dropLast(1).joinToString(".") else ""
    val dotted: String get() = path.joinToString(".")
}

class ConfigDoc(val text: String, val fields: List<CfgField>, val supported: Boolean)

object ConfigParser {
    private val ASSIGN: Pattern = Pattern.compile(
        "(?m)^(?:export[ \\t]+)?(?:(?:const|let|var)[ \\t]+([A-Za-z_\$][\\w\$]*)|(?:global|globalThis)\\.([A-Za-z_\$][\\w\$]*))[ \\t]*=[ \\t]*"
    )
    private val DEFAULT: Pattern = Pattern.compile("(?m)^(?:export[ \\t]+default|module\\.exports[ \\t]*=)[ \\t]*")

    fun parse(text: String, fileName: String): ConfigDoc {
        val fields = ArrayList<CfgField>()
        try {
            if (fileName.endsWith(".json")) {
                val n = JParser(text).parseValue()
                if (n is JObj) flatten(emptyList(), n, text, fields) else return ConfigDoc(text, emptyList(), false)
            } else {
                var from = 0
                val m = ASSIGN.matcher(text)
                while (from < text.length && m.find(from)) {
                    val key = m.group(1) ?: m.group(2) ?: ""
                    val after = m.end()
                    val node = try {
                        JParser(text, after).parseValue()
                    } catch (e: Exception) {
                        from = after
                        continue
                    }
                    flatten(listOf(key), node, text, fields)
                    from = maxOf(node.end, after)
                }
                val d = DEFAULT.matcher(text)
                if (d.find()) {
                    try {
                        val n = JParser(text, d.end()).parseValue()
                        if (n is JObj) flatten(emptyList(), n, text, fields)
                    } catch (_: Exception) {
                    }
                }
            }
        } catch (e: Exception) {
            return ConfigDoc(text, emptyList(), false)
        }
        return ConfigDoc(text, fields, fields.isNotEmpty())
    }

    private fun flatten(prefix: List<String>, node: JNode, text: String, out: MutableList<CfgField>) {
        if (node is JObj) {
            for (p in node.props) flatten(prefix + p.key, p.value, text, out)
            return
        }
        if (node is JRaw && prefix.size <= 1) return
        out.add(CfgField(prefix, node, commentFor(text, node)))
    }

    /** Komentar `// ...` di akhir baris yang sama, atau di baris tepat di atasnya. */
    private fun commentFor(text: String, node: JNode): String? {
        var lineEnd = text.indexOf('\n', node.end)
        if (lineEnd < 0) lineEnd = text.length
        val tail = text.substring(node.end, lineEnd)
        val i = tail.indexOf("//")
        if (i >= 0) {
            val c = tail.substring(i + 2).trim()
            if (c.isNotEmpty()) return c
        }
        val lineStart = text.lastIndexOf('\n', node.start - 1) + 1
        if (lineStart > 0) {
            val prevStart = text.lastIndexOf('\n', lineStart - 2) + 1
            val prev = text.substring(prevStart, lineStart - 1).trim()
            if (prev.startsWith("//")) {
                val c = prev.removePrefix("//").trim()
                if (c.isNotEmpty()) return c
            }
        }
        return null
    }

    fun quote(v: String, q: Char): String {
        val sb = StringBuilder()
        sb.append(q)
        for (ch in v) {
            when {
                ch == '\\' -> sb.append("\\\\")
                ch == '\n' -> sb.append("\\n")
                ch == '\r' -> sb.append("\\r")
                ch == '\t' -> sb.append("\\t")
                ch == q -> sb.append('\\').append(ch)
                ch == '$' && q == '`' -> sb.append('\\').append('$')
                ch < ' ' -> sb.append(String.format("\\u%04x", ch.code))
                else -> sb.append(ch)
            }
        }
        sb.append(q)
        return sb.toString()
    }

    /** Terapkan perubahan dari belakang ke depan supaya posisi nilai lain tetap benar. */
    fun applyEdits(text: String, states: List<FieldState>): String {
        val edits = ArrayList<Triple<Int, Int, String>>()
        for (st in states) {
            val lit = st.literal() ?: continue
            edits.add(Triple(st.field.node.start, st.field.node.end, lit))
        }
        edits.sortByDescending { it.first }
        val sb = StringBuilder(text)
        for ((a, b, lit) in edits) sb.replace(a, b, lit)
        return sb.toString()
    }
}

enum class FKind { STR, NUM, BOOL, LIST, READONLY }

class FieldState(val field: CfgField) {
    val kind: FKind
    var text by mutableStateOf("")
    var flag by mutableStateOf(false)
    val items = mutableStateListOf<String>()
    private var suffix = ""
    private var numericList = false
    private var quoteChar = '"'
    private var origText = ""
    private var origFlag = false
    private var origItems: List<String> = emptyList()

    init {
        val n = field.node
        when (n) {
            is JStr -> {
                kind = FKind.STR; text = n.value; quoteChar = n.quote
            }
            is JNum -> {
                kind = FKind.NUM; text = n.raw
            }
            is JBool -> {
                kind = FKind.BOOL; flag = n.value
            }
            is JArr -> {
                val simple = n.items.all { it is JStr || it is JNum }
                if (simple) {
                    kind = FKind.LIST
                    numericList = n.items.isNotEmpty() && n.items.all { it is JNum }
                    val vals = n.items.map { if (it is JStr) it.value else (it as JNum).raw }
                    val first = n.items.firstOrNull()
                    if (first is JStr) quoteChar = first.quote
                    val sfx = "@s.whatsapp.net"
                    if (vals.isNotEmpty() && n.items.all { it is JStr } && vals.all { it.endsWith(sfx) }) {
                        suffix = sfx
                        items.addAll(vals.map { it.removeSuffix(sfx) })
                    } else {
                        items.addAll(vals)
                    }
                } else {
                    kind = FKind.READONLY
                }
            }
            else -> kind = FKind.READONLY
        }
        origText = text
        origFlag = flag
        origItems = items.toList()
    }

    val suffixText: String get() = suffix

    val valid: Boolean
        get() = when (kind) {
            FKind.NUM -> NUMBER.matches(text.trim())
            else -> true
        }

    val dirty: Boolean
        get() = when (kind) {
            FKind.STR, FKind.NUM -> text != origText
            FKind.BOOL -> flag != origFlag
            FKind.LIST -> items.toList() != origItems
            FKind.READONLY -> false
        }

    /** Literal pengganti, atau null bila tidak berubah / tidak valid. */
    fun literal(): String? {
        if (!dirty || !valid) return null
        return when (kind) {
            FKind.STR -> ConfigParser.quote(text, quoteChar)
            FKind.NUM -> text.trim()
            FKind.BOOL -> flag.toString()
            FKind.LIST -> {
                val parts = items.map { it.trim() }.filter { it.isNotEmpty() }.map {
                    if (numericList && NUMBER.matches(it)) it else ConfigParser.quote(it + suffix, quoteChar)
                }
                "[" + parts.joinToString(", ") + "]"
            }
            FKind.READONLY -> null
        }
    }

    companion object {
        val NUMBER = Regex("[-+]?(?:0[xX][0-9a-fA-F]+|(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?)")
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Label ramah pemula

class LabelSet(val titles: Map<String, String>, val hints: Map<String, String>)

object Labels {
    private val builtinTitles = mapOf(
        "phoneNumber" to "Nomor WhatsApp bot",
        "owner" to "Nomor owner",
        "botName" to "Nama bot",
        "ownerName" to "Nama owner",
        "defaultPrefix" to "Prefix perintah",
        "prefix" to "Prefix perintah",
        "tim" to "Watermark / tim"
    )
    private val builtinHints = mapOf(
        "phoneNumber" to "Nomor yang dipasangkan jadi bot (pairing). Awali kode negara, tanpa + dan tanpa spasi. Contoh: 628123456789",
        "owner" to "Nomor pemilik bot. Satu nomor per baris, awali kode negara."
    )

    fun load(root: File): LabelSet {
        val titles = HashMap<String, String>(builtinTitles)
        val hints = HashMap<String, String>(builtinHints)
        try {
            val f = File(root, "launcher.json")
            if (f.isFile) {
                val labels = JSONObject(f.readText()).optJSONObject("labels")
                if (labels != null) {
                    val it = labels.keys()
                    while (it.hasNext()) {
                        val k = it.next()
                        val o = labels.optJSONObject(k)
                        if (o != null) {
                            o.optString("title", "").takeIf { t -> t.isNotBlank() }?.let { t -> titles[k] = t }
                            o.optString("hint", "").takeIf { t -> t.isNotBlank() }?.let { t -> hints[k] = t }
                        } else {
                            val t = labels.optString(k, "")
                            if (t.isNotBlank()) titles[k] = t
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return LabelSet(titles, hints)
    }

    fun humanize(key: String): String {
        val spaced = key.replace(Regex("([a-z0-9])([A-Z])"), "$1 $2").replace('_', ' ').replace('-', ' ').trim()
        return spaced.replaceFirstChar { it.uppercase() }
    }

    fun title(set: LabelSet, f: CfgField): String = set.titles[f.dotted] ?: set.titles[f.key] ?: humanize(f.key)

    fun hint(set: LabelSet, f: CfgField): String? = set.hints[f.dotted] ?: set.hints[f.key] ?: f.comment

    fun groupTitle(set: LabelSet, group: String): String =
        set.titles[group] ?: group.split('.').joinToString(" › ") { humanize(it) }
}

object ConfigFiles {
    private val skip = setOf(
        "package.json", "package-lock.json", "tsconfig.json", "jsconfig.json", "launcher.json", "manifest.json"
    )

    /** Berkas pengaturan di folder bot: dari launcher.json (configFiles) atau tebakan (settings.*, config.*, *.json). */
    fun list(root: File): List<File> {
        try {
            val meta = File(root, "launcher.json")
            if (meta.isFile) {
                val arr = JSONObject(meta.readText()).optJSONArray("configFiles")
                if (arr != null) {
                    val out = ArrayList<File>()
                    for (i in 0 until arr.length()) {
                        val f = File(root, arr.optString(i))
                        if (f.isFile) out.add(f)
                    }
                    if (out.isNotEmpty()) return out
                }
            }
        } catch (_: Throwable) {
        }
        val kids = root.listFiles() ?: return emptyList()
        return kids.filter { f ->
            val n = f.name.lowercase()
            val ext = n.substringAfterLast('.', "")
            f.isFile && f.length() < 256 * 1024 && n !in skip && ext in setOf("mjs", "js", "cjs", "json") &&
                (n.startsWith("settings") || n.startsWith("config") || ext == "json")
        }.sortedWith(compareBy({ if (it.name.lowercase().startsWith("settings")) 0 else 1 }, { it.name }))
    }
}
