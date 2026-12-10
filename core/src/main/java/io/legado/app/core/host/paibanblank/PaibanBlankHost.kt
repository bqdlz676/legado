package io.legado.app.core.host.paibanblank

import io.legado.app.core.host.paibanblank.PaibanBlankDefaults as D

/**
 * 空态兜底 Host 层：六种异常输入各自走确定的回落路径。
 * 设计约束：任何分支都返回 [PaibanBlankOutcome] 对象；NaN、Inf、负值、
 * 极巨、极微都在本层消化，绝不把异常抛给上游。
 */
class PaibanBlankHost {

    /** 空舞姿：姿态整体缺失，三项全部回落默认值。 */
    fun fromEmptyPose(): PaibanBlankOutcome = PaibanBlankOutcome(
        kind = PaibanBlankKind.EMPTY_POSE,
        sleeveLen = D.SLEEVE,
        tiltDeg = D.TILT,
        step = D.STEP,
        code = PaibanBlankKind.EMPTY_POSE.code,
        message = "姿态缺失，按默认直立舞姿兜底",
        recovered = true
    )

    /** 零袖长：袖长回落默认袖长；倾角与步距缺失时各自回落默认值。 */
    fun fromZeroSleeve(tiltDeg: Double = D.TILT, step: Double = D.STEP): PaibanBlankOutcome =
        PaibanBlankOutcome(
            kind = PaibanBlankKind.ZERO_SLEEVE,
            sleeveLen = D.SLEEVE,
            tiltDeg = safe(tiltDeg, D.TILT),
            step = safe(step, D.STEP),
            code = PaibanBlankKind.ZERO_SLEEVE.code,
            message = "袖长为零，按默认袖长兜底",
            recovered = true
        )

    /** 负步距：步距回落 0；袖长与倾角缺失时各自回落默认值。 */
    fun fromNegativeStep(sleeveLen: Double = D.SLEEVE, tiltDeg: Double = D.TILT): PaibanBlankOutcome =
        PaibanBlankOutcome(
            kind = PaibanBlankKind.NEGATIVE_STEP,
            sleeveLen = safe(sleeveLen, D.SLEEVE),
            tiltDeg = safe(tiltDeg, D.TILT),
            step = 0.0,
            code = PaibanBlankKind.NEGATIVE_STEP.code,
            message = "步距为负，按零步距兜底",
            recovered = true
        )

    /** 全 NaN：三项均缺失，整体回落默认值。 */
    fun fromAllNaN(): PaibanBlankOutcome = PaibanBlankOutcome(
        kind = PaibanBlankKind.ALL_NAN,
        sleeveLen = D.SLEEVE,
        tiltDeg = D.TILT,
        step = D.STEP,
        code = PaibanBlankKind.ALL_NAN.code,
        message = "三项均为缺失值，按默认舞姿兜底",
        recovered = true
    )

    /** 极巨：超阈值项夹取到上限并保留符号；未超项安全回落。 */
    fun fromHuge(sleeveLen: Double, tiltDeg: Double, step: Double): PaibanBlankOutcome =
        PaibanBlankOutcome(
            kind = PaibanBlankKind.HUGE,
            sleeveLen = clampHuge(sleeveLen, D.SLEEVE),
            tiltDeg = clampHuge(tiltDeg, D.TILT),
            step = clampHuge(step, D.STEP),
            code = PaibanBlankKind.HUGE.code,
            message = "存在极巨值，已夹取到上限",
            recovered = true
        )

    /** 极微：非零但小于阈值的项按 0 处理；缺失项回落默认值。 */
    fun fromTiny(sleeveLen: Double, tiltDeg: Double, step: Double): PaibanBlankOutcome =
        PaibanBlankOutcome(
            kind = PaibanBlankKind.TINY,
            sleeveLen = zeroTiny(sleeveLen, D.SLEEVE),
            tiltDeg = zeroTiny(tiltDeg, D.TILT),
            step = zeroTiny(step, D.STEP),
            code = PaibanBlankKind.TINY.code,
            message = "存在极微值，按零值处理",
            recovered = true
        )

