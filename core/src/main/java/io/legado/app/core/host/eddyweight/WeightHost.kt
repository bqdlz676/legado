package io.legado.app.core.host.eddyweight


/**
 * 河段重要度双权重排序 Host。
 *
 * 计算口径：
 * 1. 流量、面积分别按本组最大值归一到 [0,1]；最大值为 0 时归一结果记 0，
 *    避免除零。
 * 2. 总分 = 流量权重 × 归一流量 + 面积权重 × 归一面积，权重随方案切换。
 * 3. 排序按总分降序；总分相同时先比流量，再比面积，最后按 id 字典序，
 *    保证相同入参的排序结果确定可复现。
 * 4. TopK 的 K 先夹到 [0, 有效条数]；K=0 返回空 TopK，全量排序仍保留。
 */
object WeightHost {

    /** 校验单条河段，返回首个命中的非法原因；合法时返回 null */
    private fun validate(reach: Reach): InvalidReason? {
        if (reach.id.isBlank()) {
            return InvalidReason.BLANK_ID
        }
        if (!reach.flow.isFinite()) {
            return InvalidReason.NON_FINITE_FLOW
        }
        if (reach.flow < 0.0) {
            return InvalidReason.NEGATIVE_FLOW
        }
        if (!reach.basinArea.isFinite()) {
            return InvalidReason.NON_FINITE_AREA
        }
        if (reach.basinArea < 0.0) {
            return InvalidReason.NEGATIVE_AREA
        }
        return null
    }

    /**
     * 主入口：先逐条校验剔除非法河段，再按方案归一、加权、降序排序并截取 TopK；
     * 非法河段只进无效清单不参与排序，全量为空或全非法都返回确定报告而非抛异常。
     *
     * @param reaches 参评河段
     * @param scheme 权重方案
     * @param topK 需要截取的前 K 名；越界自动夹取
     */
    fun rank(
        reaches: List<Reach>,
        scheme: WeightScheme = WeightScheme.BLEND,
        topK: Int = 0
    ): WeightReport {
        val valid = ArrayList<Reach>()
        val invalidReaches = ArrayList<InvalidReach>()

        reaches.forEach { reach ->
            val reason = validate(reach)
            if (reason == null) {
                valid.add(reach)
            } else {
                invalidReaches.add(InvalidReach(reach.id, reason))
            }
        }

        if (reaches.isNotEmpty() && valid.isEmpty()) {
            return WeightReport(
                errorCode = WeightReport.ERR_ALL_INVALID,
                errorMessage = "全部河段入参非法，无有效排序对象",
                scheme = scheme,
                validCount = 0,
                invalidCount = invalidReaches.size,
                ranked = emptyList(),
                topK = emptyList(),
                maxFlow = 0.0,
                maxArea = 0.0,
                invalidIds = invalidReaches.map { it.id },
                invalidReaches = invalidReaches
            )
        }

        val maxFlow = valid.maxOfOrNull { it.flow } ?: 0.0
        val maxArea = valid.maxOfOrNull { it.basinArea } ?: 0.0

        val scored = valid.map { reach ->
            val normFlow = if (maxFlow > 0.0) reach.flow / maxFlow else 0.0
            val normArea = if (maxArea > 0.0) reach.basinArea / maxArea else 0.0
            val flowContrib = scheme.flowWeight * normFlow
            val areaContrib = scheme.areaWeight * normArea
            val score = flowContrib + areaContrib
            Scored(reach, normFlow, normArea, flowContrib, areaContrib, score)
        }

        val sorted = scored.sortedWith(
            compareByDescending<Scored> { it.score }
                .thenByDescending { it.reach.flow }
                .thenByDescending { it.reach.basinArea }
                .thenBy { it.reach.id }
        )

        val ranked = sorted.mapIndexed { index, item ->
            val flowShare = if (item.score > 0.0) item.flowContrib / item.score else 0.0
            val areaShare = if (item.score > 0.0) item.areaContrib / item.score else 0.0
            WeightedReach(
                id = item.reach.id,
                rank = index + 1,
                score = item.score,
                normFlow = item.normFlow,
                normArea = item.normArea,
                flowContrib = item.flowContrib,
                areaContrib = item.areaContrib,
                flowShare = flowShare,
                areaShare = areaShare
            )
        }

        val clampedK = topK.coerceIn(0, ranked.size)
        val topList = if (clampedK == 0) emptyList() else ranked.take(clampedK)

        return WeightReport(
            errorCode = WeightReport.OK,
            errorMessage = "排序完成",
            scheme = scheme,
            validCount = ranked.size,
            invalidCount = invalidReaches.size,
            ranked = ranked,
            topK = topList,
            maxFlow = maxFlow,
            maxArea = maxArea,
            invalidIds = invalidReaches.map { it.id },
            invalidReaches = invalidReaches
        )
    }

    /** 排序过程中的内部携带量：原始河段、归一量、分量与总分 */
    private data class Scored(
        val reach: Reach,
        val normFlow: Double,
        val normArea: Double,
        val flowContrib: Double,
        val areaContrib: Double,
        val score: Double
    )
}
