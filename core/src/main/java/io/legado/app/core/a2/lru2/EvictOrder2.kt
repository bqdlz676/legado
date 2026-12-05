package io.legado.app.core.a2.lru2

/**
 * 淘汰顺序与重排纯算件：排序规则与容量截断不依赖实例可变状态，同批记录两次排序结果一致。
 *
 * 排序键（字典序逐层兜底，保证可复现）：
 * 1. lastSeq 升序 —— 最久未访问在前；
 * 2. hits 升序 —— 序号相同时命中少的先淘汰；
 * 3. key 升序 —— 前两者仍相同（同批入账）按键名稳定兜底。
 */
object EvictOrder2 {

    /** 按淘汰顺序返回键列表；最久未访问居首。 */
    fun order(records: List<EntryRecord2>): List<String> =
        records.sortedWith(
            compareBy({ it.lastSeq }, { it.hits }, { it.key })
        ).map { it.key }

    /**
     * 按新容量重排：排序后超出 [newCapacity] 的头部条目淘汰，其余保留。
     * - newCapacity ≤0：钳为 1，标 CLAMPED。
     * - 记录数 ≤ 容量：无淘汰，保留原序，标 PLAIN。
     */
    fun reorder(records: List<EntryRecord2>, newCapacity: Int, policy: Policy2): EvictOutcome2 {
        val clamped: Int
        val mark: Mark2
        if (newCapacity <= 0) {
            clamped = 1
            mark = Mark2.CLAMPED
        } else {
            clamped = newCapacity
            mark = Mark2.PLAIN
        }
        val ordered = order(records)
        if (ordered.size <= clamped) {
            return EvictOutcome2(evicted = emptyList(), retained = ordered, policy = policy, mark = mark)
        }
        val evicted = ordered.take(ordered.size - clamped)
        val retained = ordered.drop(ordered.size - clamped)
        return EvictOutcome2(evicted = evicted, retained = retained, policy = policy, mark = mark)
    }
}
