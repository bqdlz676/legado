package io.legado.app.core.host.readingchartarium6

/**
 * 纸页边距滞回累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的 push/reset 事件总数（成功/幂等一律 +1）
 * @param sheetsClampCount 纸页入参被钳到区间边界的次数
 * @param marginClampCount 边距入参被钳到区间边界的次数
 * @param packedCount 接受且非幂等、回读后 packed 为 true 的次数
 * @param denseCount 接受且非幂等、回读后 dense 为 true 的次数
 * @param idempotentCount 接受但归一化后状态与之前完全相等（无钳制）的次数
 * @param successCount 接受且产生状态变化的次数
 */
data class SheetMarginHysteresisStats(
    var eventTotal: Int = 0,
    var sheetsClampCount: Int = 0,
    var marginClampCount: Int = 0,
    var packedCount: Int = 0,
    var denseCount: Int = 0,
    var idempotentCount: Int = 0,
    var successCount: Int = 0,
)
