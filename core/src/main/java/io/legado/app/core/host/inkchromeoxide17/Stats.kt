package io.legado.app.core.host.inkchromeoxide17

/**
 * 铬面加权窗累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的事件总数（成功/幂等一律 +1）
 * @param chromeClampCount 读数被钳到区间边界且事件被接受的次数（一次事件至多一次）
 * @param successCount 接受且产生状态变化的次数
 * @param idempotentCount 接受但归一化后状态与之前完全相等（无钳制）的次数
 */
data class ChromeWeightedWindowStats(
    var eventTotal: Int = 0,
    var chromeClampCount: Int = 0,
    var successCount: Int = 0,
    var idempotentCount: Int = 0,
)
