package io.legado.app.core.host.cakeform

import io.legado.app.core.host.cakeform.CakeformModel.Companion.CODE_DIAMETER
import io.legado.app.core.host.cakeform.CakeformModel.Companion.CODE_OK
import io.legado.app.core.host.cakeform.CakeformModel.Companion.CODE_PATTERN
import io.legado.app.core.host.cakeform.CakeformModel.Companion.CODE_THICKNESS
import io.legado.app.core.host.cakeform.CakeformModel.Companion.EPS
import io.legado.app.core.host.cakeform.CakeformModel.Companion.MAX_DIAMETER
import io.legado.app.core.host.cakeform.CakeformModel.Companion.MAX_PATTERN
import io.legado.app.core.host.cakeform.CakeformModel.Companion.MAX_THICKNESS
import io.legado.app.core.host.cakeform.CakeformModel.Companion.PATTERN_AREA
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.minOf

/**
 * 饼形折算 Host：接收径、厚、纹数，返回 [CakeformModel]。
 *
 * 设计约束（为什么这样分层）：
 * - 越界一律返回带错误码的兜底对象，不抛异常；上层排序、汇总可以无条件遍历，
 *   不会因为单个坏样本打断整批流程。
 * - 校验先于几何计算：任何派生量都在输入合法后才计算，避免 NaN 沿体积/面积链式传播。
 */
class CakeformHost {

    /**
     * 主入口：折算一只饼。
     *
     * @param diameter 饼直径（毫米），须为有限正数且不超上限
     * @param thickness 饼厚度（毫米），同上
     * @param patternCount 顶面模纹数，须为有限非负整数且不超上限
     * @return 折算结果；越界时 code 标注首个出错维度，派生量归零
     */
    fun evaluate(diameter: Double, thickness: Double, patternCount: Int): CakeformModel {
        // 先收集错误码：三个维度独立校验，避免修一个漏一个；返回首个非 0 码便于定位。
        val diameterCode = checkDiameter(diameter)
        val thicknessCode = checkThickness(thickness)
        val patternCode = checkPattern(patternCount)

        val firstBad = when {
            diameterCode != CODE_OK -> diameterCode
            thicknessCode != CODE_OK -> thicknessCode
            patternCode != CODE_OK -> patternCode
            else -> CODE_OK
        }
        if (firstBad != CODE_OK) {
            return CakeformModel.fallback(firstBad, explain(firstBad))
        }

        // 几何折算：圆柱模型。半径取直径一半；体积 πr²h；侧壁 2πrh。
        val radius = diameter / 2.0
        val topArea = CakeformModel.topAreaOf(radius)
        val sideArea = sideAreaOf(radius, thickness)
        // 受热面积取顶面 + 底面 + 侧壁：底面同样贴烤面受热，侧壁按保守上限计入；
        // 适用条件是双面受热的平烤器物，单面焗烤场景需自行折半。
        val heatedArea = topArea + topArea + sideArea
        val volume = volumeOf(radius, thickness)
        // 压纹总面积 = 纹数 × 单纹面积；顶面覆盖比例再除以顶面面积，截到 [0,1]。
        val patternArea = patternCount * PATTERN_AREA
        val rawEfficiency = if (topArea > EPS) patternArea / topArea else 0.0
        val efficiency = clip01(rawEfficiency)

        return CakeformModel(
            diameter = diameter,
            thickness = thickness,
            patternCount = patternCount,
            radius = radius,
            topArea = topArea,
            sideArea = sideArea,
            heatedArea = heatedArea,
            volume = volume,
            patternArea = patternArea,
            efficiency = efficiency,
            code = CODE_OK,
            note = "ok"
        )
    }

    /** 直径校验：非有限值、非正、超上限均判越界；NaN 与 Inf 先于大小比较拦截。 */
    private fun checkDiameter(diameter: Double): Int {
        if (!diameter.isFinite()) return CODE_DIAMETER
        if (diameter <= EPS) return CODE_DIAMETER
        if (diameter > MAX_DIAMETER) return CODE_DIAMETER
        return CODE_OK
    }

    /** 厚度校验：口径与直径一致，厚度为退化维度时同样归零处理。 */
    private fun checkThickness(thickness: Double): Int {
        if (!thickness.isFinite()) return CODE_THICKNESS
        if (thickness <= EPS) return CODE_THICKNESS
        if (thickness > MAX_THICKNESS) return CODE_THICKNESS
        return CODE_OK
    }

