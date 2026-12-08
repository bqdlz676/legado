package io.legado.app.core.host.dryrack

import kotlin.math.min

/**
 * 双权重批次排序宿主（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：先剔除非法记录，再在合法批次内做 min-max 归一化；成品率越高越好，
 * 耗糖越低越好（反向归一化）；两套权重方案可切。空批、全非法都返回确定对象，不抛异常。
 * nowMs 仅入参透传，不取系统时钟。
 */
class DryRackHost {

    /** 当前排序结论（不可变，外部只读）；每次 dispatch 整份替换，上层拿不到可变内部表。 */
    var state: RankResolution = RankResolution(
        reason = RankReason.EMPTY,
        messageKey = "",
        scheme = RankScheme.BALANCED,
        k = 0,
        totalBatches = 0,
        rankedCount = 0,
        entries = emptyList(),
        topK = emptyList(),
        resolved = false,
        avgScore = 0.0,
        bestBatchId = "",
        worstBatchId = "",
        schemeLabel = RankScheme.BALANCED.label,
    )
        private set

    /** 最近一次事件的处置标记；逐分支可观测，测试按标记判定走了排名/空批/全非法哪条路径。 */
    var lastMark: RankMark = RankMark.EMPTY
        private set

    /** 最近一次可读提示码；无提示为空串；提示码只读透出供界面展示，不参与后续判定。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DryRackStats = DryRackStats.Empty
        private set

    /** 上一次使用的方案，用于累计切换次数；空表示尚未排过。 */
    private var lastScheme: RankScheme? = null

