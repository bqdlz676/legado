package io.legado.app.core.host.shopfrontstep

/**
 * 市集五阶判定 Host：按摊档数与日均客流两套指标对照阶边界，
 * 最终取两指标中较高阶归属；旧称别名按写死对照表归入对应层级。
 *
 * 口径边界：阶边界是城市生活注记的经验分档，不等同于现代行政区划等级；
 * 输入越界一律返回 [StepOutcome.Fail]，不抛异常、不返回 null。
 */
object ShopfrontstepHost {

    /** 摊档指标阶边界（含下界），与 [MarketTier] 顺序一一对应，取自枚举下界。 */
    private val stallBounds = MarketTier.entries.map { it.minStalls }

    /** 客流指标阶边界（含下界，人次/日），与阶序一一对应，取自枚举下界。 */
    private val visitorBounds = MarketTier.entries.map { it.minVisitors }

    /**
     * 旧称/俗名归属表（写死，不接外部词库）。
     * 为什么写死：本模块只做城市生活注记的层级消歧，别名表稳定且可逐条回源；
     * 收录新词应改表并补测试，不在运行时做模糊匹配。
     * 归属理由随条目注释：通名所指的聚落规模决定落阶。
     */
    private val aliasTable: Map<String, MarketTier> = mapOf(
        // 村集：南方乡间定期集散的小市，“墟/圩”指隔日成集的野市，规模最低。
        "墟" to MarketTier.VILLAGE,
        "圩" to MarketTier.VILLAGE,
        "圩场" to MarketTier.VILLAGE,
        "场" to MarketTier.VILLAGE,
        "草市" to MarketTier.VILLAGE,
        // 镇市：港口或要道上停泊成街的商埠，常驻铺户多于村集。
        "镇街" to MarketTier.TOWN,
        "集镇" to MarketTier.TOWN,
        "埠" to MarketTier.TOWN,
        // 县市：县城关厢所在，“邑”即县城一级聚落。
        "城关" to MarketTier.COUNTY,
        "县城" to MarketTier.COUNTY,
        "邑" to MarketTier.COUNTY,
        // 州市：府州一级城厢，“府城/州城”为二级政区驻地大市。
        "府城" to MarketTier.PREFECTURE,
        "州城" to MarketTier.PREFECTURE,
        "府市" to MarketTier.PREFECTURE,
        // 都会市：都城/首府级大市，“帝都/皇城”指京师一级。
        "京城" to MarketTier.METROPOLIS,
        "皇城" to MarketTier.METROPOLIS,
        "都会" to MarketTier.METROPOLIS,
        "帝都" to MarketTier.METROPOLIS
    )

    /**
     * 指标落阶主入口。
     *
     * 校验顺序：先挡 NaN/无穷，再挡负值与空集；边界对照取较高阶。
     * 就高定级的理由：客流或摊档任一指标达到高阶，说明市集辐射力已到该档，
     * 取低阶会低估其城市生活规模。
     */
    fun classify(stalls: Double, visitors: Double): StepOutcome {
        if (!stalls.isFinite() || !visitors.isFinite()) {
            return StepErrorCode.NOT_A_FINITE_NUMBER.fail("摊档=$stalls，客流=$visitors，均须为有限数值")
        }
        if (stalls < 0.0 || visitors < 0.0) {
            return StepErrorCode.NEGATIVE_METRIC.fail("摊档=$stalls，客流=$visitors，均不得为负")
        }
        val stallRank = rankOf(stalls, stallBounds)
        val visitorRank = rankOf(visitors, visitorBounds)
        val topRank = maxOf(stallRank, visitorRank)
        if (topRank == 0) {
            return StepErrorCode.NEGATIVE_METRIC.fail("摊档=$stalls，客流=$visitors，空集不入阶")
        }
        val tier = MarketTier.ofRank(topRank)
            ?: return StepErrorCode.NOT_A_FINITE_NUMBER.fail("阶序 $topRank 无对应层级")
        return StepOutcome.Ok(StepResult(tier, stallRank, visitorRank))
    }

