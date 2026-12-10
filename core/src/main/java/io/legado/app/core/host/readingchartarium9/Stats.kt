package io.legado.app.core.host.readingchartarium9

/**
 * 阅读图卷死区差分累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的事件总数（接受路径一律 +1）
 * @param sheetsClampCount 入参被钳到区间边界且事件被接受的次数（一次事件至多一次）
 * @param deadbandEatCount 差分落在死区内（含边界）、残量被吃掉的次数（首采样另计）
 * @param idempotentCount 接受但钳后值与上一采样完全相等（delta 为 0）的次数
 * @param successCount 接受且产生非零残量的次数（含首采样建基准）
 */
data class SheetDeadbandStats(
    var eventTotal: Int = 0,
    var sheetsClampCount: Int = 0,
    var deadbandEatCount: Int = 0,
    var idempotentCount: Int = 0,
    var successCount: Int = 0,
)