    /** 事件入口；所有排序意图经此收口，先累计事件计数再分流到排名或复位，外部不直改内部状态。 */
    fun dispatch(event: RankEvent): RankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RankEvent.Rank -> onRank(event)
            RankEvent.Reset -> onReset()
        }
    }

    private fun onRank(e: RankEvent.Rank): RankResolution {
        // 方案切换计数：与上一次不同即记一次；首次排序不记切换。
        if (lastScheme != null && lastScheme != e.scheme) {
            stats = stats.copy(schemeSwitchCount = stats.schemeSwitchCount + 1)
        }
        lastScheme = e.scheme

        val total = e.records.size
        // 合法性校验：标识非空、成品率落在 0..1 且有限、耗糖非负且有限；
        // 非法记录整条剔除，不参与归一化，避免污染 min/max 边界。
        val valid = mutableListOf<BatchRecord>()
        var invalid = 0
        for (r in e.records) {
            val idOk = r.batchId.isNotBlank()
            val yieldOk = r.yieldRate.isFinite() && r.yieldRate in 0.0..1.0
            val sugarOk = r.sugarCost.isFinite() && r.sugarCost >= 0.0
            if (idOk && yieldOk && sugarOk) {
                valid.add(r)
            } else {
                invalid += 1
            }
        }
        stats = stats.copy(
            invalidBatchCount = stats.invalidBatchCount + invalid,
            rankedBatchCount = stats.rankedBatchCount + valid.size,
        )

        // 空批或全非法：返回确定空结论，entries/topK 为空表，字段类型非空。
        if (valid.isEmpty()) {
            val reason = if (total == 0) RankReason.EMPTY else RankReason.INVALID
            val hint = if (total == 0) "dryrack-empty" else "dryrack-all-invalid"
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = if (total == 0) RankMark.EMPTY else RankMark.INVALID
            lastHint = hint
            state = RankResolution(
                reason = reason,
                messageKey = hint,
                scheme = e.scheme,
                k = e.k,
                totalBatches = total,
                rankedCount = 0,
                entries = emptyList(),
                topK = emptyList(),
                resolved = false,
                avgScore = 0.0,
                bestBatchId = "",
                worstBatchId = "",
                schemeLabel = e.scheme.label,
            )
            return state
        }

        val yieldMin = valid.minOf { it.yieldRate }
        val yieldMax = valid.maxOf { it.yieldRate }
        val sugarMin = valid.minOf { it.sugarCost }
        val sugarMax = valid.maxOf { it.sugarCost }
        // 归一化分母先判零：全批同值时取中性 0.5，避免除零，也不让同值批次互相拉偏。
        val yieldSpan = yieldMax - yieldMin
        val sugarSpan = sugarMax - sugarMin
        val wY = e.scheme.weightYield
        val wS = e.scheme.weightSugar

        val built = valid.map { r ->
            val y = if (yieldSpan > 0.0) {
                (r.yieldRate - yieldMin) / yieldSpan
            } else {
                NEUTRAL_NORM
            }
            // 耗糖反向：成本越低越好，故用 1 − 归一化成本。
            val s = if (sugarSpan > 0.0) {
                1.0 - (r.sugarCost - sugarMin) / sugarSpan
            } else {
                NEUTRAL_NORM
            }
            val yieldContrib = wY * y
            val sugarContrib = wS * s
            val score = yieldContrib + sugarContrib
            // 占比分母先判零：总分非零时按段贡献拆占比，全零段占比归零。
            val yieldShare = if (score > 0.0) yieldContrib / score else 0.0
            val sugarShare = if (score > 0.0) sugarContrib / score else 0.0
            RankEntry(
                batchId = r.batchId,
                rank = 0,
                score = score,
                yieldContrib = yieldContrib,
                sugarContrib = sugarContrib,
                yieldShare = yieldShare,
                sugarShare = sugarShare,
            )
        }

        // 排序：得分降序；同分按批次标识升序兜底，保证同输入两次排序结果一致（幂等）。
        val sorted = built.sortedWith(compareByDescending<RankEntry> { it.score }.thenBy { it.batchId })
        val entries = sorted.mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        val topSize = if (e.k > 0) min(e.k, entries.size) else 0
        val topK = if (topSize > 0) entries.subList(0, topSize) else emptyList()
        // 汇总指标：平均得分、头名与末位标识；空表一律归零/空串，不抛异常。
        val avgScore = if (entries.isNotEmpty()) entries.map { it.score }.average() else 0.0
        val bestBatchId = entries.firstOrNull()?.batchId ?: ""
        val worstBatchId = entries.lastOrNull()?.batchId ?: ""

        stats = stats.copy(rankedEventCount = stats.rankedEventCount + 1)
        lastMark = RankMark.RANKED
        lastHint = ""
        state = RankResolution(
            reason = RankReason.RANKED,
            messageKey = "dryrack-ranked",
            scheme = e.scheme,
            k = e.k,
            totalBatches = total,
            rankedCount = entries.size,
            entries = entries,
            topK = topK,
            resolved = true,
            avgScore = avgScore,
            bestBatchId = bestBatchId,
            worstBatchId = worstBatchId,
            schemeLabel = e.scheme.label,
        )
        return state
    }

    private fun onReset(): RankResolution {
        state = RankResolution(
            reason = RankReason.EMPTY,
            messageKey = "",
            scheme = RankScheme.BALANCED,
            k = 0,
            totalBatches = 0,
            rankedCount = 0,
            entries = emptyList(),
            topK = emptyList(),
            resolved = false,
            avgScore = 0.0,
            bestBatchId = "",
            worstBatchId = "",
            schemeLabel = RankScheme.BALANCED.label,
        )
        lastMark = RankMark.EMPTY
        lastHint = ""
        lastScheme = null
        return state
    }

    companion object {
        /** 归一化中性值：全批同值时成品段与耗糖段都给中性 0.5。 */
        const val NEUTRAL_NORM = 0.5

        /** 通用 min-max 归一化：跨度为零返回中性值，避免除零；供壳层复用同一口径。 */
        fun normalize(value: Double, min: Double, max: Double): Double {
            val span = max - min
            return if (span > 0.0) (value - min) / span else NEUTRAL_NORM
        }
    }
}
