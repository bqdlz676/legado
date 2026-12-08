package io.legado.app.core.host.flexweight

/**
 * 双权重排序状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：Top 数小于 1 落 INVALID_K；空清单落 EMPTY_LIST；任一条目均匀度或耗毫非 0–100 或 NaN
 * 落 INVALID_ITEM；Top 数大于清单条数时钳到清单条数并落 DEGRADED_CLAMP，其余落 Ready。
 * 打分：锋颖段 = 均匀度 × 匀度权重，耗毫段 = (100 - 耗毫) × 省毫权重，总分两段相加；
 * 排序主键总分降序，平局先比锋颖段，再按编号升序兜底，保证同输入两次出榜顺序一致（幂等）。
 * nowMs 仅入参透传，不取系统时钟。
 */
class FlexweightHost {

    /** 当前榜单结论（不可变，外部只读）。 */
    var state: WeightResolution = WeightResolution(
        reason = WeightReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        scheme = WeightScheme.BALANCED,
        topK = 0,
        effectiveK = 0,
        rows = emptyList(),
        topRows = emptyList(),
        evenWeight = 0.0,
        wearWeight = 0.0,
        averageTotal = 0.0,
        reasonCode = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: WeightStage = WeightStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WeightMark = WeightMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FlexweightStats = FlexweightStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先累计 eventTotal，再按 Rank 出榜或 Reset 复位；
     *  计数与收口在同一处，避免漏计事件或把复位误当成一次出榜结论。 */
    fun dispatch(event: WeightEvent): WeightResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Rank -> onRank(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onRank(e: WeightEvent.Rank): WeightResolution {
        if (e.topK < 1) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return fail(
                reason = WeightReason.INVALID_K,
                mark = WeightMark.INVALID_K,
                hint = "flexweight-invalid-k",
                code = CODE_INVALID_K,
                scheme = e.scheme,
                requestedK = e.topK,
            )
        }
        if (e.entries.isEmpty()) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.EMPTY_LIST
            lastHint = "flexweight-empty-list"
            reasonCode = CODE_EMPTY_LIST
            state = WeightResolution(
                reason = WeightReason.EMPTY_LIST,
                messageKey = "flexweight-empty-list",
                adviceKey = "flexweight-advice-add-entries",
                resolved = false,
                scheme = e.scheme,
                topK = e.topK,
                effectiveK = 0,
                rows = emptyList(),
                topRows = emptyList(),
                evenWeight = weightEven(e.scheme),
                wearWeight = weightWear(e.scheme),
                averageTotal = 0.0,
                reasonCode = CODE_EMPTY_LIST,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        val itemBad = e.entries.any { item ->
            item.evenness.isNaN() || item.wear.isNaN() || outOfRange(item.evenness) || outOfRange(item.wear)
        }
        if (itemBad) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return fail(
                reason = WeightReason.INVALID_ITEM,
                mark = WeightMark.INVALID_ITEM,
                hint = "flexweight-invalid-item",
                code = CODE_INVALID_ITEM,
                scheme = e.scheme,
                requestedK = e.topK,
            )
        }
        val evenWeight = weightEven(e.scheme)
        val wearWeight = weightWear(e.scheme)
        val scored = e.entries.map { entry ->
            val evenPart = entry.evenness * evenWeight
            val wearPart = (SCORE_FULL - entry.wear) * wearWeight
            RankRow(
                id = entry.id,
                evenness = entry.evenness,
                wear = entry.wear,
                evenPart = evenPart,
                wearPart = wearPart,
                total = evenPart + wearPart,
                rank = 0,
            )
        }
        val ordered = scored.sortedWith(
            compareByDescending<RankRow> { it.total }
                .thenByDescending { it.evenPart }
                .thenBy { it.id },
        ).mapIndexed { index, row -> row.copy(rank = index + 1) }
        val clamped = e.topK > ordered.size
        val effectiveK = if (clamped) ordered.size else e.topK
        val topRows = ordered.take(effectiveK)
        val averageTotal = ordered.sumOf { it.total } / ordered.size
        if (clamped) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                clampedCount = stats.clampedCount + 1,
                rankedItemCount = stats.rankedItemCount + ordered.size,
            )
        } else {
            stats = stats.copy(
                readyCount = stats.readyCount + 1,
                rankedItemCount = stats.rankedItemCount + ordered.size,
            )
        }
        stats = recordScheme(e.scheme)
        lastMark = if (clamped) WeightMark.DEGRADED_CLAMP else WeightMark.READY
        lastHint = if (clamped) "flexweight-clamped" else ""
        reasonCode = if (clamped) CODE_CLAMPED else 0
        state = WeightResolution(
            reason = if (clamped) WeightReason.DEGRADED_CLAMP else WeightReason.READY,
            messageKey = if (clamped) "flexweight-clamped" else "flexweight-ready",
            adviceKey = if (clamped) "flexweight-advice-shrink-k" else "flexweight-advice-none",
            resolved = !clamped,
            scheme = e.scheme,
            topK = e.topK,
            effectiveK = effectiveK,
            rows = ordered,
            topRows = topRows,
            evenWeight = evenWeight,
            wearWeight = wearWeight,
            averageTotal = averageTotal,
            reasonCode = reasonCode,
        )
        configured = true
        stage = if (clamped) WeightStage.Degraded else WeightStage.Ready
        return state
    }

    /** 区间校验：两项打分维都必须落在 0–100，越界说明录入串行，整条清单判废而不是硬排。 */
    private fun outOfRange(value: Double): Boolean = value < 0.0 || value > SCORE_FULL

    /** 按方案取匀度权重；省毫优先方案把耗毫权重提到七成，匀度退居三成。 */
    private fun weightEven(scheme: WeightScheme): Double = if (scheme == WeightScheme.BALANCED) BALANCED_EVEN else THRIFT_EVEN

    private fun weightWear(scheme: WeightScheme): Double = if (scheme == WeightScheme.BALANCED) BALANCED_WEAR else THRIFT_WEAR

    /** 方案计数器：一次出榜只记一套方案，便于复盘权重倾向。 */
    private fun recordScheme(scheme: WeightScheme): FlexweightStats {
        return when (scheme) {
            WeightScheme.BALANCED -> stats.copy(balancedCount = stats.balancedCount + 1)
            WeightScheme.THRIFT -> stats.copy(thriftCount = stats.thriftCount + 1)
        }
    }

    /** 非法入参统一收口：榜单留空，落 Failed，不抛异常。 */
    private fun fail(
        reason: WeightReason,
        mark: WeightMark,
        hint: String,
        code: Int,
        scheme: WeightScheme,
        requestedK: Int,
    ): WeightResolution {
        lastMark = mark
        lastHint = hint
        reasonCode = code
        state = WeightResolution(
            reason = reason,
            messageKey = hint,
            adviceKey = "flexweight-advice-check-input",
            resolved = false,
            scheme = scheme,
            topK = requestedK,
            effectiveK = 0,
            rows = emptyList(),
            topRows = emptyList(),
            evenWeight = weightEven(scheme),
            wearWeight = weightWear(scheme),
            averageTotal = 0.0,
            reasonCode = code,
        )
        configured = true
        stage = WeightStage.Failed
        return state
    }

    private fun onReset(): WeightResolution {
        state = WeightResolution(
            reason = WeightReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            scheme = WeightScheme.BALANCED,
            topK = 0,
            effectiveK = 0,
            rows = emptyList(),
            topRows = emptyList(),
            evenWeight = 0.0,
            wearWeight = 0.0,
            averageTotal = 0.0,
            reasonCode = 0,
        )
        configured = false
        stage = WeightStage.Empty
        reasonCode = 0
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_EMPTY_LIST = 1
        const val CODE_INVALID_K = 3
        const val CODE_INVALID_ITEM = 4
        const val CODE_CLAMPED = 5

        const val SCORE_FULL = 100.0

        const val BALANCED_EVEN = 0.5
        const val BALANCED_WEAR = 0.5
        const val THRIFT_EVEN = 0.3
        const val THRIFT_WEAR = 0.7
    }
}
