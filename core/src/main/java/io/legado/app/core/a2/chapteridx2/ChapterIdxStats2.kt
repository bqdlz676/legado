package io.legado.app.core.a2.chapteridx2

/**
 * 章节索引画像只读快照：构建 / 定位 / 消歧计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：偏移表在目录链路持续重建，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param buildCount 建表次数
 * @param locateCount 二分定位次数
 * @param resolveCount 同名序号解析次数
 * @param duplicateGroupCount 重复标题组数
 * @param assumedCount 推定态条数（缺失标题补位）
 * @param clampedCount 钳制态条数（偏移越界）
 * @param invalidCount 非法态条数（顺序反转等）
 */
data class ChapterIdxStats2(
    val rounds: Int,
    val buildCount: Int,
    val locateCount: Int,
    val resolveCount: Int,
    val duplicateGroupCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: ChapterIdxStats2 = ChapterIdxStats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；建表 / 定位 / 消歧归 [ChapterIndex2]。
 */
class ChapterIdxStats2Recorder {

    private var rounds = 0
    private var build = 0
    private var locate = 0
    private var resolve = 0
    private var dupGroups = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: Mark2) {
        when (mark) {
            Mark2.ASSUMED -> assumed++
            Mark2.CLAMPED -> clamped++
            Mark2.INVALID -> invalid++
            Mark2.PLAIN -> Unit
        }
    }

    /** 上报一次建表；重复组数与条目三态就地上账。 */
    fun recordBuild(table: ChapterTable2) {
        rounds++
        build++
        dupGroups += table.duplicates.size
        table.entries.forEach { bump(it.mark) }
    }

    /** 上报一次定位；未命中（null）不计三态桶。 */
    fun recordLocate(hit: ChapterHit2?) {
        rounds++
        locate++
        if (hit != null) bump(hit.mark)
    }

    /** 上报一次同名序号解析；未命中（null）不计三态桶。 */
    fun recordResolve(entry: ChapterEntry2?) {
        rounds++
        resolve++
        if (entry != null) bump(entry.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ChapterIdxStats2 =
        ChapterIdxStats2(
            rounds = rounds,
            buildCount = build,
            locateCount = locate,
            resolveCount = resolve,
            duplicateGroupCount = dupGroups,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
