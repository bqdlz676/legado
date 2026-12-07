package io.legado.app.core.host.teacakeform

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 茶形规格推导主机：校验入参 → 算体积/密度 → 给茶水比、展开面积、耐泡次、注水量与紧密度档。
 *
 * 判定口径：
 * 1. 先探 NaN，再探零值/负值，最后探软界与硬界；顺序写死是为了同一组坏输入永远落同一错误码，
 *    单测可以按码精确断言，不会因分支顺序漂移。
 * 2. 非法输入返回 valid=false 的确定结果，不抛异常；计算只在合法分支内执行。
 * 3. 全部公式为纯函数推演，不取系统时钟，便于 JVM 直测与幂等复算。
 */
class TeacakeformHost {

    /** 最近一次解析结论，不可变对象；外部只读，重算时整体替换。 */
    var state: FormResult = FormResult.initial()
        private set

    /** 入口：解析一份规格，写入 state 并返回同一结果。重复调用同一入参结果一致（幂等）。 */
    fun resolve(input: FormInput): FormResult {
        val reason = validate(input)
        val result = if (reason == FormReason.OK) {
            compute(input)
        } else {
            FormResult(
                reason = reason,
                ratio = 0.0,
                areaMm2 = 0.0,
                brewCount = 0,
                density = 0.0,
                waterMl = 0.0,
                tier = CompactTier.UNKNOWN,
                valid = false,
                note = describe(reason),
            )
        }
        state = result
        return result
    }

    /** 批量解析：逐条独立归因，单条非法不拖垮整批；返回顺序与入参一致。 */
    fun resolveList(inputs: List<FormInput>): List<FormResult> = inputs.map { resolve(it) }

    /**
     * 校验顺序：NaN → 硬界 → 软界/零负。
     * 为什么 NaN 排最前：NaN 与任何数比较都为 false，若先比大小会漏判，落进错误的非法码。
     */
    private fun validate(input: FormInput): FormReason {
        if (input.diameterMm.isNaN()) return FormReason.DIAMETER_NAN
        if (input.thicknessMm.isNaN()) return FormReason.THICKNESS_NAN
        if (input.teaGrams.isNaN()) return FormReason.TEA_NAN

        if (abs(input.diameterMm) > FormBounds.DIAMETER_HARD) return FormReason.OUT_OF_RANGE
        if (abs(input.thicknessMm) > FormBounds.THICKNESS_HARD) return FormReason.OUT_OF_RANGE
        if (abs(input.teaGrams) > FormBounds.TEA_HARD) return FormReason.OUT_OF_RANGE

        if (input.diameterMm < FormBounds.DIAMETER_MIN) return FormReason.DIAMETER_INVALID
        if (input.thicknessMm < FormBounds.THICKNESS_MIN) return FormReason.THICKNESS_INVALID
        if (input.teaGrams == 0.0) return FormReason.TEA_ZERO
        if (input.teaGrams < 0.0) return FormReason.TEA_INVALID
        if (input.diameterMm > FormBounds.DIAMETER_MAX) return FormReason.DIAMETER_INVALID
        if (input.thicknessMm > FormBounds.THICKNESS_MAX) return FormReason.THICKNESS_INVALID
        if (input.teaGrams > FormBounds.TEA_MAX) return FormReason.TEA_INVALID
        return FormReason.OK
    }

    /** 合法分支：体积 → 密度 → 面积 → 茶水比 → 注水量 → 耐泡次 → 紧密度档，逐级推算。 */
    private fun compute(input: FormInput): FormResult {
        val radius = input.diameterMm / 2.0
        val volumeMm3 = PI * radius * radius * input.thicknessMm
        val density = input.teaGrams / (volumeMm3 / 1000.0)

        val area = when (input.kind) {
            // 饼茶压紧成型：展开面积取侧壁加上下两面，与紧压实体表面一致。
            FormKind.CAKE -> PI * input.diameterMm * input.thicknessMm + 2.0 * PI * radius * radius
            // 散茶无压侧壁：只摊成单层薄片，按单面投影圆面积计，不重复加侧面。
            FormKind.LOOSE -> PI * radius * radius
        }

        val baseRatio = if (input.kind == FormKind.CAKE) 18.0 else 15.0
        // 密度越高茶体越紧，浸出越慢，每克多配水；修正量按 1 g/cm³ 一档收敛，避免小密度差放大比例。
        val ratio = clampRatio(baseRatio * (1.0 + (density - 1.0) / 8.0))

        // 总注水量 = 茶水比 × 投茶量；比单给比例更贴近前端“出汤多少毫升”的直接需求。
        val waterMl = ratio * input.teaGrams

        val baseBrew = if (input.kind == FormKind.CAKE) 7 else 5
        // 耐泡次随紧密度上浮：密度每高 1 g/cm³ 加一泡，散茶基数低一档；上下夹住物理合理区间。
        val brewRaw = baseBrew + ((density - 1.0).coerceAtLeast(0.0)).roundToInt()
        val brewCount = brewRaw.coerceIn(FormBounds.BREW_MIN, FormBounds.BREW_MAX)

        val tier = tierOf(density)

        return FormResult(
            reason = FormReason.OK,
            ratio = ratio,
            areaMm2 = area,
            brewCount = brewCount,
            density = density,
            waterMl = waterMl,
            tier = tier,
            valid = true,
            note = "规格合法，按${if (input.kind == FormKind.CAKE) "饼茶" else "散茶"}口径推导",
        )
    }

    /** 茶水比夹在合理区间：低于 12 味浓苦涩，高于 30 味薄水淡，两端都不符合功夫茶常规。 */
    private fun clampRatio(value: Double): Double =
        value.coerceIn(FormBounds.RATIO_MIN, FormBounds.RATIO_MAX)

    /** 紧密度档：低密度偏松、高密度偏紧，中间档为 MEDIUM；分界值写在 FormBounds 便于调整。 */
    private fun tierOf(density: Double): CompactTier = when {
        density < FormBounds.DENSITY_LOOSE -> CompactTier.LOOSE
        density > FormBounds.DENSITY_COMPACT -> CompactTier.COMPACT
        else -> CompactTier.MEDIUM
    }

    /** 茶水比档：浓（<15）/ 适中（15–22）/ 淡（>22），供 Stats 分档计数。 */
    fun ratioBand(ratio: Double): String = when {
        ratio < 15.0 -> "浓"
        ratio <= 22.0 -> "适中"
        else -> "淡"
    }

    /** 耐泡档：少（≤5）/ 中（6–9）/ 多（≥10），与 brewCount 的物理区间对齐。 */
    fun brewBand(brewCount: Int): String = when {
        brewCount <= 5 -> "少"
        brewCount <= 9 -> "中"
        else -> "多"
    }

    /** 错误码到人读说明：note 只做提示，归因一律以 reason 枚举为准。 */
    private fun describe(reason: FormReason): String = when (reason) {
        FormReason.OK -> "合法"
        FormReason.DIAMETER_NAN -> "直径不是数字"
        FormReason.DIAMETER_INVALID -> "直径越界或为负"
        FormReason.THICKNESS_NAN -> "厚度不是数字"
        FormReason.THICKNESS_INVALID -> "厚度越界或为负"
        FormReason.TEA_NAN -> "投茶量不是数字"
        FormReason.TEA_ZERO -> "投茶量为零"
        FormReason.TEA_INVALID -> "投茶量越界或为负"
        FormReason.OUT_OF_RANGE -> "数值超出物理硬界"
    }
}
