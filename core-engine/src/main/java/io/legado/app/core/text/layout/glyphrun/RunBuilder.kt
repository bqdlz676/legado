package io.legado.app.core.text.layout.glyphrun

import kotlin.math.roundToInt
import kotlin.text.CharCategory

/**
 * 由「行原文 + 逐字前进宽 + 字号」装配逐字绘制指令流。
 *
 * 〔装配口径〕
 *  1. 横座标 = 上一字横座标 + 本字前进宽；浮点先累加成原始 x，再 roundToInt 落整。
 *  2. 取整偏差 = 取整后 x − 原始 x；逐字累计入账，供上层复算整行漂移
 *     （偏差长期同号会把整行推出版心，见 RunStats 平均偏差与报告二阶影响）。
 *  3. 空行（空串）不产任何指令，偏差记 0。
 *  4. kind 缺省按字符形态判：空白 → SPACE，标点 → PUNCT，其余 → BODY；
 *     NOTE / PLACEHOLDER 只能由上层 markup 经 kindOverrides 逐序号覆盖，本层不猜注文归属。
 *
 * 边界：前进宽列表与原文长度必须 1:1；不等长属装配契约断裂，抛 IllegalArgumentException，
 * 不静默补零或截断——宽度错配只会把整行座标悄悄带偏，必须在构建点暴露。
 */
object RunBuilder {

    /**
     * 一行装配输入。
     *
     * @param text 本行原文（按 UTF-16 单元逐条）。
     * @param widths 逐字前进宽（px，浮点）；长度须等于 text.length。
     * @param fontSize 字号（px），整行同档；注文字号由上层在覆盖档另给，本层不折算。
     * @param baselineY 基线纵座标（px），整行同一基线。
     * @param kindOverrides 序号 → 分类覆盖；未覆盖序号走默认形态判定。
     */
    data class LineInput(
        val text: String,
        val widths: List<Float>,
        val fontSize: Float,
        val baselineY: Int = 0,
        val kindOverrides: Map<Int, GlyphKind> = emptyMap(),
    )

    /**
     * 一行装配产物：不可变指令流 + 取整偏差账。
     *
     * @param runs 装配后的指令流。
     * @param roundingDeviation 取整偏差累计：Σ(取整后 x − 原始 x)，有符号量。
     * @param perCharDeviation 逐字偏差快照，供复算对账；空行为空表。
     */
    data class BuiltLine(
        val runs: GlyphRunList,
        val roundingDeviation: Float,
        val perCharDeviation: List<Float>,
    )

    /** 装配一行；纯函数，不改入参。 */
    fun build(input: LineInput): BuiltLine {
        val text = input.text
        if (text.isEmpty()) {
            return BuiltLine(GlyphRunList.EMPTY, 0f, emptyList())
        }
        if (input.widths.size != text.length) {
            throw IllegalArgumentException(
                "宽度数 ${input.widths.size} 与字数 ${text.length} 不等长",
            )
        }

        val runs = ArrayList<GlyphRun>(text.length)
        val deviations = ArrayList<Float>(text.length)
        var rawX = 0f
        var deviationSum = 0f

        for (index in text.indices) {
            val roundedX = rawX.roundToInt()
            val deviation = roundedX - rawX
            deviationSum += deviation
            deviations += deviation

            val char = text[index]
            val kind = input.kindOverrides[index] ?: classify(char)
            runs += GlyphRun(
                ordinal = index,
                char = char,
                x = roundedX,
                y = input.baselineY,
                fontSize = input.fontSize,
                kind = kind,
            )
            rawX += input.widths[index]
        }

        return BuiltLine(GlyphRunList.of(runs), deviationSum, deviations.toList())
    }

    /** 默认形态判定：空白 / 标点 / 正文三档；注文与占位只由覆盖注入。 */
    private fun classify(char: Char): GlyphKind = when {
        char.isWhitespace() -> GlyphKind.SPACE
        isPunctuation(char) -> GlyphKind.PUNCT
        else -> GlyphKind.BODY
    }

    /** 六类标点字符判据；符号、表情、生僻字不在剔除面内（口径同 index 层既有用法）。 */
    private fun isPunctuation(ch: Char): Boolean = when (ch.category) {
        CharCategory.DASH_PUNCTUATION,
        CharCategory.START_PUNCTUATION,
        CharCategory.END_PUNCTUATION,
        CharCategory.OTHER_PUNCTUATION,
        CharCategory.INITIAL_QUOTE_PUNCTUATION,
        CharCategory.FINAL_QUOTE_PUNCTUATION,
        -> true

        else -> false
    }
}
