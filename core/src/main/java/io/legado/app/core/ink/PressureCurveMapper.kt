package io.legado.app.core.ink

import kotlin.math.pow

/**
 * 压感 → 笔宽曲线映射纯函数裁决器（core 侧纯 JVM：只做配置校验、曲线分数映射与显式钳制，
 * 不引 Android / ui 类型，不抛检查异常，所有边界进 [PressureCurveState] sealed 分支）。
 *
 * 〔口径〕同一压感 + 同一配置逐次复现同一结论，不持有可变成员、不读系统时钟。曲线四档：
 * 线性 y=x；轻压感前段更陡（指数 < 1）；重压感后段更陡（指数 > 1）；恒定忽略压感取中宽。
 * 分数随压感单调不减，禁非单调曲线。
 *
 * 〔校验顺序〕非有限值闸 → 压感区间闸 → 宽度有限 / 正宽闸 → 宽档倒挂闸 → 曲线参数闸 →
 * 曲线分数 → 边界钳制。非法输入原值随拒绝态回显，不静默夹取、不裸抛、不留空白态。
 */
object PressureCurveMapper {

    /**
     * 映射入口：压感 [pressure] 按 [config] 曲线档映射到笔宽区间。
     *
     * @param pressure 压感；须 ∈ [0,1] 且为有限值。
     * @param config 笔宽区间与曲线档配置；非法配置落 [PressureCurveState.Rejected]。
     * @return 四分支之一：内部值 [PressureCurveState.Mapped]，边界 0 / 1 分别显式钳到
     * [PressureCurveState.ClampedLow] / [PressureCurveState.ClampedHigh]，非法落 [PressureCurveState.Rejected]。
     */
    fun map(
        pressure: Double,
        config: PressureCurveConfig = PressureCurveConfig.Default,
    ): PressureCurveState {
        // 非有限值闸：NaN / ±Infinity 拒收，宽度链无法在其上保持确定性。
        if (!pressure.isFinite()) {
            return PressureCurveState.Rejected(
                reason = PressureCurveFailureReason.NON_FINITE_INPUT,
                detail = "压感非有限：pressure=$pressure，无法映射笔宽",
                pressure = pressure,
            )
        }

        // 压感区间闸：压感须 ∈ [0,1]，越界不静默钳位，随拒绝态回显原值。
        if (pressure < 0.0 || pressure > 1.0) {
            return PressureCurveState.Rejected(
                reason = PressureCurveFailureReason.PRESSURE_OUT_OF_RANGE,
                detail = "压感越界：pressure=$pressure，不在 [0,1]",
                pressure = pressure,
            )
        }

        // 配置闸：任一不合法即拒绝，原值配置不被采纳。
        val configIssue = validateConfig(config)
        if (configIssue != null) {
            return PressureCurveState.Rejected(
                reason = configIssue,
                detail = "映射配置非法：minWidth=${config.minWidth}, maxWidth=${config.maxWidth}, " +
                    "tier=${config.tier}, curveParam=${config.curveParam}",
                pressure = pressure,
            )
        }

        // 边界 0：显式钳到下限并标 ClampedLow，钳位留痕可复核。
        if (pressure == 0.0) {
            return PressureCurveState.ClampedLow(
                pressure = pressure,
                width = config.minWidth,
                tier = config.tier,
            )
        }

        // 边界 1：显式钳到上限并标 ClampedHigh，钳位留痕可复核。
        if (pressure == 1.0) {
            return PressureCurveState.ClampedHigh(
                pressure = pressure,
                width = config.maxWidth,
                tier = config.tier,
            )
        }

        val fraction = fractionFor(config.tier, pressure, config.curveParam)
        val width = config.minWidth + fraction * (config.maxWidth - config.minWidth)
        return PressureCurveState.Mapped(
            pressure = pressure,
            width = width,
            tier = config.tier,
            fraction = fraction,
        )
    }

    // ---- 内部工具 ----

    /**
     * 配置合法性：宽度有限且为正、区间不倒挂、曲线参数随档合法；返回首个命中的原因码，合法返回 `null`。
     * 校验顺序固定：有限 → 正宽 → 倒挂 → 参数，便于上层按原因码分流。
     */
    private fun validateConfig(config: PressureCurveConfig): PressureCurveFailureReason? {
        if (!config.minWidth.isFinite() || !config.maxWidth.isFinite()) {
            return PressureCurveFailureReason.CONFIG_INVALID
        }
        // 零宽 / 负宽拒绝：笔宽必须为正有限，零宽出墨不可见。
        if (config.minWidth <= 0.0 || config.maxWidth <= 0.0) {
            return PressureCurveFailureReason.CONFIG_INVALID
        }
        // 宽档倒挂拒绝：min > max 区间为空，无值可落。
        if (config.minWidth > config.maxWidth) {
            return PressureCurveFailureReason.WIDTH_RANGE_INVERTED
        }
        if (!config.curveParam.isFinite()) {
            return PressureCurveFailureReason.CONFIG_INVALID
        }
        return when (config.tier) {
            // 轻压感指数须 ∈ (0,1)：等于 1 退化为线性，≤ 0 非单调。
            CurveTier.SOFT ->
                if (config.curveParam <= 0.0 || config.curveParam >= 1.0) {
                    PressureCurveFailureReason.CONFIG_INVALID
                } else {
                    null
                }
            // 重压感指数须 > 1：等于 1 退化为线性，≤ 1 不满足后段更陡。
            CurveTier.HEAVY ->
                if (config.curveParam <= 1.0) {
                    PressureCurveFailureReason.CONFIG_INVALID
                } else {
                    null
                }
            // 线性 / 恒定档参数不参与计算，有限即可。
            CurveTier.LINEAR, CurveTier.CONSTANT -> null
        }
    }

    /**
     * 曲线分数：四档均单调不减。SOFT / HEAVY 为幂函数；LINEAR 恒等；CONSTANT 取恒定中宽分数。
     * 入参 [x] 已通过区间闸，∈ (0,1)。
     */
    private fun fractionFor(tier: CurveTier, x: Double, param: Double): Double = when (tier) {
        CurveTier.LINEAR -> x
        CurveTier.SOFT -> x.pow(param)
        CurveTier.HEAVY -> x.pow(param)
        CurveTier.CONSTANT -> PressureCurveConfig.CONSTANT_FRACTION
    }
}
