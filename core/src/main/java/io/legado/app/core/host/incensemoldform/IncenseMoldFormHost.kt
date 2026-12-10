package io.legado.app.core.host.incensemoldform

/**
 * 形制 Host：负责入参校验与工艺换算编排。
 * 设计约束：越界一律返回带错误码的确定结果，不抛异常；所有除法先判分母，禁除零。
 */
class IncenseMoldFormHost {

    /**
     * 逐字段校验，返回错误码；MoldFormError.OK 表示全部通过。
     * 先拦非有限值，避免 NaN 参与量程比较恒为 false 而漏放非法条目。
     */
    fun validate(input: MoldFormInput): Int {
        // 先拦非有限值：NaN 与 ±Inf 不参与量程比较，否则比较结果恒为 false 会漏放。
        if (!input.diameterMm.isFinite() || !input.lineLengthMm.isFinite() || !input.grooveWidthMm.isFinite()) {
            return MoldFormError.ERR_NONFINITE
        }
        if (input.diameterMm < MoldFormConst.DIAMETER_MIN || input.diameterMm > MoldFormConst.DIAMETER_MAX) {
            return MoldFormError.ERR_DIAMETER
        }
        if (input.lineLengthMm < MoldFormConst.LENGTH_MIN || input.lineLengthMm > MoldFormConst.LENGTH_MAX) {
            return MoldFormError.ERR_LENGTH
        }
        if (input.grooveWidthMm < MoldFormConst.WIDTH_MIN || input.grooveWidthMm > MoldFormConst.WIDTH_MAX) {
            return MoldFormError.ERR_WIDTH
        }
        return MoldFormError.OK
    }

    /** 校验通过后做换算；失败分支直接返回零值结果，错误信息按字段给出可定位原因。 */
    fun compute(input: MoldFormInput): MoldFormResult {
        val code = validate(input)
        if (code != MoldFormError.OK) {
            return MoldFormResult.fail(code, messageFor(code, input), input)
        }
        val depth = MoldFormMath.grooveDepthMm(input.grooveWidthMm)
        val grams = MoldFormMath.powderGrams(input.lineLengthMm, input.grooveWidthMm, depth)
        val minutes = MoldFormMath.burnMinutes(input.lineLengthMm)
        val times = MoldFormMath.pressTimes(input.lineLengthMm)
        return MoldFormResult(
            ok = true,
            errorCode = MoldFormError.OK,
            errorMessage = "ok",
            diameterMm = input.diameterMm,
            lineLengthMm = input.lineLengthMm,
            grooveWidthMm = input.grooveWidthMm,
            powderGrams = grams,
            burnMinutes = minutes,
            pressTimes = times
        )
    }

    /** 错误文案与错误码一一对应，便于上层按码分流，也便于测试逐码断言。 */
    private fun messageFor(code: Int, input: MoldFormInput): String = when (code) {
        MoldFormError.ERR_DIAMETER ->
            "篆径 ${input.diameterMm} mm 超出 ${MoldFormConst.DIAMETER_MIN}-${MoldFormConst.DIAMETER_MAX} mm"
        MoldFormError.ERR_LENGTH ->
            "纹路总长 ${input.lineLengthMm} mm 超出 ${MoldFormConst.LENGTH_MIN}-${MoldFormConst.LENGTH_MAX} mm"
        MoldFormError.ERR_WIDTH ->
            "槽宽 ${input.grooveWidthMm} mm 超出 ${MoldFormConst.WIDTH_MIN}-${MoldFormConst.WIDTH_MAX} mm"
        MoldFormError.ERR_NONFINITE ->
            "存在 NaN 或无穷大参数，无法换算"
        else -> "未知错误"
    }

    /** 批量换算：逐条独立校验，单条失败不影响其余条目，结果顺序与输入一致。 */
    fun computeAll(inputs: List<MoldFormInput>): List<MoldFormResult> =
        inputs.map { compute(it) }

    /** 供报表层快速统计成功条数，避免上层重复判 ok 字段。 */
    fun successCount(results: List<MoldFormResult>): Int =
        results.count { it.ok }

    /** 供报表层按错误码归集失败条目，定位是哪一类形制参数集中越界。 */
    fun failByCode(results: List<MoldFormResult>): Map<Int, Int> {
        val bucket = HashMap<Int, Int>()
        for (r in results) {
            if (!r.ok) {
                bucket[r.errorCode] = (bucket[r.errorCode] ?: 0) + 1
            }
        }
        return bucket
    }

    /** 形制检视：换算之外给出适配与粗细提示，warning 文案逐条可定位。 */
    fun inspect(input: MoldFormInput): MoldFormInspection {
        val fits = MoldFormMath.fitsDisk(input.lineLengthMm, input.diameterMm)
        val thin = input.grooveWidthMm.isFinite() && input.grooveWidthMm < 1.0
        val warnings = ArrayList<String>()
        if (!fits) warnings.add("纹路总长超出盘面可容长度，走线易压边")
        if (thin) warnings.add("槽宽窄于 1 mm，起模易断")
        if (input.lineLengthMm.isFinite() && input.lineLengthMm > MoldFormConst.LENGTH_MAX) {
            warnings.add("纹路总长超量程")
        }
        return MoldFormInspection(
            fitsDisk = fits,
            thinGroove = thin,
            denseLine = !fits,
            warnings = warnings
        )
    }

    /** 两枚对照：粉量比与燃时比均为左除右；右项为零时比值记零，不抛异常。 */
    fun compare(left: MoldFormResult, right: MoldFormResult): FormCompare {
        val powderRatio = if (right.powderGrams > 0.0) left.powderGrams / right.powderGrams else 0.0
        val minutesRatio = if (right.burnMinutes > 0.0) left.burnMinutes / right.burnMinutes else 0.0
        val powderWinner = when {
            left.powderGrams < right.powderGrams -> "left"
            left.powderGrams > right.powderGrams -> "right"
            else -> "tie"
        }
        val minutesWinner = when {
            left.burnMinutes < right.burnMinutes -> "left"
            left.burnMinutes > right.burnMinutes -> "right"
            else -> "tie"
        }
        return FormCompare(
            powderRatio = powderRatio,
            minutesRatio = minutesRatio,
            powderWinner = powderWinner,
            minutesWinner = minutesWinner,
            note = "比值小于 1 表示 left 更优"
        )
    }

    /** 单毫米耗粉：供两枚篆模横向比较粉柱厚薄，失败条目返回零。 */
    fun powderPerMilli(result: MoldFormResult): Double =
        MoldFormMath.powderPerMm(result.lineLengthMm, result.powderGrams)

    /** 槽线投影面积：灰面负载参考，几何量非法时返回零。 */
    fun grooveArea(result: MoldFormResult): Double =
        MoldFormMath.grooveAreaMm2(result.lineLengthMm, result.grooveWidthMm)
}
