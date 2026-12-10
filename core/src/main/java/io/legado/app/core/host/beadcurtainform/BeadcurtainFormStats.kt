package io.legado.app.core.host.beadcurtainform

import kotlin.math.max
import kotlin.math.min

// 统计件：折叠历次计算为不可变快照。data class 自带 copy/equals/hashCode，
// 按规程不手写这三个方法；快照对象不可变，界面拿到后不会被后续记录改写。

/**
 * 帘格统计快照。
 * 为什么只保留最后一次结果而不是历史序列：本包口径是界面注记，
 * 趋势曲线不在职责内；保留末次值、累计计数与区间极值即可满足注记与自检。
 */
data class BeadcurtainFormStats(
    // 合法计算次数
    val computed: Int,
    // 非法入参总次数
    val failed: Int,
    // 累计总格数（Long 口径，防 Int 溢出）
    val totalCells: Long,
    // 末次单位格面积（cm²）；空态为 0
    val lastCellAreaCm2: Double,
    // 末次透光率；空态为 0
    val lastTransparency: Double,
    // 末次遮蔽比；空态为 0
    val lastOcclusion: Double,
    // 极巨入参（超面积上限）次数，只标注不拒绝
    val oversized: Int,
    // 宽度非法次数
    val errWidth: Int,
    // 高度非法次数
    val errHeight: Int,
    // 列数非法次数
    val errCols: Int,
    // 行数非法次数
    val errRows: Int,
    // 浮点脏值次数
    val errNan: Int,
    // 累计透光率求和（求平均用），不对外直接展示
    val transparencySum: Double,
    // 历史最小单格面积（cm²）；空态为 0
    val minCellAreaCm2: Double,
    // 历史最大单格面积（cm²）；空态为 0
    val maxCellAreaCm2: Double
) {

    /** 返回自身作为快照：data class 不可变，引用即快照，无需复制。 */
    fun snapshot(): BeadcurtainFormStats = this

    /** 平均透光率：累计和除以合法次数；无样本时返回 0，不抛除零异常。 */
    fun averageTransparency(): Double {
        return if (computed > 0) transparencySum / computed else 0.0
    }

    companion object {
        // 空态基准：所有计数归零、末次数值与极值为 0，供复位与初始值使用
        val Empty = BeadcurtainFormStats(
            computed = 0,
            failed = 0,
            totalCells = 0L,
            lastCellAreaCm2 = 0.0,
            lastTransparency = 0.0,
            lastOcclusion = 0.0,
            oversized = 0,
            errWidth = 0,
            errHeight = 0,
            errCols = 0,
            errRows = 0,
            errNan = 0,
            transparencySum = 0.0,
            minCellAreaCm2 = 0.0,
            maxCellAreaCm2 = 0.0
        )
    }
}

/**
 * 统计折叠器：把宿主产生的结果逐条并入快照。
 * 为什么折叠器与快照分开：快照是纯数据，折叠器负责可变累计位置，
 * 对外只暴露 snapshot()，调用方拿不到可变中间态。
 */
class BeadcurtainFormStatsRecorder {

    // 当前累计位置；初始为空态基准
    private var current: BeadcurtainFormStats = BeadcurtainFormStats.Empty

    /** 并入一次合法计算：累计格数、透光率求和并更新面积极值。 */
    fun recordComputed(
        totalCells: Long,
        result: BeadcurtainFormResult,
        oversized: Boolean
    ) {
        val minArea = if (current.computed == 0) {
            result.cellAreaCm2
        } else {
            min(current.minCellAreaCm2, result.cellAreaCm2)
        }
        val maxArea = if (current.computed == 0) {
            result.cellAreaCm2
        } else {
            max(current.maxCellAreaCm2, result.cellAreaCm2)
        }
        current = current.copy(
            computed = current.computed + 1,
            totalCells = current.totalCells + totalCells,
            lastCellAreaCm2 = result.cellAreaCm2,
            lastTransparency = result.transparency,
            lastOcclusion = result.occlusion,
            oversized = current.oversized + if (oversized) 1 else 0,
            transparencySum = current.transparencySum + result.transparency,
            minCellAreaCm2 = minArea,
            maxCellAreaCm2 = maxArea
        )
    }

    /** 并入一次非法入参：按错误码分列计数；末次数值不清零，保留上一次有效注记。 */
    fun recordFailed(err: BeadcurtainFormErr) {
        current = when (err) {
            BeadcurtainFormErr.WIDTH_NON_POSITIVE -> current.copy(failed = current.failed + 1, errWidth = current.errWidth + 1)
            BeadcurtainFormErr.HEIGHT_NON_POSITIVE -> current.copy(failed = current.failed + 1, errHeight = current.errHeight + 1)
            BeadcurtainFormErr.COLS_NON_POSITIVE -> current.copy(failed = current.failed + 1, errCols = current.errCols + 1)
            BeadcurtainFormErr.ROWS_NON_POSITIVE -> current.copy(failed = current.failed + 1, errRows = current.errRows + 1)
            BeadcurtainFormErr.SIZE_NAN -> current.copy(failed = current.failed + 1, errNan = current.errNan + 1)
            BeadcurtainFormErr.OK -> current
        }
    }

    /** 兼容无错误码口径的并入入口：只记失败总数，不拆分列。 */
    fun recordFailed() {
        current = current.copy(failed = current.failed + 1)
    }

    /** 读取当前快照（不可变）。 */
    fun snapshot(): BeadcurtainFormStats = current.snapshot()

    /** 复位到空态基准。 */
    fun reset() {
        current = BeadcurtainFormStats.Empty
    }
}
