package io.legado.app.core.a2.searchidx2

/**
 * 倒排索引只读统计快照：建表与解码结束后任何操作都不改这份数值。
 *
 * @param termCount 词项（distinct 字）总数
 * @param avgPostingSize 平均位置数 = 位置条目总数 / 词项数；空集为 0，不做除零
 * @param truncatedCount 存在位置列表被上限截断的文档数
 * @param corruptCount 差分解码判损坏的次数
 * @param emptyInputCount 输入空白被判 emptyInput 跳过的文档数
 */
data class IdxStats(
    val termCount: Int,
    val avgPostingSize: Double,
    val truncatedCount: Int,
    val corruptCount: Int,
    val emptyInputCount: Int,
) {

    companion object {

        /** 空索引归零快照：所有计数为 0，均值为 0。
         *  为什么显式造一份：空集口径唯一，上层展示统计不必再判空。 */
        val Empty: IdxStats = IdxStats(
            termCount = 0,
            avgPostingSize = 0.0,
            truncatedCount = 0,
            corruptCount = 0,
            emptyInputCount = 0,
        )

        /**
         * 由累加器装快照；均值在词项数为零时交归零口径，堵住除零异常。
         * 均值在快照时刻一次性算出，避免计数变化时实时均值在两次快照之间漂移。
         */
        fun snapshot(
            termCount: Int,
            positionTotal: Int,
            truncatedCount: Int,
            corruptCount: Int,
            emptyInputCount: Int,
        ): IdxStats {
            val avg = if (termCount > 0) positionTotal.toDouble() / termCount else 0.0
            return IdxStats(
                termCount = termCount,
                avgPostingSize = avg,
                truncatedCount = truncatedCount,
                corruptCount = corruptCount,
                emptyInputCount = emptyInputCount,
            )
        }
    }
}

/**
 * 建表 / 解码期统计累加器：只增不改，与只读快照分开。
 *
 * 为什么截断与空输入分开计数：截断是「表建了但不全」，空输入是「根本没建表」，
 * 两类缺失的上游补救手段不同（放宽上限 vs 补原文），混在一起无法分别排查。
 */
class IdxStatsRecorder {

    private var terms = 0
    private var positions = 0
    private var truncated = 0
    private var corrupt = 0
    private var emptyInput = 0

    /** 记一份非空文档建表结果；词项数与位置条目数并入累计。 */
    fun addBuilt(result: DocBuildResult.Built) {
        terms += result.postings.size
        positions += result.postings.sumOf { it.positions.size }
        if (result.truncated) truncated += 1
    }

    /** 记一份空文本输入；不并入词项与位置计数。 */
    fun addEmptyInput() {
        emptyInput += 1
    }

    /** 记一次解码损坏。 */
    fun addCorrupt() {
        corrupt += 1
    }

    /** 复制当前计数为只读快照。 */
    fun snapshot(): IdxStats = IdxStats.snapshot(
        termCount = terms,
        positionTotal = positions,
        truncatedCount = truncated,
        corruptCount = corrupt,
        emptyInputCount = emptyInput,
    )
}
