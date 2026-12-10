package io.legado.app.core.host.diziweight

/**
 * 笛音主音排序宿主：弦序与音强双权重加权，输出全量排序与 TopK，并分解每项贡献。
 * 纯函数实现，同输入同输出（幂等）；非法入参返回错误码对象，不抛异常。
 */
class DiziWeightHost {

    /**
     * 主入口：对候选列表按指定方案排序，取前 K 名。
     * K 的口径：K<=0 视为取全部；K 大于候选数时截到候选数，不补空项。
     */
    fun rank(candidates: List<VoiceCandidate>, topK: Int, scheme: WeightScheme = WeightScheme.BLENDED): WeightResult {
        val code = validate(candidates)
        if (code != ERROR_OK) {
            return WeightResult(
                ok = false,
                errorCode = code,
                scheme = scheme.label,
                voices = emptyList(),
                topK = emptyList()
            )
        }
        val orderWeights = normalize(candidates.map { 1.0 / it.order })
        val loudRaw = candidates.map { it.loudness.coerceAtLeast(0.0) }
        val loudWeights = normalize(loudRaw)
        val ranked = candidates.indices.map { i ->
            val ow = orderWeights[i]
            val lw = loudWeights[i]
            // 两套分量先按方案系数折算，总分由分量相加；占比按折算分量除以总分，保证两套占比互补为一。
            val orderPart = BLEND_ALPHA * ow
            val loudPart = (1.0 - BLEND_ALPHA) * lw
            val score = when (scheme) {
                WeightScheme.ORDER_FIRST -> ow
                WeightScheme.LOUDNESS_FIRST -> lw
                WeightScheme.BLENDED -> orderPart + loudPart
            }
            val orderShare = if (score > 0.0) orderPart / score else 0.0
            val loudShare = if (score > 0.0) loudPart / score else 0.0
            WeightedVoice(
                index = candidates[i].index,
                order = candidates[i].order,
                score = score,
                orderWeight = ow,
                loudnessWeight = lw,
                orderShare = orderShare,
                loudnessShare = loudShare
            )
        }.sortedWith(compareByDescending<WeightedVoice> { it.score }.thenBy { it.order }.thenBy { it.index })
        val k = when {
            topK <= 0 -> ranked.size
            topK > ranked.size -> ranked.size
            else -> topK
        }
        return WeightResult(
            ok = true,
            errorCode = ERROR_OK,
            scheme = scheme.label,
            voices = ranked,
            topK = ranked.take(k)
        )
    }

    /**
     * 在已有排序结果上重新截取 TopK，不重新加权。
     * 适用条件：result 来自本 Host；K 口径与 rank 一致，<=0 取全部，超长按长度截。
     */
    fun topKOf(result: WeightResult, topK: Int): List<WeightedVoice> {
        val k = when {
            topK <= 0 -> result.voices.size
            topK > result.voices.size -> result.voices.size
            else -> topK
        }
        return result.voices.take(k)
    }

    /** 查某候选的名次（1 起）；不在结果中返回 null，避免 0 名冒充首名。 */
    fun rankOf(result: WeightResult, index: Int): Int? {
        val position = result.voices.indexOfFirst { it.index == index }
        return if (position < 0) null else position + 1
    }

    /** 三套方案的标签列表；枚举标签集中在此导出，界面切换控件不另写文案，避免标签与枚举漂移。 */
    fun schemeLabels(): List<String> = WeightScheme.values().map { it.label }

    /**
     * 混合权重公式对外暴露：序权与强权各占 BLEND_ALPHA 与另一半。
     * 为什么暴露公式：上层做对照试验时需要复算单项混合分，不必复制常量口径。
     */
    fun blendedScore(orderWeight: Double, loudnessWeight: Double): Double {
        return BLEND_ALPHA * orderWeight + (1.0 - BLEND_ALPHA) * loudnessWeight
    }

    /**
     * 同一组候选在三套方案下各排一次，便于对照不同口径的主音差异。
     * 适用条件：候选只校验一次；三套方案复用同一份归一化权重，保证对照公平。
     */
    fun splitByScheme(candidates: List<VoiceCandidate>, topK: Int): Map<WeightScheme, WeightResult> {
        return WeightScheme.values().associateWith { scheme -> rank(candidates, topK, scheme) }
    }

    /**
     * 找出同分并列的候选：排序后相邻 score 相等即视为并列。
     * 并列项在上层需要按弦序或编号二次排列，这里只负责把同分组挑出来。
     */
    fun tiedVoices(result: WeightResult): List<WeightedVoice> {
        val groups = result.voices.groupBy { it.score }
        return groups.filterValues { it.size > 1 }.values.flatten()
    }

