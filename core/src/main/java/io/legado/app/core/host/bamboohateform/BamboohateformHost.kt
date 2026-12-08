package io.legado.app.core.host.bamboohateform

import kotlin.math.isFinite

/**
 * 笠面形制推算 Host：接收 [FormInput]，先做有限性与区间校验，
 * 合法再走 [FormGeometry] 推算。任何非法入参都返回带错误码的 [FormResult]，
 * 不抛异常、不返回 null；除零路径在模型层已用乘法替代，此处不再设防二次。
 */
class BamboohateformHost {

    /** 主入口：按笠径→笠高→竹骨数的顺序校验，先报错的字段优先落码，便于上游定位。 */
    fun evaluate(input: FormInput): FormResult {
        val diameter = input.diameter
        val height = input.height
        val ribs = input.ribs

        if (!diameter.isFinite()) {
            // NaN 或 ±Inf 无法参与几何推算，先挡下，避免把非有限值带进 sqrt / 面积公式。
            return fail(FormLimits.CODE_DIAMETER_NOT_FINITE, "笠径非有限值", input)
        }
        if (diameter < FormLimits.DIAMETER_MIN || diameter > FormLimits.DIAMETER_MAX) {
            // 越界笠径不做钳制（形制注记要如实标注不合规范），交上游决定是否兜底。
            return fail(FormLimits.CODE_DIAMETER_OUT_OF_RANGE, "笠径超出合理区间", input)
        }
        if (!height.isFinite() || height < FormLimits.HEIGHT_MIN || height > FormLimits.HEIGHT_MAX) {
            // 笠高与笠径同属几何骨架：非有限或越界都判非法，理由同笠径。
            return fail(FormLimits.CODE_HEIGHT_INVALID, "笠高非法或越界", input)
        }
        if (ribs < FormLimits.RIBS_MIN || ribs > FormLimits.RIBS_MAX) {
            // 竹骨数是整数根，区间外的根数会导致骨架疏密失当，直接判非法。
            return fail(FormLimits.CODE_RIBS_INVALID, "竹骨数越界", input)
        }

        val radius = diameter / 2.0
        val slant = FormGeometry.slantLength(radius, height)
        val area = FormGeometry.arcArea(radius, slant)
        val strip = FormGeometry.stripLength(ribs, slant, radius, FormLimits.WEAVE_RINGS)

        return FormResult(
            ok = true,
            errorCode = FormLimits.CODE_OK,
            errorMessage = "",
            diameter = diameter,
            height = height,
            ribs = ribs,
            slantLength = slant,
            arcArea = area,
            stripLength = strip,
            shieldRadius = radius
        )
    }

    /** 批量推算：逐条独立判定，单条非法不影响其余条目，返回与入参同序的结果列表。 */
    fun evaluateAll(inputs: List<FormInput>): List<FormResult> {
        return inputs.map { evaluate(it) }
    }

    /** 笠面分档：只对合法笠径落档；非法入参退回小笠，避免上游拿到空枚举。 */
    fun sizeClass(result: FormResult): FormSizeClass {
        if (!result.ok) {
            return FormSizeClass.SMALL
        }
        return FormSizeClass.byDiameter(result.diameter)
    }

    /**
     * 两笠对照：先比遮蔽面积，面积持平再比用料（用料少者占优）。
     * 任一非法则胜者记空串、差值为 0，保证对照对象本身确定可用。
     */
    fun compare(firstId: String, a: FormResult, secondId: String, b: FormResult): FormComparison {
        if (!a.ok || !b.ok) {
            return FormComparison(firstId, secondId, 0.0, 0.0, "")
        }
        val areaGap = a.arcArea - b.arcArea
        val stripGap = a.stripLength - b.stripLength
        val winner = when {
            a.arcArea > b.arcArea -> firstId
            b.arcArea > a.arcArea -> secondId
            a.stripLength <= b.stripLength -> firstId
            else -> secondId
        }
        return FormComparison(firstId, secondId, areaGap, stripGap, winner)
    }

    /** 兜底错误对象：数值字段置 0，保留原始入参便于回溯；全程不抛异常。 */
    private fun fail(code: Int, message: String, input: FormInput): FormResult {
        return FormResult(
            ok = false,
            errorCode = code,
            errorMessage = message,
            diameter = input.diameter,
            height = input.height,
            ribs = input.ribs,
            slantLength = 0.0,
            arcArea = 0.0,
            stripLength = 0.0,
            shieldRadius = 0.0
        )
    }
}
