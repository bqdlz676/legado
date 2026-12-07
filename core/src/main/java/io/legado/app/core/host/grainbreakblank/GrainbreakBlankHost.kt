package io.legado.app.core.host.grainbreakblank

import kotlin.math.PI

/**
 * 六种兜底宿主：先按写死的优先级分类，再给每类一组确定出参。
 * 为什么优先级要写死：同一输入可能同时踩中多条规则（如负转速也低于下限），
 * 分类次序固定后，重复承接同一参数必然得到同一结果（幂等），测试按此次序断言。
 */
class GrainbreakBlankHost {

    private var handledCount: Int = 0
    private var recoveredCount: Int = 0
    private var failedCount: Int = 0
    private var caseCounts: Array<Int> = Array(7) { 0 }
    private var lastOutcome: GrainbreakBlankOutcome = emptyOutcome()

    /** 入口：承接一组形制参数；六类非法形态全部收敛到 Degraded，不向外抛异常。 */
    fun handle(spec: GrainbreakBlankSpec): GrainbreakBlankState {
        val case = classify(spec)
        val outcome = outcomeFor(case, spec)
        handledCount += 1
        caseCounts[case.code] += 1
        lastOutcome = outcome
        return when (case) {
            GrainbreakBlankCase.OK -> GrainbreakBlankState.Ready(outcome)
            else -> {
                recoveredCount += 1
                GrainbreakBlankState.Degraded(outcome)
            }
        }
    }

    /**
     * 分类次序：NaN → 空盘 → 零层 → 负转速 → 超上限 → 低于下限 → 正常。
     * NaN 必须最先判：NaN 参与大小比较恒为 false，后置会漏判成极微或正常。
     */
    private fun classify(spec: GrainbreakBlankSpec): GrainbreakBlankCase {
        if (spec.diameterMm.isNaN() || spec.layerThicknessMm.isNaN() || spec.rotationRpm.isNaN()) {
            return GrainbreakBlankCase.ALL_NAN
        }
        if (spec.diameterMm <= 0.0) {
            return GrainbreakBlankCase.EMPTY_DISK
        }
        if (spec.layerThicknessMm == 0.0) {
            return GrainbreakBlankCase.ZERO_LAYER
        }
        if (spec.rotationRpm < 0.0) {
            return GrainbreakBlankCase.NEGATIVE_RPM
        }
        if (spec.diameterMm > BLANK_DIAMETER_MAX_MM ||
            spec.layerThicknessMm > BLANK_LAYER_MAX_MM ||
            spec.rotationRpm > BLANK_RPM_MAX
        ) {
            return GrainbreakBlankCase.OVER_MAX
        }
        if (spec.diameterMm < BLANK_DIAMETER_MIN_MM ||
            spec.layerThicknessMm < BLANK_LAYER_MIN_MM ||
            spec.rotationRpm < BLANK_RPM_MIN
        ) {
            return GrainbreakBlankCase.UNDER_MIN
        }
        return GrainbreakBlankCase.OK
    }

    /** 按类别出确定结果：断料类退零值；越界类给标定参考量；正常类按形制公式折算。 */
    private fun outcomeFor(case: GrainbreakBlankCase, spec: GrainbreakBlankSpec): GrainbreakBlankOutcome {
        val kind = referenceKind(case)
        return when (case) {
            GrainbreakBlankCase.EMPTY_DISK -> GrainbreakBlankOutcome(
                caseCode = case.code,
                caseLabel = case.label,
                handled = true,
                capacityIndex = 0.0,
                batchKg = 0.0,
                powerKw = 0.0,
                referenceKind = kind,
                note = "砻盘为空，无持料面，退零值"
            )
            GrainbreakBlankCase.ZERO_LAYER -> GrainbreakBlankOutcome(
                caseCode = case.code,
                caseLabel = case.label,
                handled = true,
                capacityIndex = 0.0,
                batchKg = 0.0,
                powerKw = 0.0,
                referenceKind = kind,
                note = "谷层厚为零，料流断开，退零值"
            )
            GrainbreakBlankCase.NEGATIVE_RPM -> GrainbreakBlankOutcome(
                caseCode = case.code,
                caseLabel = case.label,
                handled = true,
                capacityIndex = 0.0,
                batchKg = 0.0,
                powerKw = 0.0,
                referenceKind = kind,
                note = "转速为负，转向非法，退零值"
            )
            GrainbreakBlankCase.ALL_NAN -> GrainbreakBlankOutcome(
                caseCode = case.code,
                caseLabel = case.label,
                handled = true,
                capacityIndex = 0.0,
                batchKg = 0.0,
                powerKw = 0.0,
                referenceKind = kind,
                note = "参数含非数值，无法折算，退零值"
            )
            GrainbreakBlankCase.OVER_MAX -> GrainbreakBlankOutcome(
                caseCode = case.code,
                caseLabel = case.label,
                handled = true,
                capacityIndex = REF_CAPACITY_MAX,
                batchKg = REF_BATCH_MAX,
                powerKw = REF_POWER_MAX,
                referenceKind = kind,
                note = "超上限，按标定上限参考量兜底"
            )
            GrainbreakBlankCase.UNDER_MIN -> GrainbreakBlankOutcome(
                caseCode = case.code,
                caseLabel = case.label,
                handled = true,
                capacityIndex = REF_CAPACITY_MIN,
                batchKg = REF_BATCH_MIN,
                powerKw = REF_POWER_MIN,
                referenceKind = kind,
                note = "低于下限，按标定下限参考量兜底"
            )
            GrainbreakBlankCase.OK -> computeNormal(spec)
        }
    }

