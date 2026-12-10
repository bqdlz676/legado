package io.legado.app.core.a2.shelf2

/**
 * 书架画像只读快照：各排序模式次数、collision/dupGroup/invalid 计数、平均组内书数。
 *
 * 为什么用不可变快照：计数在书架操作链路里持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param recentCount 按最近阅读排序次数
 * @param titleCount 按书名排序次数
 * @param authorCount 按作者排序次数
 * @param manualCount 按手动序排序次数
 * @param collisionCount 手动序号冲突条目数
 * @param dupGroupCount 同书多组被去重的指派次数
 * @param invalidCount 组名空白判 invalid 的指派次数
 * @param avgBooksPerGroup 平均每组书数；无组时为 0，不除零
 */
data class ShelfStats(
    val recentCount: Long,
    val titleCount: Long,
    val authorCount: Long,
    val manualCount: Long,
    val collisionCount: Long,
    val dupGroupCount: Long,
    val invalidCount: Long,
    val avgBooksPerGroup: Double,
) {

    companion object {
        /** 空基线：八项归零，避免下游对 null 快照拆字段。 */
        val Empty: ShelfStats = ShelfStats(0, 0, 0, 0, 0, 0, 0, 0.0)
    }

    /** 排序总次数：四种模式之和；分组事件不计入排序分母。 */
    val sortTotal: Long get() = recentCount + titleCount + authorCount + manualCount
}

/**
 * 可变累加器：排序与分组决策点就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，模式裁决与分组收口分别归 [BookOrder]、[BookGrouping]。
 */
class ShelfStatsRecorder {

    private var recentCount = 0L
    private var titleCount = 0L
    private var authorCount = 0L
    private var manualCount = 0L
    private var collisionCount = 0L
    private var dupGroupCount = 0L
    private var invalidCount = 0L
    private var groupCount = 0L
    private var booksInGroups = 0L

    /** 上报一次排序使用；模式四选一，分别累计。 */
    fun recordSort(mode: SortMode) {
        when (mode) {
            SortMode.RECENT_READ -> recentCount++
            SortMode.TITLE -> titleCount++
            SortMode.AUTHOR -> authorCount++
            SortMode.MANUAL -> manualCount++
        }
    }

    /** 上报一次手动序冲突条目数；由排序结果带回，避免统计器自己重算冲突口径。 */
    fun recordCollision(count: Long) {
        collisionCount += count
    }

    /** 上报一次分组收口结果：去重计数、invalid 计数与组内书数一并入账。 */
    fun recordGroup(result: GroupResult) {
        dupGroupCount += result.dupGroupCount
        invalidCount += result.invalidCount
        groupCount += result.groups.size.toLong()
        for (bucket in result.groups.values) {
            booksInGroups += bucket.size.toLong()
        }
    }

    /** 取当前计数只读快照；平均组内书数按组数摊，无组返 0。 */
    fun snapshot(): ShelfStats {
        val avg = if (groupCount == 0L) 0.0 else booksInGroups.toDouble() / groupCount
        return ShelfStats(
            recentCount = recentCount,
            titleCount = titleCount,
            authorCount = authorCount,
            manualCount = manualCount,
            collisionCount = collisionCount,
            dupGroupCount = dupGroupCount,
            invalidCount = invalidCount,
            avgBooksPerGroup = avg,
        )
    }
}
