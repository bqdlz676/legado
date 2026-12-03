package io.legado.app.core.text.sortkey

/**
 * 排序键内核：拼音 / 笔画 / 部首全部由调用方注入，本件不读字典资产、不内置字表。
 *
 * 〔注入口径〕三个回调入参都是单字串（一次一个字，兼容代理对扩展字），返回 `null` 表示该字
 * 在当前来源缺键；本件对 `null` 一律兜底落末尾，绝不抛异常。
 *
 * 〔键构造口径〕
 * - 音序：逐字拼「音节 · 声调位 · 原字」，同音节再分声调，同声调再按原字码位兜底，保证全序
 *   确定；声调位从拼音串末尾数字解析（1/2/3/4，轻声与未知记 0），无尾数字按未知声调。
 * - 笔画 / 部首：逐字把整数补零定宽成字符串，使字符串字典序与数值序一致；缺值落末尾段。
 * - Unicode：直接取原串码位序，不缺键。
 *
 * 〔并列消解〕任一层并列都再交下一层，最末层是原字 / 原串码位；同一输入两次构造逐段一致，
 * 不依赖外部排序算法的稳定性。
 *
 * @param pinyinOf 单字 → 主音拼音串（多音字由注入方取定主音，本件不挑读音）；`null` / 空白为缺拼音
 * @param strokesOf 单字 → 笔画数；`null` 为缺笔画
 * @param radicalOf 单字 → 部首序号；`null` 为缺部首
 */
class SortKeys(
    val pinyinOf: (String) -> String?,
    val strokesOf: (String) -> Int?,
    val radicalOf: (String) -> Int?,
) {

    /** 键段内部分隔符：取不可见控制符，避免与拼音字母、汉字或数字相撞造成伪并列。 */
    private companion object {
        const val SEP = "\u001F"
        const val MISSING = "\uFFFD"
        const val NUM_WIDTH = 6
    }

    /**
     * 构造一条目在指定模式下的排序键；`null` / 空白条目按缺键段落末尾，不抛异常。
     */
    fun key(text: String?, mode: SortMode): String {
        if (text.isNullOrEmpty()) return MISSING
        return when (mode) {
            SortMode.PINYIN -> pinyinKey(text)
            SortMode.STROKE -> integerKey(text, strokesOf)
            SortMode.RADICAL -> integerKey(text, radicalOf)
            SortMode.UNICODE -> text
        }
    }

    /**
     * 是否降级：任一关键字缺键落末尾段，或条目为空 / `null`；Unicode 模式永不降级。
     * 供 [SortExplain] 标注，排序本身不依赖此标记。
     */
    fun isDegraded(text: String?, mode: SortMode): Boolean {
        if (text.isNullOrEmpty()) return true
        return when (mode) {
            SortMode.PINYIN -> eachChar(text).any { pinyinOf(it).isNullOrBlank() }
            SortMode.STROKE -> eachChar(text).any { strokesOf(it) == null }
            SortMode.RADICAL -> eachChar(text).any { radicalOf(it) == null }
            SortMode.UNICODE -> false
        }
    }

    /** 音序键：逐字「音节 · 声调位 · 原字」；缺拼音该字落 MISSING 段。 */
    private fun pinyinKey(text: String): String {
        val parts = eachChar(text).map { ch ->
            val py = pinyinOf(ch)
            if (py.isNullOrBlank()) {
                MISSING
            } else {
                val (syllable, tone) = splitTone(py.trim())
                buildString {
                    append(syllable.lowercase())
                    append(SEP); append(tone.toString().padStart(2, '0'))
                    append(SEP); append(ch)
                }
            }
        }
        return parts.joinToString(SEP)
    }

    /** 整数键（笔画 / 部首）：逐字补零定宽；缺值落 MISSING 段。 */
    private fun integerKey(text: String, lookup: (String) -> Int?): String {
        val parts = eachChar(text).map { ch ->
            val n = lookup(ch)
            if (n == null) MISSING else n.toString().padStart(NUM_WIDTH, '0')
        }
        return parts.joinToString(SEP)
    }

    /**
     * 拆分拼音串与声调位：末尾数字 1-4 为声调，5 / 0 记轻声，其余记未知 0；
     * 无声调尾数字时音节原样、声调记 0。
     */
    private fun splitTone(pinyin: String): Pair<String, Int> {
        val last = pinyin.lastOrNull() ?: return pinyin to 0
        if (!last.isDigit()) return pinyin to 0
        val tone = last.digitToInt().coerceIn(0, 5)
        return pinyin.dropLast(1) to tone
    }

    /** 按码点拆成单字串列表：扩展 B 等代理对不被拆成两半，注入回调拿到的是完整字。 */
    private fun eachChar(text: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            out += StringBuilder().appendCodePoint(cp).toString()
            i += if (cp >= 0x10000) 2 else 1
        }
        return out
    }
}
