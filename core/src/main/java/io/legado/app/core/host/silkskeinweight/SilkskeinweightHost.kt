package io.legado.app.core.host.silkskeinweight

/**
 * 双权重排序状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：先逐条剔非法条目（针数/耗线为负、面积非正、标识空、含非数），
 * 再在有效批次内做两段 Min-Max 归一；批次内某段全相等时归一值回 0.5，
 * 避免除零把整段拖成 NaN。综合得分 = 密度权重 × 归一密度 + 耗线权重 × 归一耗线；
 * 贡献占比按两段加权分反推，得分同为零时各回 0.5。排序按得分降序，
 * 同分按标识升序兜底，保证同批次多次出榜名次稳定（幂等）。
 * nowMs 仅入参透传，不取系统时钟。
 */
class SilkskeinweightHost {

    /** 当前榜单结论（不可变，外部只读）。 */
    var state: WeightResolution = blankResolution(WeightScheme.BALANCED, WeightReason.READY)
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
    var stats: SilkskeinweightStats = SilkskeinweightStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WeightEvent): WeightResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Rank -> onRank(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onRank(e: WeightEvent.Rank): WeightResolution {
        // 空批次：没有任何条目可排，归空态，不臆造榜单。
        if (e.items.isEmpty()) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.EMPTY_BATCH
            lastHint = "silkskeinweight-empty-batch"
            reasonCode = 0
            state = blankResolution(e.scheme, WeightReason.EMPTY_BATCH, "silkskeinweight-empty-batch")
            configured = true
            stage = WeightStage.Empty
            return state
        }
        val valid = mutableListOf<WeightItem>()
        var invalidItems = 0
        var sawNonFinite = false
        for (item in e.items) {
            // 逐条闸门：标识空、数值非数、针数/耗线为负、面积非正一律剔除并计数。
            if (item.id.isBlank() || isNonFinite(item.areaMm2) || isNonFinite(item.threadLengthMm) ||
                item.stitchCount < 0L || item.areaMm2 <= 0.0 || item.threadLengthMm < 0.0
            ) {
                invalidItems += 1
                if (item.id.isBlank() || item.areaMm2.isNaN() || item.threadLengthMm.isNaN() ||
                    item.areaMm2.isInfinite() || item.threadLengthMm.isInfinite()
                ) {
                    sawNonFinite = true
                }
                continue
            }
            valid.add(item)
        }
        stats = stats.copy(
            invalidItemCount = stats.invalidItemCount + invalidItems,
        )
        // 全部条目都被剔除：批次无可排对象，归失败态，回空白榜单。
        if (valid.isEmpty()) {
            val reason = if (sawNonFinite) WeightReason.NAN_INPUT else WeightReason.INVALID_ITEM
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = if (sawNonFinite) WeightMark.NAN_INPUT else WeightMark.INVALID_ITEM
            lastHint = if (sawNonFinite) "silkskeinweight-nan-input" else "silkskeinweight-invalid-item"
            reasonCode = if (sawNonFinite) CODE_NAN_INPUT else CODE_INVALID_ITEM
            state = blankResolution(e.scheme, reason, lastHint, "silkskeinweight-advice-check-items")
            configured = true
            stage = WeightStage.Failed
            return state
        }
        // 密度 = 针数 / 面积；面积已在闸门判过大于零，此处除法安全。
        val densities = valid.map { it.stitchCount.toDouble() / it.areaMm2 }
        val threads = valid.map { it.threadLengthMm }
        val normDensity = normalize(densities)
        val normThread = normalize(threads)
        val wD = e.scheme.densityWeight
        val wT = e.scheme.threadWeight
        val raw = valid.mapIndexed { index, item ->
            val densityPart = wD * normDensity[index]
            val threadPart = wT * normThread[index]
            val score = densityPart + threadPart
            val densityShare = if (score > 0.0) densityPart / score else 0.5
            val threadShare = if (score > 0.0) threadPart / score else 0.5
            WeightEntry(
                rank = 0,
                id = item.id,
                score = score,
                densityRaw = densities[index],
                threadRaw = threads[index],
                densityShare = densityShare,
                threadShare = threadShare,
            )
        }
        // 降序排得分；同分按标识升序，避免哈希序导致名次漂移。
        val ordered = raw.sortedWith(compareByDescending<WeightEntry> { it.score }.thenBy { it.id })
        val entries = ordered.mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        val k = if (e.topK < 0) 0 else minOf(e.topK, entries.size)
        val topEntries = entries.take(k)
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            rankedItemTotal = stats.rankedItemTotal + entries.size,
            balancedCount = stats.balancedCount + if (e.scheme == WeightScheme.BALANCED) 1 else 0,
            fineFirstCount = stats.fineFirstCount + if (e.scheme == WeightScheme.FINE_FIRST) 1 else 0,
        )
        lastMark = WeightMark.READY
        lastHint = ""
        reasonCode = 0
        state = WeightResolution(
            reason = WeightReason.READY,
            messageKey = "silkskeinweight-ready",
            adviceKey = "silkskeinweight-advice-none",
            resolved = true,
            scheme = e.scheme,
            entryCount = entries.size,
            topKCount = topEntries.size,
            entries = entries,
            topEntries = topEntries,
        )
        configured = true
        stage = WeightStage.Ready
        return state
    }

    private fun onReset(): WeightResolution {
        state = blankResolution(WeightScheme.BALANCED)
        configured = false
        stage = WeightStage.Empty
        reasonCode = 0
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    /**
     * Min-Max 归一：映射到 [0,1]；批次内取值全相等（区间为零）时各回 0.5。
     * 适用条件：入参数值已判非数；返回值恒在 [0,1]，不抛异常。
     */
    private fun normalize(values: List<Double>): List<Double> {
        val min = values.minOrNull() ?: 0.0
        val max = values.maxOrNull() ?: 0.0
        val range = max - min
        if (range <= 0.0) {
            return values.map { 0.5 }
        }
        return values.map { (it - min) / range }
    }

    /** 非数判定：NaN 与正负无穷都不可参与归一与除法。 */
    private fun isNonFinite(x: Double): Boolean = x.isNaN() || x.isInfinite()

    /** 取方案权重对（密度权重，耗线权重）；供壳层展示当前打分口径。 */
    fun schemeWeights(scheme: WeightScheme): Pair<Double, Double> =
        scheme.densityWeight to scheme.threadWeight

    /**
     * 贡献占比自检：逐条校验两段占比之和是否回到 1；容差 1e-9。
     * 适用条件：榜单条目已出；空表返回 true，避免无条目时误报。
     */
    fun sharesBalanced(entries: List<WeightEntry>): Boolean = entries.all {
        kotlin.math.abs(it.densityShare + it.threadShare - 1.0) < 1e-9
    }

    /** 方案中文标注：均衡 / 精细优先；供榜单副标题展示当前打分口径。 */
    fun schemeLabel(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.BALANCED -> "均衡"
        WeightScheme.FINE_FIRST -> "精细优先"
    }

    /** 榜单平均分：条目为空回 0，避免空榜做除法出脏值。 */
    fun averageScore(entries: List<WeightEntry>): Double {
        if (entries.isEmpty()) return 0.0
        return entries.map { it.score }.average()
    }

    /** 空白榜单工厂：条目为空表，字段类型非空，不抛异常。 */
    private fun blankResolution(
        scheme: WeightScheme,
        reason: WeightReason = WeightReason.INVALID_ITEM,
        messageKey: String = "",
        adviceKey: String = "",
    ): WeightResolution = WeightResolution(
        reason = reason,
        messageKey = messageKey,
        adviceKey = adviceKey,
        resolved = false,
        scheme = scheme,
        entryCount = 0,
        topKCount = 0,
        entries = emptyList(),
        topEntries = emptyList(),
    )

    companion object {
        /** 非法条目失败码。 */
        const val CODE_INVALID_ITEM = 1

        /** 含非数失败码。 */
        const val CODE_NAN_INPUT = 2
    }
}
