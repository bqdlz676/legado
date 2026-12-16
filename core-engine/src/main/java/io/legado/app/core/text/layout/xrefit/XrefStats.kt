package io.legado.app.core.text.layout.xrefit

/**
 * 交叉引解析只读快照：注号 / 目标规模与各判定、连线、偏移口径的计数对账。
 *
 * 〔口径〕统计只收快照不回写裁决；计数与输入逐条对账，供验收与看板核对
 * 「悬空 / 歧义 / 缺页 / 类别不明」规模。空输入给全零，不抛空指针。
 *
 * @property markCount 注号条数（含无效注号；无效者另计 [invalidCount]）。
 * @property targetCount 目标条数。
 * @property invalidCount 无效注号与类别不明目标合计。
 * @property assumedCount 类别兜底归 UNKNOWN 的目标数。
 * @property blankMarkerCount 空字形注号数（条目保留）。
 * @property clampedCount 字偏移为负被钳到 0 的注号数。
 * @property chapterOnlyCount 只有章序、缺页序的目标数。
 * @property hitCount 唯一命中条数。
 * @property ambiguousCount 多目标歧义条数。
 * @property missingCount 无目标悬空条数。
 * @property duplicateCount 重复解析的注号条数。
 * @property sameChapterCount 同章偏移条数。
 * @property crossChapterCount 跨章偏移条数。
 * @property backwardCount 反向引（目标章更早）条数。
 * @property partialCount 缺页序、偏移返 null 的条数。
 * @property averageHitTargets 每条已解析注号平均命中目标数（歧义候选计入）；无解析为 0。
 * @property danglingCount 悬空注号数：有注号无目标落点，与 [missingCount] 对账。
 */
data class XrefStats(
    val markCount: Int,
    val targetCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val blankMarkerCount: Int,
    val clampedCount: Int,
    val chapterOnlyCount: Int,
    val hitCount: Int,
    val ambiguousCount: Int,
    val missingCount: Int,
    val duplicateCount: Int,
    val sameChapterCount: Int,
    val crossChapterCount: Int,
    val backwardCount: Int,
    val partialCount: Int,
    val averageHitTargets: Double,
    val danglingCount: Int,
) {

    companion object {

        /** 空统计：全零；空输入直返。 */
        val Empty: XrefStats = XrefStats(
            markCount = 0,
            targetCount = 0,
            invalidCount = 0,
            assumedCount = 0,
            blankMarkerCount = 0,
            clampedCount = 0,
            chapterOnlyCount = 0,
            hitCount = 0,
            ambiguousCount = 0,
            missingCount = 0,
            duplicateCount = 0,
            sameChapterCount = 0,
            crossChapterCount = 0,
            backwardCount = 0,
            partialCount = 0,
            averageHitTargets = 0.0,
            danglingCount = 0,
        )

        /**
         * 汇总一批解析与偏移结果。
         *
         * @param marks 原始注号序列。
         * @param targets 原始目标序列。
         * @param resolutions 逐条连线结果。
         * @param offsets 偏移结果序列。
         */
        fun of(
            marks: List<NoteMark>,
            targets: List<Target>,
            resolutions: List<ResolveResult>,
            offsets: List<OffsetResult>,
        ): XrefStats {
            val hit = resolutions.count { it.status == ResolveStatus.HIT }
            val ambiguous = resolutions.count { it.status == ResolveStatus.AMBIGUOUS }
            val missing = resolutions.count { it.status == ResolveStatus.MISSING }
            val duplicate = resolutions.count { it.duplicate }
            val avg = if (resolutions.isEmpty()) {
                0.0
            } else {
                resolutions.sumOf { it.candidates.size }.toDouble() / resolutions.size
            }
            return XrefStats(
                markCount = marks.size,
                targetCount = targets.size,
                invalidCount = marks.count { it.invalid } + targets.count { it.invalid },
                assumedCount = targets.count { it.assumed },
                blankMarkerCount = marks.count { it.blankMarker },
                clampedCount = marks.count { it.clamped },
                chapterOnlyCount = targets.count { it.chapterOnly },
                hitCount = hit,
                ambiguousCount = ambiguous,
                missingCount = missing,
                duplicateCount = duplicate,
                sameChapterCount = offsets.count { it.sameChapter },
                crossChapterCount = offsets.count { it.crossChapter },
                backwardCount = offsets.count { it.backward },
                partialCount = offsets.count { it.partial },
                averageHitTargets = avg,
                danglingCount = missing,
            )
        }
    }
}
