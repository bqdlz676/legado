package io.legado.app.core.host.inkchromeoxide12

/**
 * 铬层抖动累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的事件总数（Push/Reset 一律 +1）
 * @param chromeClampCount 入参被钳到区间边界的次数（一次 Push 至多一次，用钳后值算样本）
 * @param successCount 被接受并完成样本/窗口更新的 Push 次数
 */
data class ChromeJitterStats(
    var eventTotal: Int = 0,
    var chromeClampCount: Int = 0,
    var successCount: Int = 0,
)
