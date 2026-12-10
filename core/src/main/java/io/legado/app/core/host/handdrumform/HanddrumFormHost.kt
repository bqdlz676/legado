package io.legado.app.core.host.handdrumform


/**
 * 形制宿主：只做校验—计算—收口，不读写外部资源。
 * 为什么 nowMs 入参而不在内部取钟：纯 JVM 约定，时间只留痕，算法本身与时钟无关，保证可重放。
 * 适用条件：同一规格重复调用结果一致（幂等）；非法入参落 Failed 状态，不抛异常。
 */
class HanddrumFormHost {

    private var lastEvent: HanddrumFormEvent = HanddrumFormEvent.Submitted
    private var stats: HanddrumFormStats = HanddrumFormStats.Empty

    /**
     * 校验入口：先判全空，再判有限性，再判正负与上限，最后判腰鼓比例。
     * 顺序有讲究：NaN 参与 <= 比较恒为 false，必须先拦有限性，否则后续分支会误放行。
     */
    fun validate(spec: HanddrumFormSpec): FormErrorCode {
        if (isAllNaN(spec)) return FormErrorCode.EMPTY_INPUT
        if (!checkFinite(spec)) return FormErrorCode.NOT_FINITE
        if (!checkPositive(spec)) return FormErrorCode.NON_POSITIVE
        if (!checkWithinLimit(spec)) return FormErrorCode.OVER_LIMIT
        if (spec.waistDiameterMm >= spec.faceDiameterMm) return FormErrorCode.BAD_RATIO
        return FormErrorCode.OK
    }

    /** 计算入口：非法规格直接落 Failed；腰径近面径落 Degraded；其余落 Ready。
     * 校验先于几何计算，非法件不进面积容积公式，避免负半径与除零污染派生量。 */
    fun compute(spec: HanddrumFormSpec, nowMs: Long): HanddrumFormState {
        val code = validate(spec)
        if (code != FormErrorCode.OK) {
            lastEvent = HanddrumFormEvent.Rejected(code)
            stats = stats.copy(rejected = stats.rejected + 1)
            return HanddrumFormState.Failed(code, reasonOf(code))
        }
        val result = calculate(spec)
        val ratio = result.waistFaceRatio
        stats = stats.copy(
            submitted = stats.submitted + 1,
            totalAreaMm2 = stats.totalAreaMm2 + result.skinAreaMm2,
            totalVolumeMm3 = stats.totalVolumeMm3 + result.cavityVolumeMm3,
            lastAreaMm2 = result.skinAreaMm2,
            lastVolumeMm3 = result.cavityVolumeMm3,
            lastUnitTension = result.faceUnitTensionNPerMm2
        )
        return if (ratio >= HanddrumFormSpec.RATIO_TOLERANCE) {
            // 腰径达到面径九成：鼓身近直筒，形制仍可参考但标注存疑，不硬判失败。
            lastEvent = HanddrumFormEvent.DegradedNote("腰径近面径，鼓身近直筒")
            stats = stats.copy(degraded = stats.degraded + 1)
            HanddrumFormState.Degraded(spec, result, "腰径近面径，鼓身近直筒，结果仅供参考")
        } else {
            lastEvent = HanddrumFormEvent.Accepted(result.skinAreaMm2)
            stats = stats.copy(accepted = stats.accepted + 1)
            HanddrumFormState.Ready(spec, result)
        }
    }

    /** 批量计算：逐条独立收口，单条非法不影响其余条目；顺序与入参一致。 */
    fun computeAll(specs: List<HanddrumFormSpec>, nowMs: Long): List<HanddrumFormState> =
        specs.map { compute(it, nowMs) }

    /** 最近一次事件留痕；初始为 Submitted，不暴露 null。 */
    fun lastEvent(): HanddrumFormEvent = lastEvent

    /** 当前统计快照；外部只读，不回写宿主内部计数。 */
    fun snapshot(): HanddrumFormStats = stats

    /** 拆解一致性核对：两段面积之和与总面积之差在百分之一容差内即视为平衡。 */
    fun auditBreakdown(result: HanddrumFormResult): Boolean {
        val sum = result.twoFaceAreaMm2 + result.bodySideMm2
        val tolerance = 1e-2 * result.skinAreaMm2
        return kotlin.math.abs(sum - result.skinAreaMm2) <= tolerance
    }

    /** 结果注记一句话：比例观感加蒙皮面积，供报告直出，不参与判定。 */
    fun describe(result: HanddrumFormResult): String =
        "${result.ratioLabel.label}，蒙皮面积 ${result.skinAreaMm2} 平方毫米"

    /** 常备档预览：按目录逐条造合法规格，只供预览，不进入宿主计数。 */
    fun presetSpecs(): List<HanddrumFormSpec> =
        FormPresetCatalog.all().map { HanddrumFormSpec.of(it) }

    /** 两条结果按蒙皮面积排序用的比较值：正数表示前者面积更大。 */
    fun compareArea(a: HanddrumFormResult, b: HanddrumFormResult): Double =
        a.skinAreaMm2 - b.skinAreaMm2

