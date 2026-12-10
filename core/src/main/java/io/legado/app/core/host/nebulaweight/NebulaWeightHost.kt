package io.legado.app.core.host.nebulaweight

/**
 * 双权重排序宿主。
 * 流程：批内 min-max 归一化 → 按方案权重合成总分 → 总分降序、id 升序兜底 → 截取 TopK。
 * 为什么先归一化再加权：时长与峰值量纲不同，不归一化直接加权会让量大的一轴独大。
 */
class NebulaWeightHost {

    /** 对一批事件排序；非法入参返回带错误码的确定 Ranked 对象，不抛异常。 */
    fun rank(
        events: List<NebulaEventRaw>,
        scheme: NebulaScheme,
        topK: Int
    ): NebulaWeightState {
        if (events.isEmpty()) {
            return NebulaWeightState.Ranked(
                events = emptyList(),
                scheme = scheme,
                topK = topK,
                errorCode = NebulaWeightErrors.EMPTY,
                message = messageOf(NebulaWeightErrors.EMPTY)
            )
        }

        // 非有限值会污染 min-max 区间，必须先于归一化拦下。
        val nonFinite = events.any { !isFinite(it.durationSec) || !isFinite(it.peak) }
        if (nonFinite) {
            return NebulaWeightState.Ranked(
                events = emptyList(),
                scheme = scheme,
                topK = topK,
                errorCode = NebulaWeightErrors.NON_FINITE,
                message = messageOf(NebulaWeightErrors.NON_FINITE)
            )
        }

        // 负值在物理上不成立，直接判非法；零值合法，可作为时长或峰值的下限。
        val illegal = events.any { it.durationSec < 0.0 || it.peak < 0.0 }
        if (illegal) {
            return NebulaWeightState.Ranked(
                events = emptyList(),
                scheme = scheme,
                topK = topK,
                errorCode = NebulaWeightErrors.ILLEGAL_VALUE,
                message = messageOf(NebulaWeightErrors.ILLEGAL_VALUE)
            )
        }

        val durNorm = normalize(events.map { it.durationSec })
        val peakNorm = normalize(events.map { it.peak })
        val scored = events.indices.map { index ->
            val durationScore = scheme.durationWeight * durNorm[index]
            val peakScore = scheme.peakWeight * peakNorm[index]
            NebulaRankedEvent(
                id = events[index].id,
                durationSec = events[index].durationSec,
                peak = events[index].peak,
                durationScore = durationScore,
                peakScore = peakScore,
                totalScore = durationScore + peakScore,
                rank = 0
            )
        }
        // 总分降序为主键；并列时按 id 升序兜底，保证同输入多次排序结果一致。
        val sorted = scored
            .sortedWith(compareByDescending<NebulaRankedEvent> { it.totalScore }.thenBy { it.id })
            .mapIndexed { index, event -> event.copy(rank = index + 1) }
        val limited = if (topK <= 0) sorted else sorted.take(topK)
        return NebulaWeightState.Ranked(
            events = limited,
            scheme = scheme,
            topK = topK,
            errorCode = NebulaWeightErrors.OK,
            message = messageOf(NebulaWeightErrors.OK)
        )
    }

    /** 成绩区间：最高分、最低分与头名断层差；不足两名时断层差记零。 */
    fun scoreRange(events: List<NebulaEventRaw>, scheme: NebulaScheme): NebulaScoreRange {
        val state = rank(events, scheme, 0)
        if (state !is NebulaWeightState.Ranked || state.events.isEmpty()) {
            return NebulaScoreRange(0.0, 0.0, 0.0, 0)
        }
        val scores = state.events.map { it.totalScore }
        val topGap = if (scores.size >= 2) scores[0] - scores[1] else 0.0
        val maxScore = scores.maxOrNull() ?: 0.0
        val minScore = scores.minOrNull() ?: 0.0
        return NebulaScoreRange(
            maxScore = maxScore,
            minScore = minScore,
            topGap = topGap,
            eventCount = scores.size
        )
    }

    /** 两方案对照：分别排序后按事件 id 对齐名次，差额写进 Flip 记录。 */
    fun compareSchemes(events: List<NebulaEventRaw>): List<NebulaSchemeFlip> {
        val dur = rank(events, NebulaScheme.DURATION_FIRST, 0) as? NebulaWeightState.Ranked
        val peak = rank(events, NebulaScheme.PEAK_FIRST, 0) as? NebulaWeightState.Ranked
        if (dur == null || peak == null || dur.errorCode != NebulaWeightErrors.OK) {
            return emptyList()
        }
        val peakRank = peak.events.associate { it.id to it.rank }
        return dur.events.map { event ->
            val peakRankValue = peakRank[event.id] ?: 0
            NebulaSchemeFlip(
                id = event.id,
                rankDurationFirst = event.rank,
                rankPeakFirst = peakRankValue,
                rankDelta = peakRankValue - event.rank
            )
        }
    }

    /** 逐事件贡献分解：分项占比之和为一；总分为零时两项占比记零。 */
    fun summarizeEvents(events: List<NebulaEventRaw>, scheme: NebulaScheme): List<NebulaEventSummary> {
        val state = rank(events, scheme, 0)
        if (state !is NebulaWeightState.Ranked) {
            return emptyList()
        }
        return state.events.map { event ->
            val durationRatio = if (event.totalScore > 1.0e-12) event.durationScore / event.totalScore else 0.0
            val peakRatio = if (event.totalScore > 1.0e-12) event.peakScore / event.totalScore else 0.0
            NebulaEventSummary(
                id = event.id,
                durationRatio = durationRatio,
                peakRatio = peakRatio,
                totalScore = event.totalScore
            )
        }
    }

    /** 单事件预检：有限且非负，供调用方在批量排序前先过滤坏样本。 */
    fun isValidEvent(event: NebulaEventRaw): Boolean {
        return isFinite(event.durationSec) && isFinite(event.peak) &&
            event.durationSec >= 0.0 && event.peak >= 0.0
    }

    /** 有效 TopK：K 非正时回退为全量，K 超条数时收敛到批内条数。 */
    fun effectiveTopK(requested: Int, eventCount: Int): Int {
        if (eventCount <= 0) {
            return 0
        }
        if (requested <= 0) {
            return eventCount
        }
        return minOf(requested, eventCount)
    }

    /** min-max 归一化：区间近零时全部记零，平权处理而不是除零发散。 */
    private fun normalize(values: List<Double>): List<Double> {
        val min = values.minOrNull() ?: return emptyList()
        val max = values.maxOrNull() ?: return emptyList()
        if (max - min <= 1.0e-12) {
            return values.map { 0.0 }
        }
        return values.map { (it - min) / (max - min) }
    }

    private fun isFinite(x: Double): Boolean = !x.isNaN() && !x.isInfinite()

    private fun messageOf(code: Int): String = when (code) {
        NebulaWeightErrors.OK -> "排序完成"
        NebulaWeightErrors.EMPTY -> "事件列表为空"
        NebulaWeightErrors.ILLEGAL_VALUE -> "存在负时长或负峰值"
        NebulaWeightErrors.NON_FINITE -> "存在 NaN 或无穷值"
        else -> "未知错误"
    }
}
