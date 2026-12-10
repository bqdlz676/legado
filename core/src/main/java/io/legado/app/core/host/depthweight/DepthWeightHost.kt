package io.legado.app.core.host.depthweight


/**
 * 印色量双权重排序注记——计算层。
 * 职责：按饱和度与耗硃双权重给一批盒次打分排序，输出 TopK 与逐条贡献分解。
 * 边界纪律：空批、非法样、K 越界都返回确定结果；分母非正才运算，杜绝除零。
 */
class DepthWeightHost {

    /**
     * 对一批盒次排序。
     *
     * 打分口径（为什么这样归一）：饱和度本身已在 [0,1]，直接取用；耗硃是越小越好，
     * 先除以本批最大耗硃量得到 0–1 的相对用量，再用 1 减它换成"省硃得分"，
     * 这样两段方向一致，加权后才可比。最大耗硃量非正时省硃得分记 0，不做除零。
     *
     * @param items 待排序盒次，可为空表
     * @param scheme 方案代号，见 [SCHEME_BALANCED] / [SCHEME_SAVING]；未知代号回退均衡
     * @param topK 取前 K 条；K 小于 0 记 0，大于条数按全量截
     * @return 排序结果，entries 全量、topK 为截断后的编号序列
     */
    fun rank(
        items: List<DepthWeightItem>,
        scheme: String,
        topK: Int,
    ): DepthWeightRankResult {
        // 方案解析：未知代号不报错，回退均衡，保证排序永远有确定权重可算。
        val (wSat, wCost) = when (scheme) {
            SCHEME_SAVING -> SAVING_W_SAT to SAVING_W_COST
            else -> BALANCED_W_SAT to BALANCED_W_COST
        }
        val effectiveScheme = if (scheme == SCHEME_SAVING) SCHEME_SAVING else SCHEME_BALANCED

        // 本批最大耗硃量：只在合法样里取，非法样不参与归一，避免极值带偏全批。
        var maxConsumption = 0.0
        for (item in items) {
            if (isValid(item) && item.consumption > maxConsumption) {
                maxConsumption = item.consumption
            }
        }

        val entries = items.map { item -> scoreOne(item, wSat, wCost, maxConsumption) }

        // 排序：合法样按得分降序，非法样一律垫底；同分按编号升序，保证同批重跑顺序稳定。
        val sorted = entries.sortedWith(
            compareByDescending<DepthWeightEntry> { it.valid }
                .thenByDescending { it.score }
                .thenBy { it.id },
        )

        // K 截断：先夹到 [0, 条数]，再取前 K；空批自然得空序列。
        val k = when {
            topK < 0 -> 0
            topK > sorted.size -> sorted.size
            else -> topK
        }
        val topIds = sorted.take(k).map { it.id }

        return DepthWeightRankResult(
            scheme = effectiveScheme,
            wSat = wSat,
            wCost = wCost,
            entries = sorted,
            topK = topIds,
            totalItems = items.size,
        )
    }

    /** 单条打分：非法样直接给零分占位，不抛异常。 */
    private fun scoreOne(
        item: DepthWeightItem,
        wSat: Double,
        wCost: Double,
        maxConsumption: Double,
    ): DepthWeightEntry {
        if (!isValid(item)) {
            return DepthWeightEntry(
                id = item.id,
                score = 0.0,
                satSegment = 0.0,
                costSegment = 0.0,
                satShare = 0.0,
                costShare = 0.0,
                valid = false,
            )
        }

        // 饱和度归一：输入已在 [0,1]，这里再夹一次，防御越界值污染加权。
        val satNorm = item.saturation.coerceIn(0.0, 1.0)
        // 耗硃归一：分母为最大耗硃量；分母非正时用量记 0，省硃得分记满分之外的安全值 0。
        val costNorm = if (maxConsumption > 0.0) item.consumption / maxConsumption else 0.0
        val costScore = 1.0 - costNorm.coerceIn(0.0, 1.0)

        val satSegment = wSat * satNorm
        val costSegment = wCost * costScore
        val score = satSegment + costSegment

        // 占比分解：总分非正（两段都没得分）时占比记 0，避免 0/0。
        val satShare = if (score > 0.0) satSegment / score else 0.0
        val costShare = if (score > 0.0) costSegment / score else 0.0

        return DepthWeightEntry(
            id = item.id,
            score = score,
            satSegment = satSegment,
            costSegment = costSegment,
            satShare = satShare,
            costShare = costShare,
            valid = true,
        )
    }

    /** 取方案说明；未知代号回退均衡，与排序口径保持一致。 */
    fun schemeInfo(scheme: String): SchemeInfo {
        return SCHEME_INFOS[scheme] ?: SCHEME_INFOS.getValue(SCHEME_BALANCED)
    }

    /**
     * 生成单条得分的人话分解。
     * 口径：先报综合分，再拆印色段与耗硃段占比；非法样直接给占位说明，不拼除法。
     * 为什么直读已算条目：占比取自打分阶段算好的两段，展示层不再重算除法，避免两处口径漂移。
     */
    fun explain(entry: DepthWeightEntry): String {
        if (!entry.valid) {
            return "${entry.id}：入参非法，得分占位零分"
        }
        return "${entry.id}：得分 ${"%.2f".format(entry.score)}，" +
            "印色占比 ${"%.2f".format(entry.satShare)}，耗硃占比 ${"%.2f".format(entry.costShare)}"
    }

    /**
     * 算一批合法样的均分。
     * 为什么单独出方法：台账既要排序结果，也要批次均分做趋势；复用同一套归一与打分，
     * 避免两套算法口径漂移。空批记 0，不做除零。
     */
    fun batchAverage(items: List<DepthWeightItem>, scheme: String): Double {
        val result = rank(items, scheme, items.size)
        val valid = result.entries.filter { it.valid }
        return if (valid.isEmpty()) 0.0 else valid.map { it.score }.average()
    }

    /**
     * 取本批最优盒次。
     * 口径：复用排序结果首条；全批非法或空批时返回占位条目，不抛异常、不给 null。
     */
    fun topOne(items: List<DepthWeightItem>, scheme: String): DepthWeightEntry {
        val result = rank(items, scheme, 1)
        return result.entries.firstOrNull()
            ?: DepthWeightEntry("-", 0.0, 0.0, 0.0, 0.0, 0.0, valid = false)
    }

    /**
     * 取合法样得分区间（最低分，最高分）。
     * 空批或全非法时返回 (0, 0) 哨兵；区间供台账判断本批成色离散程度。
     */
    fun scoreSpan(items: List<DepthWeightItem>, scheme: String): Pair<Double, Double> {
        val valid = rank(items, scheme, items.size).entries.filter { it.valid }
        if (valid.isEmpty()) return 0.0 to 0.0
        val scores = valid.map { it.score }
        val minScore = scores.minOrNull() ?: return 0.0 to 0.0
        val maxScore = scores.maxOrNull() ?: return 0.0 to 0.0
        return minScore to maxScore
    }

    /** 本批是否存在合法样；全非法或空批返回 false，供上游决定是否出 TopK 卡片。 */
    fun hasValidItem(items: List<DepthWeightItem>, scheme: String): Boolean {
        return rank(items, scheme, items.size).entries.any { it.valid }
    }

    /** 合法性：饱和度与耗硃都须有限，饱和度在 [0,1]，耗硃非负。 */
    private fun isValid(item: DepthWeightItem): Boolean {
        if (!item.saturation.isFinite() || !item.consumption.isFinite()) return false
        if (item.saturation < 0.0 || item.saturation > 1.0) return false
        if (item.consumption < 0.0) return false
        return true
    }
}
