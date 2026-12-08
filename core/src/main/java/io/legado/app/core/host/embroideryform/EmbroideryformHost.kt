package io.legado.app.core.host.embroideryform

import kotlin.math.floor

/**
 * 绣地形制配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：入参先过非数闸门（NaN/无穷一律 NAN_INPUT），再按边长 → 针距 → 线粗顺序收口；
 * 针距为零在做除法之前拦截，故内部不存在除零；线粗非正判 THREAD_INVALID。
 * 核算口径：面积 = 长 × 宽；格点 = 整格数 + 1（起针点与末针各占一格）；
 * 针数 = 长边格点 × 宽边格点；每针用线长 = 针距 + 线粗（针迹跨一个针距，
 * 另加线粗穿绕布面的余量，线越粗进出布面越长），总长 = 针数 × 每针用线长。
 * nowMs 仅入参透传，不取系统时钟。
 */
class EmbroideryformHost {

    /** 当前形制结论（不可变，外部只读）。 */
    var state: FormResolution = blankResolution()
        private set

    /** 宿主显式三态：Ready / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** 失败原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: EmbroideryformStats = EmbroideryformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先累计 eventTotal，再按 Inspect 核算或 Reset 复位，判定与累计统计在同一处收口。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        // 第一道闸门：任一是 NaN 或无穷，后续乘除都会出脏值，先整体拦下，不参与逐级判定。
        if (isNonFinite(e.widthMm) || isNonFinite(e.heightMm) ||
            isNonFinite(e.spacingMm) || isNonFinite(e.threadMm)
        ) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1, nanCount = stats.nanCount + 1)
            lastMark = FormMark.NAN_INPUT
            lastHint = "embroideryform-nan-input"
            reasonCode = CODE_NAN_INPUT
            stage = FormStage.Failed
            state = blankResolution(
                widthMm = e.widthMm,
                heightMm = e.heightMm,
                spacingMm = e.spacingMm,
                threadMm = e.threadMm,
                reason = FormReason.NAN_INPUT,
            )
            configured = true
            return state
        }
        // 第二道闸门：绣面边长非正，没有可落针的布面，归空态而非失败，提示补全尺寸。
        if (e.widthMm <= 0.0 || e.heightMm <= 0.0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                groundZeroCount = stats.groundZeroCount + 1,
            )
            lastMark = FormMark.GROUND_ZERO
            lastHint = "embroideryform-ground-zero"
            reasonCode = 0
            state = blankResolution(
                widthMm = e.widthMm,
                heightMm = e.heightMm,
                spacingMm = e.spacingMm,
                threadMm = e.threadMm,
                reason = FormReason.GROUND_ZERO,
                messageKey = "embroideryform-ground-zero",
                adviceKey = "embroideryform-advice-set-ground",
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        // 第三道闸门：针距非正会让格点除法退化，必须在除之前拦下；此处不做任何除法。
        if (e.spacingMm <= 0.0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                spacingZeroCount = stats.spacingZeroCount + 1,
            )
            lastMark = FormMark.SPACING_ZERO
            lastHint = "embroideryform-spacing-zero"
            reasonCode = CODE_SPACING_ZERO
            state = blankResolution(
                widthMm = e.widthMm,
                heightMm = e.heightMm,
                spacingMm = e.spacingMm,
                threadMm = e.threadMm,
                reason = FormReason.SPACING_ZERO,
                messageKey = "embroideryform-spacing-zero",
                adviceKey = "embroideryform-advice-set-spacing",
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        // 第四道闸门：线粗非正无法估算穿绕余量，归失败态，需重取绣线。
        if (e.threadMm <= 0.0) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                threadInvalidCount = stats.threadInvalidCount + 1,
            )
            lastMark = FormMark.THREAD_INVALID
            lastHint = "embroideryform-thread-invalid"
            reasonCode = CODE_THREAD_INVALID
            state = blankResolution(
                widthMm = e.widthMm,
                heightMm = e.heightMm,
                spacingMm = e.spacingMm,
                threadMm = e.threadMm,
                reason = FormReason.THREAD_INVALID,
                messageKey = "embroideryform-thread-invalid",
                adviceKey = "embroideryform-advice-set-thread",
            )
            configured = true
            stage = FormStage.Failed
            return state
        }
        // 正常核算：面积先算；格点按整格分度，小数余量并入末格，不另加半针。
        val area = e.widthMm * e.heightMm
        val cols = floor(e.widthMm / e.spacingMm).toLong() + 1L
        val rows = floor(e.heightMm / e.spacingMm).toLong() + 1L
        // 格点至少各为 1：边长小于一个针距时只落起针与收针两点，不出现零格点。
        val safeCols = if (cols < 1L) 1L else cols
        val safeRows = if (rows < 1L) 1L else rows
        val stitches = safeCols * safeRows
        val perStitch = e.spacingMm + e.threadMm
        val threadLength = stitches * perStitch
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            totalAreaMm2 = stats.totalAreaMm2 + area,
            totalStitchCount = stats.totalStitchCount + stitches,
            totalThreadLengthMm = stats.totalThreadLengthMm + threadLength,
        )
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "embroideryform-ready",
            adviceKey = "embroideryform-advice-none",
            resolved = true,
            widthMm = e.widthMm,
            heightMm = e.heightMm,
            spacingMm = e.spacingMm,
            threadMm = e.threadMm,
            areaMm2 = area,
            cols = safeCols,
            rows = safeRows,
            stitchCount = stitches,
            threadLengthMm = threadLength,
        )
        configured = true
        stage = FormStage.Ready
        return state
    }

    private fun onReset(): FormResolution {
        state = blankResolution()
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    /** 非数判定：NaN 与正负无穷都视为不可参与运算；Double 自带判定，不外借平台类。 */
    private fun isNonFinite(x: Double): Boolean = x.isNaN() || x.isInfinite()

    /** 空结论工厂：非法入参也回显原值便于排查，派生量一律记 0，不抛异常。 */
    private fun blankResolution(
        widthMm: Double = 0.0,
        heightMm: Double = 0.0,
        spacingMm: Double = 0.0,
        threadMm: Double = 0.0,
        reason: FormReason = FormReason.INVALID,
        messageKey: String = "",
        adviceKey: String = "",
    ): FormResolution = FormResolution(
        reason = reason,
        messageKey = messageKey,
        adviceKey = adviceKey,
        resolved = false,
        widthMm = widthMm,
        heightMm = heightMm,
        spacingMm = spacingMm,
        threadMm = threadMm,
        areaMm2 = 0.0,
        cols = 0L,
        rows = 0L,
        stitchCount = 0L,
        threadLengthMm = 0.0,
    )

    companion object {
        /** 线粗非正失败码。 */
        const val CODE_THREAD_INVALID = 1

        /** 针距为零失败码。 */
        const val CODE_SPACING_ZERO = 2

        /** 含 NaN/无穷失败码。 */
        const val CODE_NAN_INPUT = 3
    }
}
