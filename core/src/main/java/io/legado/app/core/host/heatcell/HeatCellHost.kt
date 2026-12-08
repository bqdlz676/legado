package io.legado.app.core.host.heatcell

/** 档位阈值：0/500/2000/6000/12000，五档 0..4。 */
object HeatCellThreshold {
    const val STEP_1 = 500
    const val STEP_2 = 2000
    const val STEP_3 = 6000
    const val STEP_4 = 12000
}

/**
 * 单日热力格计算入口（纯 JVM 整数运算，不碰时钟、不碰平台类型）。
 * 时间一律由 dayIndex 与 nowMs 入参给出；nowMs 为负视为调用方时钟非法。
 */
class HeatCellHost {

    /** 字数落档：<500 档 0，[500,2000) 档 1，[2000,6000) 档 2，[6000,12000) 档 3，>=12000 档 4。 */
    fun levelOf(words: Int): Int = when {
        words < HeatCellThreshold.STEP_1 -> 0
        words < HeatCellThreshold.STEP_2 -> 1
        words < HeatCellThreshold.STEP_3 -> 2
        words < HeatCellThreshold.STEP_4 -> 3
        else -> 4
    }

    /** 空白日：字数小于等于 0。 */
    fun isBlank(words: Int): Boolean = words <= 0

    /** 完成百分比：target 非正或字数非正时返回 0，不做除零兜底。 */
    fun ratioOf(words: Int, target: Int): Int {
        if (target <= 0 || words <= 0) return 0
        return words * 100 / target
    }

    /**
     * 解析单日热力格。
     * 非法（dayIndex/words/target 为负，nowMs 为负）→ Failed；
     * 目标为 0 或字数为 0 → Empty；达标 → Ready；未达标 → Degraded。
     * 先拦非法负值与负时刻，再分 Empty/Ready/Degraded；档位与完成率在合法前提下才计算，避免负字数参与除法。
     */
    fun resolve(dayIndex: Int, words: Int, target: Int, nowMs: Long): HeatCellModel {
        if (dayIndex < 0 || words < 0 || target < 0 || nowMs < 0) {
            return HeatCellModel(dayIndex, words, target, 0, true, 0, HeatCellState.Failed)
        }
        if (target == 0) {
            val level = levelOf(words)
            return HeatCellModel(dayIndex, words, target, level, isBlank(words), 0, HeatCellState.Empty)
        }
        if (words == 0) {
            return HeatCellModel(dayIndex, words, target, 0, true, 0, HeatCellState.Empty)
        }
        val level = levelOf(words)
        val ratio = ratioOf(words, target)
        val state = if (ratio >= 100) HeatCellState.Ready else HeatCellState.Degraded
        return HeatCellModel(dayIndex, words, target, level, false, ratio, state)
    }
}
