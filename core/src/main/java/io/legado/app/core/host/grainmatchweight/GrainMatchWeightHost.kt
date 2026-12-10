package io.legado.app.core.host.grainmatchweight

/**
 * 双权重排序入口（Host 层）。
 *
 * 职责：评分、排序、截断 TopK、回填名次；并提供两方案对比清单。
 * 二阶影响：上层榜单只消费本层返回的有序列表；
 * 空入参、K 非法都必须落成空列表或全量列表，不抛异常、不返 null。
 */
object GrainMatchWeightHost {

    /**
     * 按指定方案排序并取前 topK。
     *
     * 流程：逐件评分 → 比较器排序 → 截断 → 回填名次。
     * 幂等：纯函数，同一入参多次调用榜单一致。
     *
     * @param topK 取前几件；≤0 返回空列表；大于件数则返回全量。
     */
    fun rank(
        items: List<GrainMatchItem>,
        scheme: GrainMatchScheme,
        topK: Int
    ): List<GrainMatchScore> {
        if (items.isEmpty() || topK <= 0) {
            return emptyList()
        }

        val scored = items.map { GrainMatchWeightModel.score(it, scheme) }
            .sortedWith(GrainMatchWeightModel::compare)

        val limit = if (topK > scored.size) scored.size else topK
        return scored.take(limit).mapIndexed { index, s ->
            s.copy(rank = index + 1)
        }
    }

    /** 方案默认取均衡；便捷重载供只关心榜单的调用方使用。 */
    fun rank(items: List<GrainMatchItem>, topK: Int): List<GrainMatchScore> {
        return rank(items, GrainMatchScheme.BALANCED, topK)
    }

    /**
     * 逐件输出两套方案对比。
     * 适用条件：调权重前先看哪些件对方案敏感；空入参返回空列表。
     * 幂等：纯函数，不读写可变状态。
     */
    fun contrast(items: List<GrainMatchItem>): List<GrainMatchContrast> {
        if (items.isEmpty()) {
            return emptyList()
        }
        return items.map { GrainMatchWeightModel.contrast(it) }
    }
}
