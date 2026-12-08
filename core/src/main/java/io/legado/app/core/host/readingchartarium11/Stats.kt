package io.legado.app.core.host.readingchartarium11

/**
 * 纸页采样保持累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param acceptCount 采样被接受的次数（首采样无条件接受；之后 |sample-held| >= gate 接受）
 * @param holdCount 抖动不足门限、沿用旧 held 的次数
 * @param sheetsClampCount 纸页入参被钳到 [0,40] 边界的次数（一次推送至多一次）
 */
data class SheetHoldStats(
    var acceptCount: Int = 0,
    var holdCount: Int = 0,
    var sheetsClampCount: Int = 0,
)
