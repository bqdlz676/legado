package io.legado.app.core.a2.phone2

/**
 * 号码归一辅助件：数字抽取、国家码前缀表、分机标记识别、尾号掩码口径。
 *
 * 为什么字典单独成件：核心件只编排三态回执；前缀表与分隔符族是可扩展口径，
 * 后续加国家 / 地区码只动本表，不动解析与校验流程。全部字符扫描，不引正则。
 */
object PhoneDigits2 {

    /** 合法格式分隔符：空白、短横、点、括号、斜杠、制表符；其余非数字字符进非法留痕。 */
    private val SEPARATORS = setOf(' ', '-', '.', '(', ')', '/', '\u00A0', '\t')

    /**
     * 已知国家 / 地区码前缀（长前缀在前，避免短码误切）。
     * 只做前缀分隔对照，不挂归属地库、不查号段实名信息。
     */
    val COUNTRY_PREFIXES: List<String> = listOf(
        "852", "853", "886", "371",
        "86", "1", "44", "81", "65", "61", "82", "7", "33", "49", "39", "34", "91", "60", "66", "84",
    )

    /** 国内号长度合法区间（不含国家码）；总位数上限按 ITU E.164 取 15。 */
    const val MIN_NATIONAL_DIGITS = 5
    const val MAX_DIGITS = 15

    /** 数字抽取结果。 */
    data class DigitExtract(
        val digits: String,
        val illegalChars: List<PhoneIllegalChar2>,
        val hadPlus: Boolean,
    )

    /** 抽取数字位与非法字符留痕；`hadPlus` 记录是否出现加号。 */
    fun extract(raw: String): DigitExtract {
        val digits = StringBuilder()
        val illegal = mutableListOf<PhoneIllegalChar2>()
        var hadPlus = false
        raw.forEachIndexed { i, c ->
            when {
                c.isDigit() -> digits.append(c)
                c == '+' -> hadPlus = true
                SEPARATORS.contains(c) -> Unit
                else -> illegal.add(PhoneIllegalChar2(i, c))
            }
        }
        return DigitExtract(digits.toString(), illegal.toList(), hadPlus)
    }

    /** 国家码分隔：按已知表最长前缀匹配；未命中返 null 与整串。 */
    fun splitCountry(digits: String): Pair<String?, String> {
        for (prefix in COUNTRY_PREFIXES) {
            if (digits.startsWith(prefix)) return prefix to digits.substring(prefix.length)
        }
        return null to digits
    }

    /**
     * 分机号切分；返回 号码主体 to 分机数字（null 记无分机）。
     * 标记优先级：`;` → 中文「分机」→ `ext` 各写法 → 数字间的 `x/X`。
     */
    fun splitExtension(body: String): Pair<String, String?> {
        val semi = body.indexOf(';')
        if (semi >= 0) return body.substring(0, semi) to digitsOnly(body.substring(semi + 1))

        val cn = body.indexOf("分机")
        if (cn >= 0) return body.substring(0, cn) to digitsOnly(body.substring(cn + 2))

        for (marker in listOf("ext", "EXT", "Ext")) {
            val i = body.indexOf(marker)
            if (i > 0) return body.substring(0, i) to digitsOnly(body.substring(i + marker.length))
        }

        for (i in body.indices) {
            val c = body[i]
            val digitFlanked = i > 0 && body[i - 1].isDigit() &&
                i + 1 < body.length && body[i + 1].isDigit()
            if ((c == 'x' || c == 'X') && digitFlanked) {
                return body.substring(0, i) to digitsOnly(body.substring(i + 1))
            }
        }
        return body to null
    }

    /** 尾号掩码：前 3 位明文、末 4 位明文，中间打 `*`；短串按位收口。 */
    fun mask(national: String): String {
        val len = national.length
        if (len <= 4) return "*".repeat(len)
        if (len <= 7) return national.first() + "*".repeat(len - 1)
        val head = national.substring(0, 3)
        val tail = national.substring(len - 4)
        return head + "*".repeat(len - 7) + tail
    }

    /** 仅保留数字；空串返 null。 */
    internal fun digitsOnly(text: String): String? {
        val sb = StringBuilder()
        text.forEach { if (it.isDigit()) sb.append(it) }
        return if (sb.isEmpty()) null else sb.toString()
    }
}
