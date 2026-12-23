package io.legado.app.core.cache.budget.evict

/**
 * 淘汰决策的封闭结论与留痕条目（零平台依赖）。
 *
 * 为什么留痕计数独立成字段：淘汰是不可逆动作，接线层与复盘都需要「本轮丢了几条、腾了
 * 多少字节、丢完占用多少」的可回源数字；条目内再记淘汰原因，便于区分超预算淘汰与
 * 低命中淘汰。
 */
sealed interface EvictOutcome {

    /** 淘汰原因枚举：两类互斥，标签集中此处供展示与回源。 */
    enum class DropReason(val label: String) {

        /** 超预算：占用高于水位线，按策略顺序批量淘汰腾位。 */
        OVER_BUDGET("超预算"),

        /** 低命中：命中率优先档位下命中率过低，优先淘汰。 */
        LOW_HIT("低命中"),
    }

    /** 一条被淘汰的留痕条目（不可变）。 */
    data class DroppedEntry(
        val key: String,
        val bytes: Long,
        val reason: DropReason,
    )

    /** 正常结论：已按水位批量淘汰；未超水位时 [evicted] 为空列表。 */
    data class Released(
        val evicted: List<DroppedEntry>,
        val occupiedBytesAfter: Long,
        val evictedCount: Int,
        val freedBytes: Long,
    ) : EvictOutcome

    /** 不可受理：输入非法（负预算 / 水位越界 / 负字节 / 空白键 / 负序号负计数等）。 */
    data class Rejected(val reason: String) : EvictOutcome
}
