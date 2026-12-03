package io.legado.app.core.text.layout.inline

/**
 * 行内切片统计：片段数、各档计数、整块推走次数、覆盖校验失败数。
 * 纯快照汇总，不复制行内容；供自检与上层看板对账。
 *
 * @property sliceCount 片段总数。
 * @property countsByKind 各档片段数；六档键齐全，未出现的档记 0，便于直接取比值。
 * @property pushedCount 整块被推走的占位片段数（续接裁决给出的 pushed 清单长度）。
 * @property coverageFailureCount 覆盖校验未通过的行数；单行结果为 0 或 1，
 *   批量汇总时由上层逐行累加。
 */
data class InlineStats(
    val sliceCount: Int,
    val countsByKind: Map<InlineKind, Int>,
    val pushedCount: Int,
    val coverageFailureCount: Int,
) {

    companion object {

        /** 空统计：全零、空口径，避免 0 被误读成「第 0 条有片段」。 */
        val Empty: InlineStats = InlineStats(0, emptyMap(), 0, 0)

        /**
         * 由切片结果与可选续接结果汇总；只读快照，不改入参。
         *
         * @param result 切片产物（片段序列 + 覆盖校验）。
         * @param continuation 页末续接裁决；未做续接时 pushedCount 记 0。
         */
        fun of(result: SliceResult, continuation: Continuation? = null): InlineStats {
            val counts = LinkedHashMap<InlineKind, Int>()
            InlineKind.entries.forEach { counts[it] = 0 }
            result.slices.forEach { counts[it.kind] = counts[it.kind]!! + 1 }
            return InlineStats(
                sliceCount = result.slices.size,
                countsByKind = counts,
                pushedCount = continuation?.pushed?.size ?: 0,
                coverageFailureCount = if (result.coverage.valid) 0 else 1,
            )
        }
    }
}
