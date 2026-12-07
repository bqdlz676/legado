package io.legado.app.core.host.pipebowlform

import kotlin.math.isFinite

/**
 * 斗身形制 Host：校验入参 → 计算容积与耗丝口径 → 组装结果。
 * 为什么 Host 不做几何计算：公式收在 Model，Host 只做顺序编排与错误码分流，
 * 二阶影响：后续换形制（直钵/椭圆钵）只需扩 Model，Host 流程不变。
 */
class PipeBowlFormHost {

    /**
     * 单件形制核算。
     * 全程不抛异常：非数值、越界、除零均转成错误码结果；失败数值回退 0.0。
     */
    fun evaluate(input: FormInput): FormResult {
        // 先判非数值：NaN/Infinity 不参与区间比较，否则比较结果恒为 false 造成误放行。
        if (!input.bowlInnerDiameterMm.isFinite() ||
            !input.bowlDepthMm.isFinite() ||
            !input.stemLengthMm.isFinite()
        ) {
            return fail(FORM_CODE_NON_FINITE)
        }
        // 内径越界：先判下限再判上限，错误码与区间注释一一对应。
        if (input.bowlInnerDiameterMm < FORM_BOWL_DIAMETER_MIN_MM ||
            input.bowlInnerDiameterMm > FORM_BOWL_DIAMETER_MAX_MM
        ) {
            return fail(FORM_CODE_DIAMETER_OUT)
        }
        // 钵深越界：零钵深在兜底模块归一，本模块按越界拒收。
        if (input.bowlDepthMm < FORM_BOWL_DEPTH_MIN_MM ||
            input.bowlDepthMm > FORM_BOWL_DEPTH_MAX_MM
        ) {
            return fail(FORM_CODE_DEPTH_OUT)
        }
        // 柄长越界：负柄长、零柄长同样在此拒收，交由兜底模块归一。
        if (input.stemLengthMm < FORM_STEM_LENGTH_MIN_MM ||
            input.stemLengthMm > FORM_STEM_LENGTH_MAX_MM
        ) {
            return fail(FORM_CODE_STEM_OUT)
        }
        // 深径比校验：比例失调单列错误码，防止尺寸各自合规但坯料形态失衡。
        val ratio = depthRatio(input.bowlInnerDiameterMm, input.bowlDepthMm)
        if (ratio < FORM_DEPTH_RATIO_MIN || ratio > FORM_DEPTH_RATIO_MAX) {
            return fail(FORM_CODE_RATIO_OUT)
        }
        // 除零防御：区间校验已保证三项为正，此处兜底防止常数被误改后出现零分母。
        if (FORM_BOWL_DIAMETER_MIN_MM <= 0.0 || FORM_BOWL_DEPTH_MIN_MM <= 0.0) {
            return fail(FORM_CODE_GUARD_ZERO)
        }
        val bowlMl = bowlVolumeMl(input.bowlInnerDiameterMm, input.bowlDepthMm)
        val stemMl = stemBoreVolumeMl(input.bowlInnerDiameterMm, input.stemLengthMm)
        // 容积为负只可能来自公式错误；非正容积不计耗丝，回退 0.0 保持结果确定。
        val grams = if (bowlMl > 0.0) tobaccoGrams(bowlMl) else 0.0
        val mouth = mouthAreaCm2(input.bowlInnerDiameterMm)
        val bore = boreAreaCm2(input.bowlInnerDiameterMm)
        return FormResult(
            ok = true,
            errorCode = FORM_CODE_OK,
            bowlVolumeMl = bowlMl,
            stemBoreVolumeMl = stemMl,
            tobaccoGrams = grams,
            mouthAreaCm2 = mouth,
            boreAreaCm2 = bore,
            depthRatio = ratio,
            message = FORM_CODE_MESSAGES.getValue(FORM_CODE_OK),
        )
    }

    /** 失败结果统一构造：数值字段全部回退 0.0，文案取错误码表。 */
    private fun fail(code: Int): FormResult {
        return FormResult(
            ok = false,
            errorCode = code,
            bowlVolumeMl = 0.0,
            stemBoreVolumeMl = 0.0,
            tobaccoGrams = 0.0,
            mouthAreaCm2 = 0.0,
            boreAreaCm2 = 0.0,
            depthRatio = 0.0,
            message = FORM_CODE_MESSAGES[code] ?: "未知错误",
        )
    }

    /**
     * 逐项校验留痕：返回三个字段各自的检查记录，供界面或日志定位问题字段。
     * 适用条件：输入可能含非有限值；本函数不抛异常，记录内说明原因。
     */
    fun checkFields(input: FormInput): List<FormFieldCheck> {
        val diameterCheck = FormFieldCheck(
            "内径",
            input.bowlInnerDiameterMm.isFinite() &&
                input.bowlInnerDiameterMm >= FORM_BOWL_DIAMETER_MIN_MM &&
                input.bowlInnerDiameterMm <= FORM_BOWL_DIAMETER_MAX_MM,
            "内径需在 ${FORM_BOWL_DIAMETER_MIN_MM}–${FORM_BOWL_DIAMETER_MAX_MM} mm",
        )
        val depthCheck = FormFieldCheck(
            "钵深",
            input.bowlDepthMm.isFinite() &&
                input.bowlDepthMm >= FORM_BOWL_DEPTH_MIN_MM &&
                input.bowlDepthMm <= FORM_BOWL_DEPTH_MAX_MM,
            "钵深需在 ${FORM_BOWL_DEPTH_MIN_MM}–${FORM_BOWL_DEPTH_MAX_MM} mm",
        )
        val stemCheck = FormFieldCheck(
            "柄长",
            input.stemLengthMm.isFinite() &&
                input.stemLengthMm >= FORM_STEM_LENGTH_MIN_MM &&
                input.stemLengthMm <= FORM_STEM_LENGTH_MAX_MM,
            "柄长需在 ${FORM_STEM_LENGTH_MIN_MM}–${FORM_STEM_LENGTH_MAX_MM} mm",
        )
        return listOf(diameterCheck, depthCheck, stemCheck)
    }

    /** 批量核算：逐条独立求值，互不影响；失败条目保留错误码，不中断整批。 */
    fun evaluateAll(inputs: List<FormInput>): List<FormResult> {
        return inputs.map { evaluate(it) }
    }

    /** 幂等校验入口：同一输入两次求值结果全等，供测试与复算场景使用。 */
    fun evaluateTwiceEqual(input: FormInput): Boolean {
        val first = evaluate(input)
        val second = evaluate(input)
        return first == second
    }

    /** 批量是否全部通过：空批视为不通过，避免把无数据误报成合格批次。 */
    fun allValid(results: List<FormResult>): Boolean {
        if (results.isEmpty()) return false
        return results.all { it.ok }
    }
}
