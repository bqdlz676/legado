package io.legado.app.core.text.layout.indexrow

/**
 * 索引分区统计快照：规模口径 + 各类留痕次数 + 组内条目分布。
 *
 * 〔口径〕计数只累加不回写落版裁决；空输入全零，均值不除零。本快照只读，供目录复盘与
 * 上层核对「输入多少项、进索引多少项、归了几组、反查命中几次」。
 *
 * @property entryCount 入参项数（含被剔出索引的空章名）。
 * @property groupedEntryCount 进索引的有效项数。
 * @property groupCount 组数。
 * @property invalidCount 无效项次数（空章名 + 层级未知）。
 * @property assumedCount 层级未知回落 CHAPTER 的项数。
 * @property orphanVolumeCount 无卷可归的 CHAPTER 数。
 * @property prefixCutCount 前缀超上限被标记裁切的项数。
 * @property noPrefixCount 未识别出前缀的项数。
 * @property mergedCount 被并回已有组的条目数。
 * @property overCapCount 组数超上限留痕次数（0 / 1）。
 * @property emptyCount 空输入留痕次数（0 / 1）。
 * @property missCount 反查未命中次数。
 * @property workHitCount 命中 WORK 项次数。
 * @property orphanHitCount 命中孤儿卷组次数。
 * @property averagePerGroup 平均每组项数。
 * @property maxPerGroup 单组最大项数。
 * @property splitCount 被拆栏的项数。
 */
data class IndexStats(
    val entryCount: Int,
    val groupedEntryCount: Int,
    val groupCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val orphanVolumeCount: Int,
    val prefixCutCount: Int,
    val noPrefixCount: Int,
    val mergedCount: Int,
    val overCapCount: Int,
    val emptyCount: Int,
    val missCount: Int,
    val workHitCount: Int,
    val orphanHitCount: Int,
    val averagePerGroup: Float,
    val maxPerGroup: Int,
    val splitCount: Int,
) {

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无项」。 */
        val Empty: IndexStats = IndexStats(
            entryCount = 0,
            groupedEntryCount = 0,
            groupCount = 0,
            invalidCount = 0,
            assumedCount = 0,
            orphanVolumeCount = 0,
            prefixCutCount = 0,
            noPrefixCount = 0,
            mergedCount = 0,
            overCapCount = 0,
            emptyCount = 0,
            missCount = 0,
            workHitCount = 0,
            orphanHitCount = 0,
            averagePerGroup = 0f,
            maxPerGroup = 0,
            splitCount = 0,
        )

        /**
         * 汇总一趟拆栏、归组与若干次反查的留痕。
         *
         * @param entries 入参索引项表。
         * @param grouped 归组结果。
         * @param splits 本轮拆栏结果；无拆栏传空表。
         * @param hits 本轮反查结果；未命中为 null。
         */
        fun summarize(
            entries: List<Entry>,
            grouped: Grouped,
            splits: List<Split>,
            hits: List<Lookup?>,
        ): IndexStats {
            if (entries.isEmpty() && grouped.empty) return Empty

            val groupedEntryCount = grouped.groups.sumOf { it.rows.size }
            val average = if (grouped.groups.isEmpty()) {
                0f
            } else {
                groupedEntryCount.toFloat() / grouped.groups.size
            }
            return IndexStats(
                entryCount = entries.size,
                groupedEntryCount = groupedEntryCount,
                groupCount = grouped.groups.size,
                invalidCount = entries.count { it.invalid },
                assumedCount = entries.count { it.assumed },
                orphanVolumeCount = entries.count { it.orphanVolume },
                prefixCutCount = splits.count { it.prefixCut },
                noPrefixCount = splits.count { it.noPrefix },
                mergedCount = grouped.mergedCount,
                overCapCount = if (grouped.overCap) 1 else 0,
                emptyCount = if (grouped.empty) 1 else 0,
                missCount = hits.count { it == null },
                workHitCount = hits.count { it?.workHit == true },
                orphanHitCount = hits.count { it?.orphanHit == true },
                averagePerGroup = average,
                maxPerGroup = grouped.groups.maxOfOrNull { it.rows.size } ?: 0,
                splitCount = splits.size,
            )
        }
    }
}
