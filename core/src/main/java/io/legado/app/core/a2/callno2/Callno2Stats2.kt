package io.legado.app.core.a2.callno2

/**
 * 索书号排序内核画像只读快照。
 *
 * 为什么用不可变快照：批量排架对账过程中计数持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param compareOps 单条解析 / 比较次数
 * @param sortedLists 调用整表排序次数
 * @param assumedCount 推定态条数（卷次后缀缺失）
 * @param clampedCount 钳制态条数（全角 / 变体归一后成功）
 * @param invalidCount 非法态条数
 * @param tieCount 同号保序命中次数
 */
data class Callno2Stats2(
    val rounds: Int,
    val compareOps: Int,
    val sortedLists: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val tieCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Callno2Stats2 = Callno2Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：解析 / 排序回执就地上报，取 [snapshot] 冻结一帧；本层只计数，比较归 [CallNumberSorter2]。 */
class Callno2Stats2Recorder {

    private var rounds = 0
    private var compare = 0
    private var lists = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0
    private var ties = 0

    /** 上报一次单条解析回执。 */
    fun record(mark: CallnoMark2) {
        rounds++
        compare++
        when (mark) {
            CallnoMark2.ASSUMED -> assumed++
            CallnoMark2.CLAMPED -> clamped++
            CallnoMark2.INVALID -> invalid++
            CallnoMark2.PLAIN -> Unit
        }
    }

    /** 上报一次整表排序。 */
    fun recordSortedList() {
        lists++
    }

    /** 上报一次同号保序命中。 */
    fun recordTie() {
        ties++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Callno2Stats2 = Callno2Stats2(
        rounds = rounds,
        compareOps = compare,
        sortedLists = lists,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
        tieCount = ties,
    )
}
