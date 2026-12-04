package io.legado.app.core.a2.cardx2

/**
 * 正文截断结果。
 *
 * @param lines 截断后保留的行；发生截断时末行追加省略号
 * @param ellipsis 发生过截断并追加省略号
 * @param cleanCut 截断点干净：保留末行以标点收尾，断句不落在词中
 * @param keptLines 保留行数
 * @param invalid 行数上限非正，截断不可用
 */
data class TruncateResult(
    val lines: List<String>,
    val ellipsis: Boolean,
    val cleanCut: Boolean,
    val keptLines: Int,
    val invalid: Boolean,
)

/**
 * 正文截断器：按行数上限保留前置行，末行加省略号。
 *
 * 为什么把截断点干净度单独标出：卡在词中截断比超行更伤阅读；上层可按
 * cleanCut 决定是否回退到上一行，本层只如实报告截断位置的标点情况。
 */
object Truncate {

    /** 省略号标记：追加在保留末行末尾，表示正文尚有后续。 */
    private const val ELLIPSIS = "…"

    /** 句读与停顿标点：末行以此收尾视为断点干净。 */
    private const val CUT_PUNCT = "。；;！？!？，,、"

    /**
     * 按行数上限截断行序列。
     *
     * @param lines 待截断行序列，保序
     * @param maxLines 最多保留行数；非正判 invalid
     */
    fun apply(lines: List<String>, maxLines: Int): TruncateResult {
        if (maxLines <= 0) {
            return TruncateResult(
                lines = emptyList(),
                ellipsis = false,
                cleanCut = false,
                keptLines = 0,
                invalid = true,
            )
        }

        if (lines.size <= maxLines) {
            // 未触发截断：不追加省略号，整段视为干净收尾。
            return TruncateResult(
                lines = lines,
                ellipsis = false,
                cleanCut = true,
                keptLines = lines.size,
                invalid = false,
            )
        }

        val kept = lines.take(maxLines).toMutableList()
        val last = kept.last()
        val cleanCut = last.isEmpty() || last.last() in CUT_PUNCT
        kept[kept.lastIndex] = last + ELLIPSIS
        return TruncateResult(
            lines = kept,
            ellipsis = true,
            cleanCut = cleanCut,
            keptLines = kept.size,
            invalid = false,
        )
    }
}
