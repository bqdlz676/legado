package io.legado.app.core.timeline.lane

/**
 * 区间重叠关系判定（纯计算，只读入参，不改事件表顺序）。
 *
 * 为什么独立成件：分道器用重叠谓词做着色决策，上层高亮冲突边又需要一份两两重叠清单；
 * 谓词只此一处事实来源，避免两处各写一套相交判断导致口径漂移。
 */
object LaneConflict {

    /**
     * 一对重叠事件（不可变纯数据）。
     *
     * @param a 较早排序事件的 id（按归一区间起点、终点、id 字典序排前）
     * @param b 后排序事件的 id
     * @param overlapMs 重叠跨度（毫秒）；闭区间相接（end == start）跨度为 0，不计入重叠对
     */
    data class ConflictPair(
        val a: String,
        val b: String,
        val overlapMs: Long,
    )

    /**
     * 闭区间相交谓词：两事件归一后区间有公共点即重叠。
     *
     * 口径：`a.start <= b.end && b.start <= a.end`；端点相接（a.end == b.start）有公共点，
     * 谓词返回真，但 [pairs] 出清单时把跨度 0 的相接对剔除（相接可同道，不算冲突）。
     */
    fun overlaps(a: LaneEvent, b: LaneEvent): Boolean {
        val aStart = a.normalizedStart
        val aEnd = a.normalizedEnd
        val bStart = b.normalizedStart
        val bEnd = b.normalizedEnd
        return aStart <= bEnd && bStart <= aEnd
    }

    /**
     * 列出两两真正重叠（跨度 > 0）的事件对，结果确定性排序。
     *
     * 排序口径：先按 a 的排序键、再按 b 的排序键，输出按 (a, b) 字典序升序；同一对只出现
     * 一次。空表返回空表，不抛异常。
     *
     * @param events 事件表；本件不做 id 合法性拦截，脏数据清单归分配器
     */
    fun pairs(events: List<LaneEvent>): List<ConflictPair> {
        if (events.size < 2) return emptyList()
        val ordered = events.sortedWith(laneComparator())
        val out = mutableListOf<ConflictPair>()
        for (i in ordered.indices) {
            for (j in i + 1 until ordered.size) {
                val a = ordered[i]
                val b = ordered[j]
                val lo = maxOf(a.normalizedStart, b.normalizedStart)
                val hi = minOf(a.normalizedEnd, b.normalizedEnd)
                val overlap = hi - lo
                if (overlap > 0) {
                    out.add(ConflictPair(a = a.id, b = b.id, overlapMs = overlap))
                }
            }
        }
        return out.sortedWith(compareBy({ it.a }, { it.b }))
    }

    /**
     * 排序比较器：归一区间起点升序 → 终点升序 → id 字典序升序。
     *
     * 为什么三级 tie-break：只按起点排，并列起点的事件顺序在不同入参顺序下会漂移；补终点
     * 与 id 两级后，同输入两次调用输出逐字一致（确定性）。
     */
    internal fun laneComparator(): Comparator<LaneEvent> =
        compareBy({ it.normalizedStart }, { it.normalizedEnd }, { it.id })
}
