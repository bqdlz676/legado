package io.legado.app.core.host.readingatrium5

/**
 * 中庭柱网累计计数。
 * 为什么独立 data class：统计只做累计上报，不参与状态迁移；判定口径与计数口径分开，
 * 避免「为了统计好看」反过来改判定规则。字段全部 var 由 Host 内部就地累加；
 * 本类不手写 copy / equals / hashCode / toString / componentN，交 data class 合成。
 *
 * @param eventTotal 进入状态机的事件总数（成功 / 拒绝 / 幂等一律 +1）
 * @param rejectedCount 负入参被拒绝次数
 * @param clampedCount 入参或增量被钳到区间边界且事件被接受的次数（一次事件至多一次）
 * @param hallCount 接受且非幂等后、columns 本次被改写并把 hall 从 false 置真（latch 跃迁）的次数
 * @param airyCount 接受且非幂等后、span 本次被改写并回读 airy 为 true 的次数
 * @param idempotentCount 接受但归一化后状态与之前完全相等（无钳制）的次数
 * @param successCount 接受且产生状态变化的次数
 */
data class ColumnStats(
    var eventTotal: Int = 0,
    var rejectedCount: Int = 0,
    var clampedCount: Int = 0,
    var hallCount: Int = 0,
    var airyCount: Int = 0,
    var idempotentCount: Int = 0,
    var successCount: Int = 0,
)
