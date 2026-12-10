package io.legado.app.core.a2.textutil

/** 归一化结果；[emptyInput] 标记入参为 null / 空白，返回文本恒为空串。 */
data class NormalizeResult(val text: String, val emptyInput: Boolean)

/**
 * 文本归一：空白折叠、全半角互转、连续标点折叠。
 * 本件只做字符级形态规整，不改写词义；标点折叠只压重复项，不合并不同标点。
 */
object Normalize {

    private val whitespaceRun = Regex("\\s+")
    private val punctuationRun = Regex("([，。！？；、：!?.;,…—～])\\1+")

    /**
     * 归一入口：全角转半角 → 空白折叠为单空格 → 连续同标点折叠为一个。
     * null / 空白入参返空串并标 [NormalizeResult.emptyInput]，不伪造规整文本。
     */
    fun apply(input: String?): NormalizeResult {
        if (input == null || input.isBlank()) return NormalizeResult("", true)
        val half = toHalfWidth(input)
        val spaced = whitespaceRun.replace(half.trim(), " ")
        val folded = punctuationRun.replace(spaced, "$1")
        return NormalizeResult(folded, false)
    }

    /** 全角 ASCII 与全角空格转半角；其余字符原样保留。 */
    fun toHalfWidth(input: String): String = buildString(input.length) {
        for (ch in input) {
            append(when (ch) {
                in '！'..'～' -> Char(ch.code - 0xFEE0)
                '　' -> ' '
                else -> ch
            })
        }
    }

    /** 半角 ASCII 回转全角；半角空格落全角空格，与 [toHalfWidth] 对称。 */
    fun toFullWidth(input: String): String = buildString(input.length) {
        for (ch in input) {
            append(when (ch) {
                in '!'..'~' -> Char(ch.code + 0xFEE0)
                ' ' -> '　'
                else -> ch
            })
        }
    }
}
