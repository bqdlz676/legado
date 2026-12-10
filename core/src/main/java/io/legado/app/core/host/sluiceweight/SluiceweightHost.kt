package io.legado.app.core.host.sluiceweight

/** 宿主状态：Empty 初始；Ready 排好；Failed 空表/全非法/方案非法。 */
enum class SluiceWeightStage { Empty, Ready, Failed }

/**
 * 双权重渠段排序状态机（纯 JVM，不读钟、不 IO）。
 *
 * 口径：输水与渗漏分别按全段最大值归一化；综合分 = wD·normQ − wL·normL，
 * 渗漏为损失故取负向扣减；两套内置权重可切，排序结果按分降序、同分按 id 升序，保证可复算。
 * 为什么归一化再加权：输水是有量纲数值、渗漏是比率，不归一化会被数值量级压过权重设定。
 */
class SluiceweightHost {

    /** 当前排序结论（不可变，外部只读）。 */
    var state: SluiceRankResolution = emptyResolution()
        private set

    /** 宿主状态。 */
    var stage: SluiceWeightStage = SluiceWeightStage.Empty
        private set

    /** 最近一次失败归因码序数；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 只读累计台账。 */
    var stats: SluiceweightStats = SluiceweightStats.Empty
        private set

    /** 事件入口：Rank 排序，Reset 回空态。 */
    fun dispatch(event: SluiceWeightEvent) {
        when (event) {
            is SluiceWeightEvent.Rank -> rank(event)
            is SluiceWeightEvent.Reset -> reset()
        }
    }

    private fun rank(e: SluiceWeightEvent.Rank) {
        val scheme = schemeFor(e.kind)
        if (!schemeValid(scheme)) {
            settleFailure(SluiceWeightReason.SCHEME_INVALID, e.segments.size, 0)
            return
        }
        if (e.segments.isEmpty()) {
            settleFailure(SluiceWeightReason.EMPTY_LIST, 0, 0)
            return
        }
        val valid = e.segments.filter { isValid(it) }
        if (valid.isEmpty()) {
            settleFailure(SluiceWeightReason.ALL_INVALID, e.segments.size, e.segments.size)
            return
        }
        val maxQ = valid.maxOf { it.discharge }
        val maxL = valid.maxOf { it.leakage }
        val scored = valid.map { seg ->
            val normQ = if (maxQ > 0.0) seg.discharge / maxQ else 0.0
            val normL = if (maxL > 0.0) seg.leakage / maxL else 0.0
            val dischargePart = scheme.wDischarge * normQ
            val leakPart = -scheme.wLeakage * normL
            SluiceScore(
                id = seg.id,
                discharge = seg.discharge,
                leakage = seg.leakage,
                normDischarge = normQ,
                normLeakage = normL,
                dischargePart = dischargePart,
                leakPart = leakPart,
                score = dischargePart + leakPart,
                rank = 0,
            )
        }
        // 同分按 id 升序：名次不由输入顺序决定，重复运行结果一致。
        val ordered = scored.sortedWith(compareByDescending<SluiceScore> { it.score }.thenBy { it.id })
        val ranked = ordered.mapIndexed { index, s -> s.copy(rank = index + 1) }
        val k = e.k.coerceIn(1, ranked.size)
        val top = ranked.take(k)
        val meanQ = valid.map { it.discharge }.average()
        val meanL = valid.map { it.leakage }.average()
        state = SluiceRankResolution(
            reason = SluiceWeightReason.READY,
            resolved = true,
            schemeName = scheme.name,
            schemeKind = scheme.kind,
            topK = k,
            scores = ranked,
            topScores = top,
            segmentTotal = e.segments.size,
            invalidCount = e.segments.size - valid.size,
            meanDischarge = meanQ,
            meanLeakage = meanL,
            messageKey = "sluiceweight.ready",
        )
        stage = SluiceWeightStage.Ready
        reasonCode = 0
        val totalScore = ranked.sumOf { it.score }
        val topScore = top.sumOf { it.score }
        stats = stats.recordRank(valid.size, e.segments.size - valid.size, scheme.name, k, totalScore, topScore)
    }

    /** 按 id 取单段得分；查无此段回零哨兵分，不返回 null。 */
    fun scoreOf(id: String): SluiceScore = state.scores.firstOrNull { it.id == id } ?: SluiceScore(
        id = id,
        discharge = 0.0,
        leakage = 0.0,
        normDischarge = 0.0,
        normLeakage = 0.0,
        dischargePart = 0.0,
        leakPart = 0.0,
        score = 0.0,
        rank = 0,
    )

    /** 某段输水贡献占其综合分的比例；综合分非正回 0.0，供壳层拆贡献来源。 */
    fun dischargeShareOf(id: String): Double {
        val s = scoreOf(id)
        if (s.score <= 0.0) return 0.0
        return s.dischargePart / s.score
    }

    /** 榜首段得分；无有效段回零哨兵分。 */
    fun topScore(): SluiceScore = state.scores.firstOrNull() ?: zeroScore("")

    /** 榜尾段得分；无有效段回零哨兵分。 */
    fun worstScore(): SluiceScore = state.scores.lastOrNull() ?: zeroScore("")

    private fun zeroScore(id: String): SluiceScore = SluiceScore(
        id = id,
        discharge = 0.0,
        leakage = 0.0,
        normDischarge = 0.0,
        normLeakage = 0.0,
        dischargePart = 0.0,
        leakPart = 0.0,
        score = 0.0,
        rank = 0,
    )

    /** 段合法：有限、输水非负、渗漏率落在 0..1；越界段剔出排序但计入剔除数。 */
    private fun isValid(seg: SluiceSegment): Boolean = seg.discharge.isFinite() &&
        seg.leakage.isFinite() &&
        seg.discharge >= 0.0 &&
        seg.leakage >= 0.0 &&
        seg.leakage <= 1.0 &&
        seg.id.isNotEmpty()

    private fun schemeValid(scheme: WeightScheme): Boolean = scheme.wDischarge >= 0.0 &&
        scheme.wLeakage >= 0.0 &&
        (scheme.wDischarge + scheme.wLeakage) > 0.0

    private fun schemeFor(kind: WeightSchemeKind): WeightScheme = when (kind) {
        WeightSchemeKind.DISCHARGE_FIRST -> WeightScheme(
            kind = kind,
            name = "水量优先",
            wDischarge = 0.8,
            wLeakage = 0.2,
        )
        WeightSchemeKind.LEAKAGE_FIRST -> WeightScheme(
            kind = kind,
            name = "渗漏优先",
            wDischarge = 0.3,
            wLeakage = 0.7,
        )
    }

    private fun settleFailure(reason: SluiceWeightReason, total: Int, invalid: Int) {
        state = emptyResolution(reason)
        stage = SluiceWeightStage.Failed
        reasonCode = reason.ordinal
        stats = stats.recordFailed(invalid)
    }

    private fun reset() {
        state = emptyResolution()
        stage = SluiceWeightStage.Empty
        reasonCode = 0
    }

    private fun emptyResolution(reason: SluiceWeightReason = SluiceWeightReason.READY): SluiceRankResolution =
        SluiceRankResolution(
            reason = reason,
            resolved = false,
            schemeName = "",
            schemeKind = WeightSchemeKind.DISCHARGE_FIRST,
            topK = 0,
            scores = emptyList(),
            topScores = emptyList(),
            segmentTotal = 0,
            invalidCount = 0,
            meanDischarge = 0.0,
            meanLeakage = 0.0,
            messageKey = if (reason == SluiceWeightReason.READY) "sluiceweight.empty" else "sluiceweight.fail",
        )
}
