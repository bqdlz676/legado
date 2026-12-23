package io.legado.app.core.host.gestureblank

import io.legado.app.core.host.gestureblank.Blank2Event
import io.legado.app.core.host.gestureblank.Blank2Kind
import io.legado.app.core.host.gestureblank.Blank2Mark
import io.legado.app.core.host.gestureblank.Blank2Stage
import io.legado.app.core.host.gestureblank.Blank2State

/**
 * 手势空态判定宿主（纯 JVM，可单测）。
 *
 * 核查顺序（先命中先收口，后序不再回改）：
 * 1. 起止坐标任一缺失：COORD_MISSING，Empty；
 * 2. 画布宽或高非正：CANVAS_ZERO，Empty；
 * 3. 阈值为负：THRESHOLD_ILLEGAL，Failed；
 * 4. 上下文齐备：NONE，Ready。
 * 每种空态给稳定文案键与建议；不抛异常、不用 null 兜底。
 */
class GestureblankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: Blank2State = Blank2State(
        kind = Blank2Kind.NONE,
        copyKey = "",
        suggestion = "",
        reason = "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Blank2Stage = Blank2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Blank2Mark = Blank2Mark.OK
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GestureblankStats = GestureblankStats.Empty
        private set

    /** 状态机入口：只收 [Blank2Event]，不落平台类型。 */
    fun handle(event: Blank2Event) {
        when (event) {
            is Blank2Event.Inspect -> onInspect(event)
            Blank2Event.Reset -> onReset()
        }
    }

    private fun onReset() {
        state = Blank2State(Blank2Kind.NONE, "", "", "")
        stage = Blank2Stage.Empty
        reason = ""
        lastMark = Blank2Mark.OK
    }

    private fun onInspect(e: Blank2Event.Inspect) {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (!e.hasStart || !e.hasEnd) {
            state = Blank2State(
                kind = Blank2Kind.COORD_MISSING,
                copyKey = "gesture.blank.coord_missing",
                suggestion = "请重新落笔，提供完整的起止坐标",
                reason = "start or end coordinate missing",
            )
            stage = Blank2Stage.Empty
            reason = state.reason
            lastMark = Blank2Mark.MISSING_COORD
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return
        }
        if (e.canvasW <= 0 || e.canvasH <= 0) {
            state = Blank2State(
                kind = Blank2Kind.CANVAS_ZERO,
                copyKey = "gesture.blank.canvas_zero",
                suggestion = "等待版面尺寸就绪后再识别手势",
                reason = "canvas size non-positive: ${e.canvasW}x${e.canvasH}",
            )
            stage = Blank2Stage.Empty
            reason = state.reason
            lastMark = Blank2Mark.ZERO_CANVAS
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            return
        }
        if (e.threshold < 0) {
            state = Blank2State(
                kind = Blank2Kind.THRESHOLD_ILLEGAL,
                copyKey = "gesture.blank.threshold_illegal",
                suggestion = "将阈值复位为非负整数后重试",
                reason = "threshold negative: ${e.threshold}",
            )
            stage = Blank2Stage.Failed
            reason = state.reason
            lastMark = Blank2Mark.BAD_THRESHOLD
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return
        }
        state = Blank2State(Blank2Kind.NONE, "", "", "")
        stage = Blank2Stage.Ready
        reason = ""
        lastMark = Blank2Mark.OK
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
    }
}
