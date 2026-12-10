package io.legado.app.core.host.bellform

/**
 * bellform 形制判定宿主：把三维量测采样转成确定的形制结果。
 * 适用条件：口沿径、腹深、足高同为毫米口径；量测缺失以 NaN 表示。
 * 设计约束：任何非法或越界入参都返回带错误码的 FormResult，绝不抛异常，
 * 保证图谱页在残件、缺测、录入噪声下仍能渲染兜底卡片。
 */
class BellformHost {

    /** 主入口：逐段校验后再算比例，校验顺序按“先缺失、再符号、后量程”排列。 */
    fun inspect(rim: Double, belly: Double, leg: Double): FormResult {
        val sample = RimSample(rim, belly, leg)
        val nanErr = checkNaN(rim, belly, leg)
        if (nanErr != FormError.OK) {
            return fail(sample, nanErr)
        }
        if (rim == 0.0 && belly == 0.0 && leg == 0.0) {
            return fail(sample, FormError.EMPTY_SAMPLE)
        }
        if (rim <= 0.0 || belly <= 0.0 || leg <= 0.0) {
            return fail(sample, FormError.NON_POSITIVE)
        }
        if (rim < FORM_MIN_MM) {
            return fail(sample, FormError.RIM_TOO_NARROW)
        }
        if (leg < FORM_MIN_MM) {
            return fail(sample, FormError.LEG_TOO_SHORT)
        }
        if (rim > FORM_MAX_MM || belly > FORM_MAX_MM || leg > FORM_MAX_MM) {
            return fail(sample, FormError.OUT_OF_RANGE)
        }
        // 腹深显著超过口沿径两倍时器形比例失常，单列错误码供拓片复核。
        if (belly > rim * 2.2) {
            return fail(sample, FormError.BELLY_TOO_DEEP)
        }
        return classify(sample)
    }

    /** 采样对象入口：复用标量校验，避免两条判定口径不一致。 */
    fun inspectSample(sample: RimSample): FormResult {
        return inspect(sample.rimDiameter, sample.bellyDepth, sample.legHeight)
    }

    /** 有效性判断：只有错误码为 OK 的结果才进入正式图谱排序。 */
    fun isPlausible(result: FormResult): Boolean {
        return result.error == FormError.OK
    }

    /** 规整度分级：复用模型层阈值，宿主不另立标准，避免两套规整度口径。 */
    fun symmetryGrade(result: FormResult): SymmetryGrade {
        return symmetryGradeOf(result.symmetry)
    }

    /** 结果描述：把分类、比例与规整度拼成一句确定文本，供卡片副标题使用。 */
    fun describe(result: FormResult): String {
        if (result.error != FormError.OK) {
            return "形制待考：${result.error.message}"
        }
        val grade = symmetryGrade(result).label
        val ratioText = "%.2f".format(result.bellyToRim)
        return "${result.formClass.label}，腹深口径比 $ratioText，规整度$grade"
    }

    /** 两条结果排序：有效优先，同有效按对称性高者在前，保证榜单可复现。 */
    fun compare(a: FormResult, b: FormResult): Int {
        val plausibleA = if (a.error == FormError.OK) 1 else 0
        val plausibleB = if (b.error == FormError.OK) 1 else 0
        if (plausibleA != plausibleB) {
            return plausibleA - plausibleB
        }
        return b.symmetry.compareTo(a.symmetry)
    }

    /** 足身比例文本：足高占腹深的比值换算为百分比，供图谱标注足身关系。 */
    fun legProportionText(result: FormResult): String {
        if (result.error != FormError.OK || result.legToBelly.isNaN()) {
            return "足身比例待考"
        }
        val percent = "%.0f".format(result.legToBelly * 100)
        return "足高占腹深 $percent%"
    }

    /** NaN 预检：任一尺寸缺测即归 NAN_INPUT，比值计算前先拦下来防传染。 */
    private fun checkNaN(rim: Double, belly: Double, leg: Double): FormError {
        if (rim.isNaN() || belly.isNaN() || leg.isNaN()) {
            return FormError.NAN_INPUT
        }
        return FormError.OK
    }

    /** 分类与评分：比例用原始尺寸相除，对称性按足高相对腹深中轴的偏差归一。 */
    private fun classify(sample: RimSample): FormResult {
        val bellyToRim = sample.bellyDepth / sample.rimDiameter
        val legToBelly = sample.legHeight / sample.bellyDepth
        val symmetry = 1.0 - clamp01(deviationRatio(sample.legHeight, sample.bellyDepth))
        val formClass = resolveClass(bellyToRim, legToBelly)
        val note = when (formClass) {
            FormClass.TALL_LEG -> "足高占腹深八成以上，按高足鬲形归置"
            FormClass.DEEP_BELLY -> "腹深接近口沿径，深腹特征明显"
            FormClass.WIDE_MOUTH -> "腹深居中等，侈口宽腹"
            FormClass.SHALLOW_BELLY -> "腹深偏浅，盆形倾向"
            FormClass.ABNORMAL -> "比例超出常见器形区间，待考"
        }
        return FormResult(
            sample = sample,
            formClass = formClass,
            bellyToRim = bellyToRim,
            legToBelly = legToBelly,
            symmetry = symmetry,
            error = FormError.OK,
            note = note
        )
    }

    /** 形制分档：先看足高比是否达到高足门槛，再按腹深/口径比落档，等值归入深档一侧。 */
    private fun resolveClass(bellyToRim: Double, legToBelly: Double): FormClass {
        if (legToBelly >= FORM_LEG_TALL) {
            return FormClass.TALL_LEG
        }
        return when {
            bellyToRim >= FORM_RATIO_DEEP -> FormClass.DEEP_BELLY
            bellyToRim >= FORM_RATIO_MIDDLE -> FormClass.WIDE_MOUTH
            bellyToRim >= FORM_RATIO_SHALLOW -> FormClass.SHALLOW_BELLY
            else -> FormClass.ABNORMAL
        }
    }

    /** 兜底结果：错误码、零值比例与异形分类一并写死，保证调用方拿到非空确定对象。 */
    private fun fail(sample: RimSample, error: FormError): FormResult {
        return FormResult(
            sample = sample,
            formClass = FormClass.ABNORMAL,
            bellyToRim = 0.0,
            legToBelly = 0.0,
            symmetry = 0.0,
            error = error,
            note = error.message
        )
    }
}
