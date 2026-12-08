package io.legado.app.core.host.shedform

import kotlin.math.min
import kotlin.math.tan

/**
 * 仓廒形制测算 Host：校验口径、几何换算、两仓对比与储量区间都收敛在本类。
 * 为什么不放 Model：校验失败需要组合错误码与文案，对比与区间属于行为层；
 * Model 只描述数据，保持可被序列化与跨层传递。
 * 适用条件：入参为公制米与角度；非法情形返回错误码，绝不抛异常到调用方。
 */
class ShedformHost {

    /** 主入口：整包入参测算；任何非法情形返回带错误码的 FormResult。 */
    fun analyze(input: FormInput): FormResult {
        // 第一步先拦非有限值：NaN/Inf 参与比较会全部落空，必须最先判。
        if (!isFinite(input.lengthM) || !isFinite(input.widthM) || !isFinite(input.angleDeg)) {
            return fail(FormErrorCode.NOT_FINITE, "长、宽或锥角为 NaN 或无穷大，拒绝测算")
        }
        if (!isFinite(input.safetyFactor)) {
            return fail(FormErrorCode.NOT_FINITE, "留缝系数为 NaN 或无穷大，拒绝测算")
        }
        // 显式容重若给了值就必须有限；未给值时由粮种预设兜底。
        val density = resolveDensity(input)
        if (!isFinite(density) || density <= 0.0) {
            return fail(FormErrorCode.NOT_FINITE, "容重非有限或非正，拒绝测算")
        }
        // 负值先于零值判：负尺寸在几何上不成立，不能被当成空尺寸兜底。
        if (input.lengthM < 0.0 || input.widthM < 0.0) {
            return fail(FormErrorCode.NEGATIVE_DIM, "长或宽为负，几何尺寸不成立")
        }
        if (input.lengthM == 0.0) {
            return fail(FormErrorCode.EMPTY_LENGTH, "长为 0，无法构成仓廒底面")
        }
        if (input.widthM == 0.0) {
            return fail(FormErrorCode.EMPTY_WIDTH, "宽为 0，无法构成仓廒底面")
        }
        // 锥角必须落在开区间 (0, 90)：0° 堆不成锥，≥90° 正切无意义。
        if (input.angleDeg <= 0.0 || input.angleDeg >= 90.0) {
            return fail(FormErrorCode.BAD_ANGLE, "锥角须在 0 到 90 度之间（不含端点）")
        }
        if (input.angleDeg > MAX_ANGLE) {
            return fail(FormErrorCode.BAD_ANGLE, "锥角过陡，正切接近发散，拒绝测算")
        }
        // 极巨尺寸单独设限：超出上限即判越界，避免后续乘法溢出。
        if (input.lengthM > MAX_DIMENSION || input.widthM > MAX_DIMENSION) {
            return fail(FormErrorCode.OUT_OF_RANGE, "尺寸超过安全上限 $MAX_DIMENSION 米")
        }
        // 留缝系数须在 (0,1]：超过 1 等于不扣粮隙，换算失真。
        if (input.safetyFactor <= 0.0 || input.safetyFactor > 1.0) {
            return fail(FormErrorCode.NOT_FINITE, "留缝系数须在 (0,1] 之间")
        }
        val measure = compute(input, density)
        return FormResult(FormErrorCode.OK, "测算成功", measure)
    }

    /** 便捷入口：只给长、宽、角与粮种，容重与留缝系数走默认值。 */
    fun analyze(lengthM: Double, widthM: Double, angleDeg: Double, grainType: GrainType = GrainType.WHEAT): FormResult {
        return analyze(FormInput(lengthM, widthM, angleDeg, grainType))
    }

    /**
     * 两仓对比：面积、容积、储量逐项做左减右，方向标志随差额给出。
     * 为什么差值保留正负：上层既可判大小，也能直接取差额做调拨量估算。
     */
    fun compare(left: FormMeasure, right: FormMeasure, leftLabel: String, rightLabel: String): FormComparison {
        val reserveDiff = left.effectiveReserveKg - right.effectiveReserveKg
        val tie = kotlin.math.abs(reserveDiff) < 1.0e-9
        return FormComparison(
            leftLabel = leftLabel,
            rightLabel = rightLabel,
            areaDiffM2 = left.floorAreaM2 - right.floorAreaM2,
            volumeDiffM3 = left.totalVolumeM3 - right.totalVolumeM3,
            reserveDiffKg = reserveDiff,
            leftReserveHigher = reserveDiff > 1.0e-9,
            rightReserveHigher = reserveDiff < -1.0e-9,
            tie = tie
        )
    }

