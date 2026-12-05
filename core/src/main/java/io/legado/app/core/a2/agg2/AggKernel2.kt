package io.legado.app.core.a2.agg2

/**
 * 评分聚合内核：加权求和、Borda 计分、截断尾部、并列名次处理。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * Borda 口径：n 张票中名次 r（1 起）得 n-r 分；并列按竞赛名次（1224 口径），同组人数留痕。
 */
object AggKernel2 {

    /** Borda 单票得分：名次 r、票长 n，得 n-r 分（第 1 名 n-1 分）。 */
    fun bordaScore(rank: Int, ballotSize: Int): Double = (ballotSize - rank).toDouble()

    /**
     * 加权求和：Σ w_i·v_i；同时回写权重和。
     *
     * 两侧长度不符、或任一侧权重为负 → INVALID 回执，total / weightSum 占位 0。
     */
    fun weightedSum(values: List<Double>, weights: List<Double>): Agg2Weighted2 {
        if (values.size != weights.size) {
            return Agg2Weighted2(0.0, 0.0, Agg2Mark2.INVALID)
        }
        if (weights.any { it < 0.0 }) {
            return Agg2Weighted2(0.0, 0.0, Agg2Mark2.INVALID)
        }
        val total = values.zip(weights).sumOf { (v, w) -> v * w }
        return Agg2Weighted2(total, weights.sum(), Agg2Mark2.PLAIN)
    }

    /**
     * 并列名次分组：得分降序、同分按 id 字典序保序；返条目列表与并列组数。
     */
    private fun rankBlocks(scores: List<Pair<String, Double>>): Pair<List<Agg2Item2>, Int> {
        val sorted = scores.sortedWith(
            compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first }
        )
        val blocks = mutableListOf<MutableList<Pair<String, Double>>>()
        for (entry in sorted) {
            if (blocks.isEmpty() || blocks.last().last().second != entry.second) {
                blocks.add(mutableListOf(entry))
            } else {
                blocks.last().add(entry)
            }
        }
        val out = mutableListOf<Agg2Item2>()
        var rank = 1
        var groups = 0
        for (block in blocks) {
            if (block.size >= 2) groups++
            block.forEach { (id, score) -> out.add(Agg2Item2(id, score, rank, block.size)) }
            rank += block.size
        }
        return out to groups
    }

    /**
     * 独立并列名次排序：竞赛名次（1224 口径），同组人数留痕。
     */
    fun rankTies(scores: List<Pair<String, Double>>): List<Agg2Item2> = rankBlocks(scores).first

    /**
     * Borda 多票聚合。
     *
     * - 选票为空、单张选票为空、topK 非正 → INVALID 回执。
     * - 聚合后按得分降序；并列取同一名次；可按 topK 截断尾部。
     * - 标记优先级：INVALID > CLAMPED（截断）> ASSUMED（并列）> PLAIN。
     *
     * @param ballots 每张选票为有序候选 id 列表
     * @param topK 保留前 K 条；null 表示不截断
     */
    fun borda(ballots: List<List<String>>, topK: Int? = null): Agg2Result2 {
        if (ballots.isEmpty() || ballots.any { it.isEmpty() }) {
            return Agg2Result2(emptyList(), Agg2Mark2.INVALID, ballots.size, 0, 0)
        }
        if (topK != null && topK < 1) {
            return Agg2Result2(emptyList(), Agg2Mark2.INVALID, ballots.size, 0, 0)
        }

        val tally = LinkedHashMap<String, Double>()
        ballots.forEach { ballot ->
            val n = ballot.size
            ballot.forEachIndexed { idx, id ->
                val rank = idx + 1
                tally[id] = (tally[id] ?: 0.0) + bordaScore(rank, n)
            }
        }

        val (ranked, groups) = rankBlocks(tally.entries.map { it.key to it.value })
        val kept = if (topK != null && ranked.size > topK) ranked.take(topK) else ranked
        val truncated = ranked.size - kept.size

        val mark = when {
            truncated > 0 -> Agg2Mark2.CLAMPED
            groups > 0 -> Agg2Mark2.ASSUMED
            else -> Agg2Mark2.PLAIN
        }
        return Agg2Result2(kept, mark, ballots.size, truncated, groups)
    }

    /**
     * 尾部截断辅助：保留前 K 条；K < 1 返空列表。
     */
    fun truncate(items: List<Agg2Item2>, k: Int): List<Agg2Item2> =
        if (k < 1) emptyList() else items.take(k)
}
