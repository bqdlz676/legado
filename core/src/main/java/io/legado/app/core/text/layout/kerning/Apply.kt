package io.legado.app.core.text.layout.kerning

import kotlin.math.abs

/**
 * 相邻字对间的额外间隙（不可变）。
 *
 * @param gapPx 实际生效缝宽（px）；负缝为收紧，被 overlap 钳后写钳后值。
 * @param overlap 负缝绝对值超过前字宽 1/4、被钳到 −1/4 宽的留痕；防止字叠字。
 * @param fallback 该字对未登记、回落 0 的留痕。
 */
data class KernGap(
    val gapPx: Double,
    val overlap: Boolean,
    val fallback: Boolean,
)

/**
 * 一行逐字对的间隙结果（不可变）。
 *
 * @param gaps 相邻字对缝序列，长度 = 字数 − 1；单字 / 空行返空表。
 * @param charCount 原行字符总数。
 */
data class ApplyResult(
    val gaps: List<KernGap>,
    val charCount: Int,
)

/**
 * 按类型表给相邻字对出额外间隙。
 *
 * 〔缝宽口径〕缝宽 = 表查比 × 字号；字号在此层兼作前字宽的 em 估算（真实字形宽由
 * 测量层回填，本层不量字）。CJK-CJK 同类不在内置缺省缝内，未登记即 0。
 *
 * 〔防叠字口径〕负缝超过前字宽 1/4 会把两个字叠在一起，钳到 −1/4 宽并标 [overlap]；
 * 收紧是为了好看，叠字是事故，下界比外观更硬。
 *
 * 〔纯函数〕不改入参；空行 / 单字返空结果不崩；同输入两次结果逐字段一致。
 */
class Apply {

    /**
     * 出一行字对间隙。
     *
     * @param classes 逐字类型列（[GlyphClass.classifyAll] 产出）。
     * @param table 字对比表。
     * @param charSizePx 字号（px）；≤0 按 1 兜底，避免负宽除出怪事。
     */
    fun apply(classes: List<GlyphClass>, table: PairTable, charSizePx: Double): ApplyResult {
        val em = if (charSizePx > 0) charSizePx else 1.0
        val floor = -EM_OVERLAP_LIMIT * em
        val gaps = mutableListOf<KernGap>()
        for (i in 0 until classes.size - 1) {
            val kern = table[classes[i], classes[i + 1]]
            val raw = kern.ratio * em
            val overlap = raw < 0 && abs(raw) > em * EM_OVERLAP_LIMIT
            val gap = if (overlap) floor else raw
            gaps += KernGap(gap, overlap, kern.fallback)
        }
        return ApplyResult(gaps, classes.size)
    }

    companion object {

        /** 负缝收紧下限：前字宽 1/4，再深就叠字。 */
        const val EM_OVERLAP_LIMIT: Double = 0.25
    }
}
