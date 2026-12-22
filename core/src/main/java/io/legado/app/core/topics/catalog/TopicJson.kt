package io.legado.app.core.topics.catalog

/**
 * 专题小件的极小 JSON 读取工具（纯 JDK，不引第三方库）。
 *
 * 为什么单独立件：专题包内 JSON 是数据脚本离线生成的封闭口径，但搬运 / 手抄 / 版本
 * 漂移时仍可能带 BOM、尾逗号或杂散控制字符；内核不能因为一份坏件让整个专题目录崩掉。
 * 解析失败一律收口为 [JsonOutcome.Malformed]（出错偏移 + 原因），不向调用侧抛异常。
 *
 * 受理口径：对象 / 数组 / 字符串 / 数字 / 布尔 / null；容错三处——
 * - 开头 BOM（U+FEFF）剥除一次；
 * - 对象、数组允许尾逗号（`,` 后直接闭括号）；
 * - 字符串外的杂散 C0 控制字符按空白跳过；字符串内裸控制字符保留不判死。
 * 不受理：注释、单引号、未加引号的键；遇到即按畸形返回 [JsonOutcome.Malformed]。
 */
sealed interface JsonOutcome {

    /** 解析成功：归一值为 [LinkedHashMap] / [ArrayList] / [String] / [Double] / [Boolean] / null。 */
    data class Ok(val value: Any?) : JsonOutcome

    /** 解析失败：[offset] 为出错位置（越界时钳到文末），[reason] 供降级留痕回源。 */
    data class Malformed(val offset: Int, val reason: String) : JsonOutcome
}

object TopicJson {

    /** 解析入口：null / 空白文本按畸形返回，偏移 0。 */
    fun parse(text: String?): JsonOutcome {
        if (text == null) return JsonOutcome.Malformed(0, "文本缺失")
        if (text.isEmpty()) return JsonOutcome.Malformed(0, "文本为空")
        return runCatching { Parser(text).parse() }
            .fold(
                onSuccess = { JsonOutcome.Ok(it) },
                onFailure = { fail ->
                    val e = fail as? JsonFail ?: JsonFail(text.length, fail.message ?: "未知解析错误")
                    JsonOutcome.Malformed(e.offset.coerceIn(0, text.length), e.reason)
                },
            )
    }

    /** 取对象视图：非对象返空表；通配符收口，避免泛型 Map 未检取转换告警。 */
    fun obj(value: Any?): Map<String, Any?> =
        (value as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } ?: emptyMap()

    /** 取数组视图：非数组返空表；通配符收口，避免泛型 List 未检取转换告警。 */
    fun arr(value: Any?): List<Any?> =
        (value as? List<*>)?.toList() ?: emptyList()

    /** 取字符串：非字符串返 null。 */
    fun str(value: Any?): String? = value as? String

    /** 取数值：兼容 Double / Int / Long 落法；非数值返 null。 */
    fun num(value: Any?): Double? = when (value) {
        is Double -> value
        is Int -> value.toDouble()
        is Long -> value.toDouble()
        else -> null
    }

    /** 取布尔：非布尔返 null。 */
    fun bool(value: Any?): Boolean? = value as? Boolean

    /** 解析期内部失败信号：被 [parse] 收口成 [JsonOutcome.Malformed]，不外泄。 */
    private class JsonFail(val offset: Int, val reason: String) : Exception(reason)

    /** 递归下降解析器：游标就地推进，不复制原文。 */
    private class Parser(private val src: String) {
        private var pos: Int = 0

        /** 读完整文档：根值读完后不允许残留非空白内容。 */
        fun parse(): Any? {
            skipNoise()
            val value = readValue()
            skipNoise()
            if (pos < src.length) fail("尾部残留内容 @$pos")
            return value
        }

        /** 读一个 JSON 值；起始位越界即失败。 */
        private fun readValue(): Any? {
            if (pos >= src.length) fail("意外结束")
            return when (src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                '-', '+', '.', in '0'..'9' -> readNumber()
                else -> fail("非法值起始字符 '${src[pos]}' @$pos")
            }
        }

