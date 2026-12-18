package io.legado.app.core.search.defaults

import java.util.ArrayList

/**
 * 内置热门词 JSON 的容错解码器（纯 JVM，不依赖 Android org.json）。
 *
 * 为什么自研薄解析：core 内核零平台依赖，不能引入 Android 运行时 JSON；
 * 入参缺失 / 空白 / 结构损坏一律返回 null，由上层走 kill switch 占位框，
 * 解析过程不向调用方抛异常。
 *
 * 支持两种形态：
 * - `["红楼梦", "西游记"]`
 * - `[{"term": "红楼梦", "tag": "名著"}]`
 */
object HotJsonDecoder {

    /** 解码失败（缺失 / 空白 / 坏 JSON）返回 null；成功返回词条列表（已过滤空词）。 */
    fun decode(raw: String?): List<HotEntry>? {
        if (raw.isNullOrBlank()) return null
        return try {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return null
            val body = trimmed.substring(1, trimmed.length - 1).trim()
            if (body.isEmpty()) return emptyList()
            val items = splitTopLevel(body) ?: return null
            val entries = ArrayList<HotEntry>(items.size)
            for (item in items) {
                val entry = parseItem(item) ?: return null
                if (entry.term.isNotBlank()) entries.add(entry)
            }
            entries
        } catch (e: Exception) {
            null
        }
    }

    /** 按顶层逗号切分；对象 / 字符串内部逗号不下切。切分失败返回 null。 */
    private fun splitTopLevel(body: String): List<String>? {
        val parts = ArrayList<String>()
        var depth = 0
        var inString = false
        var escape = false
        val current = StringBuilder()
        for (ch in body) {
            when {
                escape -> {
                    current.append(ch)
                    escape = false
                }
                ch == '\\' -> {
                    current.append(ch)
                    escape = true
                }
                ch == '"' -> {
                    current.append(ch)
                    inString = !inString
                }
                !inString && (ch == '[' || ch == '{') -> depth += 1
                !inString && (ch == ']' || ch == '}') -> {
                    if (depth == 0) return null
                    depth -= 1
                }
                !inString && ch == ',' && depth == 0 -> {
                    parts.add(current.toString().trim())
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
        }
        if (inString || depth != 0) return null
        parts.add(current.toString().trim())
        return parts
    }

    private fun parseItem(item: String): HotEntry? {
        val t = item.trim()
        if (t.startsWith("\"") && t.endsWith("\"")) {
            val term = unquote(t) ?: return null
            return HotEntry(term = term)
        }
        if (!t.startsWith("{") || !t.endsWith("}")) return null
        val term = extractField(t, "term") ?: return null
        val tag = extractField(t, "tag") ?: ""
        return HotEntry(term = term, tag = tag)
    }

    private fun extractField(obj: String, key: String): String? {
        val needle = "\"$key\""
        val k = obj.indexOf(needle)
        if (k < 0) return null
        val colon = obj.indexOf(':', k + needle.length)
        if (colon < 0) return null
        val after = obj.substring(colon + 1).trimStart()
        if (!after.startsWith("\"")) return null
        val close = after.indexOf('"', 1)
        if (close < 0) return null
        return unquote(after.substring(0, close + 1))
    }

    private fun unquote(literal: String): String? {
        if (literal.length < 2) return null
        val inner = literal.substring(1, literal.length - 1)
        return inner.replace("\\\"", "\"").replace("\\\\", "\\")
    }
}
