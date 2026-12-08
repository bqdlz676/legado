package io.legado.app.core.host.strawmatform

import kotlin.math.ceil
import kotlin.math.isNaN

/**
 * 席面形制推算入口（Host 层）。
 *
 * 职责：先做四道工艺校验（NaN、非正、超上限、低于下限），全部通过后再推用料；
 * 任一校验失败都返回带错误码的确定性结果，绝不抛异常，也绝不把 NaN 带进除法。
 */
class StrawmatFormHost {

    /**
     * 推算一席用料。
     *
     * 计算顺序（为什么这样排）：
     * 1. 先拦 NaN——NaN 参与比较恒为 false，若不先拦会漏过后续所有正数校验；
     * 2. 再拦非正——零与负值没有工艺含义；
     * 3. 再拦越界——上下限之外的尺寸不进用料公式，避免放大误差；
     * 4. 最后才算面积、行数与草茎总长。
     */
    fun compute(input: StrawmatFormInput): StrawmatFormResult {
        val width = input.widthCm
        val length = input.lengthCm
        val diameter = input.stemDiameterMm

        if (width.isNaN() || length.isNaN() || diameter.isNaN()) {
            return fail(StrawmatFormConst.CODE_NAN, "入参含 NaN，无法推算席面形制", width, length)
        }
        if (width <= 0.0 || length <= 0.0 || diameter <= 0.0) {
            return fail(StrawmatFormConst.CODE_NON_POSITIVE, "席宽、席长、草茎径均须为正数", width, length)
        }
        if (width > StrawmatFormConst.MAX_SIDE_CM || length > StrawmatFormConst.MAX_SIDE_CM ||
            diameter > StrawmatFormConst.MAX_STEM_MM
        ) {
            return fail(StrawmatFormConst.CODE_OVER_LIMIT, "尺寸或茎径超过工艺上限，按极巨下料拒收", width, length)
        }
        if (width < StrawmatFormConst.MIN_SIDE_CM || length < StrawmatFormConst.MIN_SIDE_CM ||
            diameter < StrawmatFormConst.MIN_STEM_MM
        ) {
            return fail(StrawmatFormConst.CODE_BELOW_LIMIT, "尺寸或茎径低于工艺下限，按极微边角料处理", width, length)
        }

        // 面积 = 宽 × 长，单位平方厘米；宽长同为厘米，乘积口径一致，无需再换算。
        val area = width * length

        // 辫条宽（厘米）= 茎径(毫米) × 0.1 × 折算系数；茎径先换成厘米再乘系数。
        val braidWidthCm = diameter * StrawmatFormConst.CM_PER_MM * StrawmatFormConst.BRAID_WIDTH_FACTOR
        if (braidWidthCm <= 0.0) {
            // 除零保护：理论上正数入参不可能走到这里，兜底一条错误码，避免除以零。
            return fail(StrawmatFormConst.CODE_DERIVED_INVALID, "派生辫宽非正，终止行数推算", width, length)
        }

        // 行数 = 席宽 ÷ 辫宽，向上取整：不足一辫宽的余量也要补一行，否则席面留白。
        val rows = ceil(width / braidWidthCm).toInt()
        val safeRows = if (rows < 1) 1 else rows

        // 单行用料 = 席长 × 股数 × 绞合系数：三股各自沿席长走一遍，螺旋绞合再加 12%。
        val stemPerRow = length * StrawmatFormConst.STRANDS * StrawmatFormConst.TWIST_FACTOR

        // 整席用料 = 行数 × 单行用料；每行独立成辫，股数与绞合只在单行口径内计一次。
        val totalStem = safeRows * stemPerRow

        return StrawmatFormResult(
            code = StrawmatFormConst.CODE_OK,
            message = "席面形制推算完成",
            areaCm2 = area,
            rowCount = safeRows,
            stemPerRowCm = stemPerRow,
            totalStemLengthCm = totalStem,
            valid = true
        )
    }

    /** 批量推算：逐条独立调用，单条失败不拖累其余条目。 */
    fun computeBatch(inputs: List<StrawmatFormInput>): List<StrawmatFormResult> {
        val out = ArrayList<StrawmatFormResult>(inputs.size)
        for (item in inputs) {
            out.add(compute(item))
        }
        return out
    }

