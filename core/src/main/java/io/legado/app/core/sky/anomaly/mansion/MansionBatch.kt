package io.legado.app.core.sky.anomaly.mansion

/**
 * 二十八宿批量定位与分组归约（批号 W617 · 纯 JVM 纯函数）。
 *
 * 本件只做逐条转发与聚合计数，不新增定位口径；定位规则一律收口在 [MansionLocator]。
 */
object MansionBatch {

    /**
     * 批量定位：逐条转发 [MansionLocator.locate]，顺序与入参一一对应；纯函数确定性。
     *
     * @param longitudes 黄经列表（度；允许越界与非法值，非法值落对应回执分支）。
     * @param table 宿表；默认 [MansionCatalog.TABLE]。
     */
    fun locateBatch(
        longitudes: List<Double>,
        table: List<AnomalyMansion> = MansionCatalog.TABLE,
    ): List<MansionOutcome> =
        longitudes.map { MansionLocator.locate(it, table) }

    /**
     * 分组归约：解得结果按四方分组名计数；非法 / 空表回执计入「未归属」键。
     *
     * @param outcomes [locateBatch] 产出的回执列表。
     * @return 分组名 → 命中条数；键序固定为四方位 + 未归属，便于单测逐例核对。
     */
    fun groupRollup(outcomes: List<MansionOutcome>): Map<String, Long> {
        val buckets = LinkedHashMap<String, Long>()
        MansionQuadrant.entries.forEach { buckets[it.label] = 0L }
        buckets["未归属"] = 0L
        outcomes.forEach { outcome ->
            when (outcome) {
                is MansionOutcome.Resolved -> {
                    buckets[outcome.quadrantLabel] = buckets.getValue(outcome.quadrantLabel) + 1L
                }
                is MansionOutcome.InvalidInput, is MansionOutcome.EmptyTable -> {
                    buckets["未归属"] = buckets.getValue("未归属") + 1L
                }
            }
        }
        return buckets
    }

    /**
     * 取某一方组下全部宿名（按宿表稳定序）；表外分组返回空表，不抛异常。
     */
    fun namesOf(quadrant: MansionQuadrant, table: List<AnomalyMansion> = MansionCatalog.TABLE): List<String> =
        table.filter { it.quadrant == quadrant }.map { it.name }
}
