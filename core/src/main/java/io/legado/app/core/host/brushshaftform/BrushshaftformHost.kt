package io.legado.app.core.host.brushshaftform

import kotlin.math.PI

/**
 * 笔杆形制状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：三项入参非负且非 NaN 才进入量度；杆长为零落 SHAFT_ZERO，杆径为零落 DIAMETER_ZERO
 * （此时锥度记 0，除法前先判杆径为零，禁除零）；三项任一越出工艺区间落 OUT_OF_RANGE；
 * 正常态：握位 = 杆长 × 握位占比，锥度 = 笔头长 / 杆径，含墨容量按圆锥体积 π/3 × 半径² × 笔头长估计。
 * nowMs 仅入参透传，不取系统时钟。
 */
class BrushshaftformHost {

    /** 当前形制结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        shaftLength = 0.0,
        shaftDiameter = 0.0,
        tipLength = 0.0,
        gripLength = 0.0,
        tipTaper = 0.0,
        inkCapacity = 0.0,
        reasonCode = 0,
    )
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
    var stats: BrushshaftformStats = BrushshaftformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部形制结论，区间与零值口径只此一处。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        val nan = e.shaftLength.isNaN() || e.shaftDiameter.isNaN() || e.tipLength.isNaN()
        if (nan) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1, failedCount = stats.failedCount + 1)
            return fail(
                mark = FormMark.INVALID,
                hint = "brushshaftform-invalid-nan",
                code = CODE_INVALID_NAN,
                shaft = e.shaftLength,
                diameter = e.shaftDiameter,
                tip = e.tipLength,
            )
        }
        val negative = e.shaftLength < 0.0 || e.shaftDiameter < 0.0 || e.tipLength < 0.0
        if (negative) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1, failedCount = stats.failedCount + 1)
            return fail(
                mark = FormMark.INVALID,
                hint = "brushshaftform-invalid-negative",
                code = CODE_INVALID_NEG,
                shaft = e.shaftLength,
                diameter = e.shaftDiameter,
                tip = e.tipLength,
            )
        }
        if (e.shaftLength == 0.0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, zeroShaftCount = stats.zeroShaftCount + 1)
            lastMark = FormMark.SHAFT_ZERO
            lastHint = "brushshaftform-shaft-zero"
            reasonCode = CODE_SHAFT_ZERO
            state = FormResolution(
                reason = FormReason.SHAFT_ZERO,
                messageKey = "brushshaftform-shaft-zero",
                adviceKey = "brushshaftform-advice-set-shaft",
                resolved = false,
                shaftLength = e.shaftLength,
                shaftDiameter = e.shaftDiameter,
                tipLength = e.tipLength,
                gripLength = 0.0,
                tipTaper = 0.0,
                inkCapacity = 0.0,
                reasonCode = CODE_SHAFT_ZERO,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.shaftDiameter == 0.0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, zeroDiameterCount = stats.zeroDiameterCount + 1)
            lastMark = FormMark.DIAMETER_ZERO
            lastHint = "brushshaftform-diameter-zero"
            reasonCode = CODE_DIAMETER_ZERO
            state = FormResolution(
                reason = FormReason.DIAMETER_ZERO,
                messageKey = "brushshaftform-diameter-zero",
                adviceKey = "brushshaftform-advice-set-diameter",
                resolved = false,
                shaftLength = e.shaftLength,
                shaftDiameter = e.shaftDiameter,
                tipLength = e.tipLength,
                gripLength = 0.0,
                tipTaper = 0.0,
                inkCapacity = 0.0,
                reasonCode = CODE_DIAMETER_ZERO,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (outOfRange(e.shaftLength, e.shaftDiameter, e.tipLength)) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                outOfRangeCount = stats.outOfRangeCount + 1,
            )
            lastMark = FormMark.OUT_OF_RANGE
            lastHint = "brushshaftform-out-of-range"
            reasonCode = CODE_OUT_OF_RANGE
            state = FormResolution(
                reason = FormReason.OUT_OF_RANGE,
                messageKey = "brushshaftform-out-of-range",
                adviceKey = "brushshaftform-advice-resize",
                resolved = false,
                shaftLength = e.shaftLength,
                shaftDiameter = e.shaftDiameter,
                tipLength = e.tipLength,
                gripLength = 0.0,
                tipTaper = 0.0,
                inkCapacity = 0.0,
                reasonCode = CODE_OUT_OF_RANGE,
            )
            configured = true
            stage = FormStage.Degraded
            return state
        }
        val gripLength = e.shaftLength * GRIP_RATIO
        val tipTaper = e.tipLength / e.shaftDiameter
        val radius = e.shaftDiameter / 2.0
        val inkCapacity = PI / 3.0 * radius * radius * e.tipLength
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "brushshaftform-ready",
            adviceKey = "brushshaftform-advice-none",
            resolved = true,
            shaftLength = e.shaftLength,
            shaftDiameter = e.shaftDiameter,
            tipLength = e.tipLength,
            gripLength = gripLength,
            tipTaper = tipTaper,
            inkCapacity = inkCapacity,
            reasonCode = 0,
        )
        configured = true
        stage = FormStage.Ready
        return state
    }

    /** 越界判定：杆长、杆径、笔头长任一落在工艺区间之外即越界；区间取自传统毛笔常规量度。 */
    private fun outOfRange(shaft: Double, diameter: Double, tip: Double): Boolean {
        val shaftBad = shaft < SHAFT_MIN || shaft > SHAFT_MAX
        val diameterBad = diameter < DIAM_MIN || diameter > DIAM_MAX
        val tipBad = tip < TIP_MIN || tip > TIP_MAX
        return shaftBad || diameterBad || tipBad
    }

    /** 非法入参统一收口：回显原值，量度项记 0，落 Failed，不抛异常。 */
    private fun fail(
        mark: FormMark,
        hint: String,
        code: Int,
        shaft: Double,
        diameter: Double,
        tip: Double,
    ): FormResolution {
        lastMark = mark
        lastHint = hint
        reasonCode = code
        state = FormResolution(
            reason = FormReason.INVALID,
            messageKey = hint,
            adviceKey = "brushshaftform-advice-check-input",
            resolved = false,
            shaftLength = shaft,
            shaftDiameter = diameter,
            tipLength = tip,
            gripLength = 0.0,
            tipTaper = 0.0,
            inkCapacity = 0.0,
            reasonCode = code,
        )
        configured = true
        stage = FormStage.Failed
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            shaftLength = 0.0,
            shaftDiameter = 0.0,
            tipLength = 0.0,
            gripLength = 0.0,
            tipTaper = 0.0,
            inkCapacity = 0.0,
            reasonCode = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_NAN = 4
        const val CODE_INVALID_NEG = 3
        const val CODE_SHAFT_ZERO = 1
        const val CODE_DIAMETER_ZERO = 2
        const val CODE_OUT_OF_RANGE = 5

        /** 握位占杆长四成：传统提手握位居中偏上，四成长度便于三指撮管，余量留作笔斗与悬腕。 */
        const val GRIP_RATIO = 0.4

        const val SHAFT_MIN = 50.0
        const val SHAFT_MAX = 300.0
        const val DIAM_MIN = 4.0
        const val DIAM_MAX = 30.0
        const val TIP_MIN = 5.0
        const val TIP_MAX = 80.0
    }
}