    /**
     * 别名归属入口：去除首尾空白后精确查表。
     * 别名只定层级，不反推摊档/客流指标，因此结果中两项阶序记 0。
     */
    fun resolveAlias(raw: String): StepOutcome {
        val key = raw.trim()
        if (key.isEmpty()) {
            return StepErrorCode.UNKNOWN_ALIAS.fail("层级名称为空")
        }
        val tier = aliasTable[key]
            ?: return StepErrorCode.UNKNOWN_ALIAS.fail("“$key”未收录于层级归属表")
        return StepOutcome.Ok(StepResult(tier, 0, 0))
    }

    /**
     * 单指标对照阶边界：从高阶向低阶逐条比，命中第一条“指标 ≥ 下界”的阶。
     * 返回 0 表示低于村集下界，不构成市集。
     */
    private fun rankOf(value: Double, bounds: List<Int>): Int {
        if (value < bounds.first()) {
            return 0
        }
        var rank = 1
        for (index in bounds.indices) {
            if (value >= bounds[index]) {
                rank = index + 1
            }
        }
        return rank
    }

    /** 边界对照辅助：供测试直接核对某指标落在第几阶。 */
    fun stallRankOf(stalls: Double): Int =
        if (stalls.isFinite()) rankOf(stalls, stallBounds) else 0

    /** 边界对照辅助：供测试直接核对客流指标落在第几阶。 */
    fun visitorRankOf(visitors: Double): Int =
        if (visitors.isFinite()) rankOf(visitors, visitorBounds) else 0

    /** 已收录别名清单：供展示与测试对照，不做模糊匹配。 */
    fun knownAliases(): Set<String> =
        aliasTable.keys

    /**
     * 导出五阶边界表：上一阶下界减一为本阶上界，都会市无上界记 null。
     * 边界表与 [stallBounds]、[visitorBounds] 同源，均取自 [MarketTier] 枚举下界，改口径只需改枚举一处。
     */
    fun boundaries(): List<TierBoundary> {
        val list = ArrayList<TierBoundary>()
        for (index in MarketTier.entries.indices) {
            val tier = MarketTier.entries[index]
            val stallTo = if (index + 1 < stallBounds.size) stallBounds[index + 1] - 1 else null
            val visitorTo = if (index + 1 < visitorBounds.size) visitorBounds[index + 1] - 1 else null
            list.add(
                TierBoundary(
                    tier = tier,
                    stallsFrom = stallBounds[index],
                    stallsTo = stallTo,
                    visitorsFrom = visitorBounds[index],
                    visitorsTo = visitorTo
                )
            )
        }
        return list
    }

    /** 阶序正序列表：供汇总与展示按低阶到高阶遍历。 */
    fun orderedTiers(): List<MarketTier> =
        MarketTier.entries.toList()

    /**
     * 别名归一：去首尾空白、折叠内部多余空白。
     * 为什么只做归一不做繁简/近形转换：归属表写死精确匹配，
     * 宽松匹配会把未收录俗名误归到错误层级。
     */
    fun normalizeAlias(raw: String): String =
        raw.trim().replace(Regex("\\s+"), "")

    /**
     * 距下一阶的差距：返回摊档与客流各自还差多少到下一档下界；
     * 已在最高阶返回两项缺口为 0。缺口为负说明指标已超过当前阶下界，不另计。
     */
    fun gapToNext(tier: MarketTier, stalls: Double, visitors: Double): Pair<Double, Double> {
        val nextRank = tier.rank + 1
        val next = MarketTier.ofRank(nextRank) ?: return Pair(0.0, 0.0)
        val stallGap = (next.minStalls - stalls).coerceAtLeast(0.0)
        val visitorGap = (next.minVisitors - visitors).coerceAtLeast(0.0)
        return Pair(stallGap, visitorGap)
    }

    /** 指标是否落在某阶区间内：边界表口径的直接核对方法。 */
    fun withinBoundary(tier: MarketTier, stalls: Double, visitors: Double): Boolean {
        val stallOk = stalls >= tier.minStalls
        val visitorOk = visitors >= tier.minVisitors
        return stallOk && visitorOk
    }
}
