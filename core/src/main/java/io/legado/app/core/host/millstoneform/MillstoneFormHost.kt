package io.legado.app.core.host.millstoneform

/**
 * 磨盘形制 Host：入参校验 + 估算编排。
 *
 * 校验顺序固定：先查有限值（NaN / ±Infinity 一律拦在最前，避免污染后续比较与算术），
 * 再按直径、齿深、转速依次判边界。任一维度越界即返回对应错误码，不继续往后算，
 * 保证错误结果不会携带半成品估算值。
 */
class MillstoneFormHost {

    /**
     * 评估一组形制入参。
     *
     * @return 恒为 FormResult；code=0 时 measure 非空，否则 measure=null。
     * 本方法不抛异常：所有非法数值都被翻译成错误码与说明文字。
     */
    fun evaluate(input: FormInput): FormResult {
        val finiteIssue = checkFinite(input)
        if (finiteIssue != null) {
            return fail(FormError.ERR_NON_FINITE, finiteIssue, input)
        }

        val diameterIssue = checkDiameter(input.diameterCm)
        if (diameterIssue != null) {
            return fail(FormError.ERR_DIAMETER, diameterIssue, input)
        }

        val depthIssue = checkDepth(input.toothDepthMm)
        if (depthIssue != null) {
            return fail(FormError.ERR_DEPTH, depthIssue, input)
        }

        val rpmIssue = checkRpm(input.rpm)
        if (rpmIssue != null) {
            return fail(FormError.ERR_RPM, rpmIssue, input)
        }

        val measure = FormMeasure(
            turnAreaCm2 = FormGeometry.turnArea(input.diameterCm),
            grooveVolumeCm3 = FormGeometry.grooveVolume(input.diameterCm, input.toothDepthMm),
            powderKgPerHour = FormGeometry.powderKgPerHour(
                input.diameterCm,
                input.toothDepthMm,
                input.rpm
            ),
            hubRadiusCm = FormGeometry.hubRadius(input.diameterCm),
            grooveCount = FormGeometry.grooveCount(input.diameterCm),
            grooveWidthCm = FormGeometry.grooveWidth(input.toothDepthMm),
            layerThicknessCm = FormGeometry.layerThickness(input.toothDepthMm)
        )
        return FormResult(
            code = FormError.OK,
            message = "形制估算完成",
            input = input,
            measure = measure
        )
    }

    /** 批量评估：逐条判定，保留原始顺序；单条非法不影响其余条目。 */
    fun evaluateBatch(inputs: List<FormInput>): List<FormResult> =
        inputs.map { evaluate(it) }

    /**
     * 列出全部校验问题；空列表表示合法。
     * 先有限值后边界，问题逐条列出，便于上层一次性修正入参。
     */
    fun validate(input: FormInput): List<String> {
        val issues = mutableListOf<String>()
        if (!input.diameterCm.isFinite()) issues.add("磨盘直径非有限值")
        if (!input.toothDepthMm.isFinite()) issues.add("磨齿深度非有限值")
        if (!input.rpm.isFinite()) issues.add("转速非有限值")
        if (input.diameterCm.isFinite()) {
            checkDiameter(input.diameterCm)?.let { issues.add(it) }
        }
        if (input.toothDepthMm.isFinite()) {
            checkDepth(input.toothDepthMm)?.let { issues.add(it) }
        }
        if (input.rpm.isFinite()) {
            checkRpm(input.rpm)?.let { issues.add(it) }
        }
        return issues
    }

    /** 有限值校验：三项任一为 NaN 或无穷大即报错，提示具体哪一项不可参与算术。 */
    private fun checkFinite(input: FormInput): String? {
        if (!input.diameterCm.isFinite()) return "磨盘直径非有限值"
        if (!input.toothDepthMm.isFinite()) return "磨齿深度非有限值"
        if (!input.rpm.isFinite()) return "转速非有限值"
        return null
    }

    /** 直径边界：闭区间 [下限, 上限]；区间外（含 0、负值）判越界。 */
    private fun checkDiameter(diameterCm: Double): String? {
        val min = FormConstants.DIAMETER_MIN_CM
        val max = FormConstants.DIAMETER_MAX_CM
        return when {
            diameterCm < min -> "磨盘直径低于下限 ${min} cm"
            diameterCm > max -> "磨盘直径超出上限 ${max} cm"
            else -> null
        }
    }

    /** 齿深边界：闭区间 [下限, 上限]；0 与负值在此被拦，零齿深兜底见 furrowblank 包。 */
    private fun checkDepth(toothDepthMm: Double): String? {
        val min = FormConstants.DEPTH_MIN_MM
        val max = FormConstants.DEPTH_MAX_MM
        return when {
            toothDepthMm < min -> "磨齿深度低于下限 ${min} mm"
            toothDepthMm > max -> "磨齿深度超出上限 ${max} mm"
            else -> null
        }
    }

    /** 转速边界：闭区间 [下限, 上限]；转速为后续乘算因子，必须先保证为正且有限。 */
    private fun checkRpm(rpm: Double): String? {
        val min = FormConstants.RPM_MIN
        val max = FormConstants.RPM_MAX
        return when {
            rpm < min -> "转速低于下限 ${min} 转/分"
            rpm > max -> "转速超出上限 ${max} 转/分"
            else -> null
        }
    }

    /** 统一组装失败结果：measure 置 null，message 保留可读原因，便于上层展示与埋点。 */
    private fun fail(code: Int, message: String, input: FormInput): FormResult {
        return FormResult(code = code, message = message, input = input, measure = null)
    }

    /** 边界常量透出：测试与上层做等值归属核对时直接引用，避免两处各写一份字面量。 */
    fun diameterBounds(): Pair<Double, Double> =
        FormConstants.DIAMETER_MIN_CM to FormConstants.DIAMETER_MAX_CM

    /** 齿深边界透出，理由同直径边界。 */
    fun depthBounds(): Pair<Double, Double> =
        FormConstants.DEPTH_MIN_MM to FormConstants.DEPTH_MAX_MM

    /** 转速边界透出，理由同直径边界。 */
    fun rpmBounds(): Pair<Double, Double> =
        FormConstants.RPM_MIN to FormConstants.RPM_MAX

    /** 按盘径取尺寸档位；非法盘径返回 null。 */
    fun bandOf(diameterCm: Double): FormSizeBand? = FormSizeBand.bandOf(diameterCm)

    /** 结果可读说明：成功条目带面积与小时磨粉量，失败条目带原因。 */
    fun explain(result: FormResult): String {
        val measure = result.measure ?: return "未估算：${result.message}"
        return "盘径 ${result.input.diameterCm} cm：面积 ${measure.turnAreaCm2} cm²，" +
            "齿沟 ${measure.grooveCount} 条，小时磨粉 ${measure.powderKgPerHour} kg"
    }
}
