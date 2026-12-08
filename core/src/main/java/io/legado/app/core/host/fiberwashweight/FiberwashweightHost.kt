package io.legado.app.core.host.fiberwashweight

/**
 * 双权重排序状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：样表非空、样号非空、定量与叩解度非负、TopK ≥1 合法；任一不满足落 Failed；
 * 空表落 Empty。定量、叩解度各自除以本组最大值归一到千分率（基准为零时归一值取零，避开除零）；
 * 均衡方案权重 5/5，定量优先方案 7/3；总分降序、同分按样号升序兜底，保证同输入同序可复现。
 * nowMs 仅入参透传，不取系统时钟。
 */
class FiberwashweightHost {

    /** 当前榜单结论（不可变，外部只读）。 */
    var state: WeightResolution = emptyResolution(WeightScheme.BALANCED)
        private set

    /** 宿主显式三态：Ready / Empty / Failed。 */
    var stage: WeightStage = WeightStage.Empty
        private set

    /** 失败原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WeightMark = WeightMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FiberwashweightStats = FiberwashweightStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先累计 eventTotal，再按 Rank 出榜 / Reset 清结论，判定与计数在同一处收口。 */
    fun dispatch(event: WeightEvent): WeightResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Rank -> onRank(event)
            WeightEvent.Reset -> onReset()
        }
    }

    /** 对外暴露方案系数表：壳层切换方案、展示配比都读这一份，不另造系数。 */
    fun schemeTable(): List<SchemeWeights> = WeightSchemeTable.list

    private fun onRank(e: WeightEvent.Rank): WeightResolution {
        // 条数非法先拦：TopK 必须是正整数，否则截取无从谈起；样表问题收口在 validateRank。
        val problem = validateRank(e.samples, e.topK)
        if (problem != null) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = bumpInvalidCause(stats, problem)
            lastMark = WeightMark.INVALID
            lastHint = "fiberwashweight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WeightStage.Failed
            return state
        }
        if (e.samples.isEmpty()) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.EMPTY_LIST
            lastHint = "fiberwashweight-empty-list"
            reasonCode = 0
            state = emptyResolution(e.scheme)
            configured = true
            stage = WeightStage.Empty
            return state
        }
        val maxG = e.samples.maxOf { it.grammage }
        val maxB = e.samples.maxOf { it.beating }
        val weights = weightsOf(e.scheme)
        val wQ = weights.wQ
        val wB = weights.wB
        val label = weights.label
        val scored = e.samples.map { sample ->
            val normG = normalize(sample.grammage, maxG)
            val normB = normalize(sample.beating, maxB)
            // 两段贡献分别按权重折算，再相加得总分；整数商截断误差留在贡献项内，不另补差。
            val gShare = wQ * normG / (wQ + wB)
            val bShare = wB * normB / (wQ + wB)
            Scored(sample.sampleId, gShare + bShare, gShare, bShare)
        }
        // 同分兜底按样号升序：排序结果只依赖输入，重复出榜次序稳定。
        val ordered = scored.sortedWith(compareByDescending<Scored> { it.score }.thenBy { it.sampleId })
        val tiePairs = countTies(ordered)
        val k = if (e.topK > ordered.size) ordered.size else e.topK
        val entries = ordered.take(k).mapIndexed { index, item ->
            RankEntry(
                sampleId = item.sampleId,
                score = item.score,
                grammageShare = item.grammageShare,
                beatingShare = item.beatingShare,
                rank = index + 1,
            )
        }
        stats = if (e.scheme == WeightScheme.BALANCED) {
            stats.copy(rankedCount = stats.rankedCount + 1, balancedCount = stats.balancedCount + 1, tieCount = stats.tieCount + tiePairs)
        } else {
            stats.copy(rankedCount = stats.rankedCount + 1, firstCount = stats.firstCount + 1, tieCount = stats.tieCount + tiePairs)
        }
        lastMark = WeightMark.READY
        lastHint = ""
        reasonCode = 0
        state = WeightResolution(
            reason = WeightReason.READY,
            messageKey = "fiberwashweight-ready",
            resolved = true,
            scheme = e.scheme,
            schemeLabel = label,
            totalCount = e.samples.size,
            topK = entries.size,
            entries = entries,
            maxGrammage = maxG,
            maxBeating = maxB,
            weightQ = wQ,
            weightB = wB,
        )
        configured = true
        stage = WeightStage.Ready
        return state
    }

    private fun onReset(): WeightResolution {
        state = emptyResolution(WeightScheme.BALANCED)
        configured = false
        stage = WeightStage.Empty
        reasonCode = 0
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    /** 入参预检：返回首个问题键（topK / blank-id / negative），合法返回 null；问题分类供观测打点。 */
    private fun validateRank(samples: List<FiberSample>, topK: Int): String? = when {
        topK < 1 -> "topK"
        samples.any { it.sampleId.isBlank() } -> "blank-id"
        samples.any { it.grammage < 0 || it.beating < 0 } -> "negative"
        else -> null
    }

    /** 非法原因分因计数：问题键对应到统计字段，便于回看哪类入参最常被拦。 */
    private fun bumpInvalidCause(s: FiberwashweightStats, cause: String): FiberwashweightStats = when (cause) {
        "topK" -> s.copy(topKCount = s.topKCount + 1)
        "blank-id" -> s.copy(blankIdCount = s.blankIdCount + 1)
        else -> s.copy(negativeCount = s.negativeCount + 1)
    }

    /** 归一化：基准为零时整组同值，归一值取零，避免除零；否则折千分率整数商。 */
    private fun normalize(value: Int, max: Int): Int = if (max == 0) 0 else value * PER_MILLE / max

    /** 方案系数：查表取均衡 5/5 或定量优先 7/3；系数只改两段占比，不动归一化口径。 */
    private fun weightsOf(scheme: WeightScheme): SchemeWeights = WeightSchemeTable.of(scheme)

    /** 同分并列对数：相邻条目总分相等计一对，供观测判断榜单区分度。 */
    private fun countTies(ordered: List<Scored>): Int {
        var pairs = 0
        for (i in 1 until ordered.size) {
            if (ordered[i].score == ordered[i - 1].score) pairs += 1
        }
        return pairs
    }

    /** 空榜结论：条目表为空列表，基准归零，方案保留入参供壳层回显。 */
    private fun emptyResolution(scheme: WeightScheme): WeightResolution {
        val label = weightsOf(scheme).label
        return WeightResolution(
            reason = WeightReason.EMPTY_LIST,
            messageKey = "",
            resolved = false,
            scheme = scheme,
            schemeLabel = label,
            totalCount = 0,
            topK = 0,
            entries = emptyList(),
            maxGrammage = 0,
            maxBeating = 0,
            weightQ = WEIGHT_Q_DEFAULT,
            weightB = WEIGHT_B_DEFAULT,
        )
    }

    /** 内部计分条目：总分与两段贡献先算好，排序时只携带结果。 */
    private data class Scored(
        val sampleId: String,
        val score: Int,
        val grammageShare: Int,
        val beatingShare: Int,
    )

    companion object {
        /** 千分率基准：归一化与贡献分解统一折到 0–1000。 */
        const val PER_MILLE = 1000

        /** 空榜默认系数：回落均衡档 5/5，避免空态吐出零权重。 */
        const val WEIGHT_Q_DEFAULT = 5
        const val WEIGHT_B_DEFAULT = 5

        const val CODE_INVALID_INPUT = 1
    }
}
