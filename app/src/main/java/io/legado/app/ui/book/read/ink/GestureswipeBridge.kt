package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gestureswipe.GestureswipeHost
import io.legado.app.core.host.gestureswipe.GestureswipeStats
import io.legado.app.core.host.gestureswipe.SwipeDirection
import io.legado.app.core.host.gestureswipe.SwipeEvent
import io.legado.app.core.host.gestureswipe.SwipeMark
import io.legado.app.core.host.gestureswipe.SwipeStage
import io.legado.app.core.host.gestureswipe.SwipeState

/**
 * 滑动方向 / 速度判定 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 模型形状：app 仅出主轴枚举 [SwipeAxis]（横 / 纵 / None）；core 计算首末欧氏距离、
 *   平均速度（px/ms，浮点）、有效翻页与方向四向。app 可见主轴结论仍由既有
 *   [SwipeAxis.classify] 产出，core 距离 / 速度 / 有效标记作并行规则观测。
 * - 阈值：最小位移 / 最小速度构造缝注入，默认取 core 既有默认（30px、0.2px/ms）；
 *   负阈值由 core 落 Failed。
 * - 时长：时长先判零（非正落 Invalid）；首末重合记 [SwipeDirection.NONE]。
 *
 * 持有方式：桥实例由 View 手势桥接侧持有；Host 为桥内部私有字段。
 */
class GestureswipeBridge(
    private val host: GestureswipeHost = GestureswipeHost(),
) {

    /** 追加一个采样点；时刻 nowMs 入参代替系统钟。 */
    fun addPoint(x: Int, y: Int, nowMs: Long) {
        host.dispatch(SwipeEvent.AddPoint(x, y, nowMs))
    }

    /** 重设判定阈值；负值由 core 拒收。 */
    fun configure(minDistancePx: Float, minVelocityPxPerMs: Float) {
        host.dispatch(SwipeEvent.Configure(minDistancePx, minVelocityPxPerMs))
    }

    /** 用已累积轨迹点完成一次分析。 */
    fun analyze() {
        host.dispatch(SwipeEvent.Analyze)
    }

    /** 复位到初始快照；累计统计不清零。 */
    fun reset() {
        host.dispatch(SwipeEvent.Reset)
    }

    /** 当前分析快照只读副本。 */
    fun state(): SwipeState = host.state

    /** 判定方向。 */
    fun direction(): SwipeDirection = host.state.direction

    /** 宿主四态。 */
    fun stage(): SwipeStage = host.stage

    /** 非法入参可读原因；常规为空串。 */
    fun reason(): String = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): SwipeMark = host.lastMark

    /** 最近一次可读提示。 */
    fun lastHint(): String = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): GestureswipeStats = host.stats
}
