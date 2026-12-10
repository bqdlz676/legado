package io.legado.app.core.host.inkpalegreen4

/**
 * 淡绿釉累计计数。
 *
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加。
 *
 * @param eventTotal 进入状态机的事件总数（成功/拒绝/幂等一律 +1）
 * @param rejectedCount 非法入参被拒绝次数（除 eventTotal 外状态与计数不变）
 * @param clampedCount 入参或增量被钳到区间边界且事件被接受的次数（一次事件至多一次）
 * @param matteCount 接受且非幂等、chalk 本次改写后回读 matte 为 true 的次数
 * @param fluidCount 接受且非幂等、wash 本次改写后回读 fluid 为 true 的次数
 * @param tintedCount 接受且非幂等、tint 本次改写后回读 tinted 为 true 的次数
 * @param idempotentCount 接受但归一化后状态与之前完全相等（无钳制）的次数
 * @param successCount 接受且产生状态变化的次数
 */
data class ChalkTintStats(
    var eventTotal: Int = 0,
    var rejectedCount: Int = 0,
    var clampedCount: Int = 0,
    var matteCount: Int = 0,
    var fluidCount: Int = 0,
    var tintedCount: Int = 0,
    var idempotentCount: Int = 0,
    var successCount: Int = 0,
)
