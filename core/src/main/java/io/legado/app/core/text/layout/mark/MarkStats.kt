package io.legado.app.core.text.layout.mark

/**
 * 专名线 / 着重号落位统计：各 kind 区间数、切段数、避让条数、重叠次数。
 *
 * 〔口径〕统计只读各层结果快照，不回写裁决；计数与输入逐条对账，供验收与看板核对
 * 「错标 / 漏标 / 避让」规模。空输入给全零，不抛空指针。
 *
 * @property spanCount 非空区间条数。
 * @property byKind 各 kind 的区间条数；未出现的 kind 记 0。
 * @property segmentCount 切段总数（一条区间跨几行 / 页即计几段）。
 * @property splitSpanCount 发生切段的区间数：一条区间被切成 ≥2 段记 1 次。
 * @property placementCount 最终落位字数。
 * @property skippedPunctCount 标点 / 缺字位跳过条数。
 * @property rubyShiftedCount 注音行上移半线条数。
 * @property avoidedCount 避让条数合计：标点跳过 + 注音上移。
 * @property overlappedCount 重叠被顺延条数（只数原冲突位）。
 */
data class MarkStats(
    val spanCount: Int,
    val byKind: Map<MarkKind, Int>,
    val segmentCount: Int,
    val splitSpanCount: Int,
    val placementCount: Int,
    val skippedPunctCount: Int,
    val rubyShiftedCount: Int,
    val avoidedCount: Int,
    val overlappedCount: Int,
) {

    companion object {

        /** 空统计：全零、各 kind 归零；空输入直返。 */
        val Empty: MarkStats = MarkStats(
            spanCount = 0,
            byKind = emptyMap(),
            segmentCount = 0,
            splitSpanCount = 0,
            placementCount = 0,
            skippedPunctCount = 0,
            rubyShiftedCount = 0,
            avoidedCount = 0,
            overlappedCount = 0,
        )

        /**
         * 汇总一批结果。
         *
         * @param spans 原始区间（含空区间；空区间不计入 spanCount 与 byKind）。
         * @param segments 切段序列。
         * @param report 避让裁决。
         * @param placements 最终落位序列。
         */
        fun summarize(
            spans: List<MarkSpan>,
            segments: List<MarkSegment>,
            report: AvoidReport,
            placements: List<Placement>,
        ): MarkStats {
            val nonEmpty = spans.filterNot { it.isEmpty }
            if (nonEmpty.isEmpty() && segments.isEmpty() && placements.isEmpty()) return Empty

            val byKind = enumValues<MarkKind>().associateWith { kind ->
                nonEmpty.count { it.kind == kind }
            }
            val splitSpanCount = segments.groupBy { it.spanId }.count { it.value.size >= 2 }

            return MarkStats(
                spanCount = nonEmpty.size,
                byKind = byKind,
                segmentCount = segments.size,
                splitSpanCount = splitSpanCount,
                placementCount = placements.size,
                skippedPunctCount = report.skippedPunctCount,
                rubyShiftedCount = report.rubyShiftedCount,
                avoidedCount = report.skippedPunctCount + report.rubyShiftedCount,
                overlappedCount = report.overlappedCount,
            )
        }
    }
}