    /**
     * 总路由：按固定优先级判定命中哪一类空态。
     * 优先级写死：全 NaN → 极巨 → 负步距 → 零袖长 → 极微 → 有效。
     * 为什么这个顺序：全 NaN 必须最先判，否则 NaN 参与大小比较会误落其余分支；
     * 极巨先于负值拦截，避免超大负值被当成普通负步距。
     */
    fun guard(sleeveLen: Double, tiltDeg: Double, step: Double): PaibanBlankOutcome {
        if (sleeveLen.isNaN() && tiltDeg.isNaN() && step.isNaN()) {
            return fromAllNaN()
        }
        if (isExtreme(sleeveLen) || isExtreme(tiltDeg) || isExtreme(step)) {
            return fromHuge(sleeveLen, tiltDeg, step)
        }
        if (step < 0.0) {
            return fromNegativeStep(sleeveLen, tiltDeg)
        }
        if (sleeveLen == 0.0) {
            return fromZeroSleeve(tiltDeg, step)
        }
        if (isTiny(sleeveLen) || isTiny(tiltDeg) || isTiny(step)) {
            return fromTiny(sleeveLen, tiltDeg, step)
        }
        return PaibanBlankOutcome(
            kind = PaibanBlankKind.EMPTY_POSE,
            sleeveLen = safe(sleeveLen, D.SLEEVE),
            tiltDeg = safe(tiltDeg, D.TILT),
            step = safe(step, D.STEP),
            code = PaibanBlankCode.OK,
            message = "有效输入，未触发兜底",
            recovered = false
        )
    }

    /** 批量路由：逐条独立兜底，顺序与输入一致；空表返回空表。 */
    fun guardAll(inputs: List<Triple<Double, Double, Double>>): List<PaibanBlankOutcome> =
        inputs.map { guard(it.first, it.second, it.third) }

    /** 兜底报告：把一条结果转成可留痕的报告行，归一化三项打包带出。 */
    fun reportOf(outcome: PaibanBlankOutcome): PaibanBlankReport = PaibanBlankReport(
        kind = outcome.kind,
        code = outcome.code,
        recovered = outcome.recovered,
        normalized = Triple(outcome.sleeveLen, outcome.tiltDeg, outcome.step)
    )

    /** 默认三元组：空舞姿与全 NaN 分支共用同一份回落值。 */
    fun defaults(): Triple<Double, Double, Double> =
        Triple(D.SLEEVE, D.TILT, D.STEP)

    /** 预检：返回首个命中的空态类别；无命中返回 null，路由前可先摸底。 */
    fun precheck(sleeveLen: Double, tiltDeg: Double, step: Double): PaibanBlankKind? = when {
        PaibanBlankPredicates.allNaN(sleeveLen, tiltDeg, step) -> PaibanBlankKind.ALL_NAN
        PaibanBlankPredicates.anyHuge(sleeveLen, tiltDeg, step) -> PaibanBlankKind.HUGE
        PaibanBlankPredicates.negativeStep(step) -> PaibanBlankKind.NEGATIVE_STEP
        PaibanBlankPredicates.zeroSleeve(sleeveLen) -> PaibanBlankKind.ZERO_SLEEVE
        PaibanBlankPredicates.anyTiny(sleeveLen, tiltDeg, step) -> PaibanBlankKind.TINY
        else -> null
    }

    /** 归一化三元组：guard 之后直接取干净三项，避免上游再判 NaN。 */
    fun normalized(sleeveLen: Double, tiltDeg: Double, step: Double): Triple<Double, Double, Double> {
        val o = guard(sleeveLen, tiltDeg, step)
        return Triple(o.sleeveLen, o.tiltDeg, o.step)
    }

    /** 错误码释义：六类空态与有效各有确定文案。 */
    fun explain(code: Int): String = when (code) {
        PaibanBlankCode.OK -> "有效"
        PaibanBlankKind.EMPTY_POSE.code -> "空舞姿"
        PaibanBlankKind.ZERO_SLEEVE.code -> "零袖长"
        PaibanBlankKind.NEGATIVE_STEP.code -> "负步距"
        PaibanBlankKind.ALL_NAN.code -> "全 NaN"
        PaibanBlankKind.HUGE.code -> "极巨"
        PaibanBlankKind.TINY.code -> "极微"
        else -> "未知空态"
    }

    /** 缺失值回落：NaN 取默认值，有限值原样返回。 */
    private fun safe(value: Double, default: Double): Double =
        if (value.isNaN()) default else value

    /** 极巨判定：绝对值超阈值即算；NaN 不算极巨，交给全 NaN 分支。 */
    private fun isExtreme(value: Double): Boolean =
        !value.isNaN() && kotlin.math.abs(value) > D.EXTREME

    /** 极微判定：非零、非 NaN、绝对值小于阈值。 */
    private fun isTiny(value: Double): Boolean =
        !value.isNaN() && value != 0.0 && kotlin.math.abs(value) < D.TINY

    /** 极巨夹取：超阈值项压到 ±上限；缺失项回落默认值。 */
    private fun clampHuge(value: Double, default: Double): Double {
        if (value.isNaN()) return default
        if (value > D.EXTREME) return D.CLAMP_MAX
        if (value < -D.EXTREME) return -D.CLAMP_MAX
        return value
    }

    /** 极微清零：落入 (0, 阈值) 或 (-阈值, 0) 的项记 0；缺失项回落默认值。 */
    private fun zeroTiny(value: Double, default: Double): Double {
        if (value.isNaN()) return default
        if (kotlin.math.abs(value) < D.TINY) return 0.0
        return value
    }
}
