package io.legado.app.core.host.bridleweight

/**
 * 双权重排序宿主。
 * 职责：校验名册与参数，按方案归一化两项指标、加权打分、输出 TopK 与贡献分解。
 * 不读写平台状态；非法输入返回错误码的确定状态，列表为空但对象不为 null。
 */
class BridleweightHost {

    /**
     * 排序入口：校验、归一化、加权与 TopK 截取统一收口在此，接线侧只拿确定状态不就地算分；
     * @param horses 待排序名册；scheme 权重方案；topK 取前几名；nowMs 仅追溯入参。
     * @return 确定的 WeightState；任何非法情形不抛异常。
     */
    fun rank(
        horses: List<WeightHorse>,
        scheme: WeightScheme,
        topK: Int,
        nowMs: Long
    ): WeightState {
        // TopK 先校验：小于一没有可解释的名次，直接拦截，避免后续切片出空表。
        if (topK < 1) {
            return fail(scheme, WeightCode.INVALID_TOPK, "TopK 必须不小于一")
        }
        // 名册为空单独成码：与参数非法区分，上层可走空态提示。
        if (horses.isEmpty()) {
            return fail(scheme, WeightCode.EMPTY_ROSTER, "名册为空，无可排序马匹")
        }

        // 逐条校验：编号非空、里程有限且非负、周转非负。
        // 单条非法即整批驳回——排序口径要求名册干净，混入脏数据会污染归一化基数。
        for (horse in horses) {
            if (horse.id.isBlank()) {
                return fail(scheme, WeightCode.INVALID_ID, "存在编号为空的马匹")
            }
            if (horse.rangeKm.isNaN() || horse.rangeKm.isInfinite() || horse.rangeKm < 0.0) {
                return fail(scheme, WeightCode.INVALID_RANGE, "马匹 ${horse.id} 里程非法")
            }
            if (horse.relayCount < 0) {
                return fail(scheme, WeightCode.INVALID_RELAY, "马匹 ${horse.id} 周转次数为负")
            }
        }

        // 归一化基数取名册内最大值。最大值为零时该段指标全员为零，
        // 直接把归一化值置零，避免除以零；这也是全零里程名册的兜底口径。
        val maxRange = horses.maxOf { it.rangeKm }
        val maxRelay = horses.maxOf { it.relayCount.toDouble() }

        val weighted = horses.map { horse ->
            val normRange = if (maxRange == 0.0) 0.0 else horse.rangeKm / maxRange
            val normRelay = if (maxRelay == 0.0) 0.0 else horse.relayCount.toDouble() / maxRelay
            val rangePart = scheme.rangeWeight * normRange
            val relayPart = scheme.relayWeight * normRelay
            val score = rangePart + relayPart
            // 贡献分解：两段各占总分比例。总分零时两段都记零，不做除零。
            val rangeShare = if (score == 0.0) 0.0 else rangePart / score
            val relayShare = if (score == 0.0) 0.0 else relayPart / score
            WeightScore(
                horseId = horse.id,
                score = score,
                rangeShare = rangeShare,
                relayShare = relayShare,
                rangeWeight = scheme.rangeWeight,
                relayWeight = scheme.relayWeight,
                rank = 0
            )
        }

        // 排序：总分降序；同分按编号升序兜底，保证同一名册多次排序结果确定。
        val ordered = weighted.sortedWith(
            compareByDescending<WeightScore> { it.score }.thenBy { it.horseId }
        )
        val ranked = ordered.mapIndexed { index, score ->
            score.copy(rank = index + 1)
        }

        // TopK 截取：K 大于名册大小时取全表，不报错也不补空条目。
        val limit = if (topK > ranked.size) ranked.size else topK
        val top = ranked.take(limit)

        return WeightState(
            scores = top,
            scheme = scheme,
            code = WeightCode.OK,
            message = "排序完成，Top$limit（nowMs=$nowMs）"
        )
    }

    /** 得分等级：阈值与 WeightGrade 说明一致，集中在此判定，避免两处口径漂移。 */
    fun gradeOf(score: Double): WeightGrade = when {
        score >= 0.75 -> WeightGrade.A
        score >= 0.5 -> WeightGrade.B
        else -> WeightGrade.C
    }

    /** 与头名差距：传入榜首得分，返回差值；榜首为零（全零名册）时差距记零。 */
    fun leaderGap(score: Double, leaderScore: Double): Double =
        if (leaderScore <= 0.0) 0.0 else leaderScore - score

