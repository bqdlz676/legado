package io.legado.app.core.host.streetblockweight

/**
 * 街区双权重排序 Host：先按批次最大值做归一化，再套权重方案打分，
 * 输出 TopK 与逐条摊档段/客流段贡献分解。
 *
 * 为什么先归一化：摊档数（几十到几百）与客流（几千到几万）量纲差两个量级，
 * 不先除以批次最大值，客流段会凭数值大碾压摊档段，权重再调也救不回来。
 */
object StreetblockweightHost {

    /**
     * 排序主入口。
     * @param blocks 待排街区批次
     * @param scheme 权重方案
     * @param topK 取前 K 名；小于等于 0 视为取全部，大于批次长度也返回全部
     */
    fun rank(
        blocks: List<BlockProfile>,
        scheme: WeightScheme,
        topK: Int
    ): WeightOutcome {
        val invalid = blocks.firstOrNull { !isValid(it) }
        if (invalid != null) {
            return validate(invalid)
        }
        if (blocks.isEmpty()) {
            return WeightOutcome.Ok(emptyList(), scheme)
        }
        val maxStalls = blocks.maxOf { it.stalls }
        val maxVisitors = blocks.maxOf { it.visitors }
        val scored = blocks.map { profile ->
            scoreOne(profile, scheme, maxStalls, maxVisitors)
        }
        val sorted = scored.sortedWith(
            compareByDescending<BlockScore> { it.total }.thenBy { it.id }
        )
        val ranked = sorted.mapIndexed { index, score ->
            score.copy(rank = index + 1)
        }
        val limit = when {
            topK <= 0 -> ranked.size
            topK > ranked.size -> ranked.size
            else -> topK
        }
        return WeightOutcome.Ok(ranked.take(limit), scheme)
    }

    /** 单条有效性：标识非空、两项指标非负。 */
    private fun isValid(profile: BlockProfile): Boolean =
        profile.id.isNotBlank() && profile.stalls >= 0 && profile.visitors >= 0

    /** 非法条目诊断：按标识→负值顺序给出明确错误码。 */
    private fun validate(profile: BlockProfile): WeightOutcome.Fail {
        if (profile.id.isBlank()) {
            return WeightErrorCode.BLANK_ID.fail("存在标识为空的街区")
        }
        if (profile.stalls < 0 || profile.visitors < 0) {
            return WeightErrorCode.NEGATIVE_METRIC.fail(
                "街区 ${profile.id}：摊档=${profile.stalls}，客流=${profile.visitors}，不得为负"
            )
        }
        return WeightErrorCode.NOT_A_FINITE_NUMBER.fail("街区 ${profile.id} 指标异常")
    }

    /**
     * 单条打分：摊档段 = 摊档权重 × 摊档归一化值，客流段同理。
     * 批次最大值为 0 时归一化值记 0，避免除零；全零批次总分自然全 0。
     */
    fun scoreOne(
        profile: BlockProfile,
        scheme: WeightScheme,
        maxStalls: Int,
        maxVisitors: Int
    ): BlockScore {
        val stallNorm = if (maxStalls > 0) profile.stalls.toDouble() / maxStalls else 0.0
        val visitorNorm = if (maxVisitors > 0) profile.visitors.toDouble() / maxVisitors else 0.0
        val stallPart = scheme.stallWeight * stallNorm
        val visitorPart = scheme.visitorWeight * visitorNorm
        return BlockScore(
            id = profile.id,
            total = stallPart + visitorPart,
            stallPart = stallPart,
            visitorPart = visitorPart,
            rank = 0
        )
    }

    /** 贡献分解核对：两段之和应等于总分，浮点容差在测试侧断言。 */
    fun breakdown(score: BlockScore): Double =
        score.stallPart + score.visitorPart

    /** 批次最大值查询：供上层对照归一化口径，避免另算一遍。 */
    fun maxStallsOf(blocks: List<BlockProfile>): Int =
        blocks.maxOfOrNull { it.stalls } ?: 0

    /** 批次最大值查询：客流口径。 */
    fun maxVisitorsOf(blocks: List<BlockProfile>): Int =
        blocks.maxOfOrNull { it.visitors } ?: 0

    /** 摊档段贡献占总分比例；总分为 0 时记 0，避免除零。 */
    fun stallShare(score: BlockScore): Double =
        if (score.total == 0.0) 0.0 else score.stallPart / score.total

    /**
     * 榜单分段：前三分之一为头部，后三分之一为尾部，其余腰部。
     * 名次从 1 开始；批次不足三条时全部记头部，避免小批出现空档。
     */
    fun bandOf(rank: Int, total: Int): BlockBand {
        if (total <= 3) {
            return BlockBand.HEAD
        }
        val headEnd = total / 3
        val tailStart = total - total / 3
        return when {
            rank <= headEnd -> BlockBand.HEAD
            rank > tailStart -> BlockBand.TAIL
            else -> BlockBand.MIDDLE
        }
    }

    /**
     * 权重方案自检：两段权重之和应约等于 1。
     * 方案枚举内置权重固定合规，本方法供外部自定义权重前先校验。
     */
    fun validateScheme(scheme: WeightScheme): Boolean {
        val sum = scheme.stallWeight + scheme.visitorWeight
        return sum in 0.999..1.001 && scheme.stallWeight >= 0.0 && scheme.visitorWeight >= 0.0
    }

    /**
     * 同分分组：总分按 1e-9 容差归并，返回“分值到标识列表”的映射。
     * 用于检查排名是否被大量并列撑平；并列组越大说明区分度越低。
     */
    fun groupedTies(scores: List<BlockScore>): Map<Double, List<String>> {
        val groups = LinkedHashMap<Double, MutableList<String>>()
        for (score in scores) {
            val key = Math.round(score.total * 1.0e9) / 1.0e9
            val list = groups.getOrPut(key) { mutableListOf() }
            list.add(score.id)
        }
        return groups
    }
}