    /**
     * 储量区间：按容重浮动带宽给出低高两头估计。
     * 为什么不直接堆高区间：堆高由几何决定是确定值，不确定只来自容重，
     * 所以区间只在储量方向展开，避免把几何量也算成浮动。
     */
    fun densityBand(measure: FormMeasure, spread: Double = DEFAULT_DENSITY_SPREAD): FormDensityBand {
        val safeSpread = if (isFinite(spread) && spread > 0.0 && spread < 1.0) spread else DEFAULT_DENSITY_SPREAD
        val low = measure.effectiveReserveKg * (1.0 - safeSpread)
        val high = measure.effectiveReserveKg * (1.0 + safeSpread)
        return FormDensityBand(
            densityLowKgPerM3 = measure.densityKgPerM3 * (1.0 - safeSpread),
            densityHighKgPerM3 = measure.densityKgPerM3 * (1.0 + safeSpread),
            reserveLowKg = low,
            reserveHighKg = high
        )
    }

    /**
     * 几何换算：底面 → 锥半径 → 堆高 → 柱体/锥体容积 → 有效储量。
     * 为什么锥半径取短边一半：粮堆受仓壁约束，不能越出墙线，
     * 底面能铺开的最大圆半径由较短的一边决定。
     */
    private fun compute(input: FormInput, density: Double): FormMeasure {
        val floorArea = input.lengthM * input.widthM
        val coneRadius = min(input.lengthM, input.widthM) / 2.0
        // 休止角对应的堆高：半径乘正切，角度先转弧度。
        val pileHeight = coneRadius * tan(degToRad(input.angleDeg))
        // 仓内下部为方柱段，上部收成锥顶段；锥体积按矩形底锥三分之一计。
        val columnVolume = floorArea * pileHeight
        val coneVolume = floorArea * pileHeight / 3.0
        val totalVolume = columnVolume + coneVolume
        // 有效储量 = 总容积 × 容重 × 留缝系数；留缝系数已扣除粮隙与平仓余量。
        val reserve = totalVolume * density * input.safetyFactor
        // 单位面积储量便于跨仓比较；锥体积占比反映堆形陡缓。
        val reservePerArea = if (floorArea > 0.0) reserve / floorArea else 0.0
        val coneShare = if (totalVolume > 0.0) coneVolume / totalVolume else 0.0
        // 吨为贸易常用量纲：千克除以一千，单列便于报表直接取用。
        val reserveTonnes = reserve / 1000.0
        return FormMeasure(
            lengthM = input.lengthM,
            widthM = input.widthM,
            angleDeg = input.angleDeg,
            floorAreaM2 = floorArea,
            coneRadiusM = coneRadius,
            pileHeightM = pileHeight,
            columnVolumeM3 = columnVolume,
            coneVolumeM3 = coneVolume,
            totalVolumeM3 = totalVolume,
            effectiveReserveKg = reserve,
            effectiveReserveTonnes = reserveTonnes,
            reservePerAreaKgM2 = reservePerArea,
            coneVolumeShare = coneShare,
            densityKgPerM3 = density,
            safetyFactor = input.safetyFactor
        )
    }

    /** 单位库容储量：储量除以总容积，反映每立方米堆了多少粮，便于仓间比较。 */
    fun reservePerCubicMeter(measure: FormMeasure): Double {
        if (measure.totalVolumeM3 <= 0.0) return 0.0
        return measure.effectiveReserveKg / measure.totalVolumeM3
    }

    /** 吨余缺：目标吨数减当前吨数，正数为缺口，负数为富余；目标非法记零。 */
    fun tonnageGap(measure: FormMeasure, targetTonnes: Double): Double {
        if (!isFinite(targetTonnes) || targetTonnes < 0.0) return 0.0
        return targetTonnes - measure.effectiveReserveTonnes
    }

    /** 容重口径：显式给值用显式值，未给值（NaN）回落到粮种预设。 */
    private fun resolveDensity(input: FormInput): Double {
        return if (isFinite(input.bulkDensityKgPerM3)) input.bulkDensityKgPerM3 else input.grainType.densityKgPerM3
    }

    /** 角度转弧度：kotlin.math 未提供该顶层函数，按 π/180 折算。 */
    private fun degToRad(deg: Double): Double = deg * Math.PI / 180.0

    /** 有限性判断：NaN 与正负无穷都不算有限值，统一拦在入口。 */
    private fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }

    /** 统一构造失败结果：measure 置 null，调用方凭错误码分支处理。 */
    private fun fail(code: FormErrorCode, message: String): FormResult {
        return FormResult(code, message, null)
    }
}
