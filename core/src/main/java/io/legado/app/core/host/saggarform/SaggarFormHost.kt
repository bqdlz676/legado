package io.legado.app.core.host.saggarform

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.isFinite
import kotlin.math.isNaN
import kotlin.math.max
import kotlin.math.min

/**
 * 匣钵形制测算执行层：负责入参校验、几何折算、层数上限与热容估算。
 * 设计约束：所有非法入参走错误码分支，返回确定对象；不抛异常、不返回 null。
 * 适用条件：同材质、同口径的直筒匣钵；堆叠层数按高度与壁厚双限取小值。
 */
class SaggarFormHost {

    /**
     * 主入口：由入参模型测算形制。
     * 为什么先判有限值：NaN 参与大小比较恒为 false，若先判正负会漏网，必须前置拦截。
     */
    fun analyze(input: SaggarFormInput): SaggarFormResult {
        val d = input.diameterMm
        val h = input.heightMm
        val w = input.wallMm

        // 第一道闸：NaN 或无穷大一律判 3 号错误码，避免污染容积与热容计算。
        if (!d.isFinite() || !h.isFinite() || !w.isFinite()) {
            return fail(SaggarFormCode.NON_FINITE, "含非有限值（NaN 或无穷大）", d, h, w)
        }

        // 第二道闸：直径、高度必须为正；壁厚不允许为负；高度必须抵得住壁厚。
        if (d <= 0.0 || h <= 0.0 || w < 0.0 || h <= w) {
            return fail(SaggarFormCode.NON_POSITIVE, "尺寸非正或高度不抵壁厚", d, h, w)
        }

        val outerRadius = d / 2.0

        // 第三道闸：壁厚不得厚于外半径，否则内壁半径非正，几何上不成立。
        if (w >= outerRadius) {
            return fail(SaggarFormCode.WALL_TOO_THICK, "壁厚不小于外半径，内腔无法成形", d, h, w)
        }

        // 第四道闸：任一项超安全上限判 4 号错误码，防止极端值进入堆叠与统计。
        if (d > SaggarFormConst.MAX_DIAMETER_MM ||
            h > SaggarFormConst.MAX_HEIGHT_MM ||
            w > SaggarFormConst.MAX_WALL_MM
        ) {
            return fail(SaggarFormCode.OUT_OF_RANGE, "尺寸超出安全上限", d, h, w)
        }

        // 内腔半径 = 外半径减壁厚；侧壁双侧都扣壁厚，口径为外径故半径方向只扣一次。
        val innerRadius = outerRadius - w
        // 内腔高度 = 外高减底厚；口沿敞口不另扣，适用条件为无底盖合烧的直筒钵。
        val innerHeight = h - w

        // 内腔容积：圆柱公式 π r² h；用于估算单钵可装坯件的体积。
        val volumeMm3 = PI * innerRadius * innerRadius * innerHeight

        // 外廓圆柱体积：含壁与底，是材料体积折算的包络。
        val outerVolumeMm3 = PI * outerRadius * outerRadius * h
        // 材料体积 = 外廓圆柱体积减内腔体积；含侧壁与钵底，是热容折算的实体部分。
        val materialVolumeMm3 = outerVolumeMm3 - volumeMm3

        // 壁厚比：壁厚占外半径的比例，用于判断钵体偏厚还是偏薄，仅作注记。
        val wallRatio = w / outerRadius

        // 热容：材料毫米立方折立方厘米，乘密度得质量，再乘比热；单位为相对热容量。
        val heatCapacity = materialVolumeMm3 / SaggarFormConst.MM3_PER_CM3 *
            SaggarFormConst.BODY_DENSITY * SaggarFormConst.SPECIFIC_HEAT

        // 按高度限层：窑内堆高除单钵高，向下取整；不足一层不计入。
        val tierByHeight = floor(SaggarFormConst.MAX_STACK_HEIGHT_MM / h).toInt()
        // 按结构限层：壁厚乘系数折算可承叠层数；壁厚越薄，下部钵体承重余量越小。
        val tierByLoad = floor(w * SaggarFormConst.LOAD_FACTOR).toInt()
        // 层数上限取两限之小，并兜底不为负；任一限不足一层则单层为零。
        val tierCap = max(0, min(tierByHeight, tierByLoad))

        return SaggarFormResult(
            code = SaggarFormCode.OK,
            message = "测算有效",
            diameterMm = d,
            heightMm = h,
            wallMm = w,
            innerRadiusMm = innerRadius,
            innerHeightMm = innerHeight,
            outerVolumeMm3 = outerVolumeMm3,
            materialVolumeMm3 = materialVolumeMm3,
            volumeMm3 = volumeMm3,
            wallRatio = wallRatio,
            tierByHeight = tierByHeight,
            tierByLoad = tierByLoad,
            tierCap = tierCap,
            heatCapacity = heatCapacity
        )
    }

