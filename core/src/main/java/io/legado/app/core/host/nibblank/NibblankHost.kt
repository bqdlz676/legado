package io.legado.app.core.host.nibblank

import kotlin.math.PI

/**
 * 笔毫兜底状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 收口顺序（先致命后边界，避免一种输入被两种归因抢判）：
 * ① 任一项 NaN → ALL_NAN；② 笔头长为负 → NEGATIVE_TIP；③ 杆长为零 → EMPTY_SHAFT；
 * ④ 杆径为零 → ZERO_DIAMETER；⑤ 任一项超上限 → OVERSIZE；⑥ 任一项低于下限 → UNDERSIZE；
 * ⑦ 正常 → NORMAL。非正常态回填量度一律记 0，回显原值；极巨/极微可经钳制挽救，recovered 记 true。
 * nowMs 仅入参透传，不取系统时钟。
 */
class NibblankHost {

    /** 当前兜底结论（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        kind = BlankKind.NORMAL,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        recovered = false,
        shaftLength = 0.0,
        shaftDiameter = 0.0,
        tipLength = 0.0,
        fallbackGrip = 0.0,
        fallbackTaper = 0.0,
        fallbackCapacity = 0.0,
        reasonCode = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.NORMAL
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: NibblankStats = NibblankStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口。
     * 为什么 NaN 闸门、负值拦截与六类兜底收口在本入口：归因码、四态与回填值只随本入口推进，
     * 外部不就地改兜底结论，同一项输入重复归因一致，复位只清结论而累计台账不清零。
     */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        val anyNan = e.shaftLength.isNaN() || e.shaftDiameter.isNaN() || e.tipLength.isNaN()
        if (anyNan) {
            stats = stats.copy(failedCount = stats.failedCount + 1, allNanCount = stats.allNanCount + 1)
            return settle(
                kind = BlankKind.ALL_NAN,
                mark = BlankMark.ALL_NAN,
                message = "nibblank-all-nan",
                advice = "nibblank-advice-reenter",
                resolved = false,
                recovered = false,
                stage = BlankStage.Failed,
                code = CODE_ALL_NAN,
                shaft = e.shaftLength,
                diameter = e.shaftDiameter,
                tip = e.tipLength,
            )
        }
        if (e.tipLength < 0.0) {
            stats = stats.copy(failedCount = stats.failedCount + 1, negativeTipCount = stats.negativeTipCount + 1)
            return settle(
                kind = BlankKind.NEGATIVE_TIP,
                mark = BlankMark.NEGATIVE_TIP,
                message = "nibblank-negative-tip",
                advice = "nibblank-advice-check-tip",
                resolved = false,
                recovered = false,
                stage = BlankStage.Failed,
                code = CODE_NEGATIVE_TIP,
                shaft = e.shaftLength,
                diameter = e.shaftDiameter,
                tip = e.tipLength,
            )
        }
        if (e.shaftLength == 0.0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, emptyShaftCount = stats.emptyShaftCount + 1)
            return settle(
                kind = BlankKind.EMPTY_SHAFT,
                mark = BlankMark.EMPTY_SHAFT,
                message = "nibblank-empty-shaft",
                advice = "nibblank-advice-set-shaft",
                resolved = false,
                recovered = false,
                stage = BlankStage.Empty,
                code = CODE_EMPTY_SHAFT,
                shaft = e.shaftLength,
                diameter = e.shaftDiameter,
                tip = e.tipLength,
            )
        }
        if (e.shaftDiameter == 0.0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, zeroDiameterCount = stats.zeroDiameterCount + 1)
            return settle(
                kind = BlankKind.ZERO_DIAMETER,
                mark = BlankMark.ZERO_DIAMETER,
                message = "nibblank-zero-diameter",
                advice = "nibblank-advice-set-diameter",
                resolved = false,
                recovered = false,
                stage = BlankStage.Empty,
                code = CODE_ZERO_DIAMETER,
                shaft = e.shaftLength,
                diameter = e.shaftDiameter,
                tip = e.tipLength,
            )
        }
        if (oversize(e.shaftLength, e.shaftDiameter, e.tipLength)) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1, oversizeCount = stats.oversizeCount + 1)
            return settle(
                kind = BlankKind.OVERSIZE,
                mark = BlankMark.OVERSIZE,
                message = "nibblank-oversize",
                advice = "nibblank-advice-clamp-high",
                resolved = false,
                recovered = true,
                stage = BlankStage.Degraded,
                code = CODE_OVERSIZE,
                shaft = e.shaftLength,
                diameter = e.shaftDiameter,
                tip = e.tipLength,
            )
        }
        if (undersize(e.shaftLength, e.shaftDiameter, e.tipLength)) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1, undersizeCount = stats.undersizeCount + 1)
            return settle(
                kind = BlankKind.UNDERSIZE,
                mark = BlankMark.UNDERSIZE,
                message = "nibblank-undersize",
                advice = "nibblank-advice-clamp-low",
                resolved = false,
                recovered = true,
                stage = BlankStage.Degraded,
                code = CODE_UNDERSIZE,
                shaft = e.shaftLength,
                diameter = e.shaftDiameter,
                tip = e.tipLength,
            )
        }
        val grip = e.shaftLength * GRIP_RATIO
        val taper = e.tipLength / e.shaftDiameter
        val radius = e.shaftDiameter / 2.0
        val capacity = PI / 3.0 * radius * radius * e.tipLength
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.NORMAL
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            kind = BlankKind.NORMAL,
            messageKey = "nibblank-normal",
            adviceKey = "nibblank-advice-none",
            resolved = true,
            recovered = false,
            shaftLength = e.shaftLength,
            shaftDiameter = e.shaftDiameter,
            tipLength = e.tipLength,
            fallbackGrip = grip,
            fallbackTaper = taper,
            fallbackCapacity = capacity,
            reasonCode = 0,
        )
        configured = true
        stage = BlankStage.Ready
        return state
    }

    /** 极巨判定：三项任一超过上限；上限取传统毛笔常规量度的外沿。 */
    private fun oversize(shaft: Double, diameter: Double, tip: Double): Boolean =
        shaft > SHAFT_MAX || diameter > DIAM_MAX || tip > TIP_MAX

    /** 极微判定：三项任一低于下限（零值已在前面分支收口，此处只查正区间内的过小值）。 */
    private fun undersize(shaft: Double, diameter: Double, tip: Double): Boolean =
        shaft < SHAFT_MIN || diameter < DIAM_MIN || tip < TIP_MIN

    /** 兜底收口统一出口：回填量度记 0，归因码与四态写死，保证任何边界输入都有确定对象。 */
    private fun settle(
        kind: BlankKind,
        mark: BlankMark,
        message: String,
        advice: String,
        resolved: Boolean,
        recovered: Boolean,
        stage: BlankStage,
        code: Int,
        shaft: Double,
        diameter: Double,
        tip: Double,
    ): BlankResolution {
        lastMark = mark
        lastHint = message
        reasonCode = code
        state = BlankResolution(
            kind = kind,
            messageKey = message,
            adviceKey = advice,
            resolved = resolved,
            recovered = recovered,
            shaftLength = shaft,
            shaftDiameter = diameter,
            tipLength = tip,
            fallbackGrip = 0.0,
            fallbackTaper = 0.0,
            fallbackCapacity = 0.0,
            reasonCode = code,
        )
        configured = true
        this.stage = stage
        return state
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            kind = BlankKind.NORMAL,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            recovered = false,
            shaftLength = 0.0,
            shaftDiameter = 0.0,
            tipLength = 0.0,
            fallbackGrip = 0.0,
            fallbackTaper = 0.0,
            fallbackCapacity = 0.0,
            reasonCode = 0,
        )
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.NORMAL
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_EMPTY_SHAFT = 1
        const val CODE_ZERO_DIAMETER = 2
        const val CODE_NEGATIVE_TIP = 3
        const val CODE_ALL_NAN = 4
        const val CODE_OVERSIZE = 5
        const val CODE_UNDERSIZE = 6

        const val GRIP_RATIO = 0.4
        const val SHAFT_MIN = 50.0
        const val SHAFT_MAX = 300.0
        const val DIAM_MIN = 4.0
        const val DIAM_MAX = 30.0
        const val TIP_MIN = 5.0
        const val TIP_MAX = 80.0
    }
}
