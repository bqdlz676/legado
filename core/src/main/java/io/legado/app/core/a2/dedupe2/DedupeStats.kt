package io.legado.app.core.a2.dedupe2

/**
 * 去重统计只读快照：重复组数、淘汰本数、并列组数、非法本数、平均组内本数。
 *
 * 为什么用不可变快照：分组与择优两条支路陆续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照冻结一帧，平均组内本数与各计数基于同一帧数字对账。
 *
 * @param groupCount 重复组个数（同键 ≥2 本的组）
 * @param droppedCount 被淘汰的副本本数（保留本不计）
 * @param tieCount 同分并列的组数
 * @param invalidCount 归一后键为空、未参与分组的本数
 * @param avgBooksPerGroup 平均组内本数；只按重复组摊，零组为 0 不除零
 */
data class DedupeStats(
    val groupCount: Long,
    val droppedCount: Long,
    val tieCount: Long,
    val invalidCount: Long,
    val avgBooksPerGroup: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: DedupeStats = DedupeStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：分组回执与择优回执两条支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分两个 record 入口：分组看键、择优看评分，两路结果在不同时机产出；
 * 合在一个入口会强迫上层先完成择优再上报分组账，分组热页就拿不到实时计数。
 */
class DedupeStatsRecorder {

    private var groupCount = 0L
    private var droppedCount = 0L
    private var tieCount = 0L
    private var invalidCount = 0L

    /** 重复组内书目总账与组数，用于摊平均组内本数。 */
    private var booksInGroups = 0L

    /** 上报一次分组结果：计重复组数、非法本数与组内书目总账。 */
    fun recordGroup(result: GroupResult) {
        invalidCount += result.invalidBooks.size.toLong()
        result.dupGroups.values.forEach { members ->
            groupCount++
            booksInGroups += members.size.toLong()
        }
    }

    /** 上报一次择优结果：计淘汰本数与并列组数；单本与非法本不在此重复计。 */
    fun recordPick(result: PickResult) {
        result.groups.forEach { group ->
            if (group.tie) tieCount++
            group.picked.forEach { entry ->
                if (entry.dropped) droppedCount++
            }
        }
    }

    /** 取当前计数只读快照；平均组内本数按重复组摊，零组返 0。 */
    fun snapshot(): DedupeStats {
        val avg = if (groupCount == 0L) {
            0.0
        } else {
            booksInGroups.toDouble() / groupCount
        }
        return DedupeStats(
            groupCount = groupCount,
            droppedCount = droppedCount,
            tieCount = tieCount,
            invalidCount = invalidCount,
            avgBooksPerGroup = avg,
        )
    }
}
