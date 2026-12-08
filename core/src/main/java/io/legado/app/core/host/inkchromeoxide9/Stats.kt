package io.legado.app.core.host.inkchromeoxide9

/**
 * 闸门分阶累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的事件总数（提交/重置一律 +1）
 * @param chalkClampCount 入参被钳到区间边界且事件被接受的次数（一次事件至多一次）
 * @param advanceCount 闸门晋级次数（stage 进一级即 +1，贯通那一级也计入）
 * @param completionCount 三级贯通次数（stage 到 3 归零并计数）
 * @param successCount 接受并产生状态记录的次数
 */
data class ChalkGateStageStats(
    var eventTotal: Int = 0,
    var chalkClampCount: Int = 0,
    var advanceCount: Int = 0,
    var completionCount: Int = 0,
    var successCount: Int = 0,
)
