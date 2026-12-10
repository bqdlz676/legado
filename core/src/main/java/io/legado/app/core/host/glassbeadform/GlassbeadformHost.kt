package io.legado.app.core.host.glassbeadform

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 料坯形制推算宿主。
 * 主线：原始三元组进 → 校验兜底 → 球壳几何衡算 → 不可变结果快照出。
 * 纯函数迁移器：同一份输入重复调用结果一致（幂等），不持有跨调用可变外部状态。
 */
class GlassbeadformHost {

    private val stats = GlassbeadformStats()

    /** 只读累计计数快照；接线观测走这里，不直接改 Host 内部。 */
    val snapshot: GlassbeadformStats
        get() = stats

    /**
     * 由料团重、壁厚、外径推算可吹容积、需料量与成器直径。
     * 校验顺序固定为：有限性 → 正负 → 区间 → 几何相容 → 除零保护；
     * 每一步只报最先命中的错误码，便于定位是哪一项入参出问题。
     */
    fun calc(input: FormInput): FormResult {
        stats.recordEvent()

        // 料团重：NaN/Inf 必须最先拦截——任何数值比较在 NaN 上都会静默失败。
        if (!input.massG.isFinite()) {
            return fail(FormCode.ERR_MASS_NAN, "料团重为非有限数", GlassbeadformStats.RejectKind.NAN)
        }
        if (input.massG <= 0.0) {
            return fail(FormCode.ERR_MASS_NONPOS, "料团重必须为正数", GlassbeadformStats.RejectKind.RANGE)
        }
        if (input.massG < FormBounds.MASS_MIN || input.massG > FormBounds.MASS_MAX) {
            return fail(FormCode.ERR_MASS_RANGE, "料团重越出可行区间", GlassbeadformStats.RejectKind.RANGE)
        }

        // 壁厚：同时是壳体积与成器直径反推的除数，零或负值先接住。
        if (!input.wallMm.isFinite()) {
            return fail(FormCode.ERR_WALL_NAN, "壁厚为非有限数", GlassbeadformStats.RejectKind.NAN)
        }
        if (input.wallMm <= 0.0) {
            return fail(FormCode.ERR_WALL_NONPOS, "壁厚必须为正数", GlassbeadformStats.RejectKind.DIV_ZERO)
        }
        if (input.wallMm < FormBounds.WALL_MIN || input.wallMm > FormBounds.WALL_MAX) {
            return fail(FormCode.ERR_WALL_RANGE, "壁厚越出可行区间", GlassbeadformStats.RejectKind.RANGE)
        }

        // 外径：内腔半径由外径减壁厚得到，外径本身必须为正且在区间内。
        if (!input.diameterMm.isFinite()) {
            return fail(FormCode.ERR_DIAM_NAN, "直径为非有限数", GlassbeadformStats.RejectKind.NAN)
        }
        if (input.diameterMm <= 0.0) {
            return fail(FormCode.ERR_DIAM_NONPOS, "直径必须为正数", GlassbeadformStats.RejectKind.RANGE)
        }
        if (input.diameterMm < FormBounds.DIAM_MIN || input.diameterMm > FormBounds.DIAM_MAX) {
            return fail(FormCode.ERR_DIAM_RANGE, "直径越出可行区间", GlassbeadformStats.RejectKind.RANGE)
        }

        // 几何相容：壁厚不小于外径时内腔半径非正，球壳模型不成立。
        if (input.wallMm >= input.diameterMm) {
            return fail(FormCode.ERR_WALL_GE_DIAM, "壁厚不小于外径，内腔非正", GlassbeadformStats.RejectKind.GEOMETRY)
        }

        val outerR = input.diameterMm / 2.0
        val innerR = outerR - input.wallMm
        if (innerR < FormBounds.INNER_RADIUS_MIN) {
            return fail(FormCode.ERR_WALL_GE_DIAM, "内半径小于兜底下限", GlassbeadformStats.RejectKind.GEOMETRY)
        }

        // 可吹容积：按球壳内腔折算，mm³ 换算 cm³ 除以 1000；
        // 适用条件：料坯吹成近球状器型；扁瓶、盘口等异形口径由壳层另行折算。
        val innerVolumeMm3 = sphereVolumeMm3(innerR)
        val blowVolumeCm3 = innerVolumeMm3 / 1000.0

        // 需料量：外球与内球之间的壳体积乘琉璃密度；
        // 密度取中值 2.5 g/cm³，配方偏差造成的料量误差由容差档另行吸收。
        val shellVolumeMm3 = sphereVolumeMm3(outerR) - innerVolumeMm3
        val shellVolumeCm3 = shellVolumeMm3 / 1000.0
        val neededMassG = FormBounds.GLASS_DENSITY * shellVolumeCm3
        val supplyMarginG = input.massG - neededMassG

        // 内腔截面积 mm²：挑料开口与吹气口径参考，按内圆面积折算。
        val crossSectionMm2 = circleAreaMm2(innerR)
        // 外球表面积 mm²：挂料与散热面积估算参考。
        val outerSurfaceMm2 = sphereSurfaceMm2(outerR)

        // 壁厚比：判断薄壁近似是否成立；薄壁下壳体积≈表面积×壁厚。
        val wallRatio = input.wallMm / outerR
        val thinWallOk = wallRatio <= FormBounds.THIN_WALL_RATIO

        // 裕度比例：供料相对需料量的富余/缺口；需料量为正时才折算，否则落零。
        val marginRatio = if (neededMassG > 0.0) supplyMarginG / neededMassG else 0.0
        val supplyGrade = supplyGradeOf(marginRatio)
        // 风险标记：薄壁近似不成立或供料偏紧时置位，提示排料工序复核。
        val riskFlag = !thinWallOk || marginRatio <= FormBounds.MARGIN_SHORT

        // 成器直径反推：玻璃料体积 Vg = 料重/密度；薄壁近似 R = sqrt(Vg/(4πt))。
        // 为什么用近似：精确解是三次方程，吹制料坯估算只需要工程量级；
        // 适用条件 t/R ≤ 0.2，超出时结果仍给出，但 thinWallOk 置 false 提示近似。
        val divisor = 4.0 * PI * input.wallMm
        if (divisor <= 0.0) {
            // 二次除零保护：壁厚已在上文判正，此处仅防浮点极端值，正常路径不触发。
            return fail(FormCode.ERR_DIV_ZERO, "反推直径分母为零", GlassbeadformStats.RejectKind.DIV_ZERO)
        }
        val glassVolumeMm3 = input.massG / FormBounds.GLASS_DENSITY * 1000.0
        val finishedR = sqrt(glassVolumeMm3 / divisor)
        val finishedDiameterMm = 2.0 * finishedR

        stats.recordValid(thinWallOk, supplyMarginG < 0.0, supplyGrade)
        return FormResult(
            FormCode.OK.code,
            "计算完成",
            blowVolumeCm3,
            innerR,
            crossSectionMm2,
            outerSurfaceMm2,
            shellVolumeCm3,
            neededMassG,
            supplyMarginG,
            marginRatio,
            supplyGrade.label,
            finishedDiameterMm,
            wallRatio,
            thinWallOk,
            riskFlag,
            true
        )
    }

