package io.legado.app.core.host.torquewweight

/**
 * 双权重排序宿主：按出力比与绳耗两项指标，依可切换方案计算综合分并输出名次。
 * 分层理由：Model 管方案口径与数据结构，Host 管校验、归一化、加权与名次，Stats 只做聚合。
 * 兜底口径：非法记录保留在清单中并标错误码，不抛异常；归一化遇零量程取中性满分。
 */
class TorquewweightHost {

    /**
     * 校验单条记录：返回错误码，0 表示通过。
     * 顺序理由：非有限值会污染归一化极值，必须最先拦截；再核出力比区间与绳耗非负。
     */
    fun validate(record: WellLiftRecord): Int {
        if (!record.outputRatio.isFinite() || !record.ropeCost.isFinite()) return 4001
        if (record.outputRatio < 0.0 || record.outputRatio > 1.0) return 4002
        if (record.ropeCost < 0.0) return 4003
        return 0
    }

    /**
     * 方案反查：按码取回方案，查不到返回 null，由调用方兜底为均衡方案。
     */
    fun schemeOf(code: String): WeightScheme? {
        return WeightScheme.values().firstOrNull { it.code == code }
    }

    /**
     * 方案码兜底解析：未知码回落均衡方案，保证排序永远有确定权重可用。
     */
    fun resolveScheme(code: String): WeightScheme {
        return schemeOf(code) ?: WeightScheme.BALANCED
    }

    /**
     * 排序主入口：遍历记录，先校验再在有效集合内归一化、加权、排名。
     * 返回清单含全部记录：有效条目带名次，非法条目名次为 -1，供 Stats 分别计数。
     */
    fun rank(records: List<WellLiftRecord>, scheme: WeightScheme, topK: Int): List<RankedItem> {
        val validated = records.map { record ->
            val code = validate(record)
            if (code != 0) {
                fallbackItem(record, scheme, code)
            } else {
                RankedItem(
                    record = record,
                    normOutput = 0.0,
                    ropeScore = 0.0,
                    outputShare = 0.0,
                    ropeShare = 0.0,
                    score = 0.0,
                    schemeCode = scheme.code,
                    rank = -1,
                    errorCode = 0,
                    message = "待归一化"
                )
            }
        }

        val valid = validated.filter { it.isOk }
        // 有效集合为空时直接返回：归一化无极值可取，避免除零
        if (valid.isEmpty()) return validated

        val outputs = valid.map { it.record.outputRatio }
        val ropes = valid.map { it.record.ropeCost }
        val outMin = outputs.minOrNull() ?: 0.0
        val outMax = outputs.maxOrNull() ?: 0.0
        val ropeMin = ropes.minOrNull() ?: 0.0
        val ropeMax = ropes.maxOrNull() ?: 0.0

        val scored = valid.map { item ->
            // 出力归一化：min-max 映射到 0 到 1；量程为零说明全员持平，取中性满分 1.0
            val normOutput = normalize(item.record.outputRatio, outMin, outMax)
            // 绳耗归一化：绳耗越小越好，故取反向后映射；量程为零同样取中性满分 1.0
            val ropeScore = if (ropeMax > ropeMin) {
                1.0 - normalize(item.record.ropeCost, ropeMin, ropeMax)
            } else {
                1.0
            }
            val score = scheme.outputWeight * normOutput + scheme.ropeWeight * ropeScore
            // 两段贡献占比：各段加权分除以综合分；综合分为零时两段各半，避免除零
            val outputShare = if (score > 0.0) scheme.outputWeight * normOutput / score else 0.5
            val ropeShare = if (score > 0.0) scheme.ropeWeight * ropeScore / score else 0.5
            item.copy(
                normOutput = normOutput,
                ropeScore = ropeScore,
                outputShare = outputShare,
                ropeShare = ropeShare,
                score = score,
                message = "综合分 %.3f".format(score)
            )
        }

        // 名次排序：综合分高者在前；并列时出力分高者在前，再并列绳耗低者在前，最后按标识排稳
        val ordered = scored.sortedWith(
            compareByDescending<RankedItem> { it.score }
                .thenByDescending { it.normOutput }
                .thenBy { it.record.ropeCost }
                .thenBy { it.record.id }
        )
        val ranked = ordered.mapIndexed { index, item -> item.copy(rank = index + 1) }

        // 合并：非法条目保持兜底形态，有效条目按名次回填
        val rankedById = ranked.associateBy { it.record.id }
        return validated.map { rankedById[it.record.id] ?: it }
    }

