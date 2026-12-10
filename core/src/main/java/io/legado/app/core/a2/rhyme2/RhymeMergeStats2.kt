package io.legado.app.core.a2.rhyme2

/**
 * 韵脚归并画像只读快照。
 *
 * @param rounds 归并轮次（按篇计）
 * @param footCount 累计韵脚数
 * @param mainRhymeCount 有主韵部的篇数
 * @param offRhymeCount 出韵韵脚累计数
 * @param unknownCount 查无韵部韵脚累计数
 * @param mixedCount 跨韵部混押篇数
 * @param closureExpandedCount 闭包展开累计收录字数
 * @param assumedCount 推定态篇数
 * @param clampedCount 钳制态篇数
 * @param invalidCount 非法态篇数
 */
data class RhymeMergeStats2(
    val rounds: Int,
    val footCount: Int,
    val mainRhymeCount: Int,
    val offRhymeCount: Int,
    val unknownCount: Int,
    val mixedCount: Int,
    val closureExpandedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: RhymeMergeStats2 = RhymeMergeStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：归并回执与闭包展开就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；韵部归并与闭包展开归 [RhymeMerge2]。
 */
class RhymeMergeStats2Recorder {

    private var rounds = 0
    private var foots = 0
    private var mainRhyme = 0
    private var offRhyme = 0
    private var unknown = 0
    private var mixed = 0
    private var expanded = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一篇归并回执：韵脚 / 主韵 / 出韵 / 无韵脚 / 混押入账，篇级标记分桶。 */
    fun recordMerge(report: RhymeMergeReport2) {
        rounds += 1
        foots += report.foots.size
        if (report.mainRhyme != null) mainRhyme += 1
        offRhyme += report.offRhymeCount
        unknown += report.noRhymeCount
        if (report.mixed) mixed += 1
        when (report.mark) {
            RhymeMark2.PLAIN -> Unit
            RhymeMark2.ASSUMED -> assumed += 1
            RhymeMark2.CLAMPED -> clamped += 1
            RhymeMark2.INVALID -> invalid += 1
        }
    }

    /** 上报一次闭包展开：收录字數入账；钳制态闭包单独分桶。 */
    fun recordClosure(closure: RhymeClosure2) {
        expanded += closure.expanded.size
        if (closure.mark == RhymeMark2.CLAMPED) clamped += 1
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RhymeMergeStats2 = RhymeMergeStats2(
        rounds = rounds,
        footCount = foots,
        mainRhymeCount = mainRhyme,
        offRhymeCount = offRhyme,
        unknownCount = unknown,
        mixedCount = mixed,
        closureExpandedCount = expanded,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