    /** 鼓面圆周长：由结果留存的面半径换算，供轮廓注记取用。 */
    fun faceCircumference(result: HanddrumFormResult): Double =
        FormGeometry.circumference(result.faceRadiusMm)

    /** 鼓腰圆周长：由结果留存的腰半径换算，供轮廓注记取用。 */
    fun waistCircumference(result: HanddrumFormResult): Double =
        FormGeometry.circumference(result.waistRadiusMm)

    /** 常备档数量：目录条目数，供面板判断可选规格多少。 */
    fun presetCount(): Int = FormPresetCatalog.all().size

    /** 常备档中文名一览，顺序与目录一致。 */
    fun presetLabels(): List<String> = FormPresetCatalog.all().map { FormPresetCatalog.labelOf(it) }

    /** 两条结果比例高低比较：正数表示前者腰径占比更大。 */
    fun compareRatio(a: HanddrumFormResult, b: HanddrumFormResult): Double =
        a.waistFaceRatio - b.waistFaceRatio

    /** 比例观感注记：按腰径面径比分档，边界值归入相邻粗档，避免窄带反复跳档。 */
    private fun labelFor(ratio: Double): FormRatioLabel = when {
        ratio >= HanddrumFormSpec.RATIO_TOLERANCE -> FormRatioLabel.DEGRADED
        ratio >= HanddrumFormSpec.RATIO_STOUT -> FormRatioLabel.STOUT
        ratio >= HanddrumFormSpec.RATIO_SLENDER -> FormRatioLabel.NORMAL
        else -> FormRatioLabel.SLENDER
    }

    /** 几何计算：圆台侧面积、圆台台体体积、单侧鼓面单位张力，并留存拆解字段。 */
    private fun calculate(spec: HanddrumFormSpec): HanddrumFormResult {
        val faceR = spec.faceDiameterMm / 2.0
        val waistR = spec.waistDiameterMm / 2.0
        val halfL = spec.lengthMm / 2.0
        val singleFaceArea = FormGeometry.faceArea(faceR)
        val slant = FormGeometry.slantHalf(halfL, faceR, waistR)
        val halfSide = FormGeometry.sideSurfaceHalf(faceR, waistR, slant)
        val bodySide = 2.0 * halfSide
        val twoFace = 2.0 * singleFaceArea
        val skinArea = twoFace + bodySide
        val halfVolume = FormGeometry.halfCavityVolume(halfL, faceR, waistR)
        val volume = 2.0 * halfVolume
        // 单位张力：总绷力摊到单侧鼓面；半径已校验为正，单侧面积必大于零，不存在除零。
        val unitTension = spec.designBraceForceN / singleFaceArea
        val ratio = FormGeometry.waistFaceRatio(spec.waistDiameterMm, spec.faceDiameterMm)
        return HanddrumFormResult(
            skinArea, volume, unitTension, waistR, faceR,
            twoFace, bodySide, slant, halfL, ratio, labelFor(ratio)
        )
    }

    /** 有限性检查：四个量任一非有限即不通过；NaN 与无穷都拦在本层。 */
    private fun checkFinite(spec: HanddrumFormSpec): Boolean =
        spec.waistDiameterMm.isFinite() && spec.faceDiameterMm.isFinite() &&
            spec.lengthMm.isFinite() && spec.designBraceForceN.isFinite()

    /** 正值检查：直径、长度、绷力都必须大于零；零值在公式里无定义。 */
    private fun checkPositive(spec: HanddrumFormSpec): Boolean =
        spec.waistDiameterMm > 0.0 && spec.faceDiameterMm > 0.0 &&
            spec.lengthMm > 0.0 && spec.designBraceForceN > 0.0

    /** 上限检查：几何量与绷力分别对照各自上限，超界即拒绝。 */
    private fun checkWithinLimit(spec: HanddrumFormSpec): Boolean =
        spec.waistDiameterMm <= HanddrumFormSpec.MAX_MM &&
            spec.faceDiameterMm <= HanddrumFormSpec.MAX_MM &&
            spec.lengthMm <= HanddrumFormSpec.MAX_MM &&
            spec.designBraceForceN <= HanddrumFormSpec.MAX_FORCE_N

    /** 错误码到人话注记，文案只作说明，不参与判定。 */
    private fun reasonOf(code: FormErrorCode): String = when (code) {
        FormErrorCode.OK -> "合法"
        FormErrorCode.EMPTY_INPUT -> "规格为空，几何量全缺"
        FormErrorCode.NOT_FINITE -> "含 NaN 或无穷值，无法参与几何计算"
        FormErrorCode.NON_POSITIVE -> "直径、长度或绷力必须为正数"
        FormErrorCode.OVER_LIMIT -> "几何量或绷力超出工艺上限"
        FormErrorCode.BAD_RATIO -> "腰径不小于面径，不成腰鼓形"
    }

    /** 全空判定：四个量同时为 NaN 才算空规格；单量 NaN 走 NOT_FINITE 分支。 */
    private fun isAllNaN(spec: HanddrumFormSpec): Boolean =
        spec.waistDiameterMm.isNaN() && spec.faceDiameterMm.isNaN() &&
            spec.lengthMm.isNaN() && spec.designBraceForceN.isNaN()
}