        /** 读对象：键值按出现顺序入 LinkedHashMap，保原始排列；容忍尾逗号。 */
        private fun readObject(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            pos++ // 吞 '{'
            skipNoise()
            if (pos < src.length && src[pos] == '}') { pos++; return out }
            while (true) {
                skipNoise()
                val key = readString()
                skipNoise()
                expect(':')
                skipNoise()
                out[key] = readValue()
                skipNoise()
                when {
                    pos >= src.length -> fail("对象未闭合")
                    src[pos] == ',' -> {
                        pos++
                        skipNoise()
                        // 尾逗号容错：逗号后直接闭括号即收尾
                        if (pos < src.length && src[pos] == '}') { pos++; break }
                    }
                    src[pos] == '}' -> { pos++; break }
                    else -> fail("对象键值后期期望 , 或 } @$pos")
                }
            }
            return out
        }

        /** 读数组：元素顺序保留；容忍尾逗号。 */
        private fun readArray(): List<Any?> {
            val out = ArrayList<Any?>()
            pos++ // 吞 '['
            skipNoise()
            if (pos < src.length && src[pos] == ']') { pos++; return out }
            while (true) {
                out.add(readValue())
                skipNoise()
                when {
                    pos >= src.length -> fail("数组未闭合")
                    src[pos] == ',' -> {
                        pos++
                        skipNoise()
                        if (pos < src.length && src[pos] == ']') { pos++; break }
                    }
                    src[pos] == ']' -> { pos++; break }
                    else -> fail("数组元素后期期望 , 或 ] @$pos")
                }
            }
            return out
        }

        /** 读字符串：标准转义与 Unicode 码位；裸控制字符保留，引号闭合失败收口为畸形。 */
        private fun readString(): String {
            val out = StringBuilder()
            pos++ // 吞开引号
            while (pos < src.length) {
                val c = src[pos]
                when {
                    c == '"' -> { pos++; return out.toString() }
                    c == '\\' -> {
                        pos++
                        if (pos >= src.length) fail("转义未闭合")
                        when (src[pos]) {
                            '"' -> { out.append('"'); pos++ }
                            '\\' -> { out.append('\\'); pos++ }
                            '/' -> { out.append('/'); pos++ }
                            'b' -> { out.append('\b'); pos++ }
                            'f' -> { out.append('\u000C'); pos++ }
                            'n' -> { out.append('\n'); pos++ }
                            'r' -> { out.append('\r'); pos++ }
                            't' -> { out.append('\t'); pos++ }
                            'u' -> out.append(readUnicode())
                            else -> fail("未知转义 \\${src[pos]} @$pos")
                        }
                    }
                    else -> { out.append(c); pos++ }
                }
            }
            fail("字符串未闭合")
        }

        /** 读 `\uXXXX` 四位十六进制码位并吞掉五个字符；非法码位失败由入口收口。 */
        private fun readUnicode(): Char {
            if (pos + 5 > src.length) fail("Unicode 转义不完整")
            val hex = src.substring(pos + 1, pos + 5)
            val code = hex.toIntOrNull(16) ?: fail("Unicode 码位非法：$hex")
            pos += 5
            return code.toChar()
        }

        /** 读字面量：true / false / null；拼写不符失败由入口收口。 */
        private fun readLiteral(word: String, value: Any?): Any? {
            if (!src.startsWith(word, pos)) fail("字面量拼写不符 @$pos")
            pos += word.length
            return value
        }

        /** 读数字：整数 / 小数 / 科学计数；落不回 Double 即失败。 */
        private fun readNumber(): Any? {
            val start = pos
            while (pos < src.length && src[pos] in "-+.eE0123456789") pos++
            val token = src.substring(start, pos)
            return token.toDoubleOrNull() ?: fail("数字非法：$token")
        }

        /** 跳过空白与杂散 C0 控制字符；开头 BOM 只剥一次。 */
        private fun skipNoise() {
            if (pos == 0 && src.isNotEmpty() && src[0] == '\uFEFF') pos++
            while (pos < src.length) {
                val c = src[pos]
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c.code < 0x20) pos++
                else break
            }
        }

        /** 期望冒号：缺位失败由入口收口，不静默跳过。 */
        private fun expect(ch: Char) {
            if (pos >= src.length || src[pos] != ch) fail("期望 '$ch' @$pos")
            pos++
        }

        private fun fail(reason: String): Nothing = throw JsonFail(pos, reason)
    }
}
