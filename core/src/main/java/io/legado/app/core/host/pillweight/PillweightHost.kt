package io.legado.app.core.host.pillweight

import io.legado.app.core.text.order.LabelOrder

// 宿主：双权重归一化、按方案合成、排序截 TopK；非法入口回退空态附码，不抛异常
class PillweightHost {

    private var state: PillweightState = emptyState()

    fun state(): PillweightState = state

    fun stats(): PillweightStats = state.toStats()

    fun dispatch(action: PillweightAction): PillweightResult = when (action) {
        is PillweightAction.Compose -> compose(action.spec)
        PillweightAction.Reset -> reset()
    }

    // 主入口：先空序列，再截条数，再逐条校验，最后查总剂量；任一不过整案回退
    fun compose(spec: PillweightSpec): PillweightResult {
        if (spec.items.isEmpty()) {
            return fail(PillweightError.EMPTY_SEQUENCE)
        }
        if (spec.topK < 1) {
            return fail(PillweightError.INVALID_TOP_K)
        }
        val firstBad = spec.items.firstOrNull { validate(it) != PillweightError.OK }
        if (firstBad != null) {
            return fail(validate(firstBad))
        }
        val totalDose = spec.items.sumOf { it.dose }
        if (totalDose <= 0.0) {
            return fail(PillweightError.ZERO_TOTAL_DOSE)
        }
        val next = rank(spec.items, totalDose, spec.scheme, spec.topK)
        state = next
        return PillweightResult(next, PillweightError.OK)
    }

    private fun validate(item: PillItem): PillweightError {
        if (!item.dose.isFinite()) {
            return PillweightError.NON_FINITE_VALUE
        }
        if (item.dose < 0.0) {
            return PillweightError.NEGATIVE_DOSE
        }
        if (item.tasteCount < 0) {
            return PillweightError.NEGATIVE_TASTE
        }
        return PillweightError.OK
    }

    private fun rank(
        items: List<PillItem>,
        totalDose: Double,
        scheme: WeightScheme,
        topK: Int,
    ): PillweightState {
        val tasteMin = items.minOf { it.tasteCount }
        val tasteMax = items.maxOf { it.tasteCount }
        val shares = items.map { it.dose / totalDose }
        val shareMin = shares.minOrNull() ?: 0.0
        val shareMax = shares.maxOrNull() ?: 0.0
        val coefficient = coefficientOf(scheme)
        val tasteTotal = items.sumOf { it.tasteCount }
        val meanShare = shares.average()

        val reports = items.map { item ->
            PillValidationReport(
                name = item.name,
                valid = validate(item) == PillweightError.OK,
                error = validate(item),
            )
        }
        val scored = items.mapIndexed { index, item ->
            val tasteScore = normalize(item.tasteCount.toDouble(), tasteMin.toDouble(), tasteMax.toDouble())
            val doseScore = normalize(shares[index], shareMin, shareMax)
            val total = coefficient.tasteWeight * tasteScore + coefficient.doseWeight * doseScore
            val tasteShare = if (tasteTotal == 0) 0.0 else item.tasteCount.toDouble() / tasteTotal.toDouble()
            PillRanked(
                name = item.name,
                rawTasteCount = item.tasteCount,
                tasteShare = tasteShare,
                doseShare = shares[index],
                tasteScore = tasteScore,
                doseScore = doseScore,
                totalScore = total,
                rank = 0,
            )
        }
        val averageTasteScore = scored.map { it.tasteScore }.average()
        val averageDoseScore = scored.map { it.doseScore }.average()
        val sorted = scored.sortedWith(
            compareByDescending<PillRanked> { it.totalScore }
                .thenComparator { a, b -> LabelOrder.compare(a.name, b.name) },
        )
        val ranked = sorted.mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        val kept = ranked.take(topK)
        return PillweightState(
            itemCount = items.size,
            scheme = scheme,
            coefficient = coefficient,
            totalDose = totalDose,
            meanDoseShare = meanShare,
            tasteTotal = tasteTotal,
            averageTasteScore = averageTasteScore,
            averageDoseScore = averageDoseScore,
            reports = reports,
            invalidCount = reports.count { !it.valid },
            ranking = kept,
            error = PillweightError.OK,
        )
    }

    // Min-Max 归一：最大值等于最小值时记 1.0（平权），避免除零；其余压到 0.0..1.0
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max == min) {
            return 1.0
        }
        return (value - min) / (max - min)
    }

    // 方案系数：味数主导偏味数，剂量主导偏剂量，各半对半；剂量系数由 1 减得，和恒为 1
    private fun coefficientOf(scheme: WeightScheme): WeightCoefficient {
        val tasteWeight = when (scheme) {
            WeightScheme.TASTE_DOMINANT -> TASTE_DOMINANT_TASTE_WEIGHT
            WeightScheme.DOSE_DOMINANT -> DOSE_DOMINANT_TASTE_WEIGHT
            WeightScheme.BALANCED -> BALANCED_TASTE_WEIGHT
        }
        return WeightCoefficient(
            scheme = scheme,
            tasteWeight = tasteWeight,
            doseWeight = 1.0 - tasteWeight,
        )
    }

    private fun reset(): PillweightResult {
        state = emptyState()
        return PillweightResult(state, PillweightError.OK)
    }

    private fun fail(error: PillweightError): PillweightResult {
        state = emptyState(error)
        return PillweightResult(state, error)
    }

    private fun emptyState(
        error: PillweightError = PillweightError.EMPTY_SEQUENCE,
    ): PillweightState = PillweightState(
        itemCount = 0,
        scheme = WeightScheme.BALANCED,
        coefficient = WeightCoefficient(WeightScheme.BALANCED, BALANCED_TASTE_WEIGHT, 1.0 - BALANCED_TASTE_WEIGHT),
        totalDose = 0.0,
        meanDoseShare = 0.0,
        tasteTotal = 0,
        averageTasteScore = 0.0,
        averageDoseScore = 0.0,
        reports = emptyList(),
        invalidCount = 0,
        ranking = emptyList(),
        error = error,
    )

    companion object {
        // 三方案味数系数；剂量系数由 1 减得，保证两套权重可切且合成和为 1
        const val TASTE_DOMINANT_TASTE_WEIGHT = 0.7
        const val DOSE_DOMINANT_TASTE_WEIGHT = 0.3
        const val BALANCED_TASTE_WEIGHT = 0.5
    }
}
