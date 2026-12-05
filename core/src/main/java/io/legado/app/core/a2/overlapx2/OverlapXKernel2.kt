package io.legado.app.core.a2.overlapx2

/**
 * overlapx2 区间重叠内核：多组区间相交 / 相邻 / 包含判定、重叠长度计算、簇划分、非法标注。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * 判定顺序确定，同一组输入两次产出逐对、逐簇一致（可复现）。
 */
object OverlapXKernel2 {

    /** 视为连通的关系集合（相交 / 包含 / 相等 / 相邻纳入同一簇）。 */
    private val CONNECTED: Set<OverlapX2Relation2> = setOf(
        OverlapX2Relation2.OVERLAP,
        OverlapX2Relation2.CONTAINS,
        OverlapX2Relation2.CONTAINED,
        OverlapX2Relation2.EQUAL,
        OverlapX2Relation2.ADJACENT,
    )

    /** 两区间关系判定（左闭右开）。 */
    fun relation(a: OverlapX2Interval2, b: OverlapX2Interval2): OverlapX2Relation2 {
        if (!a.isValid || !b.isValid) return OverlapX2Relation2.INVALID
        val sa = a.start
        val ea = a.end
        val sb = b.start
        val eb = b.end
        if (sa == sb && ea == eb) return OverlapX2Relation2.EQUAL
        if (sa <= sb && eb <= ea) return OverlapX2Relation2.CONTAINS
        if (sb <= sa && ea <= eb) return OverlapX2Relation2.CONTAINED
        if (maxOf(sa, sb) < minOf(ea, eb)) return OverlapX2Relation2.OVERLAP
        if (ea == sb || eb == sa) return OverlapX2Relation2.ADJACENT
        return OverlapX2Relation2.DISJOINT
    }

    /** 重叠长度；任一非法为 0，相邻 / 相离为 0。 */
    fun overlapLen(a: OverlapX2Interval2, b: OverlapX2Interval2): Int {
        if (!a.isValid || !b.isValid) return 0
        return maxOf(0, minOf(a.end, b.end) - maxOf(a.start, b.start))
    }

    /** 全量逐对关系回执（i < j）。 */
    fun pairRelations(intervals: List<OverlapX2Interval2>): List<OverlapX2Pair2> {
        val pairs = mutableListOf<OverlapX2Pair2>()
        for (i in intervals.indices) {
            for (j in i + 1 until intervals.size) {
                val rel = relation(intervals[i], intervals[j])
                pairs.add(OverlapX2Pair2(i, j, rel, overlapLen(intervals[i], intervals[j])))
            }
        }
        return pairs
    }

    /**
     * 连通簇划分：相交 / 相邻 / 包含 / 相等的区间连边成簇。
     * 非法区间与零长区间不与任何人连边；成员下标升序，簇按首成员升序。
     */
    fun cluster(intervals: List<OverlapX2Interval2>): List<OverlapX2Cluster2> {
        val n = intervals.size
        val parent = IntArray(n) { it }

        fun find(x: Int): Int {
            var cur = x
            while (parent[cur] != cur) {
                parent[cur] = parent[parent[cur]]
                cur = parent[cur]
            }
            return cur
        }

        fun union(x: Int, y: Int) {
            val rx = find(x)
            val ry = find(y)
            if (rx != ry) parent[rx] = ry
        }

        for (i in intervals.indices) {
            if (!intervals[i].isValid || intervals[i].isZero) continue
            for (j in i + 1 until intervals.size) {
                if (!intervals[j].isValid || intervals[j].isZero) continue
                if (relation(intervals[i], intervals[j]) in CONNECTED) union(i, j)
            }
        }

        val buckets = LinkedHashMap<Int, MutableList<Int>>()
        for (i in intervals.indices) {
            val root = find(i)
            buckets.getOrPut(root) { mutableListOf() }.add(i)
        }
        return buckets.values
            .map { OverlapX2Cluster2(it.sorted()) }
            .sortedBy { it.members.first() }
    }

    /**
     * 分析主入口：逐对关系 + 簇划分 + 非法 / 零长标注。
     *
     * 标记优先级：INVALID（有反向 / 空输入）> CLAMPED（有零长）> ASSUMED（有相邻对）> PLAIN。
     */
    fun analyze(intervals: List<OverlapX2Interval2>): OverlapX2Result2 {
        if (intervals.isEmpty()) {
            return OverlapX2Result2(emptyList(), emptyList(), emptyList(), 0, 0, OverlapX2Probe2.INVALID)
        }

        val invalid = intervals.filter { !it.isValid }
        val zeroCount = intervals.count { it.isValid && it.isZero }
        val pairs = pairRelations(intervals)
        val clusters = cluster(intervals)
        val adjacentCount = pairs.count { it.relation == OverlapX2Relation2.ADJACENT }

        val mark = when {
            invalid.isNotEmpty() -> OverlapX2Probe2.INVALID
            zeroCount > 0 -> OverlapX2Probe2.CLAMPED
            adjacentCount > 0 -> OverlapX2Probe2.ASSUMED
            else -> OverlapX2Probe2.PLAIN
        }
        return OverlapX2Result2(pairs, clusters, invalid, zeroCount, adjacentCount, mark)
    }
}
