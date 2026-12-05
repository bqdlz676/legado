package io.legado.app.core.a2.dupx2

/**
 * 重名消歧统计只读快照（不可变纯数据）。
 *
 * 为什么统计与回执分开：回执是一趟分组 / 消歧的即时清单，画像是跨多趟累计的回显
 * （计入条目几、撞名组几、组内副本几、非法几、来源推定几、出方案几）；累计过程放
 * [Dupx2Stats2Recorder]，出账落成快照拷贝，外部拿不到可变状态。
 *
 * @param entryCount 计入条目总数
 * @param groupCount 撞名组个数
 * @param duplicateCount 撞名组内副本条目数
 * @param invalidCount 归一后名为空的非法条目数
 * @param assumedCount 来源缺失推定条目数
 * @param renamedCount 排出的消歧方案条数
 */
data class Dupx2Stats2(
    val entryCount: Int,
    val groupCount: Int,
    val duplicateCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val renamedCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Dupx2Stats2 = Dupx2Stats2(0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：逐趟吃 [DupxOutcome]，取 [snapshot] 冻结一帧上报。
 * 不用可变全局单例：每本书 / 每次导入可独立起止，多份记录互不串账。
 */
class Dupx2Stats2Recorder {

    private var entryCount = 0
    private var groupCount = 0
    private var duplicateCount = 0
    private var invalidCount = 0
    private var assumedCount = 0
    private var renamedCount = 0

    /** 上报一趟消歧回执；条目从分组 / 单本 / 非法 / 钳制四类清单合并归集。 */
    fun record(outcome: DupxOutcome) {
        val all = buildList {
            addAll(outcome.groups.flatMap { it.entries })
            addAll(outcome.singletons)
            addAll(outcome.invalid)
            addAll(outcome.clamped)
        }
        entryCount += all.size
        groupCount += outcome.groups.size
        duplicateCount += outcome.groups.sumOf { it.entries.size }
        invalidCount += outcome.invalid.size
        assumedCount += all.count { it.source.trim().isEmpty() }
        renamedCount += outcome.plans.size
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Dupx2Stats2 =
        Dupx2Stats2(
            entryCount = entryCount,
            groupCount = groupCount,
            duplicateCount = duplicateCount,
            invalidCount = invalidCount,
            assumedCount = assumedCount,
            renamedCount = renamedCount,
        )
}