    /**
     * TopK 截取：按名次取前 k 条；k 非正时返回空清单，k 超过有效条数时返回全部有效条目。
     */
    fun topK(records: List<WellLiftRecord>, scheme: WeightScheme, k: Int): List<RankedItem> {
        if (k <= 0) return emptyList()
        val ranked = rank(records, scheme, k).filter { it.isOk }
        return ranked.sortedBy { it.rank }.take(k)
    }

    /**
     * 归一化私有工具：min-max 映射；量程为零返回 1.0，防止零量程除零。
     */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max - min <= 0.0) return 1.0
        return (value - min) / (max - min)
    }

    /**
     * 非法条目兜底：两段归一化与综合分取 0.0，名次 -1，错误码与说明带回。
     */
    private fun fallbackItem(record: WellLiftRecord, scheme: WeightScheme, code: Int): RankedItem {
        val reason = when (code) {
            4001 -> "指标含 NaN 或无穷，无法排序"
            4002 -> "出力比超出 0 到 1 区间"
            4003 -> "绳耗为负，按残误兜底"
            else -> "井次指标不可用"
        }
        return RankedItem(
            record = record,
            normOutput = 0.0,
            ropeScore = 0.0,
            outputShare = 0.0,
            ropeShare = 0.0,
            score = 0.0,
            schemeCode = scheme.code,
            rank = -1,
            errorCode = code,
            message = reason
        )
    }

    /**
     * 记录是否可参与排序：校验通过才算有效，供表单前置拦截。
     */
    fun isValid(record: WellLiftRecord): Boolean {
        return validate(record) == 0
    }

    /**
     * 贡献分解人读写法：拼出两段占比与综合分，非法条目注明问题类别。
     */
    fun decompositionText(item: RankedItem): String {
        if (!item.isOk) return "分解未通过：${item.message}"
        return "出力段 %.0f%%，绳耗段 %.0f%%，综合分 %.3f".format(
            item.outputShare * 100.0,
            item.ropeShare * 100.0,
            item.score
        )
    }

    /**
     * 方案权重对照：返回两套方案的出力、绳耗权重写法，供注记页说明口径差异。
     */
    fun schemeText(scheme: WeightScheme): String {
        return "${scheme.label}：出力权重 %.1f，绳耗权重 %.1f".format(
            scheme.outputWeight,
            scheme.ropeWeight
        )
    }

    /**
     * 两套方案名次是否一致：逐条比对有效条目名次，全部一致返回真。
     * 适用条件：用于注记页判断换方案是否改变井次先后；空清单视为一致。
     */
    fun ranksStableAcrossSchemes(records: List<WellLiftRecord>): Boolean {
        val balanced = rank(records, WeightScheme.BALANCED, Int.MAX_VALUE).filter { it.isOk }
        val saving = rank(records, WeightScheme.LABOR_SAVING, Int.MAX_VALUE).filter { it.isOk }
        if (balanced.size != saving.size) return false
        val left = balanced.sortedBy { it.record.id }.map { it.rank }
        val right = saving.sortedBy { it.record.id }.map { it.rank }
        return left == right
    }

    /**
     * 单条记录在给定方案下的综合分：无其他对照时按全员持平的中性口径估算。
     * 适用条件：注记页只落一条记录时给示意分；正式排名仍走 rank 入口。
     */
    fun standaloneScore(record: WellLiftRecord, scheme: WeightScheme): Double {
        if (!isValid(record)) return 0.0
        return scheme.outputWeight * record.outputRatio + scheme.ropeWeight * (1.0 - record.ropeCost)
    }
}
