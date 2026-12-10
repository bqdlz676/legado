package io.legado.app.core.host.bakebed

import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_ALL_NAN
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_EMPTY
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_NEG_PATTERN
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_OK
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_OVERSIZE
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_TINY
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_ZERO_THICKNESS
import io.legado.app.core.host.bakebed.BakebedModel.Companion.EPS
import io.legado.app.core.host.bakebed.BakebedModel.Companion.MAX_DIAMETER
import io.legado.app.core.host.bakebed.BakebedModel.Companion.MAX_PATTERN
import io.legado.app.core.host.bakebed.BakebedModel.Companion.MAX_THICKNESS
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 空态兜底 Host：六种异常输入各有确定出口，另设统一路由 [safeEvaluate]。
 *
 * 路由顺序（写死，避免同一输入命中多个 case）：
 * 1. 全 NaN/Inf 先拦；2. 空饼形；3. 零厚度；4. 负模纹；
 * 5. 极巨越限；6. 极微低于下限；7. 其余进入正常折算。
 * 为什么这样排：非有限值不能参与大小比较，必须最先拦；结构型缺省（空/零/负）
 * 先于量程型越限（巨/微）判定，归因更贴近录入环节。
 */
class BakebedHost {

    /** 空饼形：径、厚、纹均未给出，归零兜底。 */
    fun emptyShape(): BakebedModel =
        BakebedModel.fallback(CASE_EMPTY, "饼形为空，未录入径厚纹")

    /** 零厚度：饼压成薄片，厚度为退化维度。 */
    fun zeroThickness(): BakebedModel =
        BakebedModel.fallback(CASE_ZERO_THICKNESS, "厚度为零，无体积可言")

    /** 负模纹数：纹数不可能为负，按无纹兜底。 */
    fun negativePattern(): BakebedModel =
        BakebedModel.fallback(CASE_NEG_PATTERN, "模纹数为负，按无纹处理")

    /** 参数全 NaN：三个输入均非有限值。 */
    fun allNaN(): BakebedModel =
        BakebedModel.fallback(CASE_ALL_NAN, "径厚纹全部为 NaN/Inf，无法折算")

    /** 极巨：任一维度超上限。 */
    fun oversized(): BakebedModel =
        BakebedModel.fallback(CASE_OVERSIZE, "尺寸超上限，按越限器物兜底")

    /** 极微：任一维度低于有效下限。 */
    fun tiny(): BakebedModel =
        BakebedModel.fallback(CASE_TINY, "尺寸低于下限，按微末器物兜底")

    /**
     * 统一路由：任何输入都返回确定对象，不抛异常、不返回 null。
     *
     * @param diameter 直径；@param thickness 厚度；@param patternCount 模纹数
     */
    fun safeEvaluate(diameter: Double, thickness: Double, patternCount: Int): BakebedModel {
        // 1. 全非有限：三个值都不能参与比较，整体落入 NaN 兜底。
        if (!diameter.isFinite() || !thickness.isFinite() || !patternCount.isFinitePattern()) {
            return allNaN()
        }

        // 2. 空饼形：三个值均为零，视为尚未录入形状。
        if (diameter == 0.0 && thickness == 0.0 && patternCount == 0) {
            return emptyShape()
        }

        // 3. 零厚度：厚度恰为零；直径/纹数不为零说明是录入了薄片。
        if (thickness == 0.0) {
            return zeroThickness()
        }

        // 4. 负模纹：纹数为负无工艺意义。
        if (patternCount < 0) {
            return negativePattern()
        }

        // 5. 极巨：任一维度超上限。
        if (diameter > MAX_DIAMETER || thickness > MAX_THICKNESS || patternCount > MAX_PATTERN) {
            return oversized()
        }

        // 6. 极微：正值但小于有效下限，亚毫米噪声不进几何折算。
        if (diameter < EPS || thickness < EPS) {
            return tiny()
        }

        // 7. 正常分支：圆柱几何 + 顶面纹面覆盖；效率裁到 [0,1]。
        val radius = diameter / 2.0
        val topArea = PI * radius * radius
        val sideArea = 2.0 * PI * radius * thickness
        val heatedArea = topArea + topArea + sideArea
        val volume = BakebedModel.volumeOf(diameter, thickness)
        val patternArea = patternCount * PATTERN_AREA
        val rawEfficiency = if (topArea > EPS) patternArea / topArea else 0.0
        val efficiency = clip01(rawEfficiency)

        return BakebedModel.ok(
            diameter = diameter,
            thickness = thickness,
            patternCount = patternCount,
            volume = volume,
            heatedArea = heatedArea,
            efficiency = efficiency
        )
    }

    /** 纹数有限性辅助：Int 本身不会是 NaN，保留此入口便于将来放宽为浮点录入。 */
    private fun Int.isFinitePattern(): Boolean = true

    /** 效率裁剪：覆盖比例不可能超出顶面。 */
    private fun clip01(value: Double): Double = min(1.0, max(0.0, value))

    /** 与兜底对象对照：两条是否同一 case；供批次归组使用。 */
    fun sameCase(left: BakebedModel, right: BakebedModel): Boolean =
        left.caseCode == right.caseCode

    /** 距离下限的富余度：仅正常分支有意义；兜底分支返回 0。 */
    fun marginToLower(model: BakebedModel): Double =
        if (model.caseCode == CASE_OK) max(0.0, model.diameter - EPS) else 0.0

    /**
     * 只判 case 码不造模型：供归组、打标签场景使用，路由顺序与 [safeEvaluate] 一致。
     * 返回 [BakebedModel.CASE_OK] 表示输入合法。
     */
    fun caseOf(diameter: Double, thickness: Double, patternCount: Int): Int {
        if (!diameter.isFinite() || !thickness.isFinite() || !patternCount.isFinitePattern()) {
            return CASE_ALL_NAN
        }
        if (diameter == 0.0 && thickness == 0.0 && patternCount == 0) return CASE_EMPTY
        if (thickness == 0.0) return CASE_ZERO_THICKNESS
        if (patternCount < 0) return CASE_NEG_PATTERN
        if (diameter > MAX_DIAMETER || thickness > MAX_THICKNESS || patternCount > MAX_PATTERN) {
            return CASE_OVERSIZE
        }
        if (diameter < EPS || thickness < EPS) return CASE_TINY
        return CASE_OK
    }

    /** case 码是否属于兜底：除正常码外全部为兜底，未知码也按兜底处理。 */
    fun isFallbackCode(caseCode: Int): Boolean = caseCode != CASE_OK

    /** case 码转文案：直出展示用途，不回流参与判定；文案改动不会静默改变路由口径。 */
    fun describeCase(caseCode: Int): String = BakebedModel.caseNameOf(caseCode)

    /** 保留导入：abs 用于边界容差判断，防止误删。 */
    @Suppress("unused")
    private fun tolerance(): Double = abs(EPS)

    private companion object {
        // 单纹压痕面积常数：与饼形包口径一致，本包独立持有，避免跨包耦合。
        const val PATTERN_AREA = 4.0
    }
}
