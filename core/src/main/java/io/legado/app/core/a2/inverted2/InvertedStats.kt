package io.legado.app.core.a2.inverted2

/**
 * 倒排链路只读统计快照。
 *
 * @param termCount 词条数
 * @param docCount 纳入构建的文档数
 * @param avgPostingLength 平均倒排长度 = 条目总数 / 词条数；无词条为 0，不除零
 * @param dupCount 同词同文档重复合并词频次数
 * @param emptyCount 集合运算判 empty 次数
 * @param sortedCount 集合运算输出有序次数
 * @param invalidCount 空词 / 空文档标识跳过次数
 */
data class InvertedStats(
    val termCount: Int,
    val docCount: Int,
    val avgPostingLength: Double,
    val dupCount: Int,
    val emptyCount: Int,
    val sortedCount: Int,
    val invalidCount: Int,
) {

    companion object {

        /** 空基线：计数归零、平均倒排长度 0。 */
        val Empty: InvertedStats = InvertedStats(0, 0, 0.0, 0, 0, 0, 0)

        /** 由累加器装快照；词条为零时平均长度交归零口径，堵住除零。 */
        fun snapshot(
            termCount: Int,
            docCount: Int,
            postingTotal: Int,
            dupCount: Int,
            emptyCount: Int,
            sortedCount: Int,
            invalidCount: Int,
        ): InvertedStats {
            val avg = if (termCount > 0) postingTotal.toDouble() / termCount else 0.0
            return InvertedStats(
                termCount = termCount,
                docCount = docCount,
                avgPostingLength = avg,
                dupCount = dupCount,
                emptyCount = emptyCount,
                sortedCount = sortedCount,
                invalidCount = invalidCount,
            )
        }
    }
}

/**
 * 倒排期统计累加器：构建结果与集合运算结果同条到达，就地递增后取快照冻结一帧。
 */
class InvertedStatsRecorder {

    private var termCount = 0
    private var docCount = 0
    private var postingTotal = 0
    private var dupCount = 0
    private var emptyCount = 0
    private var sortedCount = 0
    private var invalidCount = 0

    /** 记一轮倒排构建：累加词条、条目总数、文档数与合并 / 跳过计数。 */
    fun recordBuild(result: BuildResult) {
        termCount += result.postings.size
        docCount += result.docCount
        postingTotal += result.postings.values.sumOf { it.size }
        dupCount += result.dupCount
        invalidCount += result.invalidCount
    }

    /** 记一轮集合运算：空结果记 empty，非空有序结果记 sorted。 */
    fun recordSet(result: SetResult) {
        if (result.empty) {
            emptyCount += 1
        } else if (result.sorted) {
            sortedCount += 1
        }
    }

    /** 复制当前计数为只读快照；无词条时平均倒排长度交归零口径。 */
    fun snapshot(): InvertedStats {
        if (termCount == 0 && docCount == 0 && postingTotal == 0) return InvertedStats.Empty
        return InvertedStats.snapshot(
            termCount = termCount,
            docCount = docCount,
            postingTotal = postingTotal,
            dupCount = dupCount,
            emptyCount = emptyCount,
            sortedCount = sortedCount,
            invalidCount = invalidCount,
        )
    }
}
