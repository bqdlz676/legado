package io.legado.app.core.host.longtableform

/**
 * 案面形制状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：
 * 1. 先查 NaN：任一维度为 NaN 落 NAN_INPUT——NaN 参与大小比较恒为 false，
 *    若不前置拦截，会漏过负值/零值分支直接算出脏数据。
 * 2. 再查负值：任一维度 < 0 落 NEGATIVE_INPUT。
 * 3. 再查零值：长/宽/厚任一为零落对应 Empty 态，面积材积按零记，挠度不做除法。
 * 4. 再查超上限：超出工艺取材尺寸落 OVER_LIMIT。
 * 5. 合法几何：面积 = 长×宽；材积 = 长×宽×厚；截面惯性矩 I = 宽×厚³/12；
 *    跨中挠度按简支梁跨中集中载式 δ = P·L³/(48·E·I) 估算；
 *    允许挠度取传统案面限值 L/250；δ ≤ 限值落 Ready，否则落 Degraded。
 * 挠度式偏保守：集中载比均布载挠度更大，案作注记只用于比较厚薄取舍，不作施工图依据。
 * nowMs 仅入参透传，不取系统时钟。
 */
class LongtableformHost {

    /** 当前形制结论（不可变，外部只读）。 */
    var state: FormResolution = emptyResolution(0.0, 0.0, 0.0)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LongtableformStats = LongtableformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        // 前置 NaN 拦截：Double.NaN 比较恒 false，必须用 isNaN 显式判，否则脏数据漏网。
        if (e.lengthMm.isNaN() || e.widthMm.isNaN() || e.thickMm.isNaN()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1, nanCount = stats.nanCount + 1)
            return fail(
                reason = FormReason.NAN_INPUT,
                mark = FormMark.NAN_INPUT,
                hint = "longtableform-nan-input",
                code = CODE_NAN_INPUT,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                advice = "longtableform-advice-check-numeric",
            )
        }
        // 负值拦截：木材尺寸不可能为负，负值视为录入错误，不参与几何估算。
        if (e.lengthMm < 0.0 || e.widthMm < 0.0 || e.thickMm < 0.0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return fail(
                reason = FormReason.NEGATIVE_INPUT,
                mark = FormMark.NEGATIVE_INPUT,
                hint = "longtableform-negative-input",
                code = CODE_NEGATIVE_INPUT,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                advice = "longtableform-advice-set-positive",
            )
        }
        // 零值分维度收口：板厚为零单独计数，便于观察「有面无胎」的录入漏项。
        if (e.lengthMm == 0.0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return zeroCase(
                reason = FormReason.LENGTH_ZERO,
                mark = FormMark.LENGTH_ZERO,
                hint = "longtableform-length-zero",
                code = CODE_LENGTH_ZERO,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                advice = "longtableform-advice-set-length",
            )
        }
        if (e.widthMm == 0.0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return zeroCase(
                reason = FormReason.WIDTH_ZERO,
                mark = FormMark.WIDTH_ZERO,
                hint = "longtableform-width-zero",
                code = CODE_WIDTH_ZERO,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                advice = "longtableform-advice-set-width",
            )
        }
        if (e.thickMm == 0.0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, zeroThickCount = stats.zeroThickCount + 1)
            return zeroCase(
                reason = FormReason.THICK_ZERO,
                mark = FormMark.THICK_ZERO,
                hint = "longtableform-thick-zero",
                code = CODE_THICK_ZERO,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                advice = "longtableform-advice-set-thick",
            )
        }
        // 超上限收口：取材尺寸超出常案工艺区间，避免把巨型板料算进常规用料估算。
        if (e.lengthMm > MAX_LENGTH_MM || e.widthMm > MAX_WIDTH_MM || e.thickMm > MAX_THICK_MM) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1, overLimitCount = stats.overLimitCount + 1)
            return fail(
                reason = FormReason.OVER_LIMIT,
                mark = FormMark.OVER_LIMIT,
                hint = "longtableform-over-limit",
                code = CODE_OVER_LIMIT,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                advice = "longtableform-advice-split-board",
            )
        }
        // 合法几何：面积与材积先算，供后续开料与配板直接取用。
        val area = e.lengthMm * e.widthMm
        val volume = area * e.thickMm
        // 截面惯性矩 I = b·h³/12：板厚三次方，厚薄对刚度影响最大，这也是加厚比加宽更抗弯的原因。
        val inertia = e.widthMm * e.thickMm * e.thickMm * e.thickMm / 12.0
        // 挠度估算：惯性矩已非零（板厚 > 0），分母安全；若惯性矩因异常落零则挠度记 0，不做除法。
        val deflection = if (inertia > 0.0) {
            LIVE_LOAD_N * e.lengthMm * e.lengthMm * e.lengthMm / (48.0 * WOOD_MODULUS_MPA * inertia)
        } else {
            0.0
        }
        // 允许挠度 = 跨长/250：传统木作起拱与验收的常用比例，跨长已非零，除法安全。
        val allowable = e.lengthMm / ALLOWABLE_RATIO
        val ratio = if (e.lengthMm > 0.0) deflection / e.lengthMm * 100.0 else 0.0
        val spanThick = if (e.thickMm > 0.0) e.lengthMm / e.thickMm else 0.0
        val within = deflection <= allowable
        if (within) {
            stats = stats.copy(readyCount = stats.readyCount + 1)
            lastMark = FormMark.READY
            lastHint = ""
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.READY,
                messageKey = "longtableform-ready",
                adviceKey = "longtableform-advice-none",
                resolved = true,
                lengthMm = e.lengthMm,
                widthMm = e.widthMm,
                thickMm = e.thickMm,
                areaMm2 = area,
                volumeMm3 = volume,
                momentInertia = inertia,
                deflectionMm = deflection,
                deflectionRatio = ratio,
                spanThickRatio = spanThick,
                allowableDeflectionMm = allowable,
                withinLimit = true,
            )
            configured = true
            stage = FormStage.Ready
        } else {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = FormMark.READY
            lastHint = "longtableform-deflection-over"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.READY,
                messageKey = "longtableform-degraded",
                adviceKey = "longtableform-advice-thicken",
                resolved = false,
                lengthMm = e.lengthMm,
                widthMm = e.widthMm,
                thickMm = e.thickMm,
                areaMm2 = area,
                volumeMm3 = volume,
                momentInertia = inertia,
                deflectionMm = deflection,
                deflectionRatio = ratio,
                spanThickRatio = spanThick,
                allowableDeflectionMm = allowable,
                withinLimit = false,
            )
            configured = true
            stage = FormStage.Degraded
        }
        return state
    }

    private fun zeroCase(
        reason: FormReason,
        mark: FormMark,
        hint: String,
        code: Int,
        length: Double,
        width: Double,
        thick: Double,
        advice: String,
    ): FormResolution {
        lastMark = mark
        lastHint = hint
        reasonCode = code
        state = FormResolution(
            reason = reason,
            messageKey = hint,
            adviceKey = advice,
            resolved = false,
            lengthMm = length,
            widthMm = width,
            thickMm = thick,
            areaMm2 = 0.0,
            volumeMm3 = 0.0,
            momentInertia = 0.0,
            deflectionMm = 0.0,
            deflectionRatio = 0.0,
            spanThickRatio = 0.0,
            allowableDeflectionMm = 0.0,
            withinLimit = false,
        )
        configured = true
        stage = FormStage.Empty
        return state
    }

    private fun fail(
        reason: FormReason,
        mark: FormMark,
        hint: String,
        code: Int,
        length: Double,
        width: Double,
        thick: Double,
        advice: String,
    ): FormResolution {
        lastMark = mark
        lastHint = hint
        reasonCode = code
        state = FormResolution(
            reason = reason,
            messageKey = hint,
            adviceKey = advice,
            resolved = false,
            lengthMm = length,
            widthMm = width,
            thickMm = thick,
            areaMm2 = 0.0,
            volumeMm3 = 0.0,
            momentInertia = 0.0,
            deflectionMm = 0.0,
            deflectionRatio = 0.0,
            spanThickRatio = 0.0,
            allowableDeflectionMm = 0.0,
            withinLimit = false,
        )
        configured = true
        stage = FormStage.Failed
        return state
    }

    private fun onReset(): FormResolution {
        state = emptyResolution(0.0, 0.0, 0.0)
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    private fun emptyResolution(length: Double, width: Double, thick: Double): FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        lengthMm = length,
        widthMm = width,
        thickMm = thick,
        areaMm2 = 0.0,
        volumeMm3 = 0.0,
        momentInertia = 0.0,
        deflectionMm = 0.0,
        deflectionRatio = 0.0,
        spanThickRatio = 0.0,
        allowableDeflectionMm = 0.0,
        withinLimit = false,
    )

    companion object {
        // 错误码：与 reason 一一对应，壳层可按码分流，不靠字符串比对。
        const val CODE_NEGATIVE_INPUT = 1
        const val CODE_LENGTH_ZERO = 2
        const val CODE_WIDTH_ZERO = 3
        const val CODE_THICK_ZERO = 4
        const val CODE_OVER_LIMIT = 5
        const val CODE_NAN_INPUT = 6

        // 工艺取材上限（mm）：常案尺寸区间，超出即视为需拼板或另行放样。
        const val MAX_LENGTH_MM = 5000.0
        const val MAX_WIDTH_MM = 2000.0
        const val MAX_THICK_MM = 200.0

        // 抗弯估算常数：E 取软硬木顺纹模量均值 9000 N/mm²；P 为案面折算集中载 1500 N。
        const val WOOD_MODULUS_MPA = 9000.0
        const val LIVE_LOAD_N = 1500.0

        // 允许挠度跨长比 1/250：传统案面验收常用限值，跨长超出此挠度即提示加厚或起拱。
        const val ALLOWABLE_RATIO = 250.0
    }
}
