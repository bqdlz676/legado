package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gestureedge2.Edge2Event
import io.legado.app.core.host.gestureedge2.Edge2Mark
import io.legado.app.core.host.gestureedge2.Edge2Side
import io.legado.app.core.host.gestureedge2.Edge2Stage
import io.legado.app.core.host.gestureedge2.Edge2State
import io.legado.app.core.host.gestureedge2.Gestureedge2Host
import io.legado.app.core.host.gestureedge2.Gestureedge2Stats

/**
 * 最近边 / 拖拽比例边缘判定 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 最近边：core 取起点到四边内距最小者；内距 ≤ 边缘阈值记命中。阈值 [edgeThresholdPx]
 *   构造缝注入，默认 24px（core 既有默认）。
 * - 单位：拖拽比例沿法线向内折算 0–1000，整数截断并钳 [0, 1000]；core 内部整数运算，
 *   桥不做浮点二次换算。
 * - 拒收：画布非正、坐标越界、阈值为负由 core 落 Failed，不抛异常、不用 null 兜底。
 *
 * 持有方式：桥实例由 View 手势桥接侧持有；Host 为桥内部私有字段。
 */
class GestureEdge2Bridge(
    private val host: Gestureedge2Host = Gestureedge2Host(),
    /** 边缘命中阈值 px（默认 core 既有 24px）。 */
    private val edgeThresholdPx: Int = 24,
) {

    init {
        host.configure(edgeThresholdPx)
    }

    /** 一次边缘探测：起止坐标与画布宽高（px）均由外部入参。 */
    fun observe(
        startX: Int,
        startY: Int,
        endX: Int,
        endY: Int,
        canvasW: Int,
        canvasH: Int,
    ) {
        host.handle(
            Edge2Event.Observe(startX, startY, endX, endY, canvasW, canvasH),
        )
    }

    /** 复位：回到无样本初始态；累计统计不清零。 */
    fun reset() {
        host.handle(Edge2Event.Reset)
    }

    /** 当前判定快照只读副本。 */
    fun state(): Edge2State = host.state

    /** 命中边枚举。 */
    fun side(): Edge2Side = host.state.side

    /** 宿主四态。 */
    fun stage(): Edge2Stage = host.stage

    /** 拒收 / 降级原因；正常通过为空串。 */
    fun reason(): String = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): Edge2Mark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): Gestureedge2Stats = host.stats
}
