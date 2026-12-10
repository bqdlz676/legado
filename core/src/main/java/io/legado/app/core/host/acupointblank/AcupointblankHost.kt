package io.legado.app.core.host.acupointblank

import kotlin.math.abs

// 宿主：六类输入逐一归类、逐值清洗、剂量兜底；任何分支都返回确定对象，不抛异常、不留 null
class AcupointblankHost {

    private var state: BlankState = emptyState()

    fun state(): BlankState = state

    fun stats(): AcupointblankStats = state.toStats()

    fun dispatch(action: AcupointblankAction): BlankResult = when (action) {
        is AcupointblankAction.Inspect -> inspect(action.spec)
        AcupointblankAction.Reset -> reset()
    }

    // 主入口：归类、逐值清洗、剂量报告三步独立；清洗结果由条目汇总成 normalized 序列
    fun inspect(spec: BlankSpec): BlankResult {
        val sample = spec.sample
        val kind = classify(sample)
        val entries = buildEntries(sample.values)
        val normalized = entries.map { it.cleaned }
        val doseReport = buildDoseReport(sample.dose, kind)
        val fallback = if (doseReport.reason == DoseReason.OK) sample.dose else DEFAULT_DOSE
        val finiteCount = sample.values.count { it.isFinite() }
        val next = BlankState(
            kind = kind,
            sampleSize = sample.values.size,
            normalized = normalized,
            entries = entries,
            nanCount = entries.count { it.flag == ValueFlag.NAN },
            hugeCount = entries.count { it.flag == ValueFlag.HUGE },
            tinyCount = entries.count { it.flag == ValueFlag.TINY },
            zeroCount = entries.count { it.flag == ValueFlag.ZERO },
            finiteCount = finiteCount,
            nonFiniteCount = sample.values.size - finiteCount,
            normalizedMin = normalized.minOrNull() ?: 0.0,
            normalizedMax = normalized.maxOrNull() ?: 0.0,
            normalizedRange = (normalized.maxOrNull() ?: 0.0) - (normalized.minOrNull() ?: 0.0),
            distinctCount = normalized.distinct().size,
            entryCount = entries.size,
            doseReport = doseReport,
            fallbackDose = fallback,
            error = BlankError.OK,
        )
        state = next
        return BlankResult(next, BlankError.OK)
    }

    // 归类顺序写死：空序列 → 零剂量 → 全 NaN → 单候 → 极巨 → 极微 → 正常
    // 前置类先吞掉后续判断，例如单条 NaN 归全 NaN 而不是单候，保证同输入归类唯一
    private fun classify(sample: BlankSample): BlankKind {
        if (sample.values.isEmpty()) {
            return BlankKind.EMPTY_SEQUENCE
        }
        if (doseIsZero(sample.dose)) {
            return BlankKind.ZERO_DOSE
        }
        if (sample.values.all { it.isNaN() }) {
            return BlankKind.ALL_NAN
        }
        if (sample.values.size == 1) {
            return BlankKind.SINGLE_READING
        }
        if (sample.values.any { isHuge(it) }) {
            return BlankKind.EXTREME_HUGE
        }
        if (sample.values.any { isTiny(it) }) {
            return BlankKind.EXTREME_TINY
        }
        return BlankKind.NORMAL
    }

    // 逐值建档：先打标记再清洗，标记与清洗口径同源，避免两处阈值不一致
    private fun buildEntries(values: List<Double>): List<CleanEntry> = values.map { value ->
        val flag = flagOf(value)
        CleanEntry(
            original = value,
            cleaned = clean(value),
            flag = flag,
        )
    }

    // 零剂量判定：必须有限且恰为 0.0；NaN 剂量不算零剂量，归入非有限回退
    private fun doseIsZero(dose: Double): Boolean = dose.isFinite() && dose == 0.0

    // 极巨判定：非有限值（无穷）或绝对值达到阈值；归类与清洗共用同一判定，避免阈值两套
    private fun isHuge(value: Double): Boolean = !value.isFinite() || abs(value) >= HUGE

    // 极微判定：非零且绝对值不超过阈值；零值单列，不并入极微
    private fun isTiny(value: Double): Boolean = value != 0.0 && abs(value) <= TINY

    // 单值标记顺序：NaN → 极巨（含无穷）→ 零值 → 极微 → 正常；零值不并入极微
    private fun flagOf(value: Double): ValueFlag = when {
        value.isNaN() -> ValueFlag.NAN
        isHuge(value) -> ValueFlag.HUGE
        value == 0.0 -> ValueFlag.ZERO
        isTiny(value) -> ValueFlag.TINY
        else -> ValueFlag.NORMAL
    }

    // 序列清洗：NaN 换 0.0；无穷与越巨夹到 ±HUGE；极微与零值保留原值
    private fun clean(value: Double): Double = when {
        value.isNaN() -> 0.0
        isHuge(value) -> if (value > 0) HUGE else -HUGE
        else -> value
    }

    // 剂量报告：非有限值先回退；零剂量与全 NaN 两案按归类回退；其余原样保留
    private fun buildDoseReport(dose: Double, kind: BlankKind): DoseReport {
        val finite = dose.isFinite()
        val reason = when {
            !finite -> DoseReason.NON_FINITE
            kind == BlankKind.ZERO_DOSE -> DoseReason.ZERO_DOSE_FALLBACK
            kind == BlankKind.ALL_NAN -> DoseReason.ALL_NAN_FALLBACK
            else -> DoseReason.OK
        }
        return DoseReport(raw = dose, finite = finite, reason = reason)
    }

    private fun reset(): BlankResult {
        state = emptyState()
        return BlankResult(state, BlankError.OK)
    }

    private fun emptyState(): BlankState = BlankState(
        kind = BlankKind.EMPTY_SEQUENCE,
        sampleSize = 0,
        normalized = emptyList(),
        entries = emptyList(),
        nanCount = 0,
        hugeCount = 0,
        tinyCount = 0,
        zeroCount = 0,
        finiteCount = 0,
        nonFiniteCount = 0,
        normalizedMin = 0.0,
        normalizedMax = 0.0,
        normalizedRange = 0.0,
        distinctCount = 0,
        entryCount = 0,
        doseReport = DoseReport(DEFAULT_DOSE, finite = true, reason = DoseReason.OK),
        fallbackDose = DEFAULT_DOSE,
        error = BlankError.OK,
    )

    companion object {
        // 极巨阈值：绝对值达到即夹；极微阈值：非零且绝对值不超过即标极微；默认剂量 0.0
        const val HUGE = 1e15
        const val TINY = 1e-12
        const val DEFAULT_DOSE = 0.0
    }
}
