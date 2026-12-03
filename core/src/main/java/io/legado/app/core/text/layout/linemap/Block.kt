package io.legado.app.core.text.layout.linemap

import kotlin.math.ceil

/** 排版块种类：正文段 / 标题 / 插图 / 注文 / 空行占位。 */
enum class BlockKind { PARAGRAPH, HEADING, FIGURE, NOTE, BLANK }

/**
 * 排版块：种类、声明行数、高度 px，以及折算后实际占的行位。
 *
 * 〔折算口径〕正文段 / 标题声明 lines >0 时用声明行数；图 / 注一律按 heightPx 折算；
 * 空行恒占 1 行。lines ≤0 时段 / 标题也回落高度折算。heightPx ≤0 或行高非法折算不出，
 * 判 [invalid]，按 1 行兜底并标 [assumed]——坏块不许抛，也不许占 0 行把后续行号顶成断层。
 *
 * @property lines 入参声明行数（原值留存，不回改）。
 * @property heightPx 钳负后的块高 px。
 * @property lineCost 实际消耗的行位数（1 基口径，恒 ≥1）。
 * @property invalid 高度为负被钳 0，或高度折算不出。
 * @property assumed 折算失败按 1 行兜底。
 * @property converted 行位由高度折算而来（图 / 注恒是；段 / 标题行数缺失回落折算也是）。
 */
data class Block(
    val kind: BlockKind,
    val lines: Int,
    val heightPx: Int,
    val lineCost: Int,
    val invalid: Boolean,
    val assumed: Boolean,
    val converted: Boolean,
) {

    companion object {
        /** 默认行高 px：折算兜底用；上层注入真实行高覆盖。 */
        const val DEFAULT_LINE_HEIGHT_PX: Int = 24

        /**
         * 由声明口径构造块。
         *
         * @param kind 块种类。
         * @param lines 声明行数；≤0 走高度折算。
         * @param heightPx 块高 px；<0 钳 0 并标 [invalid]。
         * @param lineHeightPx 行高折算 px；≤0 视为折算不出。
         */
        fun of(
            kind: BlockKind,
            lines: Int,
            heightPx: Int,
            lineHeightPx: Int = DEFAULT_LINE_HEIGHT_PX,
        ): Block {
            val clampedHeight = if (heightPx < 0) 0 else heightPx
            val invalidHeight = heightPx < 0
            val convertible = clampedHeight > 0 && lineHeightPx > 0

            return when (kind) {
                // 空行占位与内容脱钩：无论喂进多少行 / 高，恒占 1 行。
                BlockKind.BLANK -> Block(
                    kind = kind,
                    lines = lines,
                    heightPx = clampedHeight,
                    lineCost = 1,
                    invalid = invalidHeight,
                    assumed = false,
                    converted = false,
                )

                BlockKind.FIGURE, BlockKind.NOTE -> {
                    val cost = if (convertible) {
                        ceil(clampedHeight.toDouble() / lineHeightPx).toInt()
                    } else {
                        1
                    }
                    Block(
                        kind = kind,
                        lines = lines,
                        heightPx = clampedHeight,
                        lineCost = cost,
                        invalid = invalidHeight || !convertible,
                        assumed = !convertible,
                        converted = convertible,
                    )
                }

                BlockKind.PARAGRAPH, BlockKind.HEADING -> {
                    if (lines > 0) {
                        return Block(
                            kind = kind,
                            lines = lines,
                            heightPx = clampedHeight,
                            lineCost = lines,
                            invalid = invalidHeight,
                            assumed = false,
                            converted = false,
                        )
                    }
                    val cost = if (convertible) {
                        ceil(clampedHeight.toDouble() / lineHeightPx).toInt()
                    } else {
                        1
                    }
                    Block(
                        kind = kind,
                        lines = lines,
                        heightPx = clampedHeight,
                        lineCost = cost,
                        invalid = invalidHeight || !convertible,
                        assumed = !convertible,
                        converted = convertible,
                    )
                }
            }
        }
    }
}
