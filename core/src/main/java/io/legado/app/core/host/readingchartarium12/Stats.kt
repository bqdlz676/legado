package io.legado.app.core.host.readingchartarium12

/**
 * 环形缓冲纸页累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改缓冲规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的事件总数（推送 / 重置一律 +1）
 * @param sheetsClampCount 入参或增量被钳到区间边界且事件被接受的次数（一次事件至多一次）
 * @param successCount 接受并产生一次缓冲写入的次数（Reset 不计入）
 * @param resetCount 投递 Reset 回到全零态的次数
 */
data class SheetRingStats(
    var eventTotal: Int = 0,
    var sheetsClampCount: Int = 0,
    var successCount: Int = 0,
    var resetCount: Int = 0,
)