    /**
     * 失败结果构造：面积按入参能算多少算多少，算不动就给 0；
     * 行数与用料给确定性零值，保证上层拿到的对象字段类型完整、无 null。
     */
    private fun fail(code: Int, message: String, width: Double, length: Double): StrawmatFormResult {
        val fallbackArea = if (width.isNaN() || length.isNaN() || width <= 0.0 || length <= 0.0) {
            0.0
        } else {
            width * length
        }
        return StrawmatFormResult(
            code = code,
            message = message,
            areaCm2 = fallbackArea,
            rowCount = 0,
            stemPerRowCm = 0.0,
            totalStemLengthCm = 0.0,
            valid = false
        )
    }

    /** 派生尺寸明细：长宽比 = 长 ÷ 宽；宽非正记 0，禁除零。 */
    fun dimensionOf(input: StrawmatFormInput): FormDimension {
        val stemCm = if (input.stemDiameterMm.isNaN()) {
            0.0
        } else {
            input.stemDiameterMm * StrawmatFormConst.CM_PER_MM
        }
        val ratio = if (input.widthCm > 0.0 && !input.widthCm.isNaN()) {
            input.lengthCm / input.widthCm
        } else {
            0.0
        }
        return FormDimension(
            widthCm = input.widthCm,
            lengthCm = input.lengthCm,
            stemDiameterMm = input.stemDiameterMm,
            stemDiameterCm = stemCm,
            aspectRatio = ratio
        )
    }

    /** 逐条列出校验问题；无问题返回空表，便于上层汇总哪几项不达标。 */
    fun issuesOf(input: StrawmatFormInput): List<FormIssue> {
        val issues = ArrayList<FormIssue>()
        if (input.widthCm.isNaN() || input.lengthCm.isNaN() || input.stemDiameterMm.isNaN()) {
            issues.add(FormIssue(StrawmatFormConst.CODE_NAN, "存在 NaN 参数"))
            return issues
        }
        if (input.widthCm <= 0.0) {
            issues.add(FormIssue(StrawmatFormConst.CODE_NON_POSITIVE, "席宽非正"))
        }
        if (input.lengthCm <= 0.0) {
            issues.add(FormIssue(StrawmatFormConst.CODE_NON_POSITIVE, "席长非正"))
        }
        if (input.stemDiameterMm <= 0.0) {
            issues.add(FormIssue(StrawmatFormConst.CODE_NON_POSITIVE, "茎径非正"))
        }
        if (input.widthCm > StrawmatFormConst.MAX_SIDE_CM ||
            input.lengthCm > StrawmatFormConst.MAX_SIDE_CM
        ) {
            issues.add(FormIssue(StrawmatFormConst.CODE_OVER_LIMIT, "边长超上限"))
        }
        if (input.stemDiameterMm > StrawmatFormConst.MAX_STEM_MM) {
            issues.add(FormIssue(StrawmatFormConst.CODE_OVER_LIMIT, "茎径超上限"))
        }
        if (input.widthCm < StrawmatFormConst.MIN_SIDE_CM ||
            input.lengthCm < StrawmatFormConst.MIN_SIDE_CM
        ) {
            issues.add(FormIssue(StrawmatFormConst.CODE_BELOW_LIMIT, "边长低于下限"))
        }
        if (input.stemDiameterMm < StrawmatFormConst.MIN_STEM_MM) {
            issues.add(FormIssue(StrawmatFormConst.CODE_BELOW_LIMIT, "茎径低于下限"))
        }
        return issues
    }

    /** 按成席面积归等级。 */
    fun gradeOf(result: StrawmatFormResult): FormGrade = FormGrade.gradeOf(result.areaCm2)

    /** 需备草束数：整席用料 ÷ 单捆长度，向上取整；用料非正记 0。 */
    fun bundlesNeeded(result: StrawmatFormResult): Int {
        if (result.totalStemLengthCm <= 0.0) {
            return 0
        }
        val raw = result.totalStemLengthCm / BUNDLE_LENGTH_CM
        return ceil(raw).toInt()
    }
}
