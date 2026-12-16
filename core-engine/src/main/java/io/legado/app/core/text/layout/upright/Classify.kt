package io.legado.app.core.text.layout.upright

/**
 * 逐字符分类并切成同类别、同全半角的连续片段。
 *
 * 〔分工〕本件只切串与标类别：方向裁决归 [Rotate]，占列归 [Fit]；不引用兄弟排版包。
 * 全角与半角即便同类别也切开——只有半角才进旋转判定，全角随汉字直立占格。
 */
object Classify {

    /** 片段数可注入上限：超出只标 [Result.overCap]，不截断切分。 */
    const val DEFAULT_CAP: Int = 20000

    /** 分类结果：片段序列 + 是否超片段上限。 */
    data class Result(val runs: List<Run>, val overCap: Boolean)

    /** 单字符裁决：类别、全半角、是否未知兜底。 */
    private data class CharClass(
        val kind: RunKind,
        val halfWidth: Boolean,
        val assumed: Boolean,
        val invalid: Boolean,
    )

    /**
     * 切分整串。
     *
     * @param colPitchPx 缺测宽度回落用的可注入列距（本件不实测字宽）。
     * @param cap 片段数上限；超出不截断，仅在结果上标 [Result.overCap]。
     */
    fun classify(text: String, colPitchPx: Float = 40f, cap: Int = DEFAULT_CAP): Result {
        val out = mutableListOf<Run>()
        var i = 0
        val n = text.length
        while (i < n) {
            val first = classifyCodePoint(text.codePointAt(i))
            var end = codePointEnd(text, i)
            while (end < n) {
                val next = classifyCodePoint(text.codePointAt(end))
                if (next != first) break
                end = codePointEnd(text, end)
            }
            val segment = text.substring(i, end)
            val run = Run.create(
                text = segment,
                kind = first.kind,
                lengthPx = 0f,
                colPitchPx = colPitchPx,
                halfWidth = first.halfWidth,
                assumed = first.assumed,
                invalid = first.invalid,
            )
            if (run != null) out += run
            i = end
        }
        return Result(runs = out, overCap = out.size > cap)
    }

    /** 单码点归类；识别不出的符号归 PUNCT 并标无效兜底。 */
    private fun classifyCodePoint(cp: Int): CharClass = when {
        isHan(cp) -> CharClass(RunKind.HAN, halfWidth = false, assumed = false, invalid = false)

        isHalfLatin(cp) -> CharClass(RunKind.LATIN, halfWidth = true, assumed = false, invalid = false)
        isFullLatin(cp) -> CharClass(RunKind.LATIN, halfWidth = false, assumed = false, invalid = false)

        isHalfDigit(cp) -> CharClass(RunKind.DIGIT, halfWidth = true, assumed = false, invalid = false)
        isFullDigit(cp) -> CharClass(RunKind.DIGIT, halfWidth = false, assumed = false, invalid = false)

        isKnownPunct(cp) -> CharClass(
            RunKind.PUNCT,
            halfWidth = cp < 0x80,
            assumed = false,
            invalid = false,
        )

        // 未知符号：类别先归 PUNCT 兜底，待上层字符表复核，故标 invalid + assumed。
        else -> CharClass(
            RunKind.PUNCT,
            halfWidth = cp < 0x80,
            assumed = true,
            invalid = true,
        )
    }

    private fun isHan(cp: Int): Boolean = when (cp) {
        in 0x4E00..0x9FFF,   // 常用表意
        in 0x3400..0x4DBF,   // 扩展 A
        in 0x20000..0x2A6DF, // 扩展 B
        in 0x2A700..0x2B73F, // 扩展 C
        in 0x2B740..0x2B81F, // 扩展 D
        in 0x2B820..0x2CEAF -> true // 扩展 E
        else -> false
    }

    private fun isHalfLatin(cp: Int): Boolean =
        cp in 0x41..0x5A || cp in 0x61..0x7A || cp == 0x2D // 拉丁字母 + 西文连字符

    private fun isFullLatin(cp: Int): Boolean =
        cp in 0xFF21..0xFF3A || cp in 0xFF41..0xFF5A

    private fun isHalfDigit(cp: Int): Boolean =
        cp in 0x30..0x39 || cp == 0x2E // 半角数字 + 小数点

    private fun isFullDigit(cp: Int): Boolean =
        cp in 0xFF10..0xFF19 || cp == 0xFF0E

    private fun isKnownPunct(cp: Int): Boolean = when {
        cp in 0x20..0x2F || cp in 0x3A..0x40 || cp in 0x5B..0x60 || cp in 0x7B..0x7E -> true
        cp in 0x3000..0x303F -> true   // 中文标点
        cp in 0xFF00..0xFFEF -> true   // 全角标点 / 全角形式
        cp == 0x2014 || cp == 0x2018 || cp == 0x2019 || cp == 0x201C ||
            cp == 0x201D || cp == 0x2026 || cp == 0x00B7 -> true
        else -> false
    }

    /** 码点在串内占几个 UTF-16 单元：补充平面代理对占 2，其余占 1。 */
    private fun codePointEnd(text: String, start: Int): Int =
        if (text.codePointAt(start) >= 0x10000) start + 2 else start + 1
}
