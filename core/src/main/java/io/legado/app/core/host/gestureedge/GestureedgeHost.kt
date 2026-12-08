package io.legado.app.core.host.gestureedge

import io.legado.app.core.host.gestureedge.EdgeEvent
import io.legado.app.core.host.gestureedge.EdgeMark
import io.legado.app.core.host.gestureedge.EdgeStage
import io.legado.app.core.host.gestureedge.EdgeState

/**
 * 边缘手势区判定迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 左 / 右 / 上 / 下缘按条带宽度命中，左缘即系统返回区；
 * - 阅读区冲突 = 命中缘条带，且落点落在阅读内缩矩形之内；
 * - 落点越屏记越屏标记并拒收；屏宽高非正 / 边缘宽度非法落非法态；
 * - 四态 Ready / Degraded(有冲突) / Empty(无样本) / Failed(非法入参)。
 */
class GestureedgeHost {

    /** 当前探测快照（不可变，外部只读）。 */
    var state: EdgeState = EdgeState(
        inLeftEdge = false,
        inRightEdge = false,
        inTopEdge = false,
        inBottomEdge = false,
        inSystemReturn = false,
        readingConflict = false,
        insideScreen = false,
        x = 0,
        y = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: EdgeStage = EdgeStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: EdgeMark = EdgeMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GestureedgeStats = GestureedgeStats.Empty
        private set

    /** 屏宽（px），未配置为 0。 */
    private var screenWidth: Int = 0

    /** 屏高（px），未配置为 0。 */
    private var screenHeight: Int = 0

    /** 缘条带宽度（px），默认 24。 */
    private var edgeWidthPx: Int = 24

    /** 是否完成过至少一次探测。 */
    private var probedOnce: Boolean = false

    /** 事件入口：先累计事件总数，再按封闭集合分发到探测 / 配置 / 复位。
     * 为什么单设入口：壳层只发事件不直改内部字段，保证探测与配置共用同一套计数口径。 */
    fun dispatch(event: EdgeEvent): EdgeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is EdgeEvent.Probe -> onProbe(event.x, event.y)
            is EdgeEvent.Configure -> onConfigure(event.screenWidth, event.screenHeight, event.edgeWidthPx)
            EdgeEvent.Reset -> onReset()
        }
    }

    /** 探测一个落点：命中缘条带并判定是否与阅读区冲突。 */
    fun probe(x: Int, y: Int): EdgeState {
        if (screenWidth <= 0 || screenHeight <= 0) {
            // 未配置屏参：拒收，不改快照。
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = EdgeMark.OUT_OF_SCREEN
            lastHint = "screen-not-configured"
            return state
        }
        val insideScreen = x >= 0 && x < screenWidth && y >= 0 && y < screenHeight
        if (!insideScreen) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = EdgeMark.OUT_OF_SCREEN
            lastHint = "point-out-of-screen"
            state = state.copy(insideScreen = false, x = x, y = y)
            return state
        }
        val inLeftEdge = x < edgeWidthPx
        val inRightEdge = x > screenWidth - edgeWidthPx
        val inTopEdge = y < edgeWidthPx
        val inBottomEdge = y > screenHeight - edgeWidthPx
        val edgeHit = inLeftEdge || inRightEdge || inTopEdge || inBottomEdge
        val inReadingZone = x >= 0 && x <= screenWidth && y >= 0 && y <= screenHeight
        val readingConflict = edgeHit && inReadingZone
        state = EdgeState(
            inLeftEdge = inLeftEdge,
            inRightEdge = inRightEdge,
            inTopEdge = inTopEdge,
            inBottomEdge = inBottomEdge,
            inSystemReturn = inLeftEdge,
            readingConflict = readingConflict,
            insideScreen = true,
            x = x,
            y = y,
        )
        when {
            readingConflict -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = EdgeMark.CONFLICT
                lastHint = "edge-reading-conflict"
            }
            edgeHit -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = EdgeMark.EDGE
                lastHint = "edge-hit"
            }
            else -> {
                lastMark = EdgeMark.PLAIN
                lastHint = ""
            }
        }
        probedOnce = true
        refreshStage()
        return state
    }

    /** 配置屏参与缘条带宽度；非法参数落非法态，不覆盖既有配置。 */
    fun configure(screenWidth: Int, screenHeight: Int, edgeWidthPx: Int): EdgeState {
        val minSide = Math.min(screenWidth, screenHeight)
        if (screenWidth <= 0 || screenHeight <= 0 || edgeWidthPx < 0 || edgeWidthPx > minSide / 2) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = EdgeMark.INVALID
            lastHint = "invalid-screen-params"
            stage = EdgeStage.Failed
            reason = "screen params are invalid"
            return state
        }
        this.screenWidth = screenWidth
        this.screenHeight = screenHeight
        this.edgeWidthPx = edgeWidthPx
        lastMark = EdgeMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onProbe(x: Int, y: Int): EdgeState = probe(x, y)

    private fun onConfigure(screenWidth: Int, screenHeight: Int, edgeWidthPx: Int): EdgeState =
        configure(screenWidth, screenHeight, edgeWidthPx)

    private fun onReset(): EdgeState {
        state = EdgeState(
            inLeftEdge = false,
            inRightEdge = false,
            inTopEdge = false,
            inBottomEdge = false,
            inSystemReturn = false,
            readingConflict = false,
            insideScreen = false,
            x = 0,
            y = 0,
        )
        probedOnce = false
        screenWidth = 0
        screenHeight = 0
        edgeWidthPx = 24
        stage = EdgeStage.Empty
        reason = ""
        lastMark = EdgeMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == EdgeStage.Failed) return
        stage = when {
            stats.finishedCount > 0 -> EdgeStage.Degraded
            !probedOnce -> EdgeStage.Empty
            else -> EdgeStage.Ready
        }
    }
}
