package io.legado.app.core.a2.callno2

/**
 * 索书号排序核心件：字母 + 数字混合比较、小数段与卷次比较、同号保序、非法段标注。
 *
 * 比较次序：分类字母（忽略大小写）→ 分类号整数 → 小数段（补零对齐后逐位）→
 * 著者号整数 → 卷次后缀。键全等返回 0；外层排序为稳定排序，同号保持原始先后。
 * 非法号统一排在合法号之后；非法段下标在解析回执里逐项留痕。
 */
object CallNumberSorter2 {

    /**
     * 解析一条索书号。
     * @param raw 待解析原文
     */
    fun parse(raw: String): CallNoRead2 {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return CallNoRead2("", null, null, null, null, emptyList(), CallnoMark2.INVALID, raw)
        }
        val (norm, clamped) = CallNoTokenizer2.normalize(trimmed)
        val tokens = CallNoTokenizer2.tokenize(norm)
        val illegal = tokens.filterIsInstance<CallToken2.Illegal>().map { it.index }

        var letters = ""
        var classInt: Int? = null
        var frac: String? = null
        var cutter: Int? = null
        var volume: String? = null
        var slashSeen = false
        for (token in tokens) {
            when (token) {
                is CallToken2.Letter -> letters += token.value
                is CallToken2.IntSeg -> if (slashSeen) cutter = token.value else classInt = token.value
                is CallToken2.FracSeg -> frac = token.digits
                is CallToken2.Slash -> slashSeen = true
                is CallToken2.Suffix -> volume = token.value
                is CallToken2.Illegal -> Unit
            }
        }

        val mark = when {
            illegal.isNotEmpty() -> CallnoMark2.INVALID
            letters.isEmpty() -> CallnoMark2.INVALID
            clamped -> CallnoMark2.CLAMPED
            volume == null -> CallnoMark2.ASSUMED
            else -> CallnoMark2.PLAIN
        }
        return CallNoRead2(
            letters = letters.uppercase(),
            classInteger = classInt,
            classFraction = frac,
            cutter = cutter,
            volume = volume,
            invalidSegments = illegal,
            mark = mark,
            raw = raw,
        )
    }

    /** 两条索书号键序比较；合法号在前，非法号在后；键全等返回 0。 */
    fun compare(a: String, b: String): Int {
        val ra = parse(a)
        val rb = parse(b)
        val invalidA = ra.mark == CallnoMark2.INVALID
        val invalidB = rb.mark == CallnoMark2.INVALID
        if (invalidA != invalidB) return if (invalidA) 1 else -1

        val byLetters = ra.letters.compareTo(rb.letters)
        if (byLetters != 0) return byLetters
        val byClassInt = compareInt(ra.classInteger, rb.classInteger)
        if (byClassInt != 0) return byClassInt
        val byFrac = compareFraction(ra.classFraction, rb.classFraction)
        if (byFrac != 0) return byFrac
        val byCutter = compareInt(ra.cutter, rb.cutter)
        if (byCutter != 0) return byCutter
        val byVolume = compareVolume(ra.volume, rb.volume)
        if (byVolume != 0) return byVolume
        return 0
    }

    /** 稳定排序：同号保持输入先后；Kotlin stdlib sortedWith 为稳定排序。 */
    fun sort(items: List<String>): List<String> = items.sortedWith(::compare)

    private fun compareInt(a: Int?, b: Int?): Int {
        val av = a ?: -1
        val bv = b ?: -1
        return av.compareTo(bv)
    }

    /** 小数段补尾随零对齐后逐位比较：57 对 6 即 570 对 600。 */
    private fun compareFraction(a: String?, b: String?): Int {
        val ax = a ?: ""
        val bx = b ?: ""
        val width = maxOf(ax.length, bx.length)
        return ax.padEnd(width, '0').compareTo(bx.padEnd(width, '0'))
    }

    /** 卷次后缀：纯数字按整数，否则按串；空后缀排前。 */
    private fun compareVolume(a: String?, b: String?): Int {
        val av = a ?: ""
        val bv = b ?: ""
        val aNum = av.toIntOrNull()
        val bNum = bv.toIntOrNull()
        if (aNum != null && bNum != null) return aNum.compareTo(bNum)
        return av.compareTo(bv)
    }
}
