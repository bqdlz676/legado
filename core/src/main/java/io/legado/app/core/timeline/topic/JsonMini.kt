package io.legado.app.core.timeline.topic

/**
 * 最小 JSON 只读解析器（纯 JDK，零外部库；core main 不引 org.json / kotlinx）。
 *
 * 为什么自建：core main 禁平台依赖，仓内既有解析器只吃 TSV / CSV；专题五份资产是
 * JSON，需要一条与平台无关的取值缝。本件只解析本仓资产用到的子集：对象 / 数组 /
 * 字符串 / 数字 / true / false / null；任何畸形输入返 null，不抛异常穿透。
 *
 * 边界口径：数字统一落成 [Double]，年份 / 月日由调用侧用 `toIntOrNull` 收口；
 * 字符串内转义只覆盖 JSON 标准转义与 `\uXXXX`，其余原样保留。
 */
internal object JsonMini {

    /** 解析入口：空白 / 缺失文本返 null；根节点为对象或数组。 */
    fun parse(text: String?): Any? {
        if (text.isNullOrBlank()) return null
        return runCatching { Parser(text).readValue() }.getOrNull()
    }

    /** 取对象视图：非对象返空表；通配符收口，避免泛型 Map 未检取转换告警。 */
    fun obj(value: Any?): Map<String, Any?> =
        (value as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } ?: emptyMap()

    /** 取数组视图：非数组返空表；通配符收口，避免泛型 List 未检取转换告警。 */
    fun arr(value: Any?): List<Any?> =
        (value as? List<*>)?.toList() ?: emptyList()

    /** 取字符串：非字符串返 null。 */
    fun str(value: Any?): String? = value as? String

    /** 取数值：兼容 Double / Int / Long 三种落法，非数值返 null。 */
    fun num(value: Any?): Double? = when (value) {
        is Double -> value
        is Int -> value.toDouble()
        is Long -> value.toDouble()
        else -> null
    }

    /** 递归下降解析器：游标就地推进，不复制原文。 */
    private class Parser(private val src: String) {
        private var pos: Int = 0

        /** 读一个 JSON 值；读完不强制收尾，供调用侧按需再查尾部。 */
        fun readValue(): Any? {
            skipWs()
            return when (src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> readNumber()
            }
        }

        /** 读对象：键值对按出现顺序入 LinkedHashMap，保资产原始排列。 */
        private fun readObject(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            pos++ // 吞 '{'
            skipWs()
            if (src[pos] == '}') { pos++; return out }
            while (true) {
                skipWs()
                val key = readString()
                skipWs()
                expect(':')
                val value = readValue()
                out[key] = value
                skipWs()
                when (src[pos]) {
                    ',' -> { pos++; continue }
                    '}' -> { pos++; break }
                    else -> throw IllegalStateException("对象键值后期望 , 或 }")
                }
            }
            return out
        }

        /** 读数组：元素顺序保留；空数组返空表。 */
        private fun readArray(): List<Any?> {
            val out = ArrayList<Any?>()
            pos++ // 吞 '['
            skipWs()
            if (src[pos] == ']') { pos++; return out }
            while (true) {
                out.add(readValue())
                skipWs()
                when (src[pos]) {
                    ',' -> { pos++; continue }
                    ']' -> { pos++; break }
                    else -> throw IllegalStateException("数组元素后期望 , 或 ]")
                }
            }
            return out
        }

        /** 读字符串：处理标准转义与 Unicode 码位；引号闭合失败抛异常由入口收口。 */
        private fun readString(): String {
            val out = StringBuilder()
            pos++ // 吞开引号
            while (pos < src.length) {
                val c = src[pos]
                when (c) {
                    '"' -> { pos++; return out.toString() }
                    '\\' -> {
                        pos++
                        when (src[pos]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> out.append(readUnicode())
                            else -> throw IllegalStateException("未知转义 \\${src[pos]}")
                        }
                        pos++
                    }
                    else -> { out.append(c); pos++ }
                }
            }
            throw IllegalStateException("字符串未闭合")
        }

        /** 读 `\uXXXX` 四位十六进制码位；非法码位抛异常由入口返 null。 */
        private fun readUnicode(): Char {
            val hex = src.substring(pos + 1, pos + 5)
            val code = hex.toInt(16)
            return code.toChar()
        }

        /** 读字面量：true / false / null；拼写不符抛异常由入口收口。 */
        private fun readLiteral(word: String, value: Any?): Any? {
            if (!src.startsWith(word, pos)) throw IllegalStateException("字面量拼写不符")
            pos += word.length
            return value
        }

        /** 读数字：覆盖整数 / 小数 / 科学计数；解析失败返 null 由调用侧落缺考。 */
        private fun readNumber(): Any? {
            val start = pos
            while (pos < src.length && src[pos] in "-+.eE0123456789") pos++
            return src.substring(start, pos).toDoubleOrNull()
        }

        /** 跳过空白：JSON 空白只含空格 / 制表 / 换行 / 回车。 */
        private fun skipWs() {
            while (pos < src.length && src[pos] in " \t\n\r") pos++
        }

        /** 期望冒号：缺位抛异常由入口收口，不静默跳过。 */
        private fun expect(ch: Char) {
            if (src[pos] != ch) throw IllegalStateException("期望 '$ch'")
            pos++
        }
    }
}
