package io.legado.app.core.host.bronzemirrorform

import kotlin.math.isNaN

/**
 * 镜形评估 Host。
 * 职责：把原始尺寸换算成焦比、有效反射面积、形变率与风险等级。
 * 设计原则：所有非法入参都转成确定模型并挂错误码，绝不向上抛异常；
 * 适用条件：球面反射镜的静态几何估算，不涉及装配应力、温度场与镀膜损耗。
 */
class MirrorFormHost {

    /**
     * 入口评估：先做合法性分流，合法再进入几何计算。
     * 错误码判定顺序即优先级：NaN 最先，其次空尺寸、非正、工程越界。
     */
    fun evaluate(input: MirrorFormInput): MirrorFormModel {
        val d = input.diameterMm
        val r = input.curvatureRadiusMm
        val t = input.thicknessMm

        // 先判 NaN：NaN 参与任何比较都会失真，必须最先兜底，避免后续边界判定被带偏。
        val nanCode = detectNaN(d, r, t)
        if (nanCode != null) {
            return MirrorFormFactory.invalid(d, r, t, nanCode)
        }

        // 空尺寸：直径为 0 视为未给有效镜面，单独编码，便于上层区分“没量”与“量错”。
        if (d == 0.0) {
            return MirrorFormFactory.invalid(d, r, t, FormCode.EMPTY_DIMENSION)
        }
        if (d <= 0.0) {
            return MirrorFormFactory.invalid(d, r, t, FormCode.NONPOSITIVE_DIAMETER)
        }
        if (r <= 0.0) {
            return MirrorFormFactory.invalid(d, r, t, FormCode.NONPOSITIVE_RADIUS)
        }
        if (t <= 0.0) {
            return MirrorFormFactory.invalid(d, r, t, FormCode.NONPOSITIVE_THICKNESS)
        }

        // 工程边界：超出则不进入计算，返回越界错误码；边界内才允许做几何换算。
        val rangeCode = detectOutOfRange(d, r, t)
        if (rangeCode != null) {
            return MirrorFormFactory.invalid(d, r, t, rangeCode)
        }

        return compute(d, r, t)
    }

    /** 便捷重载：直接给三数，避免调用方先拼 Input 对象。 */
    fun evaluate(diameterMm: Double, curvatureRadiusMm: Double, thicknessMm: Double): MirrorFormModel =
        evaluate(MirrorFormInput(diameterMm, curvatureRadiusMm, thicknessMm))

    /** 批量评估：逐件走同一分流，返回与入参等长的结果表，非法件同样落表不丢弃。 */
    fun evaluateAll(inputs: List<MirrorFormInput>): List<MirrorFormModel> {
        if (inputs.isEmpty()) return emptyList()
        return inputs.map { evaluate(it) }
    }

    /** NaN 探测：三件分别检查，任一件为 NaN 即归 NAN_INPUT，不区分是哪一件以便上层统一兜底。 */
    private fun detectNaN(d: Double, r: Double, t: Double): FormCode? {
        if (d.isNaN() || r.isNaN() || t.isNaN()) return FormCode.NAN_INPUT
        return null
    }

    /** 工程越界探测：上下限逐一比对，任一维度出界即归 OUT_OF_RANGE。 */
    private fun detectOutOfRange(d: Double, r: Double, t: Double): FormCode? {
        val diameterOut = d < MirrorFormBounds.MIN_DIAMETER_MM || d > MirrorFormBounds.MAX_DIAMETER_MM
        val radiusOut = r < MirrorFormBounds.MIN_RADIUS_MM || r > MirrorFormBounds.MAX_RADIUS_MM
        val thicknessOut = t < MirrorFormBounds.MIN_THICKNESS_MM || t > MirrorFormBounds.MAX_THICKNESS_MM
        if (diameterOut || radiusOut || thicknessOut) return FormCode.OUT_OF_RANGE
        return null
    }

    /** 合法域内的几何计算：焦距、焦比、面积、完好率、形变率逐条标定。 */
    private fun compute(d: Double, r: Double, t: Double): MirrorFormModel {
        // 球面镜焦距 f = R/2：平行光会聚在曲率半径一半处，这是球面反射镜的固定几何关系。
        val focalLength = r / 2.0
        // 焦比 F = f/D：焦距除以口径，值越小镜面越“快”，同等口径下聚光能力越强。
        val fNumber = focalLength / d
        // 几何面积：圆面 π(D/2)²，作为有效面积的上限基线。
        val geometricArea = MirrorFormFactory.circleArea(d)
        // 厚度直径比：厚度相对口径的薄厚程度，用于面形完好率折损。
        val thicknessDiameterRatio = t / d
        // 半径直径比：口径相对曲率的开放程度，供上层判断镜面陡缓。
        val radiusDiameterRatio = r / d
        // 面形完好率：厚径比达到参考值即视为完好（1.0），越薄折损越多；下限防止面积被抹零。
        val integrityRatio = t / (d * MirrorFormBounds.THICKNESS_DIAMETER_REF)
        val integrity = MirrorFormFactory.clampUnit(integrityRatio).coerceAtLeast(MirrorFormBounds.MIN_INTEGRITY)
        // 面积折损比：1 减完好率，代表因薄软而放弃的反射口径占比。
        val areaLossRatio = MirrorFormFactory.clampUnit(1.0 - integrity)
        // 有效反射面积：几何面积乘完好率，代表真正可用的反射口径。
        val effectiveArea = geometricArea * integrity
        // 形变率：自重下垂经验正比于 D²/(R·t)，口径平方放大、半径与厚度分担；标定后钳到 0..1。
        val deformRaw = (d * d) / (r * t) / MirrorFormBounds.DEFORM_CALIBRATION
        val deformation = MirrorFormFactory.clampUnit(deformRaw)
        // 风险等级：由形变率与完好率联合映射，非法样不经过此分支。
        val verdict = FormVerdict.of(deformation, integrity)
        // 备注：把关键比值写成可读结论，便于落表展示而不必上层再拼字符串。
        val note = buildNote(d, fNumber, integrity, deformation, verdict)
        return MirrorFormModel(
            diameterMm = d,
            curvatureRadiusMm = r,
            thicknessMm = t,
            focalLengthMm = focalLength,
            fNumber = fNumber,
            geometricAreaMm2 = geometricArea,
            effectiveAreaMm2 = effectiveArea,
            faceIntegrity = integrity,
            areaLossRatio = areaLossRatio,
            thicknessDiameterRatio = thicknessDiameterRatio,
            radiusDiameterRatio = radiusDiameterRatio,
            deformationRate = deformation,
            verdict = verdict,
            note = note,
            errorCode = FormCode.OK
        )
    }

    /** 组装备注：只引用已算好的字段，不重复做几何判断，保证备注与模型数值一致。 */
    private fun buildNote(d: Double, fNumber: Double, integrity: Double, deformation: Double, verdict: FormVerdict): String {
        val fText = if (fNumber.isFinite()) "焦比 %.2f".format(fNumber) else "焦比不可算"
        val integrityText = "完好率 %.2f".format(integrity)
        val deformText = "形变率 %.2f".format(deformation)
        return "口径 ${d}mm；$fText；$integrityText；$deformText；结论：${verdict.label}"
    }
}
