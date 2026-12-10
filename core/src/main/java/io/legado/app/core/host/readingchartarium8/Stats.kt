package io.legado.app.core.host.readingchartarium8

/**
 * 笺册闭区间命中累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的事件总数（命中/不命中/钳制一律 +1）
 * @param inBandCount 落在闭区间 [16, 36]（含两端）的次数
 * @param outCount 落在区间外（含越界钳制后不算命中）的次数
 * @param streakIn 当前连续命中段长度；遇到不命中归零
 * @param streakOut 当前连续不命中段长度；遇到命中归零
 * @param sheetsClampCount 入参被钳到域内边界的次数（一次事件至多一次）
 */
data class SheetBandRatioStats(
    var eventTotal: Int = 0,
    var inBandCount: Int = 0,
    var outCount: Int = 0,
    var streakIn: Int = 0,
    var streakOut: Int = 0,
    var sheetsClampCount: Int = 0,
)
