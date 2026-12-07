package io.legado.app.core.host.corridorweight

import kotlin.math.isFinite

/**
 * 游线权重排序门面。
 * 设计取向：方案先归一化，景点先筛非法，再算分、排序、截 TopK；
 * 并列时按 id 升序兜底，保证同一份输入名次确定，幂等可测。
 */
class WeightHost {

    /** 校验方案：两项权重都须为非负有限值，且之和大于 0，否则无法归一。 */
    fun validateScheme(scheme: WeightScheme): Int {
        if (!scheme.depthRatio.isFinite() || !scheme.timeRatio.isFinite()) {
            return WeightCode.BAD_SCHEME
        }
        if (scheme.depthRatio < 0.0 || scheme.timeRatio < 0.0) {
            return WeightCode.BAD_SCHEME
        }
        if (scheme.depthRatio + scheme.timeRatio <= 0.0) {
            return WeightCode.BAD_SCHEME
        }
        return WeightCode.OK
    }

    /** 校验单个景点：景深与游时都须为非负有限值。 */
    internal fun spotValid(spot: Spot): Boolean {
        return spot.depth.isFinite() && spot.stayMinutes.isFinite() &&
            spot.depth >= 0.0 && spot.stayMinutes >= 0.0
    }

    /**
     * 主入口：给景点列表、权重方案与 K，返回 TopK 与贡献分解。
     * 适用条件：列表可为空；非法景点被剔除，不参与排序；K 大于有效景点数时返回全部有效景点。
     */
    fun rank(spots: List<Spot>, scheme: WeightScheme, k: Int): WeightResult {
        if (k < WeightConstants.MIN_K) {
            return WeightResult(emptyList(), scheme.name, 0, WeightCode.BAD_K, "TopK 数量必须大于等于 1")
        }
        val schemeCode = validateScheme(scheme)
        if (schemeCode != WeightCode.OK) {
            return WeightResult(emptyList(), scheme.name, 0, schemeCode, "权重方案非法")
        }
        val valid = spots.filter { spotValid(it) }
        if (valid.isEmpty()) {
            val code = if (spots.isEmpty()) WeightCode.EMPTY else WeightCode.SPOT_NON_FINITE
            return WeightResult(emptyList(), scheme.name, 0, code, "没有可排序的有效景点")
        }
        val normalized = normalize(scheme)
        val scored = valid.map { score(it, normalized) }
            .sortedWith(compareByDescending<WeightedSpot> { it.totalScore }.thenBy { it.id })
        val limited = scored.take(k)
        val ranked = limited.mapIndexed { index, spot -> spot.copy(rank = WeightConstants.RANK_START + index) }
        return WeightResult(ranked, scheme.name, valid.size, WeightCode.OK, "ok")
    }

    /** 重载：用预置方案排序，省去调用方持有方案对象；空列表给最小 K，避免误判成 K 非法。 */
    fun rank(spots: List<Spot>, scheme: WeightScheme): WeightResult {
        val k = if (spots.isEmpty()) WeightConstants.MIN_K else spots.size
        return rank(spots, scheme, k)
    }

    /** 预置方案清单：切换方案时从这里取，口径与模型层一致。 */
    fun presets(): List<WeightScheme> = WeightScheme.PRESETS

    /** 按方案名查预置方案；未命中返回 null，调用方回落默认方案。 */
    fun schemeByName(name: String): WeightScheme? {
        return WeightScheme.PRESETS.firstOrNull { it.name == name }
    }

    /**
     * 方案切换：同一批景点在目标方案下重新排序。
     * 适用条件：目标方案非法或景点全无效时，返回带错误码的确定结果；不抛异常。
     */
    fun switchScheme(spots: List<Spot>, target: WeightScheme, k: Int): WeightResult {
        return rank(spots, target, k)
    }

    /** 名次条目列表：把排序结果压成 id、名次、分数三元组，供名次表渲染。 */
    fun entries(result: WeightResult): List<RankEntry> {
        return result.topK.map { RankEntry(it.id, it.rank, it.totalScore) }
    }

    /**
     * 批次综合均分：只统计有效景点的综合分；全无效回 0。
     * 适用条件：方案非法时 rank 结果为空，均分同样回 0，不抛异常。
     */
    fun averageScore(spots: List<Spot>, scheme: WeightScheme): Double {
        val result = rank(spots, scheme)
        if (result.topK.isEmpty()) {
            return 0.0
        }
        return result.topK.map { it.totalScore }.average()
    }

    /** 名次反查表：id 到排序条目，供界面按景点 id 查位次；未收录的 id 查询回落 null。 */
    fun rankMap(result: WeightResult): Map<String, WeightedSpot> {
        return result.topK.associateBy { it.id }
    }

    /**
     * 方案归一化：两项权重除以总和，使贡献分解口径可比。
     * 为什么归一：预置方案和为 1，自定义方案可能只给相对比例，不归一会让综合分量纲漂移。
     */
    internal fun normalize(scheme: WeightScheme): Pair<Double, Double> {
        val sum = scheme.depthRatio + scheme.timeRatio
        return scheme.depthRatio / sum to scheme.timeRatio / sum
    }

    /**
     * 算单个景点的综合分与两项贡献。
     * 适用条件：景点已通过 spotValid，方案已归一。
     * 贡献分解 = 原始量乘对应权重；两项相加即综合分，不另加偏置，保证可拆解、可对账。
     */
    internal fun score(spot: Spot, ratios: Pair<Double, Double>): WeightedSpot {
        val depthContrib = spot.depth * ratios.first
        val timeContrib = spot.stayMinutes * ratios.second
        return WeightedSpot(
            id = spot.id,
            totalScore = depthContrib + timeContrib,
            depthContribution = depthContrib,
            timeContribution = timeContrib,
            rank = 0
        )
    }

    /**
     * 综合分档位：以批次均值为基准，高档不低于均值乘 HIGH_FACTOR，低档不高于均值乘 LOW_FACTOR。
     * 适用条件：批次均值为 0 时一律归中，避免除零与无意义的高低划分。
     */
    fun bandOf(spot: WeightedSpot, average: Double): ScoreBand {
        if (average <= 0.0) {
            return ScoreBand.MID
        }
        return when {
            spot.totalScore >= average * WeightConstants.HIGH_FACTOR -> ScoreBand.HIGH
            spot.totalScore <= average * WeightConstants.LOW_FACTOR -> ScoreBand.LOW
            else -> ScoreBand.MID
        }
    }

    /** 错误码中文缘由，集中一处。 */
    internal fun messageOf(code: Int): String {
        return when (code) {
            WeightCode.BAD_K -> "TopK 数量必须大于等于 1"
            WeightCode.BAD_SCHEME -> "权重方案非法"
            WeightCode.SPOT_NON_FINITE -> "景点含非有限或负值"
            WeightCode.EMPTY -> "景点列表为空"
            else -> "ok"
        }
    }
}
