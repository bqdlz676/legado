package io.legado.app.core.text.layout.ruby

/**
 * 注音落位统计：块数与五类留痕计数、平均压缩比；只读结果快照，不回写裁决。
 *
 * 〔口径〕空输入给全零，不抛空指针；计数与输入逐条对账，供验收与看板核对
 * 「无效 / 规格钳制 / 过紧 / 重叠顺延 / 截断」规模。
 *
 * @property spanCount 入块总数（含 invalid）。
 * @property invalidCount 无效块数：区间倒挂或注音串空。
 * @property clampedCount 规格比例越界被钳的批次数（一份规格钳制记 1）。
 * @property tightCount 压缩低于可读下限仍超宽的块数。
 * @property shiftedCount 重叠被右移顺延的块数。
 * @property truncatedCount 超行宽被截断的块数。
 * @property avgCompressRatio 有效块压缩比均值；无有效块记 1（未压缩口径）。
 */
data class RubyStats(
    val spanCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val tightCount: Int,
    val shiftedCount: Int,
    val truncatedCount: Int,
    val avgCompressRatio: Float,
) {

    companion object {

        /** 空统计：全零、均值记 1；空输入直返。 */
        val Empty: RubyStats = RubyStats(
            spanCount = 0,
            invalidCount = 0,
            clampedCount = 0,
            tightCount = 0,
            shiftedCount = 0,
            truncatedCount = 0,
            avgCompressRatio = 1f,
        )

        /**
         * 汇总一批落位结果与一份规格。
         *
         * @param placement 落位序列。
         * @param spec 本批规格；其钳制标记计入 clampedCount。
         */
        fun summarize(placement: RubyPlacement, spec: RubySpec): RubyStats {
            val entries = placement.entries
            val valid = entries.filterNot { it.invalid }
            val avg = if (valid.isEmpty()) 1f else valid.map { it.fit.compressRatio }.average().toFloat()

            return RubyStats(
                spanCount = entries.size,
                invalidCount = entries.count { it.invalid },
                clampedCount = if (spec.clamped) 1 else 0,
                tightCount = entries.count { it.tight },
                shiftedCount = entries.count { it.shifted },
                truncatedCount = entries.count { it.truncated },
                avgCompressRatio = avg,
            )
        }
    }
}
