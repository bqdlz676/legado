package io.legado.app.core.a2.diff2

/**
 * 文本差异内核画像只读快照。
 *
 * 为什么用不可变快照：差异块序列会喂给章节比对与更新提示，半更新状态会让上层拼错新旧文；
 * 取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param compareCount 比对次数
 * @param keepBlocks 保留块数
 * @param deleteBlocks 删除块数
 * @param insertBlocks 插入块数
 * @param degradedCount 阈值降级次数
 * @param assumedCount 空输入推定条数
 * @param clampedCount 阈值降级钳制条数
 * @param invalidCount 非法条目条数
 */
data class DiffStats2(
    val rounds: Int,
    val compareCount: Int,
    val keepBlocks: Int,
    val deleteBlocks: Int,
    val insertBlocks: Int,
    val degradedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: DiffStats2 = DiffStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：差异回执就地上报，取 [snapshot] 冻结一帧；本层只计数，比对归 [Diff2] / [Lcs2]。 */
class DiffStats2Recorder {

    private var rounds = 0
    private var compares = 0
    private var keeps = 0
    private var deletes = 0
    private var inserts = 0
    private var degraded = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次差异回执；按操作体例分桶计块，降级与三态就地上账。 */
    fun recordDiff(result: DiffResult2) {
        rounds++
        compares++
        result.blocks.forEach { block ->
            when (block.op) {
                DiffOp2.KEEP -> keeps++
                DiffOp2.DELETE -> deletes++
                DiffOp2.INSERT -> inserts++
            }
        }
        when (result.mark) {
            DiffMark2.ASSUMED -> assumed++
            DiffMark2.CLAMPED -> {
                // 依 KDoc：degradedCount 计「阈值降级」次数，即 CLAMPED；INVALID 归 invalidCount，不计降级。
                clamped++
                degraded++
            }
            DiffMark2.INVALID -> invalid++
            DiffMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): DiffStats2 = DiffStats2(
        rounds = rounds,
        compareCount = compares,
        keepBlocks = keeps,
        deleteBlocks = deletes,
        insertBlocks = inserts,
        degradedCount = degraded,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
