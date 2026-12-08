package io.legado.app.core.host.oilpressform

import io.legado.app.core.host.oilpressform.FormSpec.Companion.BASE_FORCE_N
import io.legado.app.core.host.oilpressform.FormSpec.Companion.BASE_OIL_CONTENT
import io.legado.app.core.host.oilpressform.FormSpec.Companion.BULK_DENSITY_G_PER_ML
import io.legado.app.core.host.oilpressform.FormSpec.Companion.STANDARD_WEDGE_MM

/**
 * 榨具形制宿主：接收形制参数，做区间校验与纯函数推算，输出确定的 FormState。
 * 为什么宿主只出 State：调用方（界面层 / 统计层）只消费不可变状态，
 * 推算过程不暴露内部可变字段，保证同入参两次调用结果等值（幂等）。
 */
class OilpressformHost(private val spec: FormSpec = FormSpec.DEFAULT) {

    private var lastState: FormState = FormState.empty(0L)
    private var submissions: Int = 0
    private var validCount: Int = 0
    private var rejectedCount: Int = 0
    private var totalBatchKg: Double = 0.0
    private var bestYieldRate: Double = 0.0
    private var maxPressureKpa: Double = 0.0
    private var maxBatchKg: Double = 0.0
    private var lastError: FormError? = null

    /** 提交一组形制参数并推算。
     *  校验顺序：长 → 宽 → 楔厚 → 料层厚，先报最先越界的一项，便于作坊现场定位。
     *  越界一律返回错误状态，不抛异常；除零分支由面积 / 体积兜底错误码保护。 */
    fun submit(
        lengthMm: Double,
        widthMm: Double,
        wedgeThicknessMm: Double,
        layerThicknessMm: Double,
        nowMs: Long
    ): FormState {
        submissions += 1

        val lengthOk = inRange(lengthMm, spec.minLengthMm, spec.maxLengthMm)
        if (!lengthOk) return reject(FormError.LengthInvalid, nowMs)

        val widthOk = inRange(widthMm, spec.minWidthMm, spec.maxWidthMm)
        if (!widthOk) return reject(FormError.WidthInvalid, nowMs)

        val wedgeOk = inRange(wedgeThicknessMm, spec.minWedgeMm, spec.maxWedgeMm)
        if (!wedgeOk) return reject(FormError.WedgeInvalid, nowMs)

        val layerOk = inRange(layerThicknessMm, spec.minLayerMm, spec.maxLayerMm)
        if (!layerOk) return reject(FormError.LayerInvalid, nowMs)

        // 槽底面积：毫米² 折成厘米²（÷100）。面积为零走兜底错误码，禁止后续除法踩零。
        val areaCm2 = (lengthMm * widthMm) / 100.0
        if (areaCm2 <= 0.0) return reject(FormError.ZeroArea, nowMs)

        // 料坯体积：厘米² × 毫米 ÷ 10 = 毫升；体积为零同样兜底拦截。
        val volumeMl = areaCm2 * layerThicknessMm / 10.0
        if (volumeMl <= 0.0) return reject(FormError.ZeroVolume, nowMs)

        // 单次压榨料坯质量：体积(ml) × 散料密度(g/ml) ÷ 1000 = 千克。
        val batchKg = volumeMl * BULK_DENSITY_G_PER_ML / 1000.0

        // 压强估算：施力随楔厚与标定楔厚的比值缩放，受力面积由厘米²折成米²（÷10000）。
        // 楔厚比值夹紧在 [0.2, 2.0]，避免薄楔 / 厚楔把力推到量级之外。
        val wedgeRatio = clampDouble(wedgeThicknessMm / STANDARD_WEDGE_MM, 0.2, 2.0)
        val forceN = BASE_FORCE_N * wedgeRatio
        val areaM2 = areaCm2 / 10000.0
        val pressureKpa = forceN / areaM2 / 1000.0

        // 出油率：基准含油率 × 压紧效率。效率由楔厚比与料层厚薄比共同决定，
        // 料层越厚越难榨透，故层厚比按 100mm 为满分线折算；结果夹紧在 [0, 基准含油率]。
        val layerRatio = clampDouble(layerThicknessMm / 100.0, 0.2, 1.0)
        val efficiency = clampDouble(wedgeRatio * layerRatio, 0.0, 1.0)
        val yieldRate = clampDouble(BASE_OIL_CONTENT * efficiency, 0.0, BASE_OIL_CONTENT)

        // 估算出油质量：料坯质量 × 出油率；为压榨量口径下的派生注记，不代表实际出油。
        val oilMassKg = batchKg * yieldRate
        val band = bandOf(pressureKpa)

        val state = FormState(
            valid = true,
            error = null,
            batchVolumeMl = volumeMl,
            batchKg = batchKg,
            areaCm2 = areaCm2,
            efficiency = efficiency,
            pressureKpa = pressureKpa,
            yieldRate = yieldRate,
            oilMassKg = oilMassKg,
            band = band,
            snapshotAtMs = nowMs
        )
        recordValid(state)
        lastState = state
        return state
    }

    /** 复位：回到空态，统计计数清零。 */
    fun reset(nowMs: Long): FormState {
        submissions = 0
        validCount = 0
        rejectedCount = 0
        totalBatchKg = 0.0
        bestYieldRate = 0.0
        maxPressureKpa = 0.0
        maxBatchKg = 0.0
        lastError = null
        lastState = FormState.empty(nowMs)
        return lastState
    }

    /** 取最近一次状态；宿主未提交过时返回空态。 */
    fun current(): FormState = lastState

    /** 取当前标定副本：供界面回显合法区间，不暴露宿主内部计数。 */
    fun spec(): FormSpec = spec

    /** 取量级中文标签：状态无量级（非法）时返回空串，调用方无需判空枚举。 */
    fun bandLabel(state: FormState): String {
        val band = state.band ?: return ""
        return bandLabel(band)
    }

    /** 汇总当前统计快照。 */
    fun stats(): OilpressformStats = OilpressformStats(
        submissions = submissions,
        validCount = validCount,
        rejectedCount = rejectedCount,
        totalBatchKg = totalBatchKg,
        bestYieldRate = bestYieldRate,
        maxPressureKpa = maxPressureKpa,
        maxBatchKg = maxBatchKg,
        averageBatchKg = averageBatchKg(),
        lastError = lastError,
        snapshotAtMs = lastState.snapshotAtMs
    )

    private fun reject(error: FormError, nowMs: Long): FormState {
        rejectedCount += 1
        lastError = error
        val state = FormState.empty(nowMs).copy(error = error, valid = false)
        lastState = state
        return state
    }

    private fun recordValid(state: FormState) {
        validCount += 1
        totalBatchKg += state.batchKg
        if (state.yieldRate > bestYieldRate) bestYieldRate = state.yieldRate
        if (state.pressureKpa > maxPressureKpa) maxPressureKpa = state.pressureKpa
        if (state.batchKg > maxBatchKg) maxBatchKg = state.batchKg
        lastError = null
    }

    /** 合法条目平均料坯质量：合法提交为零时取 0.0，避免除零。 */
    private fun averageBatchKg(): Double {
        if (validCount <= 0) return 0.0
        return totalBatchKg / validCount.toDouble()
    }
}