    /** 分数中位数：偶数个取中间两项均值；空结果返回 null，空序列不伪造中位值，上层按 null 判空态。 */
    fun medianScore(result: WeightResult): Double? {
        val scores = result.voices.map { it.score }.sorted()
        if (scores.isEmpty()) return null
        val mid = scores.size / 2
        return if (scores.size % 2 == 1) scores[mid] else (scores[mid - 1] + scores[mid]) / 2.0
    }

    /** 序权原始分：弦序越小越高，1/order；order 非正返回 0.0，不进负数权重。 */
    fun orderRawWeight(order: Int): Double {
        if (order <= 0) return 0.0
        return 1.0 / order
    }

    /** 强权原始分：音强截断到非负；NaN 先归零，避免污染求和。 */
    fun loudnessRawWeight(loudness: Double): Double {
        if (!loudness.isFinite()) return 0.0
        return loudness.coerceAtLeast(0.0)
    }

    /** 排序末位候选；空结果返回 null，不补零分记录，避免空态被误当成真实末位。 */
    fun weakest(result: WeightResult): WeightedVoice? = result.voices.lastOrNull()

    /** 是否存在同分并列；并列在上层需要二次排列，这里只给布尔标记。 */
    fun hasTies(result: WeightResult): Boolean = tiedVoices(result).isNotEmpty()

    /** 取前 n 名贡献分解；只在全量排序上截前缀、不重算权重，K 口径与 TopK 一致。 */
    fun topContributors(result: WeightResult, n: Int): List<WeightedVoice> {
        val k = when {
            n <= 0 -> result.voices.size
            n > result.voices.size -> result.voices.size
            else -> n
        }
        return result.voices.take(k)
    }

    /**
     * 分数分桶：按分数四舍五入到整数桶计数。
     * 用途：看主音分数是否集中；桶宽固定为 1.0，避免不同调用方各取一档。
     */
    fun scoreBuckets(result: WeightResult): Map<Int, Int> {
        return result.voices.groupingBy { it.score.toInt() }.eachCount()
    }

    /** 校验结果所用方案与给定方案是否一致；按标签比对缓存键，跨方案的旧结果不会被误复用。 */
    fun schemeMatches(result: WeightResult, scheme: WeightScheme): Boolean = result.scheme == scheme.label

    /** 结果中全部候选编号，按排序后的次序返回；只回传编号不回传候选对象，避免上层误改副本。 */
    fun candidateIndexes(result: WeightResult): List<Int> = result.voices.map { it.index }

    /** 按名次取候选（1 起）；名次越界返回 null，不给末位冒充。 */
    fun scoreAt(result: WeightResult, rank: Int): WeightedVoice? {
        if (rank <= 0 || rank > result.voices.size) return null
        return result.voices[rank - 1]
    }

    /** 结果所用方案标签；结果自带标签，上报与缓存键对齐时不必再反查枚举。 */
    fun resultScheme(result: WeightResult): String = result.scheme

    /** 结果是否为有效排序：ok 且列表非空；错误分支的空表不算有效排序，防止空结果被当成排名使用。 */
    fun isRanked(result: WeightResult): Boolean = result.ok && result.voices.isNotEmpty()

    /**
     * 校验候选列表。
     * 顺序为什么这样排：先查空（空列表后续归一化会除零），再查弦序符号，
     * 再查音强有限性与非负，最后查编号重复——重复编号会让贡献分解对不上号。
     */
    private fun validate(candidates: List<VoiceCandidate>): Int {
        if (candidates.isEmpty()) return ERROR_EMPTY
        if (candidates.any { it.order <= 0 }) return ERROR_ORDER_INVALID
        if (candidates.any { !it.loudness.isFinite() || it.loudness < 0.0 }) return ERROR_LOUDNESS_INVALID
        if (candidates.map { it.index }.distinct().size != candidates.size) return ERROR_DUPLICATE_INDEX
        return ERROR_OK
    }

    /**
     * 归一化到和为 1。全零时返回等权列表，避免除零得到 NaN；
     * 适用条件：原始权重非负，调用方已在校验阶段保证符号。
     */
    private fun normalize(raw: List<Double>): List<Double> {
        val sum = raw.sum()
        if (sum <= 0.0) {
            val equal = 1.0 / raw.size
            return raw.map { equal }
        }
        return raw.map { it / sum }
    }

    companion object {
        /** 混合方案中弦序权重占比，音强占另一半；写死便于两套口径对照。 */
        const val BLEND_ALPHA = 0.5

        /** 错误码：0 正常；1 空候选；2 弦序非正；3 音强非法；4 编号重复。 */
        const val ERROR_OK = 0
        const val ERROR_EMPTY = 1
        const val ERROR_ORDER_INVALID = 2
        const val ERROR_LOUDNESS_INVALID = 3
        const val ERROR_DUPLICATE_INDEX = 4
    }
}
