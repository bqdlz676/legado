package io.legado.app.core.host.readingchartarium15

/**
 * 快慢双窗累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的事件总数（样本/复位一律 +1）
 * @param sheetsClampCount 入参被钳到区间边界且事件被接受的次数（一次事件至多一次）
 * @param pushCount 实际推入样本到窗口的次数
 * @param resetCount 清空窗口复位的次数
 */
data class SheetDualWindowStats(
    var eventTotal: Int = 0,
    var sheetsClampCount: Int = 0,
    var pushCount: Int = 0,
    var resetCount: Int = 0,
)
