package io.legado.app.core.a2.urlpart2

/**
 * URL 编码辅助件：十六进制判定、百分号编码还原、规范再编码、默认端口表。
 *
 * 为什么单独成件：核心件只编排部件回执；编码字符族与默认端口是可扩展字典，
 * 后续补协议只动本表。全部字符扫描，不引 java.net、不引正则。
 */
object UrlEncode2 {

    /** 十六进制字符值；非十六进制返 -1。 */
    fun hexValue(ch: Char): Int = when (ch) {
        in '0'..'9' -> ch - '0'
        in 'a'..'f' -> ch - 'a' + 10
        in 'A'..'F' -> ch - 'A' + 10
        else -> -1
    }

    /** 编码还原结果。 */
    data class DecodeOut(val decoded: String, val malformed: Boolean)

    /**
     * 百分号编码还原：`%XX` 转对应字符；残缺 `%`（后随非两位十六进制）字面保留，
     * malformed 置 true 交核心件记推定。
     */
    fun decode(segment: String): DecodeOut {
        val sb = StringBuilder()
        var malformed = false
        var i = 0
        while (i < segment.length) {
            val c = segment[i]
            if (c == '%' && i + 2 < segment.length) {
                val h1 = hexValue(segment[i + 1])
                val h2 = hexValue(segment[i + 2])
                if (h1 >= 0 && h2 >= 0) {
                    sb.append(((h1 shl 4) or h2).toChar())
                    i += 3
                    continue
                }
                malformed = true
            }
            sb.append(c)
            i++
        }
        return DecodeOut(sb.toString(), malformed)
    }

    /** 规范再编码：未保留字符与空格转百分号编码，保留字符原样。 */
    fun encode(text: String): String {
        val sb = StringBuilder()
        text.forEach { c ->
            when {
                c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~" -> sb.append(c)
                c == ' ' -> sb.append("%20")
                else -> {
                    val code = c.code
                    sb.append('%')
                    sb.append(hexUpper((code ushr 4) and 0xF))
                    sb.append(hexUpper(code and 0xF))
                }
            }
        }
        return sb.toString()
    }

    /** 协议默认端口；无默认端口表内记录返 null。 */
    fun defaultPort(scheme: String): Int? = when (scheme) {
        "http", "ws" -> 80
        "https", "wss" -> 443
        "ftp" -> 21
        else -> null
    }

    private fun hexUpper(nibble: Int): Char = when (nibble) {
        in 0..9 -> '0' + nibble
        else -> 'A' + (nibble - 10)
    }
}
