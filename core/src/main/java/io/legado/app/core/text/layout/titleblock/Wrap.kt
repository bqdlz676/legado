package io.legado.app.core.text.layout.titleblock

/**
 * 题块排行结果。
 *
 * @property lines 排好的各行文字；拼回逐字等于原题，不丢字、不补省略号。
 * @property lineCount 行数；[invalid] 时为 0。
 * @property tooManyLines 行数超过可注入上限（默认 4）；文字全部保留，宁可溢出报告。
 * @property invalid 规格坏配置或调用方可排宽 ≤0：不出排行结果。
 * @property overflow 存在整字 / 整词宽过可排宽、本行溢出；只报告，不截断。
 */
data class WrapResult(
    val lines: List<String>,
    val lineCount: Int,
    val tooManyLines: Boolean,
    val invalid: Boolean,
    val overflow: Boolean,
)

/**
 * 章首题排行器：按字宽（charSize + charGap）累加换行，只落整字边界。
 *
 * 〔断行口径〕CJK 字、标点、空白各自成一个可断单元；连续 ASCII 字母数字合成一个词，
 * 词内不许断。词宽超过可排宽时整词独占一行并标 [WrapResult.overflow]，不拆半格。
 * 〔超行口径〕行数超过 [DEFAULT_MAX_LINES] 标 [WrapResult.tooManyLines]，全部文字
 * 保留交上层处置（降字号 / 缩字距 / 跨页），本层不截尾、不补省略号。
 * 〔可排宽校验〕spec.maxWidthPx ≤0 时取调用方传入的 availPx；availPx 仍 ≤0 判 invalid。
 */
object Wrap {

    /** 题块可注入行数上限：超过只报告，不压文字。 */
    const val DEFAULT_MAX_LINES: Int = 4

    /**
     * 把题文排成交回若干行。
     *
     * @param title 题文；按 UTF-16 字符计字，空串返空行结果。
     * @param spec 题规格；[TitleSpec.invalid] 时返 invalid 结果。
     * @param availPx 调用方传入的可排宽（px）；spec 自带宽 >0 时优先用自带宽。
     * @param maxLines 可注入行数上限，默认 [DEFAULT_MAX_LINES]。
     */
    fun wrap(
        title: String,
        spec: TitleSpec,
        availPx: Float,
        maxLines: Int = DEFAULT_MAX_LINES,
    ): WrapResult {
        val effectiveWidth = if (spec.maxWidthPx > 0f) spec.maxWidthPx else availPx
        if (spec.invalid || !effectiveWidth.isFinite() || effectiveWidth <= 0f) {
            return WrapResult(emptyList(), lineCount = 0, tooManyLines = false,
                invalid = true, overflow = false)
        }
        if (title.isEmpty()) {
            return WrapResult(emptyList(), lineCount = 0, tooManyLines = false,
                invalid = false, overflow = false)
        }

        val tokens = tokenize(title)
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        var currentWidth = 0f
        var overflow = false

        for (token in tokens) {
            val tokenWidth = measure(token, spec)
            if (current.isEmpty()) {
                current.append(token)
                currentWidth = tokenWidth
                if (tokenWidth > effectiveWidth) overflow = true
                continue
            }
            val joinedWidth = currentWidth + spec.charGapPx + tokenWidth
            if (joinedWidth <= effectiveWidth) {
                current.append(token)
                currentWidth = joinedWidth
            } else {
                lines.add(current.toString())
                current = StringBuilder(token)
                currentWidth = tokenWidth
                if (tokenWidth > effectiveWidth) overflow = true
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())

        return WrapResult(
            lines = lines,
            lineCount = lines.size,
            tooManyLines = lines.size > maxLines,
            invalid = false,
            overflow = overflow,
        )
    }

    /**
     * 分词：ASCII 字母数字连成整词（词内不断）；其余字符一字一单元（CJK 字 / 标点 / 空白
     * 各自成一个可断单元，不合并到同一词块）。分词只决定断行点，不改变字符顺序，拼回必等于原题。
     */
    private fun tokenize(title: String): List<String> {
        val tokens = mutableListOf<String>()
        var buf = StringBuilder()
        var inWord = false
        fun flushWord() {
            if (inWord) {
                tokens.add(buf.toString())
                buf = StringBuilder()
                inWord = false
            }
        }
        for (ch in title) {
            val isWordChar = ch.code < 128 && ch.isLetterOrDigit()
            when {
                isWordChar && inWord -> buf.append(ch)
                isWordChar -> {
                    flushWord()
                    buf = StringBuilder(ch.toString())
                    inWord = true
                }
                else -> {
                    flushWord()
                    // CJK / 标点 / 空白一字一单元，逐字入表，断行点落在字间。
                    tokens.add(ch.toString())
                }
            }
        }
        flushWord()
        return tokens
    }

    /** 一段文字宽 = 字数 × 字号 + (字数−1) × 字距；空串宽 0。 */
    private fun measure(text: String, spec: TitleSpec): Float {
        if (text.isEmpty()) return 0f
        val n = text.length
        return n * spec.charSizePx + (n - 1) * spec.charGapPx
    }
}
