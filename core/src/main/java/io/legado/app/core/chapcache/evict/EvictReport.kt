package io.legado.app.core.chapcache.evict

/**
 * 淘汰决策的封闭结论与计数回报（零平台依赖）。
 *
 * 为什么计数独立成字段：淘汰不可逆，接线层与复盘都需要「本轮丢几条、腾多少字节、护几条、
 * 其中冷章 / 大章各几个」的可回源数字；条目内再记淘汰原因与冷热大标记，便于区分久未访问
 * 淘汰与超预算承压淘汰。
 */
sealed interface EvictReport {

    /** 淘汰原因枚举：两类互斥，标签集中此处供展示与回源，不在分支里拼字符串。 */
    enum class DropReason(val label: String) {

        /** 久未访问：空闲超过阈值的冷章优先淘汰。 */
        COLD("久未访问"),

        /** 超预算：章仍温热，但占用越过硬预算，按顺序承压淘汰。 */
        OVER_BUDGET("超预算"),
    }

    /** 一条被淘汰的留痕条目（不可变）。 */
    data class DroppedEntry(
        val chapterIndex: Int,
        val bytes: Long,
        val reason: DropReason,
        val cold: Boolean,
        val heavy: Boolean,
    )

    /**
     * 正常结论：已按双阈值与保护档淘汰到硬预算内。
     *
     * @param evicted 淘汰顺序列表（优先淘汰者在前）
     * @param occupiedBytesAfter 淘汰后剩余占用字节数
     * @param evictedCount 淘汰条数；与 [evicted] 长度一致
     * @param freedBytes 淘汰腾位字节合计；与条目字节之和一致
     * @param protectedCount 受保护章数（当前章 + 前后 N 章），本轮不参与淘汰
     * @param coldEvicted 被淘汰条目中判为冷章的条数
     * @param heavyEvicted 被淘汰条目中判为大章的条数
     */
    data class Freed(
        val evicted: List<DroppedEntry>,
        val occupiedBytesAfter: Long,
        val evictedCount: Int,
        val freedBytes: Long,
        val protectedCount: Int,
        val coldEvicted: Int,
        val heavyEvicted: Int,
    ) : EvictReport

    /** 不可受理：档位非法 / 时刻为负 / 候选字节或时刻为负等；本态不做任何淘汰判断。 */
    data class Rejected(val reason: String) : EvictReport
}