    /**
     * 两套方案对照：分别全量排序，统计名次不一致的马匹数与各自头名。
     * 为什么全量而不是 TopK：方案差异要看整榜位移，截前几名会漏掉中后段换序。
     */
    fun compareSchemes(horses: List<WeightHorse>): SchemeCompare {
        val balanced = rank(horses, WeightScheme.BALANCED, horses.size, 0L).scores
        val rangeFirst = rank(horses, WeightScheme.RANGE_FIRST, horses.size, 0L).scores
        val balancedRank = balanced.mapIndexed { index, score -> score.horseId to index }.toMap()
        val rangeRank = rangeFirst.mapIndexed { index, score -> score.horseId to index }.toMap()
        var swaps = 0
        for (id in balancedRank.keys) {
            if (balancedRank[id] != rangeRank[id]) swaps += 1
        }
        return SchemeCompare(
            balancedTopId = balanced.firstOrNull()?.horseId ?: "",
            rangeFirstTopId = rangeFirst.firstOrNull()?.horseId ?: "",
            swapCount = swaps
        )
    }

    /**
     * 归一化明细：按名册最大值归一化，最大值为零的段记零，除零兜底。
     * 名册为空时返回全零明细，保证调用方拿到确定对象。
     */
    fun breakdownOf(horse: WeightHorse, scheme: WeightScheme, roster: List<WeightHorse>): WeightBreakdown {
        if (roster.isEmpty()) {
            return WeightBreakdown(horse.id, 0.0, 0.0, 0.0, 0.0)
        }
        val maxRange = roster.maxOf { it.rangeKm }
        val maxRelay = roster.maxOf { it.relayCount.toDouble() }
        val normRange = if (maxRange == 0.0) 0.0 else horse.rangeKm / maxRange
        val normRelay = if (maxRelay == 0.0) 0.0 else horse.relayCount.toDouble() / maxRelay
        return WeightBreakdown(
            horseId = horse.id,
            normRange = normRange,
            normRelay = normRelay,
            rangePart = scheme.rangeWeight * normRange,
            relayPart = scheme.relayWeight * normRelay
        )
    }

    /** 榜单平均分：空榜记零，避免除零；口径与统计件均值一致。 */
    fun averageScore(scores: List<WeightScore>): Double =
        if (scores.isEmpty()) 0.0 else scores.sumOf { it.score } / scores.size

    /** 榜单分差：榜首与榜尾之差，空榜记零；分差越大说明马匹差距越悬殊。 */
    fun scoreSpread(scores: List<WeightScore>): Double =
        if (scores.isEmpty()) 0.0 else scores.maxOf { it.score } - scores.minOf { it.score }

    /** 按编号查名次：查不到返回零，零不参与正式名次（名次从一起）。 */
    fun rankOf(horseId: String, scores: List<WeightScore>): Int =
        scores.firstOrNull { it.horseId == horseId }?.rank ?: 0

    /** 名册预检：计数非法条目，供上层在排序前决定是否先清洗数据。 */
    fun invalidCount(horses: List<WeightHorse>): Int = horses.count {
        it.id.isBlank() || it.rangeKm.isNaN() || it.rangeKm.isInfinite() ||
            it.rangeKm < 0.0 || it.relayCount < 0
    }

    /** 方案数量：供上层校验权重方案表是否齐全，枚举被改时这里同步暴露。 */
    fun schemeCount(): Int = WeightScheme.values().size

    /** 某方案权重直述：供设置页展示当前里程与周转配比。 */
    fun schemeText(scheme: WeightScheme): String =
        "${scheme.label} 里程${scheme.rangeWeight} 周转${scheme.relayWeight}"

    /** 全部方案列表：供设置页展示可切换的权重方案，顺序与枚举一致。 */
    fun schemes(): List<WeightScheme> = WeightScheme.values().toList()

    /** 名次表直述：编号加名次拼接，供调试日志与测试对照。 */
    fun rankText(scores: List<WeightScore>): String =
        scores.joinToString("，") { "${it.horseId}#${it.rank}" }

    /** 是否上等：阈值与 gradeOf 一致，供列表标记直接调用，避免两处各写阈值。 */
    fun isGradeA(score: Double): Boolean = score >= 0.75

    /** 名册编号列表：按原顺序提取编号，供去重检查与展示。 */
    fun idsOf(horses: List<WeightHorse>): List<String> = horses.map { it.id }

    /** 榜单摘要：汇总条数、平均分、分差与头名，供卡片视图直接取用。 */
    fun summarize(state: WeightState): RankSummary = RankSummary(
        count = state.scores.size,
        averageScore = averageScore(state.scores),
        spread = scoreSpread(state.scores),
        topId = state.scores.firstOrNull()?.horseId ?: ""
    )

    /** 空状态：得分列表为空，方案记均衡，供复位与初值使用。 */
    fun emptyState(): WeightState = WeightState(
        scores = emptyList(),
        scheme = WeightScheme.BALANCED,
        code = WeightCode.EMPTY_ROSTER,
        message = "空状态，未提交名册"
    )

    /** 统一失败构造：得分列表为空，错误码与文案随附。 */
    private fun fail(
        scheme: WeightScheme,
        code: WeightCode,
        message: String
    ): WeightState = WeightState(
        scores = emptyList(),
        scheme = scheme,
        code = code,
        message = message
    )
}
