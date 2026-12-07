package io.legado.app.core.host.brickcarveform

import kotlin.math.ceil
import kotlin.math.max

/**
 * 砖坯形制宿主：入口只产出 State，不向调用方抛异常。
 *
 * 校验顺序：先 NaN/无穷，再逐项非正与密度区间，最后判尺度越界。
 * 先判非数是因为 NaN 参与比较恒为 false，若先做大小比较会漏网，
 * 把非法值带进折算；非正与越界分开，是为了给不同兜底文案。
 */
class BrickcarveFormHost {

    // 最近一次状态；初始为非法态，理由是尚未输入规格。
    private var lastState: BrickcarveFormState = BrickcarveFormState.Invalid(
        BRICKCARVE_FORM_ERR_NAN, "尚未输入规格"
    )

    // 调用计数：成功一次、非法一次，供 Stats 快照汇总。
    private var readyCalls: Int = 0
    private var invalidCalls: Int = 0

    /** 读取最近状态，外部不可变引用直接返回。 */
    fun state(): BrickcarveFormState = lastState

    /** 标准砖单块面积（cm²）：常量相乘，定义处已保证为正，无除零风险。 */
    fun standardBrickArea(): Double = FORM_STANDARD_WIDTH_CM * FORM_STANDARD_HEIGHT_CM

    /**
     * 主入口：校验通过才折算，任一越界返回 Invalid。
     * 适用条件：宽/高/厚为正值且落在可行域，密度落在 0..1，四者均有限。
     */
    fun compute(spec: BrickcarveFormSpec): BrickcarveFormState {
        val numericCode = checkNumeric(spec)
        if (numericCode != BRICKCARVE_FORM_OK) {
            return adoptInvalid(numericCode)
        }
        if (spec.widthCm <= 0.0) {
            return adoptInvalid(BRICKCARVE_FORM_ERR_WIDTH_NONPOSITIVE)
        }
        if (spec.heightCm <= 0.0) {
            return adoptInvalid(BRICKCARVE_FORM_ERR_HEIGHT_NONPOSITIVE)
        }
        if (spec.thicknessCm <= 0.0) {
            return adoptInvalid(BRICKCARVE_FORM_ERR_THICKNESS_NONPOSITIVE)
        }
        if (spec.density < FORM_DENSITY_MIN || spec.density > FORM_DENSITY_MAX) {
            return adoptInvalid(BRICKCARVE_FORM_ERR_DENSITY_OUT_OF_RANGE)
        }
        val boundCode = checkBounds(spec)
        if (boundCode != BRICKCARVE_FORM_OK) {
            return adoptInvalid(boundCode)
        }
        val result = evaluate(spec)
        readyCalls += 1
        lastState = BrickcarveFormState.Ready(spec, result)
        return lastState
    }

    /** NaN 与无穷检测：四参数任一命中即归对应错误码；NaN 优先于无穷。 */
    private fun checkNumeric(spec: BrickcarveFormSpec): Int {
        if (spec.widthCm.isNaN() || spec.heightCm.isNaN() ||
            spec.thicknessCm.isNaN() || spec.density.isNaN()
        ) {
            return BRICKCARVE_FORM_ERR_NAN
        }
        if (spec.widthCm.isInfinite() || spec.heightCm.isInfinite() ||
            spec.thicknessCm.isInfinite() || spec.density.isInfinite()
        ) {
            return BRICKCARVE_FORM_ERR_INFINITE
        }
        return BRICKCARVE_FORM_OK
    }

    /** 尺度可行域：任一维低于下限记不足，高于上限记超限；密度另由区间校验。 */
    private fun checkBounds(spec: BrickcarveFormSpec): Int {
        if (spec.widthCm < FORM_MIN_WIDTH_CM || spec.heightCm < FORM_MIN_HEIGHT_CM ||
            spec.thicknessCm < FORM_MIN_THICKNESS_CM
        ) {
            return BRICKCARVE_FORM_ERR_UNDERSIZE
        }
        if (spec.widthCm > FORM_MAX_WIDTH_CM || spec.heightCm > FORM_MAX_HEIGHT_CM ||
            spec.thicknessCm > FORM_MAX_THICKNESS_CM
        ) {
            return BRICKCARVE_FORM_ERR_OVERSIZE
        }
        return BRICKCARVE_FORM_OK
    }