    /** 裕度比例分档：左闭右开口径由阈值常量收口，边界值归入适中档。 */
    private fun supplyGradeOf(ratio: Double): SupplyGrade {
        return when {
            ratio >= FormBounds.MARGIN_SURPLUS -> SupplyGrade.SURPLUS
            ratio <= FormBounds.MARGIN_SHORT -> SupplyGrade.SHORT
            else -> SupplyGrade.BALANCED
        }
    }

    /**
     * 批量口径：逐条独立推算，单条失败不拖累其余条目。
     * 适用条件：排料台账一次录入多件料坯；结果顺序与入参顺序一一对应。
     */
    fun batchCalc(inputs: List<FormInput>): List<FormResult> {
        return inputs.map { calc(it) }
    }

    /**
     * 结果一句话摘要；供日志与台账展示，不参与计算。
     * 拒入条目只回错误说明，不拼接兜底数值，避免误读为真实器型口径。
     */
    fun describe(result: FormResult): String {
        if (!result.valid) {
            return "拒入：${result.message}"
        }
        return "可吹 ${result.blowVolumeCm3} cm³，需料 ${result.neededMassG} g，" +
            "成器直径 ${result.finishedDiameterMm} mm，供料${result.supplyGrade}"
    }

    /** 球体积 mm³；半径为正时调用，负值不在本函数内兜底（校验已收口）。 */
    private fun sphereVolumeMm3(radiusMm: Double): Double {
        return 4.0 / 3.0 * PI * radiusMm.pow(3.0)
    }

    /** 内腔截面积 mm²；内半径已由校验保证为正。 */
    private fun circleAreaMm2(radiusMm: Double): Double {
        return PI * radiusMm.pow(2.0)
    }

    /** 外球表面积 mm²；供挂料面积与散热估算参考。 */
    private fun sphereSurfaceMm2(radiusMm: Double): Double {
        return 4.0 * PI * radiusMm.pow(2.0)
    }

    /** 统一拒入出口：错误码与兜底数值在此装配，保证失败路径字段类型非空。 */
    private fun fail(code: FormCode, message: String, kind: GlassbeadformStats.RejectKind): FormResult {
        stats.recordRejected(kind)
        return FormResult(
            code.code,
            message,
            0.0,
            0.0,
            0.0,
            0.0,
            0.0,
            0.0,
            0.0,
            0.0,
            SupplyGrade.BALANCED.label,
            FormBounds.FALLBACK_DIAM,
            0.0,
            false,
            false,
            false
        )
    }
}
