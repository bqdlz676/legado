package io.legado.app.contrast.sim

/**
 * 零依赖最小 JSON 解析器：只为本项目的战役数据服务（ENG-002：换一场仗只换 JSON，不换代码）。
 * 为什么不用 org.json：Android 单元测试里 android.jar 的 org.json 是抛 Stub 的空壳，
 * 要它就得再加 testOptions 或第三方依赖；引擎是纯 JVM 契约（ENG-028 离线跑），自解析最稳。
 * 数字统一进 Double，对象用 LinkedHashMap 保序，数组用 List；语法错抛 JsonSyntaxError（调用方兜底）。
 */
object Json {
    class JsonSyntaxError(message: String) : Exception(message)

    fun parse(text: String): Any? = Parser(text).run { val v = value(); skipWs(); v }

    @Suppress("UNCHECKED_CAST")
    fun obj(v: Any?): Map<String, Any?> = v as? Map<String, Any?> ?: emptyMap()

    @Suppress("UNCHECKED_CAST")
    fun arr(v: Any?): List<Any?> = v as? List<Any?> ?: emptyList()

    fun str(v: Any?, d: String = ""): String = v as? String ?: d

    fun num(v: Any?, d: Double = 0.0): Double = (v as? Number)?.toDouble() ?: d

    fun int(v: Any?, d: Int = 0): Int = (v as? Number)?.toInt() ?: d

    fun bool(v: Any?, d: Boolean = false): Boolean = v as? Boolean ?: d

    private class Parser(private val s: String) {
        private var i = 0

        fun skipWs() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++
        }

        fun value(): Any? {
            skipWs()
            if (i >= s.length) throw JsonSyntaxError("JSON 意外结束 @$i")
            return when (s[i]) {
                '{' -> objectValue()
                '[' -> arrayValue()
                '"' -> stringValue()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> numberValue()
            }
        }

        private fun expect(word: String) {
            if (!s.startsWith(word, i)) throw JsonSyntaxError("期望 $word @$i")
            i += word.length
        }

        private fun objectValue(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            i++ // {
            skipWs()
            if (i < s.length && s[i] == '}') { i++; return map }
            while (true) {
                skipWs()
                val key = stringValue()
                skipWs()
                if (i >= s.length || s[i] != ':') throw JsonSyntaxError("键 $key 后缺冒号 @$i")
                i++
                map[key] = value()
                skipWs()
                if (i >= s.length) throw JsonSyntaxError("对象未闭合")
                when (s[i]) {
                    ',' -> i++
                    '}' -> { i++; return map }
                    else -> throw JsonSyntaxError("对象成员后有非法字符 ${s[i]} @$i")
                }
            }
        }

        private fun arrayValue(): List<Any?> {
            val list = ArrayList<Any?>()
            i++ // [
            skipWs()
            if (i < s.length && s[i] == ']') { i++; return list }
            while (true) {
                list.add(value())
                skipWs()
                if (i >= s.length) throw JsonSyntaxError("数组未闭合")
                when (s[i]) {
                    ',' -> i++
                    ']' -> { i++; return list }
                    else -> throw JsonSyntaxError("数组元素后有非法字符 ${s[i]} @$i")
                }
            }
        }

        private fun stringValue(): String {
            if (i >= s.length || s[i] != '"') throw JsonSyntaxError("期望字符串 @$i")
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= s.length) throw JsonSyntaxError("转义未完成")
                        when (val e = s[i++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'n' -> sb.append('\n')
                            't' -> sb.append('\t')
                            'r' -> sb.append('\r')
                            'u' -> {
                                if (i + 4 > s.length) throw JsonSyntaxError("\\u 转义不足 4 位")
                                sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4
                            }
                            else -> throw JsonSyntaxError("未知转义 \\$e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw JsonSyntaxError("字符串未闭合")
        }

        private fun numberValue(): Double {
            val start = i
            if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
            while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == 'e' || s[i] == 'E')) i++
            if (start == i) throw JsonSyntaxError("非法 token @$i: ${s[i]}")
            return s.substring(start, i).toDoubleOrNull() ?: throw JsonSyntaxError("非法数字 ${s.substring(start, i)}")
        }
    }
}