package io.legado.app.core.host.pageslider

import io.legado.app.core.host.pageslider.PageSliderEvent
import io.legado.app.core.host.pageslider.PageSliderMark
import io.legado.app.core.host.pageslider.PageSliderStage
import io.legado.app.core.host.pageslider.PageSliderStats
import io.legado.app.core.host.pageslider.SliderState

/**
 * 页码滑条状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 区间必须 min ≥ 0 且 max > min，否则回落 0..1 并计 invalid；步长 ≤0 回落 1 并计 invalid；
 * - Seek 先钳到 [min, max]（钳制计 clamped），再向下对齐到 step 倍数（对齐计 snapped）；
 * - Nudge 在边界不动且计 rejected；拖拽中 Nudge 被拒计 rejected，拖拽中 Seek 放行；
 * - 三态 Ready / Degraded（有 invalid / snapped / clamped）/ Empty（未设范围）；Failed 为契约对称预留。
 */
class PageSliderHost {

    /** 当前滑条快照（不可变，外部只读）。 */
    var slider: SliderState = SliderState(DEFAULT_MIN, DEFAULT_MIN, DEFAULT_MAX, DEFAULT_STEP, false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PageSliderStage = PageSliderStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PageSliderMark = PageSliderMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PageSliderStats = PageSliderStats.Empty
        private set

    /** 是否曾收到过合法或非法的区间设定：空态靠这个标志判，不能看当前区间是否为默认值。 */
    private var hasRange: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PageSliderEvent): SliderState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        val out = when (event) {
            is PageSliderEvent.SetRange -> onSetRange(event.min, event.max, event.step)
            is PageSliderEvent.Seek -> onSeek(event.value)
            is PageSliderEvent.Nudge -> onNudge(event.dir)
            PageSliderEvent.BeginDrag -> onBeginDrag()
            PageSliderEvent.EndDrag -> onEndDrag()
            PageSliderEvent.Reset -> onReset()
        }
        deriveStage()
        return out
    }

    private fun onSetRange(min: Int, max: Int, step: Int): SliderState {
        val rangeInvalid = min < 0 || max <= min
        val stepInvalid = step <= 0
        if (rangeInvalid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        if (stepInvalid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        val effMin = if (rangeInvalid) DEFAULT_MIN else min
        val effMax = if (rangeInvalid) DEFAULT_MAX else max
        val effStep = if (stepInvalid) DEFAULT_STEP else step

        val anchored = slider.value.coerceIn(effMin, effMax)
        val aligned = alignToStep(anchored, effMin, effMax, effStep)
        slider = SliderState(
            value = aligned.value,
            min = effMin,
            max = effMax,
            step = effStep,
            dragging = false,
        )
        hasRange = true
        lastMark = if (rangeInvalid || stepInvalid) PageSliderMark.INVALID else PageSliderMark.PLAIN
        lastHint = null
        deriveStage()
        return slider
    }

    private fun onSeek(value: Int): SliderState {
        val aligned = alignToStep(value, slider.min, slider.max, slider.step)
        slider = slider.copy(value = aligned.value)
        lastMark = when {
            aligned.clamped -> PageSliderMark.CLAMPED
            aligned.snapped -> PageSliderMark.SNAPPED
            else -> PageSliderMark.PLAIN
        }
        lastHint = null
        stats = stats.copy(
            clampedCount = stats.clampedCount + if (aligned.clamped) 1 else 0,
            snappedCount = stats.snappedCount + if (aligned.snapped) 1 else 0,
        )
        return slider
    }

    private fun onNudge(dir: Int): SliderState {
        if (slider.dragging) {
            reject()
            return slider
        }
        if (dir == 0) {
            reject()
            return slider
        }
        if (dir < 0 && slider.value <= slider.min) {
            reject()
            return slider
        }
        if (dir > 0 && slider.value >= slider.max) {
            reject()
            return slider
        }
        val candidate = slider.value + dir * slider.step
        val aligned = alignToStep(candidate, slider.min, slider.max, slider.step)
        slider = slider.copy(value = aligned.value)
        lastMark = when {
            aligned.clamped -> PageSliderMark.CLAMPED
            aligned.snapped -> PageSliderMark.SNAPPED
            else -> PageSliderMark.PLAIN
        }
        lastHint = null
        stats = stats.copy(
            clampedCount = stats.clampedCount + if (aligned.clamped) 1 else 0,
            snappedCount = stats.snappedCount + if (aligned.snapped) 1 else 0,
        )
        return slider
    }

    private fun onBeginDrag(): SliderState {
        slider = slider.copy(dragging = true)
        lastMark = PageSliderMark.PLAIN
        lastHint = null
        return slider
    }

    private fun onEndDrag(): SliderState {
        slider = slider.copy(dragging = false)
        lastMark = PageSliderMark.PLAIN
        lastHint = null
        return slider
    }

    private fun onReset(): SliderState {
        slider = SliderState(DEFAULT_MIN, DEFAULT_MIN, DEFAULT_MAX, DEFAULT_STEP, false)
        hasRange = false
        reason = null
        lastMark = PageSliderMark.PLAIN
        lastHint = null
        deriveStage()
        return slider
    }

    private fun reject() {
        lastMark = PageSliderMark.REJECTED
        lastHint = null
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    /** 钳制 + 步长对齐：先 coerceIn 出区间，再以 min 为基准向下取整到 step 倍数；越出末档回落 max。 */
    private fun alignToStep(value: Int, min: Int, max: Int, step: Int): AlignedValue {
        val clamped = value.coerceIn(min, max)
        val clampedFlag = clamped != value
        val steps = (clamped - min) / step
        var aligned = min + steps * step
        if (aligned > max) {
            aligned = max
        }
        val snappedFlag = aligned != clamped
        return AlignedValue(aligned, clampedFlag, snappedFlag)
    }

    private fun deriveStage() {
        stage = when {
            reason != null -> PageSliderStage.Failed
            !hasRange -> PageSliderStage.Empty
            stats.invalidCount > 0 || stats.clampedCount > 0 || stats.snappedCount > 0 -> PageSliderStage.Degraded
            else -> PageSliderStage.Ready
        }
    }

    /** 对齐结果内部载体：纯计算值，不对外暴露。 */
    private data class AlignedValue(
        val value: Int,
        val clamped: Boolean,
        val snapped: Boolean,
    )

    companion object {
        /** 默认下界（区间非法回落值）。 */
        const val DEFAULT_MIN: Int = 0

        /** 默认上界（区间非法回落值）。 */
        const val DEFAULT_MAX: Int = 1

        /** 默认步长（步长非法回落值）。 */
        const val DEFAULT_STEP: Int = 1
    }
}
