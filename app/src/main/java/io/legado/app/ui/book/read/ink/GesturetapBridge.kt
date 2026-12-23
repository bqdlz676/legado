package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gesturetap.GesturetapHost
import io.legado.app.core.host.gesturetap.GesturetapStats
import io.legado.app.core.host.gesturetap.TapDecision
import io.legado.app.core.host.gesturetap.TapEvent
import io.legado.app.core.host.gesturetap.TapMark
import io.legado.app.core.host.gesturetap.TapStage
import io.legado.app.core.host.gesturetap.TapState

/**
 * 点击 / 长按判定 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 判定口径：位移超抖动容差 [slopPx] 即抖动忽略（时长不再参与）；容差内且时长 ≥
 *   [longPressMs] 记长按；容差内且时长不足记点击。app 路由既有结论（点中字优先 /
 *   长按进文字选择）保持不变，core 判定作并行规则观测。
 * - 阈值：长按时长 ms、抖动容差 px 构造缝注入，默认 core 既有默认（400ms、8px）；
 *   负阈值由 core 落 Failed。
 * - 时钟：按下 / 抬起时刻 nowMs 入参代替系统钟。
 *
 * 持有方式：桥实例由 View 手势桥接侧持有；Host 为桥内部私有字段。
 */
class GesturetapBridge(
    private val host: GesturetapHost = GesturetapHost(),
    /** 长按阈值 ms（默认 core 既有 400ms）。 */
    private val longPressMs: Long = 400L,
    /** 抖动容差 px（默认 core 既有 8px）。 */
    private val slopPx: Float = 8f,
) {

    init {
        host.configure(longPressMs, slopPx)
    }

    /** 按下；坐标与时刻由壳层换算，nowMs 入参代替系统钟。 */
    fun down(x: Int, y: Int, nowMs: Long) {
        host.dispatch(TapEvent.Down(x, y, nowMs))
    }

    /** 抬起；与最近一次 Down 配对完成判定。 */
    fun up(x: Int, y: Int, nowMs: Long) {
        host.dispatch(TapEvent.Up(x, y, nowMs))
    }

    /** 复位到初始快照；累计统计不清零。 */
    fun reset() {
        host.dispatch(TapEvent.Reset)
    }

    /** 当前判定快照只读副本。 */
    fun state(): TapState = host.state

    /** 最近一次判定结论。 */
    fun decision(): TapDecision = host.state.decision

    /** 宿主四态。 */
    fun stage(): TapStage = host.stage

    /** 非法入参可读原因；常规为空串。 */
    fun reason(): String = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): TapMark = host.lastMark

    /** 最近一次可读提示。 */
    fun lastHint(): String = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): GesturetapStats = host.stats
}
