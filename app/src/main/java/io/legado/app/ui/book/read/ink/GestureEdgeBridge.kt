package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gestureedge.EdgeEvent
import io.legado.app.core.host.gestureedge.EdgeMark
import io.legado.app.core.host.gestureedge.EdgeStage
import io.legado.app.core.host.gestureedge.EdgeState
import io.legado.app.core.host.gestureedge.GestureedgeHost
import io.legado.app.core.host.gestureedge.GestureedgeStats
import kotlin.math.roundToInt

/**
 * 阅读页边缘手势区判定 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 单位 / 基：app 边缘带按屏宽比例 [InkTokens.EDGE_FRACTION]（1/5）折算 px；core 入参为
 *   绝对边缘宽度 px。桥在 configure 时把比例折算成 px：edgePx = round(width × EDGE_FRACTION)，
 *   两侧坐标均 0 基、屏内区间 [0, width) / [0, height)。
 * - 分区模型：app 仅左右缘固定分带 + 底栏优先，纯函数出 [ReaderZone]；core 四边条带命中、
 *   阅读内缩矩形冲突判定、越屏拒收并带四态。app 可见分区仍以 [ZoneClassifier.classify]
 *   为唯一结论，core 探测结果作并行规则观测。
 * - 非法屏参：宽高非正 / 边缘宽度非法由 core 落 Failed，不抛异常。
 *
 * 持有方式：桥实例由 View 手势桥接侧持有；Host 为桥内部私有字段。
 */
class GestureEdgeBridge(
    private val host: GestureedgeHost = GestureedgeHost(),
) {

    /** 配置屏宽高；边缘宽度由既有比例 [InkTokens.EDGE_FRACTION] 折算 px。 */
    fun configure(screenWidth: Int, screenHeight: Int) {
        val edgePx = (screenWidth * InkTokens.EDGE_FRACTION).roundToInt()
        host.dispatch(EdgeEvent.Configure(screenWidth, screenHeight, edgePx))
    }

    /** 探测一个落点；坐标 Float px 由桥取整到 Int。 */
    fun probe(x: Float, y: Float) {
        host.dispatch(EdgeEvent.Probe(x.roundToInt(), y.roundToInt()))
    }

    /** 复位到初始快照；累计统计不清零。 */
    fun reset() {
        host.dispatch(EdgeEvent.Reset)
    }

    /** 当前探测快照只读副本。 */
    fun state(): EdgeState = host.state

    /** 宿主四态。 */
    fun stage(): EdgeStage = host.stage

    /** 状态不变量被破坏时的可读原因；常规为空串。 */
    fun reason(): String = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): EdgeMark = host.lastMark

    /** 最近一次可读提示。 */
    fun lastHint(): String = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): GestureedgeStats = host.stats
}
