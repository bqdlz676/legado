package io.legado.app.core.chapcache.evict

/**
 * 淘汰双阈值与保护档（不可变纯数据，纯 JVM）。
 *
 * 为什么阈值独立成件：空闲时长、大章体积、保护邻章数、硬预算四项是接线层可配置的一组档位，
 * 集中此处校验合法性，规划器只负责按档排序与淘汰，不在分支里散落魔法数。
 *
 * 〔合法口径〕
 * - [idleThresholdMs] 必须为正：空闲超过它才记冷章；0 会把所有章一刀切判冷。
 * - [heavyThresholdBytes] 可为 0：0 表示只要有字节就算大章；不可为负。
 * - [protectNeighbors] 为当前章前后受保护章数；0 表示只护当前章本身，不可为负。
 * - [budgetBytes] 硬预算必须为正；占用与预算无从比较时规划器拒绝。
 */
data class EvictThresholds(
    val idleThresholdMs: Long,
    val heavyThresholdBytes: Long,
    val protectNeighbors: Int,
    val budgetBytes: Long,
) {

    /** 合法性汇总：四项档位各自落在上述口径内；非法档位规划器直接拒绝留痕。 */
    val valid: Boolean
        get() = idleThresholdMs > 0L &&
            heavyThresholdBytes >= 0L &&
            protectNeighbors >= 0 &&
            budgetBytes > 0L
}
