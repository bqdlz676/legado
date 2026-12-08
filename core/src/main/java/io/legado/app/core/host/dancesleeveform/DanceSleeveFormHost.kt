package io.legado.app.core.host.dancesleeveform

import io.legado.app.core.host.dancesleeveform.DanceSleeveFormCode as Code
import io.legado.app.core.host.dancesleeveform.DanceSleeveFormBounds as Bounds

/**
 * 舞姿形态 Host 层：入参校验 + 几何换算的唯一收口。
 * 设计约束：任何非法输入都返回带错误码的 [DanceSleeveFormOutput]，绝不抛异常、绝不返回 null；
 * 上游拿到对象后先看 [DanceSleeveFormOutput.ok] 再取几何量。
 */
class DanceSleeveFormHost {

    /** 双精度入口：便于脚本直接传三个实数，不必先构造 Input。 */
    fun evaluate(sleeveLen: Double, tiltDeg: Double, step: Double): DanceSleeveFormOutput =
        evaluate(DanceSleeveFormInput(sleeveLen, tiltDeg, step))

    /** 主入口：先校验三项边界，全部通过后再走几何换算。校验前置是为了让非法输入不进三角换算，避免除零与溢出。 */
    fun evaluate(input: DanceSleeveFormInput): DanceSleeveFormOutput {
        val fault = validate(input)
        if (fault != null) {
            return DanceSleeveFormOutput(
                arcLength = 0.0,
                radius = 0.0,
                followDelay = 0.0,
                code = fault.code,
                message = fault.message
            )
        }
        val arc = DanceSleeveFormMath.arcOf(input.sleeveLen, input.tiltDeg)
        val radius = DanceSleeveFormMath.radiusOf(input.sleeveLen, input.tiltDeg, input.step)
        val delay = DanceSleeveFormMath.delayOf(input.sleeveLen, input.tiltDeg, input.step)
        if (!DanceSleeveFormMath.isFinite(arc) ||
            !DanceSleeveFormMath.isFinite(radius) ||
            !DanceSleeveFormMath.isFinite(delay)
        ) {
            return DanceSleeveFormOutput(0.0, 0.0, 0.0, Code.ERR_EXTREME, "换算结果非有限值")
        }
        return DanceSleeveFormOutput(arc, radius, delay, Code.OK, "有效舞姿形态")
    }

    /**
     * 批量入口：逐条独立换算，单条失败不影响其余条目；返回顺序与输入一致。
     * 适用条件：舞队花名册逐人测算；空列表返回空表，不抛。
     */
    fun evaluateAll(inputs: List<DanceSleeveFormInput>): List<DanceSleeveFormOutput> =
        inputs.map { evaluate(it) }

    /** 校验返回首个命中的错误；全通过返回 null。校验顺序固定为 极巨 → 袖长 → 倾角 → 步距。 */
    private fun validate(input: DanceSleeveFormInput): Fault? {
        if (DanceSleeveFormMath.isExtreme(input.sleeveLen) ||
            DanceSleeveFormMath.isExtreme(input.tiltDeg) ||
            DanceSleeveFormMath.isExtreme(input.step)
        ) {
            return Fault(Code.ERR_EXTREME, "输入存在极巨值，拒绝参与几何换算")
        }
        if (DanceSleeveFormMath.isNaN(input.sleeveLen)) {
            return Fault(Code.ERR_SLEEVE, "袖长缺失（NaN）")
        }
        if (input.sleeveLen <= Bounds.SLEEVE_MIN || input.sleeveLen > Bounds.SLEEVE_MAX) {
            return Fault(Code.ERR_SLEEVE, "袖长须在 (0, ${Bounds.SLEEVE_MAX}] 厘米")
        }
        if (DanceSleeveFormMath.isNaN(input.tiltDeg)) {
            return Fault(Code.ERR_TILT, "倾角缺失（NaN）")
        }
        if (input.tiltDeg < Bounds.TILT_MIN || input.tiltDeg > Bounds.TILT_MAX) {
            return Fault(Code.ERR_TILT, "倾角须在 [${Bounds.TILT_MIN}, ${Bounds.TILT_MAX}] 度")
        }
        if (DanceSleeveFormMath.isNaN(input.step)) {
            return Fault(Code.ERR_STEP, "步距缺失（NaN）")
        }
        if (input.step < Bounds.STEP_MIN || input.step > Bounds.STEP_MAX) {
            return Fault(Code.ERR_STEP, "步距须在 [${Bounds.STEP_MIN}, ${Bounds.STEP_MAX}] 厘米")
        }
        return null
    }

    /** 兜底输入：blank 层需要一个确定的直立舞姿作为回落对象。 */
    fun fallbackInput(): DanceSleeveFormInput =
        DanceSleeveFormInput(Bounds.FALLBACK_SLEEVE, Bounds.FALLBACK_TILT, Bounds.FALLBACK_STEP)

    /** 按预设名取典型舞姿并换算；预设本身在边界内，结果必然有效。 */
    fun evaluatePreset(preset: DanceSleevePreset): DanceSleeveFormOutput =
        evaluate(preset.sleeveLen, preset.tiltDeg, preset.step)

    /** 全部预设的批量换算：供编舞菜单一次铺开三种起手式。一次取全预设，菜单不必逐个查枚举再换算。 */
    fun evaluatePresets(): List<DanceSleeveFormOutput> =
        DanceSleevePreset.entries.map { evaluatePreset(it) }

    /** 两条舞姿对比：逐项差值与综合偏差幅度，无效条目按清零几何量参与。偏差只作提示比较，无效条目几何量已清零，不拖垮差值。 */
    fun compare(a: DanceSleeveFormOutput, b: DanceSleeveFormOutput): DanceSleeveFormDelta =
        DanceSleeveFormMath.deltaOf(a, b)

    /** 偏差档位：综合幅度越小，两条舞姿越接近，供界面提示“变势大小”。档位只作界面提示，不参与落阶或排序判定。 */
    fun deltaBand(delta: DanceSleeveFormDelta): String = when {
        delta.magnitude <= 0.0 -> "同姿"
        delta.magnitude < Bounds.DELTA_BAND_SMALL -> "小变势"
        delta.magnitude < Bounds.DELTA_BAND_MID -> "中变势"
        else -> "大变势"
    }

    /** 错误码到中文释义的查表：供统计层与界面文案共用。 */
    fun explain(code: Int): String = when (code) {
        Code.OK -> "有效"
        Code.ERR_SLEEVE -> "袖长非法"
        Code.ERR_TILT -> "倾角非法"
        Code.ERR_STEP -> "步距非法"
        Code.ERR_EXTREME -> "极巨值拦截"
        else -> "未知错误码"
    }

    /** 内部载体：校验失败时带出错误码与人类可读说明。 */
    private data class Fault(val code: Int, val message: String)
}