    /** 纹数校验：负纹数无工艺意义；超上限封顶拦截，防止极值扭曲效率占比。 */
    private fun checkPattern(patternCount: Int): Int {
        if (patternCount < 0) return CODE_PATTERN
        if (patternCount > MAX_PATTERN) return CODE_PATTERN
        return CODE_OK
    }

    /** 侧壁面积：2πrh；仅在半径、厚度合法时由主入口调用。 */
    private fun sideAreaOf(radius: Double, thickness: Double): Double =
        2.0 * PI * radius * thickness

    /** 单只体积：πr²h；圆柱一阶近似，鼓肚与圆角偏差不在本层修正。 */
    private fun volumeOf(radius: Double, thickness: Double): Double =
        PI * radius * radius * thickness

    /** 效率裁剪：压纹覆盖不可能超过顶面，超过 1 按满覆盖处理；低于 0 归零。 */
    private fun clip01(value: Double): Double = min(1.0, max(0.0, value))

    /** 错误码到人话说明：note 只做注记，不参与计算，便于界面直出。 */
    private fun explain(code: Int): String = when (code) {
        CODE_DIAMETER -> "直径越界：须为有限正数且不超上限"
        CODE_THICKNESS -> "厚度越界：须为有限正数且不超上限"
        CODE_PATTERN -> "模纹数越界：须为非负且不超上限"
        else -> "未知越界"
    }

    /**
     * 同批次两只饼的体积差：供排序与对照使用；坏样本按 0 计入，不抛异常。
     * 返回正值表示左只体积更大。
     */
    fun volumeGap(left: CakeformModel, right: CakeformModel): Double =
        left.volume - right.volume

    /** 效率高低对照：返回 -1/0/1，便于批次内稳定排序；等值时按纹数次序兜底。 */
    fun compareEfficiency(left: CakeformModel, right: CakeformModel): Int = when {
        left.efficiency > right.efficiency -> 1
        left.efficiency < right.efficiency -> -1
        else -> left.patternCount.compareTo(right.patternCount)
    }

    /**
     * 幂等校验辅助：同一输入重复折算结果一致；
     * 为什么需要：批次重试、缓存回填时不允许几何值漂移，调用方可用本方法自检。
     */
    fun reevaluate(model: CakeformModel): CakeformModel =
        evaluate(model.diameter, model.thickness, model.patternCount)

    /**
     * 表面积体积比：受热面积 / 体积；比值越高说明越易熟透。
     * 适用条件：模型有效；体积为零（坏样本）时返回 0，不做除零。
     */
    fun surfaceToVolumeRatio(model: CakeformModel): Double =
        if (model.isValid && model.volume > EPS) model.heatedArea / model.volume else 0.0

    /**
     * 三维度错误码清单：便于上层一次性看到哪些维度越界。
     * 清单按直径、厚度、纹数次序排列；全有效返回空列表。
     */
    fun dimensionCodes(diameter: Double, thickness: Double, patternCount: Int): List<Int> {
        val codes = mutableListOf<Int>()
        if (checkDiameter(diameter) != CODE_OK) codes.add(CODE_DIAMETER)
        if (checkThickness(thickness) != CODE_OK) codes.add(CODE_THICKNESS)
        if (checkPattern(patternCount) != CODE_OK) codes.add(CODE_PATTERN)
        return codes
    }

    /** 纹面密度：单位顶面面积上的纹数；坏样本返回 0。 */
    fun patternDensity(model: CakeformModel): Double =
        if (model.isValid && model.topArea > EPS) model.patternCount / model.topArea else 0.0

    /** 扁实度：厚度 / 直径；比值越小越扁。坏样本返回 0，不做除零。 */
    fun flatness(model: CakeformModel): Double =
        if (model.isValid && model.diameter > EPS) model.thickness / model.diameter else 0.0

    /** 单只批量折算：逐条调用 [evaluate]，坏条目各自落码，不中断整批。 */
    fun evaluateBatch(
        diameters: List<Double>,
        thicknesses: List<Double>,
        patternCounts: List<Int>
    ): List<CakeformModel> {
        val size = minOf(diameters.size, thicknesses.size, patternCounts.size)
        return (0 until size).map { i ->
            evaluate(diameters[i], thicknesses[i], patternCounts[i])
        }
    }
}
