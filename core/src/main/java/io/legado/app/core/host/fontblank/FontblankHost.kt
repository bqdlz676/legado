package io.legado.app.core.host.fontblank

/**
 * 字号空态状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：字号超出上下界判 SIZE_OUT_OF_RANGE，给回退档位与文案键；
 * - 判据②：屏宽低于最小可用宽度判 WIDTH_TOO_NARROW，给回退档位与文案键；
 * - 判据③：损坏标志非 0 判 SETTING_CORRUPT，优先级高于字号 / 屏宽检查；
 * - 判据④：三类空态均回落到默认字号 180 与默认倍数 170；
 * - 判据⑤：入参负值落 Failed，不计入常规空态计数；
 * - 判据⑥：Ready / Degraded(可回退越界) / Empty(未评估) / Failed(损坏或不变量)。
 *
 * 时间口径：本包不读系统时钟；如需时刻序列由事件入参携带。
 */
class FontblankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: FontblankState = FontblankState(
        reason = BlankReason.INITIAL,
        copyKey = FontblankSpec.KEY_INITIAL,
        fallbackSizeX10 = FontblankSpec.DEFAULT_SIZE_X10,
        fallbackRatioX100 = FontblankSpec.DEFAULT_RATIO_X100,
    )
        private set

    /** 宿主显式四态。 */
    var stage: FontblankStage = FontblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FontblankStats = FontblankStats.Empty
        private set

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 统计计数与状态判定在同一入口收口，避免旁路绕过计数直接改态。
     */
    fun dispatch(event: FontblankEvent): FontblankState {
        return when (event) {
            is FontblankEvent.Evaluate -> onEvaluate(event.sizeX10, event.widthPx, event.corruptFlag)
            FontblankEvent.Reset -> onReset()
        }
    }

    /** 判据①②③④⑤：按优先级裁决一次评估。 */
    private fun onEvaluate(sizeX10: Int, widthPx: Int, corruptFlag: Int): FontblankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (sizeX10 < 0 || widthPx < 0 || corruptFlag < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = FontblankStage.Failed
            reason = "negative blank value"
            state = state.copy(reason = BlankReason.SETTING_CORRUPT, copyKey = FontblankSpec.KEY_CORRUPT)
            return state
        }

        if (corruptFlag != 0) {
            // 判据③：损坏优先，覆盖其余检查。
            stats = stats.copy(corruptCount = stats.corruptCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            stage = FontblankStage.Failed
            reason = "setting corrupt"
            state = FontblankState(
                reason = BlankReason.SETTING_CORRUPT,
                copyKey = FontblankSpec.KEY_CORRUPT,
                fallbackSizeX10 = FontblankSpec.DEFAULT_SIZE_X10,
                fallbackRatioX100 = FontblankSpec.DEFAULT_RATIO_X100,
            )
            return state
        }

        if (!FontblankSpec.sizeInRange(sizeX10)) {
            // 判据①：字号超界。
            stats = stats.copy(sizeOORCount = stats.sizeOORCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            stage = FontblankStage.Degraded
            reason = null
            state = FontblankState(
                reason = BlankReason.SIZE_OUT_OF_RANGE,
                copyKey = FontblankSpec.KEY_SIZE_OUT,
                fallbackSizeX10 = FontblankSpec.DEFAULT_SIZE_X10,
                fallbackRatioX100 = FontblankSpec.DEFAULT_RATIO_X100,
            )
            return state
        }

        if (widthPx < FontblankSpec.MIN_WIDTH_PX) {
            // 判据②：屏宽过窄。
            stats = stats.copy(narrowCount = stats.narrowCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            stage = FontblankStage.Degraded
            reason = null
            state = FontblankState(
                reason = BlankReason.WIDTH_TOO_NARROW,
                copyKey = FontblankSpec.KEY_WIDTH_NARROW,
                fallbackSizeX10 = FontblankSpec.DEFAULT_SIZE_X10,
                fallbackRatioX100 = FontblankSpec.DEFAULT_RATIO_X100,
            )
            return state
        }

        // 判据⑥：组合正常。
        stats = stats.copy(readyCount = stats.readyCount + 1)
        stage = FontblankStage.Ready
        reason = null
        state = FontblankState(
            reason = BlankReason.READY,
            copyKey = FontblankSpec.KEY_READY,
            fallbackSizeX10 = FontblankSpec.DEFAULT_SIZE_X10,
            fallbackRatioX100 = FontblankSpec.DEFAULT_RATIO_X100,
        )
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): FontblankState {
        state = FontblankState(
            reason = BlankReason.INITIAL,
            copyKey = FontblankSpec.KEY_INITIAL,
            fallbackSizeX10 = FontblankSpec.DEFAULT_SIZE_X10,
            fallbackRatioX100 = FontblankSpec.DEFAULT_RATIO_X100,
        )
        stage = FontblankStage.Empty
        reason = null
        return state
    }
}
