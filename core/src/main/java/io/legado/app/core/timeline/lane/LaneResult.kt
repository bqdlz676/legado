package io.legado.app.core.timeline.lane

/**
 * 泳道分配结果数据模型（纯 JVM，封闭状态互斥，禁 `null` 出层）。
 *
 * 为什么用 sealed 互斥态：空输入、脏数据、成功三种出口必须让上层逐态收口，不能靠返回
 * `null` 或空集合把失败态藏起来；每条失败都带可回源原因短句，不静默降级。
 */

/**
 * 单个事件的落道记录（不可变纯数据）。
 *
 * @param eventId 回查键，同入参 [LaneEvent.id]
 * @param lane 道号，从 0 起连续编号；成功态下道号必落在 [0, laneCount)
 * @param startMs 归一后的区间起点（毫秒）
 * @param endMs 归一后的区间终点（毫秒）
 */
data class LaneSlot(
    val eventId: String,
    val lane: Int,
    val startMs: Long,
    val endMs: Long,
)

/**
 * 泳道分配封闭结果：成功 / 空输入 / 非法数据，三态互斥。
 */
sealed interface LaneAssignResult {

    /**
     * 成功：事件已分到最少道数，同道内事件两两不重叠。
     *
     * @param laneCount 道数（= 同时刻最大并发重叠数，区间图贪心着色的最优道数）
     * @param lanes 每道的事件 id 序列，按归一后时间序排列；道号即列表下标
     * @param assignment 逐事件落道记录，顺序同归一排序后的事件序列，供上层按 id 回查
     */
    data class Success(
        val laneCount: Int,
        val lanes: List<List<String>>,
        val assignment: List<LaneSlot>,
    ) : LaneAssignResult

    /**
     * 空输入：入参事件表为空；出空道而非崩溃，原因短句可回源展示。
     *
     * @param reason 空输入原因短句（中文）
     */
    data class Empty(val reason: String) : LaneAssignResult

    /**
     * 非法数据：空 id、重复 id 等无法确定性回查的情况；逐条列出坏 id。
     *
     * @param reason 非法原因短句（中文）
     * @param badIds 命中问题的事件 id 清单（去重后按字典序）
     */
    data class Invalid(val reason: String, val badIds: List<String>) : LaneAssignResult
}