    /** 参考类型：断料类零值兜底，越界类分别取标定上/下限参考，正常类为公式折算。 */
    private fun referenceKind(case: GrainbreakBlankCase): String {
        return when (case) {
            GrainbreakBlankCase.EMPTY_DISK,
            GrainbreakBlankCase.ZERO_LAYER,
            GrainbreakBlankCase.NEGATIVE_RPM,
            GrainbreakBlankCase.ALL_NAN -> "零值兜底"
            GrainbreakBlankCase.OVER_MAX -> "标定上限参考"
            GrainbreakBlankCase.UNDER_MIN -> "标定下限参考"
            GrainbreakBlankCase.OK -> "正常折算"
        }
    }

    /** 正常形制折算：与砻盘形制包同一套物理口径，包内自洽，不跨包引用。 */
    private fun computeNormal(spec: GrainbreakBlankSpec): GrainbreakBlankOutcome {
        val radiusM = spec.diameterMm / 2000.0
        val areaM2 = PI * radiusM * radiusM
        val rimSpeedMps = PI * (spec.diameterMm / 1000.0) * spec.rotationRpm / 60.0
        val capacityIndex = areaM2 * rimSpeedMps / spec.layerThicknessMm
        val areaMm2 = areaM2 * 1_000_000.0
        val volumeCm3 = areaMm2 * spec.layerThicknessMm / 1000.0
        val batchKg = volumeCm3 * 0.56 * 0.82 / 1000.0
        val torqueNm = batchKg * radiusM * 9.81
        val omegaRadPerSec = spec.rotationRpm * 2.0 * PI / 60.0
        val powerKw = torqueNm * omegaRadPerSec / 1000.0 / 0.85 * 1.25
        return GrainbreakBlankOutcome(
            caseCode = GrainbreakBlankCase.OK.code,
            caseLabel = GrainbreakBlankCase.OK.label,
            handled = true,
            capacityIndex = capacityIndex,
            batchKg = batchKg,
            powerKw = powerKw,
            referenceKind = "正常折算",
            note = "参数在合法区间，正常折算"
        )
    }

    /** 最近一次承接结果；未承接时返回确定空结果，对外不出现 null。 */
    fun latest(): GrainbreakBlankOutcome = lastOutcome

    /** 累计承接条数。 */
    fun sampleCount(): Int = handledCount

    /** 生成统计快照；六类情形分别计数，便于复盘兜底主要落在哪一类。 */
    fun stats(): GrainbreakBlankStats = GrainbreakBlankStats(
        samples = handledCount,
        recoveredSamples = recoveredCount,
        failedSamples = failedCount,
        emptyDisk = caseCounts[GrainbreakBlankCase.EMPTY_DISK.code],
        zeroLayer = caseCounts[GrainbreakBlankCase.ZERO_LAYER.code],
        negativeRpm = caseCounts[GrainbreakBlankCase.NEGATIVE_RPM.code],
        allNaN = caseCounts[GrainbreakBlankCase.ALL_NAN.code],
        overMax = caseCounts[GrainbreakBlankCase.OVER_MAX.code],
        underMin = caseCounts[GrainbreakBlankCase.UNDER_MIN.code]
    )

    /** 复位：计数清零，最近结果退回确定空结果；重复调用结果一致。 */
    fun reset() {
        handledCount = 0
        recoveredCount = 0
        failedCount = 0
        caseCounts = Array(7) { 0 }
        lastOutcome = emptyOutcome()
    }

    private fun emptyOutcome(): GrainbreakBlankOutcome = GrainbreakBlankOutcome(
        caseCode = GrainbreakBlankCase.OK.code,
        caseLabel = GrainbreakBlankCase.OK.label,
        handled = false,
        capacityIndex = 0.0,
        batchKg = 0.0,
        powerKw = 0.0,
        referenceKind = "尚无入参",
        note = "尚无入参"
    )
}
