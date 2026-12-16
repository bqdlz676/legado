package io.legado.app.core.text.layout.gloss

/**
 * 注疏级联与续标汇总统计。
 *
 * @property blockCount 输入块总数（含坏块；坏块不计入各级计数）。
 * @property perLevel 裁决层级 → 块数；未出现层级不留键。
 * @property invalidCount 坏块数（区间倒挂 / 行数非正）。
 * @property clampedCount 层级越界钳制 + 字号跌破下限钳制的合计次数。
 * @property reparentedCount 父链断裂退 1 级的次数。
 * @property orphanSplitCount 被拆出单行段的续标次数。
 * @property bodyAllowancePx 正文让宽总量 = 所有条目最大绝对缩进（px）；注疏区向左缩进，
 *   正文首行须让出这一宽度才不与注疏叠行。
 * @property continuedCount 续标条目数（含 FIRST 与 CONTINUED）。
 */
data class GlossStats(
    val blockCount: Int,
    val perLevel: Map<Int, Int>,
    val invalidCount: Int,
    val clampedCount: Int,
    val reparentedCount: Int,
    val orphanSplitCount: Int,
    val bodyAllowancePx: Int,
    val continuedCount: Int,
) {
    companion object {
        val Empty: GlossStats = GlossStats(0, emptyMap(), 0, 0, 0, 0, 0, 0)

        /**
         * 汇总块列表、级联条目与续标条目；空输入全零，不抛空指针。
         *
         * @param clampedCount 层级 / 字号钳制次数由调用方按 [GlossLevel] 与 [LevelSize]
         *   裁决结果累计传入；本件不重复裁决，避免两套钳制口径漂移。
         */
        fun summarize(
            blocks: List<GlossBlock>,
            entries: List<CascadeEntry>,
            continued: List<ContinuedEntry>,
            clampedCount: Int,
        ): GlossStats {
            val validEntries = entries.filterNot { it.invalid }
            val perLevel = validEntries.groupingBy { it.depth }.eachCount()
            return GlossStats(
                blockCount = blocks.size,
                perLevel = perLevel,
                invalidCount = blocks.count { it.invalid },
                clampedCount = clampedCount,
                reparentedCount = entries.count { it.reparented },
                orphanSplitCount = continued.count { it.orphanSplit },
                bodyAllowancePx = validEntries.maxOfOrNull { it.indentPx } ?: 0,
                continuedCount = continued.size,
            )
        }
    }
}
