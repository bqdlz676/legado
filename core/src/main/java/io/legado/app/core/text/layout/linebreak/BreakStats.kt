package io.legado.app.core.text.layout.linebreak

/**
 * 断行统计：行数、紧急硬切次数、悬挂次数、平均行长。
 *
 * 〔口径〕平均行长按行文本字符数求均值，保留实数；无行时为 0.0，不除零。
 * 统计只汇总量级，不回写断行结果；不可变值对象。
 */
data class BreakStats(
    val lineCount: Int,
    val emergencyCount: Int,
    val hangCount: Int,
    val averageLineLength: Double,
) {

    /** 是否无任何行（空串 / 纯换行输入的空段）。 */
    val isEmpty: Boolean get() = lineCount == 0

    companion object {

        /** 零统计口径；空输入兜底用。 */
        val Empty: BreakStats = BreakStats(0, 0, 0, 0.0)

        /**
         * 由行序列汇总统计。[lineLengths] 为每行字符数；空序列返回 [Empty]。
         * [emergencyCount] / [hangCount] 由断行循环按打标行数累加后传入。
         */
        fun fromLines(
            lineLengths: List<Int>,
            emergencyCount: Int,
            hangCount: Int,
        ): BreakStats {
            if (lineLengths.isEmpty()) return Empty
            val total = lineLengths.sum().toDouble()
            return BreakStats(
                lineCount = lineLengths.size,
                emergencyCount = emergencyCount,
                hangCount = hangCount,
                averageLineLength = total / lineLengths.size,
            )
        }
    }
}
