package io.legado.app.core.host.inkchromeoxide15

/**
 * 铬面乘积累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param pushCount 接受的 Push 次数（Reset 清零）
 * @param chromeClampCount chrome 入参被钳到区间边界的次数（一次 Push 至多一次）
 * @param bodyClampCount body 入参被钳到区间边界的次数（一次 Push 至多一次）
 */
data class ChromeBodyProductStats(
    var pushCount: Int = 0,
    var chromeClampCount: Int = 0,
    var bodyClampCount: Int = 0,
)
