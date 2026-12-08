package io.legado.app.core.host.readingchartarium16

/**
 * 阅览图卷饱和曲线累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param pushCount 接受的推送次数（每次 Push 一律 +1）
 * @param clampCount 入参被钳到区间边界且事件被接受的次数（一次事件至多一次）
 */
data class SheetSaturateCurveStats(
    var pushCount: Int = 0,
    var clampCount: Int = 0,
)