    /** 砖面面积（cm²）：宽乘高，正值前提下结果为正。 */
    fun faceArea(spec: BrickcarveFormSpec): Double = spec.widthCm * spec.heightCm

    /** 坯体体积（cm³）：面积乘坯厚。 */
    fun rawVolume(spec: BrickcarveFormSpec): Double =
        faceArea(spec) * spec.thicknessCm

    /** 排布：列数与排数按标准砖边长向上取整，拼缝在两方向各减一。 */
    fun layoutOf(spec: BrickcarveFormSpec): BrickcarveFormLayout {
        val colCount = ceil(spec.widthCm / FORM_STANDARD_WIDTH_CM).toInt()
        val rowCount = ceil(spec.heightCm / FORM_STANDARD_HEIGHT_CM).toInt()
        val jointCount = max(0, colCount - 1) + max(0, rowCount - 1)
        return BrickcarveFormLayout(colCount, rowCount, jointCount)
    }

    /** 需砖数：列数乘排数；单件不足一块按一块计。 */
    fun estimateBricks(spec: BrickcarveFormSpec): Int {
        val layout = layoutOf(spec)
        return layout.colCount * layout.rowCount
    }

    /** 纹样占比直读：密度即剔料在坯体中的覆盖比例，供界面单独展示。 */
    fun coverageRatio(spec: BrickcarveFormSpec): Double = spec.density

    /** 折算：面积→坯体体积→可剔料量；排布明细随结果返回。 */
    private fun evaluate(spec: BrickcarveFormSpec): BrickcarveFormResult {
        val area = faceArea(spec)
        val volume = rawVolume(spec)
        // 可剔料量 = 坯体体积 × 纹样密度。密度表征纹样覆盖比例：
        // 素面（0）不剔料；满幅（1）按全体积折算。体积恒为正，结果不为负。
        val carvableVolume = volume * spec.density
        val layout = layoutOf(spec)
        return BrickcarveFormResult(
            faceAreaCm2 = area,
            rawVolumeCm3 = volume,
            carvableVolumeCm3 = carvableVolume,
            brickCount = layout.colCount * layout.rowCount,
            layout = layout
        )
    }

    /** 记录非法态并返回；同时累计非法计数，供快照区分成功与兜底。 */
    private fun adoptInvalid(code: Int): BrickcarveFormState {
        invalidCalls += 1
        lastState = BrickcarveFormState.Invalid(code, reasonOf(code))
        return lastState
    }

    /** 错误码到中文原因的固定映射；新增错误码须同步本表。 */
    private fun reasonOf(code: Int): String = when (code) {
        BRICKCARVE_FORM_OK -> "规格合法"
        BRICKCARVE_FORM_ERR_WIDTH_NONPOSITIVE -> "砖面宽必须为正值"
        BRICKCARVE_FORM_ERR_HEIGHT_NONPOSITIVE -> "砖面高必须为正值"
        BRICKCARVE_FORM_ERR_THICKNESS_NONPOSITIVE -> "坯厚必须为正值"
        BRICKCARVE_FORM_ERR_DENSITY_OUT_OF_RANGE -> "纹样密度须落在 0 到 1 之间"
        BRICKCARVE_FORM_ERR_NAN -> "规格含非数值（NaN）"
        BRICKCARVE_FORM_ERR_INFINITE -> "规格含无穷大"
        BRICKCARVE_FORM_ERR_UNDERSIZE -> "坯体任一维低于成坯下限"
        BRICKCARVE_FORM_ERR_OVERSIZE -> "坯体任一维超出装坯上限"
        else -> "未知非法规格"
    }

    /** 标准砖宽常量，供排布预览展示。 */
    fun standardWidthCm(): Double = FORM_STANDARD_WIDTH_CM

    /** 标准砖高常量，供排布预览展示。 */
    fun standardHeightCm(): Double = FORM_STANDARD_HEIGHT_CM

    /** 成坯下限宽度，供表单输入约束。 */
    fun minWidthCm(): Double = FORM_MIN_WIDTH_CM

