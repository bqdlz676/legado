package io.legado.app.core.host.inkchromeoxide7

/**
 * 铬滑滑动窗口累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的事件总数（Push/Reset 一律 +1）
 * @param successCount 接受并产生状态变化的次数
 * @param clampedCount 入参被钳到区间边界且事件被接受的次数（一次事件至多一次）
 * @param chromeClampCount chrome 字段被钳制的次数
 * @param slipClampCount slip 字段被钳制的次数
 * @param resetCount Reset 事件被接受的次数
 */
data class ChromeSlipWindowStats(
    var eventTotal: Int = 0,
    var successCount: Int = 0,
    var clampedCount: Int = 0,
    var chromeClampCount: Int = 0,
    var slipClampCount: Int = 0,
    var resetCount: Int = 0,
)
