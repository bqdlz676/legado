package io.legado.app.core.host.patinaweight

import kotlin.math.isNaN

/**
 * 镜样排序 Host。
 * 职责：按反射率与年代双权重打分，输出 TopK 与贡献分解；两套权重方案可切换。
 * 设计原则：非法样给零分排在合法样之后，不抛异常；同分时按 id 升序兜底，保证名次稳定可复现。
 */
class SampleWeightHost {

    /**
     * 排序入口。
     * topK 先钳到 [0, 样例数]：传负数或超大数都回落到确定区间，不抛越界。
     */
    fun rank(inputs: List<SampleWeightInput>, scheme: WeightScheme, topK: Int): List<SampleWeightModel> {
        if (inputs.isEmpty()) return emptyList()

        // 先逐件校验，合法样才进入年代归一化的最小/最大统计。
        val validated = inputs.map { it to validate(it) }
        val validInputs = validated.filter { it.second == WeightCode.OK }.map { it.first }
        val ageMin = validInputs.minOfOrNull { it.ageYears } ?: WeightBounds.MIN_AGE_YEARS
        val ageMax = validInputs.maxOfOrNull { it.ageYears } ?: WeightBounds.MIN_AGE_YEARS

        val models = validated.map { (input, code) ->
            if (code == WeightCode.OK) buildValid(input, scheme, ageMin, ageMax)
            else SampleWeightFactory.invalid(input, scheme, code)
        }

        // 排序键：合法样在前，分数降序，并列按 id 升序；非法样整体垫底且内部同样按 id 稳定。
        val sorted = models.sortedWith(
            compareByDescending<SampleWeightModel> { it.isValid }
                .thenByDescending { it.totalScore }
                .thenBy { it.id }
        )
        val ranked = sorted.mapIndexed { index, model -> model.copy(rank = index + 1) }
        val k = topK.coerceIn(0, ranked.size)
        return ranked.take(k)
    }

    /** 单样校验：按反射率、年代顺序分流，任一非法即挂对应错误码。 */
    private fun validate(input: SampleWeightInput): WeightCode {
        if (input.reflectance.isNaN()) return WeightCode.NAN_REFLECTANCE
        if (input.reflectance < WeightBounds.MIN_REFLECTANCE || input.reflectance > WeightBounds.MAX_REFLECTANCE) {
            return WeightCode.REFLECTANCE_OUT_OF_RANGE
        }
        if (input.ageYears.isNaN()) return WeightCode.NAN_AGE
        if (input.ageYears < WeightBounds.MIN_AGE_YEARS) return WeightCode.NEGATIVE_AGE
        return WeightCode.OK
    }

    /**
     * 合法样打分：反射率本身已归一化；年代按批次极差归一化，越老得分越高。
     * 批次年代同值时给中性分 0.5，避免无差异年代被强行拉到 0。
     */
    private fun buildValid(
        input: SampleWeightInput,
        scheme: WeightScheme,
        ageMin: Double,
        ageMax: Double
    ): SampleWeightModel {
        val normReflectance = input.reflectance
        val ageRange = ageMax - ageMin
        val normAge = if (ageRange > 0.0) {
            (input.ageYears - ageMin) / ageRange
        } else {
            WeightBounds.NEUTRAL_AGE_SCORE
        }
        // 反射贡献与年代贡献分别用对应权重乘归一化分，便于上层拆解排名依据。
        val refContrib = scheme.refWeight * normReflectance
        val eraContrib = scheme.eraWeight * normAge
        val total = refContrib + eraContrib
        // 贡献占比：总分近 0 时两份额记 0，避免除零；份额描述排名主要靠哪一维。
        val refShare = if (total > 0.0) refContrib / total else 0.0
        val eraShare = if (total > 0.0) eraContrib / total else 0.0
        val band = ScoreBand.of(total).label
        return SampleWeightModel(
            id = input.id,
            reflectance = input.reflectance,
            ageYears = input.ageYears,
            schemeName = scheme.schemeName,
            refWeight = scheme.refWeight,
            eraWeight = scheme.eraWeight,
            normReflectance = normReflectance,
            normAge = normAge,
            refContrib = refContrib,
            eraContrib = eraContrib,
            refShare = refShare,
            eraShare = eraShare,
            totalScore = total,
            band = band,
            rank = 0,
            code = WeightCode.OK
        )
    }

    /** 方案权重回查：供统计层展示当前排序口径。 */
    fun schemeOf(name: String): WeightScheme {
        return WeightScheme.values().firstOrNull { it.schemeName == name } ?: WeightScheme.PRESERVE_FIRST
    }

    /** 档位分布：按高/中/低聚合合法样计数，缺档记 0 而不是缺键。 */
    fun bandDistribution(models: List<SampleWeightModel>): Map<String, Int> {
        val base = ScoreBand.values().associate { it.label to 0 }
        val counted = models.filter { it.isValid }.groupBy { it.band }.mapValues { it.value.size }
        return base + counted
    }

    /** TopK 标识列表：取名次最前的 K 个 id，供上层直接展示榜单。 */
    fun topIds(models: List<SampleWeightModel>, k: Int): List<String> {
        val limit = k.coerceIn(0, models.size)
        return models.sortedBy { it.rank }.take(limit).map { it.id }
    }

    /** 批次内最高分：合法样中总分最大者，空批次记 0。 */
    fun topScore(models: List<SampleWeightModel>): Double {
        val valid = models.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.maxOf { it.totalScore }
    }

    /** 合法样计数：供上层快速判断榜单是否有可展示内容。 */
    fun validCount(models: List<SampleWeightModel>): Int = models.count { it.isValid }

    /** 非法样计数：与合法计数互补，定位入参瑕疵占比。 */
    fun invalidCount(models: List<SampleWeightModel>): Int = models.count { !it.isValid }

    /** 中档以上样例数：高档加中档，代表可进入推荐池的规模。 */
    fun recommendableCount(models: List<SampleWeightModel>): Int {
        return models.count { it.isValid && it.band != ScoreBand.LOW.label }
    }
}
