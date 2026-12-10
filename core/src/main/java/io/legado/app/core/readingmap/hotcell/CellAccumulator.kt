package io.legado.app.core.readingmap.hotcell

/**
 * 位置采样落格内核：一批 [CellPoint] 按 [CellShape] 落格累加，越界 / 非法样本剔入留痕。
 *
 * 〔口径〕
 * 1. 同一格重复采样累加：count +1、totalWeight += weight（不取最大；区别于
 *    `core.stats.heat.grid` 同日取最大的日历网格口径，两件 FQN 隔离、互不引用）；
 * 2. 越界坐标、非有限坐标、负权重、负时间戳一律不进格，进 [CellMap.dropped] 留痕；
 * 3. 非法判定顺序：先非有限 → 再越界 → 再负权重 → 再负时间戳，同一笔只记首条原因，
 *    避免一笔样本在留痕里重复计数；
 * 4. 纯函数：不读系统钟、不持可变状态；同一份输入两次落格逐字段一致。
 */
object CellAccumulator {

    /** 原因码：坐标超出 [0,1] 闭合范围。 */
    const val REASON_OOB: String = "OOB"

    /** 原因码：坐标为 NaN / ±Inf，无法折算下标。 */
    const val REASON_NOT_FINITE: String = "NOT_FINITE"

    /** 原因码：权重为负，污染色阶，不暗中归零。 */
    const val REASON_NEG_WEIGHT: String = "NEG_WEIGHT"

    /** 原因码：时间戳为负，时间口径非法。 */
    const val REASON_NEG_MS: String = "NEG_MS"

    /**
     * 落格入口。
     *
     * 为什么收口在本入口：网格几何与采样列表只由上层注入，本入口不就地改写；落格累加
     * 与丢弃留痕只随本入口推进，同输入重复落格结论一致。
     *
     * @param shape 网格几何
     * @param points 采样列表；重复样本在同格累加
     * @return 落格成品，含累加表与丢弃留痕
     */
    fun accumulate(shape: CellShape, points: List<CellPoint>): CellMap {
        val buckets = LinkedHashMap<Pair<Int, Int>, CellBucket>()
        val dropped = ArrayList<DroppedSample>()

        for (p in points) {
            val reason = rejectReason(shape, p)
            if (reason != null) {
                dropped += DroppedSample(p.x, p.y, p.weight, p.atMs, reason)
                continue
            }
            val (col, row) = shape.cellOf(p.x, p.y)!!
            val key = col to row
            val prev = buckets[key]
            buckets[key] = if (prev == null) {
                CellBucket(col, row, 1, p.weight, p.atMs)
            } else {
                CellBucket(
                    col = col,
                    row = row,
                    count = prev.count + 1,
                    totalWeight = prev.totalWeight + p.weight,
                    lastMs = if (p.atMs > prev.lastMs) p.atMs else prev.lastMs,
                )
            }
        }

        return CellMap(shape.cols, shape.rows, buckets.values.toList(), dropped)
    }

    /** 首条非法原因；合法返回 null。判定顺序见件头第 3 条。 */
    private fun rejectReason(shape: CellShape, p: CellPoint): String? {
        if (!p.x.isFinite() || !p.y.isFinite()) return REASON_NOT_FINITE
        if (!shape.contains(p.x, p.y)) return REASON_OOB
        if (p.weight < 0L) return REASON_NEG_WEIGHT
        if (p.atMs < 0L) return REASON_NEG_MS
        return null
    }
}
