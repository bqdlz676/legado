package io.legado.app.core.a2.gesture2

/**
 * 手势只读统计快照：识别结束后任何操作都不改这份数值。
 *
 * @param recognizeCount 进入识别的轨迹总数
 * @param tapCount 点击型候选次数
 * @param longPressCount 长按型候选次数
 * @param slideCount 滑动型候选次数
 * @param doubleTapCount 双击型次数
 * @param resolvedCount 裁决唯一胜出次数
 * @param tieCount 裁决并列次数
 * @param stillCount 仍按次数
 * @param invalidCount 非法输入次数
 */
data class GestureStats(
    val recognizeCount: Int,
    val tapCount: Int,
    val longPressCount: Int,
    val slideCount: Int,
    val doubleTapCount: Int,
    val resolvedCount: Int,
    val tieCount: Int,
    val stillCount: Int,
    val invalidCount: Int,
) {

    companion object {

        /** 空动效归零快照：所有计数为 0。
         *  为什么显式造一份而不是留空引用：上层展示统计时不必再判空，空集口径唯一。 */
        val Empty: GestureStats = GestureStats(
            recognizeCount = 0,
            tapCount = 0,
            longPressCount = 0,
            slideCount = 0,
            doubleTapCount = 0,
            resolvedCount = 0,
            tieCount = 0,
            stillCount = 0,
            invalidCount = 0,
        )

        /** 由累加器装快照。 */
        fun snapshot(
            recognizeCount: Int,
            tapCount: Int,
            longPressCount: Int,
            slideCount: Int,
            doubleTapCount: Int,
            resolvedCount: Int,
            tieCount: Int,
            stillCount: Int,
            invalidCount: Int,
        ): GestureStats = GestureStats(
            recognizeCount = recognizeCount,
            tapCount = tapCount,
            longPressCount = longPressCount,
            slideCount = slideCount,
            doubleTapCount = doubleTapCount,
            resolvedCount = resolvedCount,
            tieCount = tieCount,
            stillCount = stillCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 手势统计累加器：只增不改，与纯数据快照分开。
 *
 * 为什么识别与裁决分两个入口入账：识别候选可能一轨迹多型，各型分别归口；裁决结论是
 * 另一条时序链路，resolved/tie 不与候选计数串账，对账时两路能各自回溯。
 */
class GestureStatsRecorder {

    private var recognized = 0
    private var taps = 0
    private var longPresses = 0
    private var slides = 0
    private var doubleTaps = 0
    private var resolved = 0
    private var ties = 0
    private var stills = 0
    private var invalids = 0

    /** 记一次识别；非法与仍按不进各型候选账。 */
    fun addRecognition(recognition: Recognition) {
        recognized += 1
        when {
            recognition.invalid -> invalids += 1
            recognition.still -> stills += 1
            else -> recognition.candidates.forEach { candidate ->
                when (candidate) {
                    GestureType.TAP -> taps += 1
                    GestureType.LONG_PRESS -> longPresses += 1
                    GestureType.SLIDE -> slides += 1
                    GestureType.DOUBLE_TAP -> doubleTaps += 1
                }
            }
        }
    }

    /** 记一次裁决结论；双击型经合成器入账时由本入口的上游识别分支归口。 */
    fun addVeto(veto: VetoOutcome) {
        when (veto) {
            is VetoOutcome.Resolved -> resolved += 1
            is VetoOutcome.Tie -> ties += 1
        }
    }

    /** 直接记一条双击；供合成器在 TAP/DOUBLE_TAP 归口时补账。 */
    fun addDoubleTap() {
        doubleTaps += 1
    }

    /** 复制当前计数为只读快照。 */
    fun snapshot(): GestureStats = GestureStats.snapshot(
        recognizeCount = recognized,
        tapCount = taps,
        longPressCount = longPresses,
        slideCount = slides,
        doubleTapCount = doubleTaps,
        resolvedCount = resolved,
        tieCount = ties,
        stillCount = stills,
        invalidCount = invalids,
    )
}