    /** 装坯上限宽度，供表单输入约束。 */
    fun maxWidthCm(): Double = FORM_MAX_WIDTH_CM

    /** 密度合法区间上下限，供滑块量程标定。 */
    fun densityRange(): Pair<Double, Double> = FORM_DENSITY_MIN to FORM_DENSITY_MAX

    /** 成坯下限高度，供表单输入约束。 */
    fun minHeightCm(): Double = FORM_MIN_HEIGHT_CM

    /** 装坯上限高度，供表单输入约束。 */
    fun maxHeightCm(): Double = FORM_MAX_HEIGHT_CM

    /** 成坯下限厚度，供表单输入约束。 */
    fun minThicknessCm(): Double = FORM_MIN_THICKNESS_CM

    /** 装坯上限厚度，供表单输入约束。 */
    fun maxThicknessCm(): Double = FORM_MAX_THICKNESS_CM

    /**
     * 预检规格是否合法：不改变状态，只返回布尔。
     * 供界面在提交前禁用折算按钮，避免产生一次非法计数。
     */
    fun isLegalSpec(spec: BrickcarveFormSpec): Boolean {
        if (checkNumeric(spec) != BRICKCARVE_FORM_OK) return false
        if (spec.widthCm <= 0.0 || spec.heightCm <= 0.0 || spec.thicknessCm <= 0.0) return false
        if (spec.density < FORM_DENSITY_MIN || spec.density > FORM_DENSITY_MAX) return false
        return checkBounds(spec) == BRICKCARVE_FORM_OK
    }

    /** 复位：清空最近状态与计数，回到初始非法态。 */
    fun reset() {
        readyCalls = 0
        invalidCalls = 0
        lastState = BrickcarveFormState.Invalid(
            BRICKCARVE_FORM_ERR_NAN, "尚未输入规格"
        )
    }

    /** 成功态结果摘要；非法态返回零值摘要，避免外部判空。 */
    fun currentSummary(): Triple<Double, Int, Int> = when (lastState) {
        is BrickcarveFormState.Ready -> {
            val r = (lastState as BrickcarveFormState.Ready).result
            Triple(r.carvableVolumeCm3, r.brickCount, r.layout.jointCount)
        }
        is BrickcarveFormState.Invalid -> Triple(0.0, 0, 0)
    }

    /** 成功态砖面面积；非法态记零。 */
    fun currentFaceArea(): Double = when (lastState) {
        is BrickcarveFormState.Ready ->
            (lastState as BrickcarveFormState.Ready).result.faceAreaCm2
        is BrickcarveFormState.Invalid -> 0.0
    }

    /** 成功态坯体体积；非法态记零。 */
    fun currentRawVolume(): Double = when (lastState) {
        is BrickcarveFormState.Ready ->
            (lastState as BrickcarveFormState.Ready).result.rawVolumeCm3
        is BrickcarveFormState.Invalid -> 0.0
    }

    /** 成功态列数；非法态记零。 */
    fun currentColCount(): Int = when (lastState) {
        is BrickcarveFormState.Ready ->
            (lastState as BrickcarveFormState.Ready).result.layout.colCount
        is BrickcarveFormState.Invalid -> 0
    }

    /** 成功态排数；非法态记零。 */
    fun currentRowCount(): Int = when (lastState) {
        is BrickcarveFormState.Ready ->
            (lastState as BrickcarveFormState.Ready).result.layout.rowCount
        is BrickcarveFormState.Invalid -> 0
    }

    /** 成功调用次数，供统计件读取。 */
    fun readyCallCount(): Int = readyCalls

    /** 非法调用次数，供统计件读取。 */
    fun invalidCallCount(): Int = invalidCalls

    /** 成功态中文简述：需砖数、拼缝数与可剔料量；非法态给出原因。 */
    fun describe(): String = when (lastState) {
        is BrickcarveFormState.Ready -> {
            val r = (lastState as BrickcarveFormState.Ready).result
            "需砖 ${r.brickCount} 块，拼缝 ${r.layout.jointCount} 道，可剔料 ${r.carvableVolumeCm3} cm³"
        }
        is BrickcarveFormState.Invalid ->
            (lastState as BrickcarveFormState.Invalid).reason
    }
}