    /** 便捷重载：直接传三件尺寸，内部仍走同一校验与折算链路，保证两条入口口径一致。 */
    fun analyze(diameterMm: Double, heightMm: Double, wallMm: Double): SaggarFormResult {
        return analyze(SaggarFormInput(diameterMm, heightMm, wallMm))
    }

    /** 批量测算：保留入参顺序，非法条目以错误码结果返回，不中断整批。 */
    fun analyzeAll(inputs: List<SaggarFormInput>): List<SaggarFormResult> {
        return inputs.map { analyze(it) }
    }

    /**
     * 入参体检：返回问题说明列表；空列表表示可进入测算。
     * 为什么单列体检：供上层在批量测算前预判，不改变 analyze 的错误码口径。
     */
    fun validate(input: SaggarFormInput): List<String> {
        val issues = mutableListOf<String>()
        if (!input.diameterMm.isFinite() || !input.heightMm.isFinite() || !input.wallMm.isFinite()) {
            issues.add("存在 NaN 或无穷大")
        }
        if (input.diameterMm <= 0.0) issues.add("直径非正")
        if (input.heightMm <= 0.0) issues.add("高度非正")
        if (input.wallMm < 0.0) issues.add("壁厚为负")
        if (input.heightMm <= input.wallMm) issues.add("高度不抵壁厚")
        if (input.wallMm >= input.diameterMm / 2.0) issues.add("壁厚不小于外半径")
        return issues
    }

    /** 判断结果是否有效：供统计层分拣合法与非法条目，口径与 code=0 保持一致。 */
    fun isValid(result: SaggarFormResult): Boolean {
        return result.code == SaggarFormCode.OK
    }

    /**
     * 估算单钵可装坯件数：内腔容积除假定单件体积，向下取整。
     * 适用条件：坯件尺寸均一、留有余量；异形件不在此口径内。非法结果返回零。
     */
    fun estimatePieceCount(result: SaggarFormResult): Int {
        if (!isValid(result)) return 0
        return floor(result.volumeMm3 / SaggarFormConst.PIECE_VOLUME_MM3).toInt()
    }

    /**
     * 两件测算对比装坯容积：a 大于 b 返回 1，小于返回 -1，相等返回 0。
     * 为什么用容积而不是外径：外径大不一定内腔大，壁厚差异会改变可装量。
     */
    fun compareByVolume(a: SaggarFormResult, b: SaggarFormResult): Int {
        return when {
            a.volumeMm3 > b.volumeMm3 -> 1
            a.volumeMm3 < b.volumeMm3 -> -1
            else -> 0
        }
    }

    /** 把可能为 NaN 的尺寸归一为有限兜底值；用于空态展示，不回写测算结果。 */
    fun safeDouble(value: Double, fallback: Double): Double {
        return if (value.isNaN() || !value.isFinite()) fallback else value
    }

    /**
     * 错误码分支统一构造：几何与数值字段给兜底零值，避免下游解包时遇到未定义状态。
     * @param code 错误码，含义见模型注释；@param message 中文说明；其余为原始入参留痕。
     */
    private fun fail(code: Int, message: String, d: Double, h: Double, w: Double): SaggarFormResult {
        return SaggarFormResult(
            code = code,
            message = message,
            diameterMm = d,
            heightMm = h,
            wallMm = w,
            innerRadiusMm = 0.0,
            innerHeightMm = 0.0,
            outerVolumeMm3 = 0.0,
            materialVolumeMm3 = 0.0,
            volumeMm3 = 0.0,
            wallRatio = 0.0,
            tierByHeight = 0,
            tierByLoad = 0,
            tierCap = 0,
            heatCapacity = 0.0
        )
    }
}
