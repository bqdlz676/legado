package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gestureswipe2.Gestureswipe2Host
import io.legado.app.core.host.gestureswipe2.Gestureswipe2Stats
import io.legado.app.core.host.gestureswipe2.Swipe2Direction
import io.legado.app.core.host.gestureswipe2.Swipe2Event
import io.legado.app.core.host.gestureswipe2.Swipe2Mark
import io.legado.app.core.host.gestureswipe2.Swipe2Stage
import io.legado.app.core.host.gestureswipe2.Swipe2State

/**
 * 翻页滑动判定（位移 / 速度）app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 模型形状：app 仅出主轴枚举；core 同时输出方向、主轴位移（px）、速度（px/s，整数
 *   截断）与有效翻页标记。app 可见结论仍走既有主轴分类，core 结果作并行观测。
 * - 单位：位移 = max(|dx|, |dy|)；速度 = 位移 × 1000 / 时长（px/s），整数截断；
 *   阈值（最小位移 px、最小速度 px/s）构造缝注入，默认 core 既有默认（30px、300px/s）。
 * - 拒收：时长非正、阈值为负由 core 落 Failed，不抛异常、不用 null 兜底。
 *
 * 持有方式：桥实例由 View 手势桥接侧持有；Host 为桥内部私有字段。
 */
class Gestureswipe2Bridge(
    private val host: Gestureswipe2Host = Gestureswipe2Host(),
    /** 最小位移阈值 px（默认 core 既有 30px）。 */
    private val minDistancePx: Int = 30,
    /** 最小速度阈值 px/s（默认 core 既有 300px/s）。 */
    private val minVelocityPxPerSec: Int = 300,
) {

    init {
        host.configure(minDistancePx, minVelocityPxPerSec)
    }

    /** 一条完整轨迹：起止坐标与起止时刻（ms）由外部入参，宿主不取系统钟。 */
    fun track(
        startX: Int,
        startY: Int,
        startMs: Long,
        endX: Int,
        endY: Int,
        endMs: Long,
    ) {
        host.handle(
            Swipe2Event.Track(startX, startY, startMs, endX, endY, endMs),
        )
    }

    /** 复位：回到无样本初始态；累计统计不清零。 */
    fun reset() {
        host.handle(Swipe2Event.Reset)
    }

    /** 当前判定快照只读副本。 */
    fun state(): Swipe2State = host.state

    /** 判定方向。 */
    fun direction(): Swipe2Direction = host.state.direction

    /** 宿主四态。 */
    fun stage(): Swipe2Stage = host.stage

    /** 拒收 / 降级原因；正常通过为空串。 */
    fun reason(): String = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): Swipe2Mark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): Gestureswipe2Stats = host.stats
}
