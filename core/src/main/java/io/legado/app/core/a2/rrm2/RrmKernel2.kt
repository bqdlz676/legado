package io.legado.app.core.a2.rrm2

/**
 * 多路结果合并内核：Reciprocal Rank Fusion（RRF）口径。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * 得分口径：item 在第 i 路榜名次 r（1 起），贡献 w_i/(k+r)；同 id 跨榜累加，最优名次取最小 r。
 * 稳定保序：得分降序；同分先按首次出现的来源序号升序，再按名次升序，同输入两次逐序一致。
 */
object RrmKernel2 {

    /** 标准 RRF 常数（k=60，Cormack 等 2009）。 */
    const val DEFAULT_K: Int = 60

    /** 单路倒数名次贡献：weight/(k+rank)。 */
    fun reciprocal(rank: Int, weight: Double, k: Int): Double = weight / (k + rank)

    /**
     * 查询某 id 在榜单中的名次（1 起；未出现返 null）。
     */
    fun rankOf(items: List<String>, id: String): Int? {
        val idx = items.indexOf(id)
        return if (idx < 0) null else idx + 1
    }

    /**
     * 多路 RRF 合并。
     *
     * 校验顺序：k 非正 → INVALID；任一路权重为负 → INVALID；全部榜单为空 → INVALID。
     * 存在空榜（非全空）→ CLAMPED；id 跨两路及以上出现 → ASSUMED；否则 PLAIN。
     * 标记优先级：INVALID > CLAMPED > ASSUMED > PLAIN。
     *
     * @param sources 各路榜单与权重
     * @param k 倒数名次常数，缺省 [DEFAULT_K]
     */
    fun merge(sources: List<Rrm2Source2>, k: Int = DEFAULT_K): Rrm2Result2 {
        if (k <= 0) {
            return Rrm2Result2(emptyList(), k, sources.size, 0, 0, Rrm2Mark2.INVALID)
        }
        if (sources.any { it.weight < 0.0 }) {
            return Rrm2Result2(emptyList(), k, sources.size, 0, 0, Rrm2Mark2.INVALID)
        }
        val nonEmpty = sources.filter { it.items.isNotEmpty() }
        if (sources.isEmpty() || nonEmpty.isEmpty()) {
            return Rrm2Result2(emptyList(), k, sources.size, 0, sources.size, Rrm2Mark2.INVALID)
        }

        val missing = sources.size - nonEmpty.size

        // id -> 聚合状态；LinkedHashMap 保留首次出现顺序以做稳定保序。
        val firstSeen = LinkedHashMap<String, Pair<Int, Int>>()
        val score = LinkedHashMap<String, Double>()
        val bestRank = HashMap<String, Int>()
        val sourceRanks = HashMap<String, MutableList<Pair<Int, Int>>>()

        sources.forEachIndexed { idx, src ->
            src.items.forEachIndexed { pos, id ->
                val rank = pos + 1
                score[id] = (score[id] ?: 0.0) + reciprocal(rank, src.weight, k)
                bestRank[id] = minOf(bestRank[id] ?: Int.MAX_VALUE, rank)
                sourceRanks.getOrPut(id) { mutableListOf() }.add(idx to rank)
                if (!firstSeen.containsKey(id)) firstSeen[id] = idx to rank
            }
        }

        val hits = score.map { (id, s) ->
            val seen = firstSeen.getValue(id)
            Rrm2Hit2(
                id = id,
                score = s,
                bestRank = bestRank.getValue(id),
                sources = sourceRanks.getValue(id).size,
                sourceRanks = sourceRanks.getValue(id).toList(),
            )
        }.sortedWith(
            compareByDescending<Rrm2Hit2> { it.score }
                .thenBy { firstSeen.getValue(it.id).first }
                .thenBy { firstSeen.getValue(it.id).second }
        )

        val merged = hits.count { it.sources >= 2 }
        val mark = when {
            missing > 0 -> Rrm2Mark2.CLAMPED
            merged > 0 -> Rrm2Mark2.ASSUMED
            else -> Rrm2Mark2.PLAIN
        }
        return Rrm2Result2(hits, k, sources.size, merged, missing, mark)
    }
}
