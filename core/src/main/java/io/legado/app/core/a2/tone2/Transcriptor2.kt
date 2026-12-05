package io.legado.app.core.a2.tone2

/**
 * 数字标法 ↔ 符号标法互转辅助件。
 *
 * 调号落位口径：优先落在 a / o / e 上；无 a/o/e 时落 i / u / ü；iu、ui 相连时
 * 标在后一个元音上。轻声（0）与缺失不标调号。表为不可变常量，纯函数无状态。
 */
object Transcriptor2 {

    /** 元音 → [轻声, 一声, 二声, 三声, 四声] 调号字符。 */
    private val VOWEL_MARKS: Map<Char, CharArray> = mapOf(
        'a' to charArrayOf('a', 'ā', 'á', 'ǎ', 'à'),
        'o' to charArrayOf('o', 'ō', 'ó', 'ǒ', 'ò'),
        'e' to charArrayOf('e', 'ē', 'é', 'ě', 'è'),
        'i' to charArrayOf('i', 'ī', 'í', 'ǐ', 'ì'),
        'u' to charArrayOf('u', 'ū', 'ú', 'ǔ', 'ù'),
        'ü' to charArrayOf('ü', 'ǖ', 'ǘ', 'ǚ', 'ǜ'),
    )

    /** 调号字符 → (plain vowel, tone)；用于从符号标法反解数字标法。 */
    private val ACCENT_REVERSE: Map<Char, Pair<Char, Int>> = buildMap {
        VOWEL_MARKS.forEach { (vowel, marks) ->
            marks.forEachIndexed { index, accented ->
                if (index > 0) put(accented, vowel to index)
            }
        }
    }

    /**
     * 从符号标法反解字母体与声调；token 不含调号时返 null。
     *
     * @return Pair(去调号字母体, 声调 1..4)；轻声元音无调号，不在此反解范围
     */
    fun decodeDiacritic(token: String): Pair<String, Int>? {
        token.forEachIndexed { index, c ->
            val hit = ACCENT_REVERSE[c]
            if (hit != null) {
                val plain = hit.first
                val base = token.substring(0, index) + plain + token.substring(index + 1)
                return base to hit.second
            }
        }
        return null
    }

    /** 渲染符号标法；tone 非 1..4 时原样返回字母体。 */
    fun placeMark(base: String, tone: Int): String {
        if (tone !in 1..4) return base
        val target = targetVowel(base) ?: return base
        val marks = VOWEL_MARKS.getValue(target)
        val accented = marks[tone]
        val idx = base.indexOf(target)
        return base.substring(0, idx) + accented + base.substring(idx + 1)
    }

    /** 渲染数字标法：1..4 尾附数字；轻声补 0；缺失不补。 */
    fun digitForm(base: String, tone: Int): String = when (tone) {
        in 1..4 -> base + tone
        0 -> base + "0"
        else -> base
    }

    /** 按 a/o/e 优先、iu/ui 落后者的口径挑标调元音；无可标元音返 null。 */
    private fun targetVowel(base: String): Char? {
        for (v in charArrayOf('a', 'o', 'e')) {
            if (base.contains(v)) return v
        }
        val hasI = base.contains('i')
        val hasU = base.contains('u') || base.contains('ü')
        if (hasI && hasU) {
            val iPos = base.indexOf('i')
            val uPos = maxOf(base.indexOf('u'), base.indexOf('ü'))
            return if (uPos > iPos) base[uPos] else 'i'
        }
        return when {
            base.contains('i') -> 'i'
            base.contains('u') -> 'u'
            base.contains('ü') -> 'ü'
            else -> null
        }
    }
}
