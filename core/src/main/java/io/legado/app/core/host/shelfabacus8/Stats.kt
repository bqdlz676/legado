package io.legado.app.core.host.shelfabacus8

/**
 * 算板负载累计计数。
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加；
 * 本类不手写 copy / equals / hashCode / toString / componentN，交 data class 合成。
 *
 * @param eventTotal 进入状态机的事件总数（成功 / 拒绝 / 幂等一律 +1）
 * @param rejectedCount 非法入参被拒绝次数（除 eventTotal 外状态与其余计数不变）
 * @param clampedCount 入参或增量被钳到区间边界且事件被接受的次数（一次事件至多一次）
 * @param fullRailCount 接受且非幂等后、rail 本次被改写并回读 fullRail 为 true 的次数
 * @param heavyBeadCount 接受且非幂等后、bead 本次被改写并回读 heavyBead 为 true 的次数
 * @param loadedCount 接受且非幂等后、本次改写过任一相关字段并回读 loaded 为 true 的次数
 * @param idempotentCount 接受但归一化后状态与之前完全相等（无钳制）的次数
 * @param successCount 接受且产生状态变化的次数
 */
data class BeadLoadStats(
    var eventTotal: Int = 0,
    var rejectedCount: Int = 0,
    var clampedCount: Int = 0,
    var fullRailCount: Int = 0,
    var heavyBeadCount: Int = 0,
    var loadedCount: Int = 0,
    var idempotentCount: Int = 0,
    var successCount: Int = 0,
)
