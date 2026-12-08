package io.legado.app.core.host.readingchartarium7

/**
 * 纸页桶直方图累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的事件总数（成功/钳制一律 +1）
 * @param sheetsClampCount 入参越界被钳到域内边界的次数（一次事件至多一次）
 * @param successCount 接受并落桶的次数
 */
data class SheetBucketHistogramStats(
    var eventTotal: Int = 0,
    var sheetsClampCount: Int = 0,
    var successCount: Int = 0,
)
