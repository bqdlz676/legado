package io.legado.app.core.host.readingchartarium4

/**
 * 图表厅累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的事件总数（成功/拒绝/幂等一律 +1）
 * @param rejectedCount 非法入参被拒绝次数（除 eventTotal 外状态与计数不变）
 * @param clampedCount 入参或增量被钳到区间边界且事件被接受的次数（一次事件至多一次）
 * @param packedCount latch 由 false 转 true 的那一事件次数；后续保持真不重复计
 * @param wideMarginCount 接受且非幂等、margin 本次改写后回读 wideMargin 为 true 的次数
 * @param sealedCount 接受且非幂等、seal 本次改写后回读 sealed 为 true 的次数
 * @param idempotentCount 接受但归一化后状态与之前完全相等（无钳制）的次数
 * @param successCount 接受且产生状态变化的次数
 */
data class SheetSealStats(
    var eventTotal: Int = 0,
    var rejectedCount: Int = 0,
    var clampedCount: Int = 0,
    var packedCount: Int = 0,
    var wideMarginCount: Int = 0,
    var sealedCount: Int = 0,
    var idempotentCount: Int = 0,
    var successCount: Int = 0,
)
