package io.legado.app.core.data.progsync

/**
 * 阅读进度云同步 · 最小 JSON 编解码（纯 JDK，无外部依赖）。
 *
 * 〔为什么自写而不引 JSON 库〕core 主侧按纯净度门禁只允许 JDK 类（testImplementation 仅
 * JUnit），不能在 main 侧引入 Gson / kotlinx.serialization。本件只覆盖本协议需要的值文法：
 * 对象、数组、字符串、整数、小数、布尔、null；足以把四类条目文档编解码并在往返中保留未知字段。
 *
 * 〔值模型〕对象用 [LinkedHashMap] 保插入序，数组用 [List]；数字整数落 [Long]，小数落
 * [Double]。解析器对未知键 / 未知值原样收进 Map / List，供上层放进 `extras` 向前兼容保留。
 *
 * 〔边界〕不支持 JSON 注释、尾逗号、Unicode 转义以外的特殊字面量；非法输入抛出
 * [IllegalStateException]，由编解码层兜底成「跳过该文档」，不把畸形串透传给裁决器。
 */
internal object ProgSyncJson {

    /** 把一个受支持的值编成 JSON 文本。 */
    fun stringify(value: Any?): String = buildString { appendValue(value) }

    /** 把 JSON 文本解析成值模型；文法非法时抛 [IllegalStateException]。 */
    fun parse(text: String): Any? = Parser(text).parseValue()

    private fun StringBuilder.appendValue(value: Any?) {
        when (value) {
            null -> append("null")
            is Boolean -> append(if (value) "true" else "false")
            is Long -> append(value.toString())
            is Int -> append(value.toString())
            is Short -> append(value.toString())
            is Byte -> append(value.toString())
            is Double -> append(numberText(value))
            is Float -> append(numberText(value.toDouble()))
            is String -> appendString(value)
            is Map<*, *> -> {
                append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) append(',')
                    first = false
                    appendString(k.toString())
                    append(':')
                    appendValue(v)
                }
                append('}')
            }
            is List<*> -> {
                append('[')
                var first = true
                for (v in value) {
                    if (!first) append(',')
                    first = false
                    appendValue(v)
                }
                append(']')
            }
            else -> throw IllegalStateException("不支持的 JSON 值类型: ${value::class.java.name}")
        }
    }

    private fun numberText(v: Double): String =
        if (v.isFinite() && v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

    private fun StringBuilder.appendString(s: String) {
        append('"')
        for (ch in s) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
        append('"')
    }

    private class Parser(private val text: String) {
        private var pos: Int = 0

        fun parseValue(): Any? {
            skipWs()
            return when {
                pos >= text.length -> error("JSON 意外结束")
                text[pos] == '"' -> parseString()
                text[pos] == '{' -> parseObject()
                text[pos] == '[' -> parseArray()
                text.startsWith("true", pos) -> { pos += 4; true }
                text.startsWith("false", pos) -> { pos += 5; false }
                text.startsWith("null", pos) -> { pos += 4; null }
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            expect('{')
            skipWs()
            if (peek() == '}') { pos++; return out }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                expect(':')
                out[key] = parseValue()
                skipWs()
                when (peek()) {
                    ',' -> { pos++ }
                    '}' -> { pos++; break }
                    else -> error("对象期望 ',' 或 '}'")
                }
            }
            return out
        }

        private fun parseArray(): List<Any?> {
            val out = mutableListOf<Any?>()
            expect('[')
            skipWs()
            if (peek() == ']') { pos++; return out }
            while (true) {
                out.add(parseValue())
                skipWs()
                when (peek()) {
                    ',' -> { pos++ }
                    ']' -> { pos++; break }
                    else -> error("数组期望 ',' 或 ']'")
                }
            }
            return out
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (true) {
                if (pos >= text.length) error("字符串未闭合")
                val ch = text[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= text.length) error("转义未闭合")
                        val e = text[pos++]
                        when (e) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                if (pos + 4 > text.length) error("\\u 转义不足")
                                val hex = text.substring(pos, pos + 4)
                                pos += 4
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> error("非法转义 \\$e")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
        }

        private fun parseNumber(): Any? {
            val start = pos
            while (pos < text.length && text[pos].let { it in '0'..'9' || it in ".eE+-" }) pos++
            val raw = text.substring(start, pos)
            if (raw.isEmpty()) error("非法数字")
            return if (raw.any { it in ".eE" }) raw.toDouble() else raw.toLong()
        }

        private fun skipWs() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        private fun peek(): Char = if (pos < text.length) text[pos] else '\u0000'

        private fun expected(c: Char): Nothing = error("期望 '$c'，实际 '${peek()}'")
        private fun expect(c: Char) { if (peek() != c) expected(c); pos++ }

        private fun error(msg: String): Nothing =
            throw IllegalStateException("JSON 解析失败 @$pos: $msg")
    }
}
